//! 统一的退出管线：**所有**「结束 MCTier」的入口都汇到这里。
//!
//! # 为什么需要这个模块
//!
//! 以前退出逻辑散落在四五个地方，各自为政，于是出现了「点了关闭/退出，窗口没了但进程
//! 还在跑」这类问题。根因有三类，都必须在这一层解决：
//!
//! 1. **macOS 的 `Cmd+Q` / 应用菜单「退出 MCTier」根本不发 `RunEvent::ExitRequested`。**
//!    tao 在 `applicationWillTerminate` 里直接发 `Event::LoopDestroyed`，Tauri 只把它
//!    映射成 `RunEvent::Exit`。原来只监听 `ExitRequested`，等于这条最常见的退出路径
//!    完全跳过清理（网络会话、hosts、配置、特权守护进程、原生采集统统没收拾）。
//! 2. **清理全程是纯 `await`，没有任何硬截止。** 任何一步卡住（AppCore 锁被长任务占着、
//!    守护进程命令 FIFO 的阻塞 `open()`、磁盘慢、DNS 慢）都会让 `app.exit()` 永远不被
//!    调用——表现就是「关掉了，但进程一直在」。
//! 3. **重复点击没有任何效果**：`SHUTDOWN_IN_PROGRESS` 一旦置位就再也不复位，第一次清理
//!    卡住之后，后面每一次「退出」都被 `return` 吞掉，应用彻底退不掉。
//!
//! 现在的保证：
//! - 首次退出 → 限时清理（每步都有 `timeout`）→ 结束事件循环 → 进程结束；
//! - 清理期间**独立 OS 线程**盯着 [`HARD_DEADLINE`]，到点直接 `std::process::exit`，
//!   无论清理卡在哪儿都不会留下「看不见但还活着」的进程；
//! - `RunEvent::Exit`（macOS Cmd+Q 路径）做一次同步兜底清理，保证那条路也不再漏清理；
//! - `SIGTERM`/`SIGINT`/`SIGHUP`（系统注销、活动监视器「退出」）转成同一条退出管线。
//!
//! 任何新加的退出入口都必须调用本模块的函数，**不允许**再直接 `app.exit()`。

use std::sync::atomic::{AtomicBool, AtomicU8, Ordering};
use std::time::{Duration, Instant};
use tauri::{AppHandle, Manager};

use crate::modules::tauri_commands::AppState;

/// 核心服务（大厅/信令/网络/hosts/配置）清理预算。
pub const CORE_BUDGET: Duration = Duration::from_secs(6);
/// 特权守护进程回收预算。
#[cfg(target_os = "macos")]
pub const DAEMON_BUDGET: Duration = Duration::from_secs(3);
/// 等进行中的录像落盘的最长时间。
pub const RECORDING_GRACE: Duration = Duration::from_secs(8);
/// 整体硬截止：到这个时刻无论清理进行到哪一步，进程都必须结束。
pub const HARD_DEADLINE: Duration = Duration::from_secs(10);
/// 事件循环应当在这个时间内响应退出；否则直接从进程层面结束。
const EVENT_LOOP_GRACE: Duration = Duration::from_millis(1500);

const IDLE: u8 = 0;
const CLEANING: u8 = 1;
const DONE: u8 = 2;

/// 退出状态机。
///
/// 单独抽出来是为了能脱离 Tauri 运行时做单元测试——退出流程最怕的就是「状态机本身
/// 写错」，而它在真实应用里没法可靠复现。
pub struct QuitGate(AtomicU8);

impl QuitGate {
    pub const fn new() -> Self {
        Self(AtomicU8::new(IDLE))
    }

    /// 抢到「由我启动清理管线」的角色。只有第一次返回 `true`。
    pub fn begin(&self) -> bool {
        self.0
            .compare_exchange(IDLE, CLEANING, Ordering::AcqRel, Ordering::Acquire)
            .is_ok()
    }

    /// 清理管线是否正在跑（用于区分「重复退出请求」与「前端录像收尾回执」）。
    pub fn is_cleaning(&self) -> bool {
        self.0.load(Ordering::Acquire) == CLEANING
    }

    /// 标记退出已排定；返回 `true` 表示是本次调用把它从「未完成」推到「完成」的。
    pub fn finish(&self) -> bool {
        self.0.swap(DONE, Ordering::AcqRel) != DONE
    }

    #[cfg(test)]
    fn phase(&self) -> u8 {
        self.0.load(Ordering::Acquire)
    }
}

impl Default for QuitGate {
    fn default() -> Self {
        Self::new()
    }
}

static GATE: QuitGate = QuitGate::new();

/// 用户/系统请求退出：首次调用启动限时清理管线，之后由硬截止兜底。
///
/// 幂等；重复调用只记日志，不会并行跑第二套清理（清理之间会互相抢锁）。
pub fn request_exit(app: &AppHandle, reason: &str) {
    if !GATE.begin() {
        log::info!("退出请求（{reason}）重复到达，退出管线已在进行中，忽略");
        return;
    }
    log::info!(
        "退出请求（{reason}）：开始限时清理，硬截止 {:?}",
        HARD_DEADLINE
    );
    start_watchdog(app.clone());
    let app = app.clone();
    tauri::async_runtime::spawn(async move {
        cleanup(&app, true).await;
        force_exit(&app, "清理完成");
    });
}

/// 前端 `exit_app` 命令入口。
///
/// 清理已经在跑时，这通常意味着「录像已经落盘，可以继续了」——此时**不能**把整个
/// 进程硬关掉（会丢掉还没做完的网络/hosts 清理），只需让管线继续等待即可。
pub fn exit_from_frontend(app: &AppHandle) {
    if GATE.is_cleaning() {
        log::info!("前端回报退出收尾完成，退出管线继续");
        return;
    }
    request_exit(app, "前端退出命令");
}

/// 重启前退出：先回收特权守护进程，再结束当前进程。
pub async fn exit_for_restart(app: &AppHandle) {
    #[cfg(target_os = "macos")]
    {
        if tokio::time::timeout(
            Duration::from_millis(1500),
            crate::modules::macos_privileged_daemon::shutdown_daemon(),
        )
        .await
        .is_err()
        {
            log::warn!("重启前回收特权守护进程超时，继续重启");
        }
    }
    force_exit(app, "重启以应用新设置");
}

/// 立刻结束（不跑清理）。只用于「清理已排定」或「必须马上让位给新进程」的场景。
pub fn force_exit(app: &AppHandle, reason: &str) {
    GATE.finish();
    log::info!("MCTier 退出：{reason}；结束事件循环");
    app.exit(0);
    // `app.exit()` 只是给事件循环发消息。如果事件循环此刻被占住（窗口已隐藏、
    // 主线程卡在某个回调里），这条消息可能永远不被处理——所以再补一刀，
    // 保证进程一定在这之后结束。宁可日志没写完，也不能留一个看不见的僵尸进程。
    std::thread::spawn(|| {
        std::thread::sleep(EVENT_LOOP_GRACE);
        log::warn!("事件循环未在 {EVENT_LOOP_GRACE:?} 内结束，直接终止进程");
        std::process::exit(0);
    });
}

/// `RunEvent::Exit` 入口：事件循环已经结束，主线程可以安全阻塞做最后一次清理。
///
/// macOS 上 `Cmd+Q`、应用菜单「退出 MCTier」、系统关机都走这条路，而它们
/// **不会**触发 `ExitRequested`；不在这里补一次，就等于这些退出方式从来不清理。
pub fn exit_blocking(app: &AppHandle) {
    if !GATE.finish() {
        // 正常路径：清理管线已经跑完并自己调了 `app.exit()`，这里无事可做。
        return;
    }
    log::info!("事件循环结束（未走清理管线）：执行同步兜底清理");
    let app = app.clone();
    let budget = HARD_DEADLINE;
    // 事件循环已停，主线程不再被 UI 依赖，阻塞是安全的；但仍加 catch_unwind，
    // 免得运行时已销毁时 panic 导致进程以异常码退出。
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(move || {
        tauri::async_runtime::block_on(async move {
            if tokio::time::timeout(budget, cleanup(&app, false))
                .await
                .is_err()
            {
                log::error!("兜底清理超过 {budget:?}，放弃剩余步骤");
            }
        })
    }));
    if result.is_err() {
        log::error!("兜底清理过程发生 panic，直接结束进程");
    }
    log::info!("兜底清理结束，退出进程");
}

/// 一次完整的退出清理。每一步都有独立预算，任何一步失败/超时都不会阻断后续步骤。
pub async fn cleanup(app: &AppHandle, wait_for_recording: bool) {
    // 1) 录像落盘：给前端一次收尾机会，但绝不无限等（以前这里能永远卡住不退出）。
    if wait_for_recording && crate::modules::screen_recording::finish_before_exit(app) {
        let deadline = Instant::now() + RECORDING_GRACE;
        while crate::modules::screen_recording::is_active() && Instant::now() < deadline {
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        if crate::modules::screen_recording::is_active() {
            log::warn!("录像在 {RECORDING_GRACE:?} 内未完成落盘，保留 .partial 后继续退出");
            crate::modules::screen_recording::close_output();
        } else {
            log::info!("录像已落盘");
        }
    }

    // 2) 网络 / 信令 / hosts / 配置。
    if let Some(state) = app.try_state::<AppState>() {
        let core = std::sync::Arc::clone(&state.core);
        // 单独 spawn：即使拿到锁之后卡住，也能被 timeout 丢掉，不阻塞退出。
        let task = tauri::async_runtime::spawn(async move { core.lock().await.shutdown().await });
        match tokio::time::timeout(CORE_BUDGET, task).await {
            Ok(Ok(Ok(()))) => log::info!("核心服务已清理"),
            Ok(Ok(Err(error))) => log::error!("核心服务清理失败: {error}"),
            Ok(Err(error)) => log::error!("核心服务清理任务异常结束: {error}"),
            Err(_) => log::error!("核心服务清理超过 {CORE_BUDGET:?}，放弃等待"),
        }
    }

    // 3) 本地采集：这些是纯本地句柄，关掉即可，不需要等。
    crate::modules::native_capture::stop_all();
    crate::modules::native_microphone::stop_all();
    crate::modules::voice_ice::stop();

    // 4) macOS 常驻特权守护进程：它持有 root 子进程，必须显式回收。
    #[cfg(target_os = "macos")]
    {
        if tokio::time::timeout(
            DAEMON_BUDGET,
            crate::modules::macos_privileged_daemon::shutdown_daemon(),
        )
        .await
        .is_err()
        {
            log::error!("特权守护进程关闭超过 {DAEMON_BUDGET:?}，放弃等待（看门狗会兜底）");
        }
    }
}

/// 硬截止看门狗：独立 OS 线程，不受异步运行时影响。
fn start_watchdog(_app: AppHandle) {
    static STARTED: AtomicBool = AtomicBool::new(false);
    if STARTED.swap(true, Ordering::AcqRel) {
        return;
    }
    std::thread::spawn(move || {
        std::thread::sleep(HARD_DEADLINE);
        if GATE.is_cleaning() {
            log::error!("退出清理超过 {HARD_DEADLINE:?} 仍未结束，强制终止进程");
            // 不依赖事件循环、不依赖运行时：直接结束进程。
            std::process::exit(0);
        }
    });
}

/// 把系统终止信号接进统一退出管线。
///
/// 系统注销/关机、活动监视器的「退出」都会发 `SIGTERM`；默认行为是立刻杀进程，
/// 于是网络会话和 root 子进程只能靠看门狗事后收敛。接管之后走同一条限时清理。
pub fn install_signal_handler(app: &AppHandle) {
    #[cfg(unix)]
    {
        use std::os::fd::RawFd;
        use std::sync::OnceLock;

        static APP_FOR_SIGNAL: OnceLock<AppHandle> = OnceLock::new();
        static SIGNAL_WRITE_FD: std::sync::atomic::AtomicI32 =
            std::sync::atomic::AtomicI32::new(-1);

        let _ = APP_FOR_SIGNAL.set(app.clone());

        let mut fds: [RawFd; 2] = [-1, -1];
        // 自管道：信号处理函数里只允许做 async-signal-safe 的事（write 一个字节），
        // 真正的退出逻辑放到独立线程，避免在信号上下文里拿锁。
        if unsafe { libc::pipe(fds.as_mut_ptr()) } != 0 {
            log::warn!("创建信号自管道失败，跳过终止信号接管");
            return;
        }
        SIGNAL_WRITE_FD.store(fds[1], Ordering::Relaxed);

        extern "C" fn forward_signal(_signal: libc::c_int) {
            let fd = SIGNAL_WRITE_FD.load(Ordering::Relaxed);
            if fd >= 0 {
                let byte = 1u8;
                unsafe {
                    libc::write(fd, &byte as *const u8 as *const libc::c_void, 1);
                }
            }
        }

        unsafe {
            for signal in [libc::SIGTERM, libc::SIGINT, libc::SIGHUP] {
                libc::signal(signal, forward_signal as *const () as libc::sighandler_t);
            }
        }

        let read_fd = fds[0];
        std::thread::spawn(move || {
            let mut byte = 0u8;
            loop {
                let read =
                    unsafe { libc::read(read_fd, &mut byte as *mut u8 as *mut libc::c_void, 1) };
                if read <= 0 {
                    std::thread::sleep(Duration::from_millis(50));
                    continue;
                }
                let Some(app) = APP_FOR_SIGNAL.get() else {
                    std::process::exit(0);
                };
                log::info!("收到系统终止信号，转入统一退出管线");
                request_exit(app, "系统终止信号");
            }
        });
    }
    #[cfg(not(unix))]
    let _ = app;
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_the_first_quit_request_starts_the_pipeline() {
        let gate = QuitGate::new();
        assert!(gate.begin(), "首次退出请求必须启动清理管线");
        assert!(!gate.begin(), "重复请求不能并行启动第二套清理");
        assert!(gate.is_cleaning());
    }

    #[test]
    fn finishing_marks_the_gate_done_and_blocks_further_cleanup() {
        let gate = QuitGate::new();
        assert!(gate.begin());
        assert!(gate.finish(), "第一次 finish 应当把自己从进行中推进到完成");
        assert_eq!(gate.phase(), DONE);
        assert!(!gate.finish(), "重复 finish 应当是空操作");
        assert!(!gate.begin(), "已经退出后不能再回到清理中");
        assert!(!gate.is_cleaning());
    }

    #[test]
    fn hard_deadline_is_larger_than_every_step_budget() {
        // 硬截止必须大于单步预算之和的一半以上，否则会在正常清理时抢跑；
        // 但也不能太松，否则用户会觉得「点了退出没反应」。
        assert!(HARD_DEADLINE >= CORE_BUDGET + RECORDING_GRACE / 2);
        assert!(HARD_DEADLINE <= Duration::from_secs(15));
    }
}
