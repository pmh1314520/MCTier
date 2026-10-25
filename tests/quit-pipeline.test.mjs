import test from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

/**
 * 退出管线守卫。
 *
 * 背景：以前「结束 MCTier」的入口散落在窗口关闭、托盘菜单、前端 exit_app、
 * 重启命令、`RunEvent::ExitRequested` 五六个地方，各自拼一套清理，结果就是
 * 点了退出窗口没了、进程还在跑（网络会话/root 特权子进程/hosts 都没人收尾）。
 * 现在统一收敛到 `modules/shutdown.rs`。这组测试守住三件事：
 *   1. 不允许任何地方绕过 shutdown 模块直接退出；
 *   2. macOS 那条不发 ExitRequested 的退出路径必须有兜底；
 *   3. 权限守护进程的命令通道不允许再用会永久阻塞的 FIFO open。
 */

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

function rustFiles(directory) {
  const full = path.join(root, directory);
  const out = [];
  for (const name of readdirSync(full)) {
    const file = path.join(full, name);
    if (statSync(file).isDirectory()) {
      out.push(...rustFiles(path.join(directory, name)));
    } else if (name.endsWith('.rs')) {
      out.push(path.relative(root, file));
    }
  }
  return out;
}

/** 测试用的独立 webview 小程序也在关自己的窗口，它们不是产品退出路径。 */
const TEST_HARNESS = /(_test\.rs$|\/webview_test\.rs$)/;

test('退出只允许经由统一的 shutdown 模块', () => {
  const offenders = [];
  for (const file of rustFiles('src-tauri/src')) {
    if (TEST_HARNESS.test(file)) continue;
    if (file.endsWith(path.join('modules', 'shutdown.rs'))) continue;
    const source = readFileSync(path.join(root, file), 'utf8');
    source.split('\n').forEach((line, index) => {
      if (/^\s*(\/\/|\/\*|\*)/.test(line)) return; // 注释里提到 app.exit() 不算
      // 事件循环退出 / 进程退出都必须收敛，否则就是「关不掉」或「没清理就退」。
      if (/\.exit\s*\(\s*(0|[a-z_]+)\s*\)\s*;/.test(line)) {
        offenders.push(`${file}:${index + 1} ${line.trim()}`);
      }
    });
  }
  assert.deepEqual(
    offenders,
    [],
    `这些地方绕过了统一退出管线（会漏清理或退不掉）：\n${offenders.join('\n')}`,
  );
});

test('macOS 的 Cmd+Q 路径（RunEvent::Exit）有兜底清理', () => {
  const lib = readFileSync(path.join(root, 'src-tauri/src/lib.rs'), 'utf8');
  assert.match(
    lib,
    /matches!\(&event, tauri::RunEvent::Exit\)[\s\S]{0,200}exit_blocking/,
    'tao 在 macOS 上只发 LoopDestroyed（=> RunEvent::Exit），不发 ExitRequested；' +
      '不处理它，Cmd+Q 就会跳过全部清理。',
  );
  assert.match(lib, /RunEvent::ExitRequested[\s\S]{0,200}request_exit/, 'ExitRequested 必须转入统一管线');
});

test('系统终止信号与前端退出命令都接进同一管线', () => {
  const lib = readFileSync(path.join(root, 'src-tauri/src/lib.rs'), 'utf8');
  assert.match(lib, /shutdown::install_signal_handler/, 'SIGTERM/SIGINT 必须接管，否则注销/关机路径直接杀进程');

  const session = readFileSync(
    path.join(root, 'src-tauri/src/modules/tauri_commands/session.rs'),
    'utf8',
  );
  assert.match(session, /shutdown::exit_from_frontend/, '前端 exit_app 必须走统一管线');
});

test('退出清理有硬截止，不能无限等待', () => {
  const shutdown = readFileSync(path.join(root, 'src-tauri/src/modules/shutdown.rs'), 'utf8');
  assert.match(shutdown, /HARD_DEADLINE/, '必须定义硬截止');
  assert.match(shutdown, /std::process::exit\(0\)/, '硬截止到点必须直接结束进程');
  // 录像落盘是唯一会等前端的步骤，必须有上限，否则前端卡住 = 永远退不掉。
  assert.match(shutdown, /RECORDING_GRACE/, '等待录像落盘必须有上限');
  const recording = readFileSync(path.join(root, 'src-tauri/src/modules/screen_recording.rs'), 'utf8');
  assert.match(recording, /pub fn is_active\(\)/, '退出流程需要能查询录像是否还在写');
});

test('特权守护进程的命令通道不允许阻塞式打开 FIFO', () => {
  const daemon = readFileSync(
    path.join(root, 'src-tauri/src/modules/macos_privileged_daemon.rs'),
    'utf8',
  );
  assert.match(daemon, /O_NONBLOCK/, 'FIFO 写端必须非阻塞打开 + 重试，否则没有读者时会永久卡住（且卡住时持有 DAEMON 锁）');
  assert.doesNotMatch(
    daemon,
    /OpenOptions::new\(\)\s*\n?\s*\.write\(true\)\s*\n?\s*\.open\(/,
    '不得再用阻塞式 OpenOptions::open() 打开命令 FIFO',
  );
  // 「写完 stop 指令就删会话目录」会让守护进程找不到 pid 文件、杀不到 easytier-core。
  assert.doesNotMatch(
    daemon,
    /write_command\(&daemon\.command_fifo, &line\)\.is_ok\(\)\s*\{\s*\n\s*let _ = std::fs::remove_dir_all/,
    '必须等守护进程删掉 pid 文件（真的 kill 成功）之后再删会话目录',
  );
});
