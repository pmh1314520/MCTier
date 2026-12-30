# 无图形界面 Linux 组网（MCTier CLI）

基于开源项目 **MCTier**（github.com/pmh1314520/MCTier，Tauri + WebKitGTK 图形客户端）的
**信令协议 v3** 独立实现的纯命令行客户端。原项目必须有桌面环境才能运行，
本项目将其协议抽取为独立 CLI，行为与官方客户端对齐，可跑在无图形界面的 Linux 上。

> **✅ 已通过实机判定实验**：与 Windows 图形客户端互连，显示 **P2P + 可达**（2026-12-25 闭环）。
> 三层缺陷（easytier 参数 / WebRTC 应答 / 14540 探测端口）全部修复，与官方 GUI 行为一致。

## 功能

- **两种入口模式**：`--create` 创建大厅（注册成功即为房主）；默认 `join` 加入已有大厅
- **组网层**：启动 `easytier-core`（14 组基础参数 1:1 复刻官方 GUI + 6 个可选出口参数，默认全关），通过 `--peer` 指定的
  TCP 节点加入虚拟局域网，虚拟 IP 固定网段 `10.126.126.0/24`
- **应用层**：连接信令服务器完成 `register-v3` 注册，在 GUI 玩家的成员列表中可见
- **WebRTC 应答器**（`webrtc_reply.py`）：收到 offer 回 answer、双向交换 ICE 候选、
  datachannel 健康包每 2s 回送 `{"v":1,"packets":N}`，防止对端判定语音链路失联
- **可达性判定**（`chat_probe.py`）：监听虚拟 IP:14540 聊天端口，响应 GUI 延迟探测
  （TCP connect 800ms 超时×3 轮），连通即显示"可达"
- **双模式重连**（详见下文）
- **IP 冲突自动换址**：按原项目 candidate 算法自动换同网段空闲地址（254 次 / 60s 窗口）
- **日志极简**：INFO 只记生命周期事件；**默认不写日志文件到硬盘**

## 与官方 GUI 对齐的三层机制

官方图形客户端判定对端 **P2P / 可达 / 不可达** 涉及三层，本项目全部复刻：

| 层级 | 判定机制（源码依据） | 对应模块 | 关键参数/端口 | 验证状态 |
|---|---|---|---|---|
| **网络层** | easytier 加密 + 延迟优先选路，中继→P2P 自动升级 | `mctier_cli.py` | `--encryption-algorithm aes-256-gcm`、`--latency-first true` | ✅ P2P |
| **应用层** | WebRTC offer/answer/ICE 交换 + datachannel 健康包 | `webrtc_reply.py` | aiortc，通道 `mctier-voice-health-v1` | ✅ connected |
| **判定层** | TCP connect 虚拟 IP:**14540**（`minecraft_discovery.rs` measure_one） | `chat_probe.py` | 端口 14540（`chat_service.rs` CHAT_SERVER_PORT） | ✅ 可达 |

## 部署（上传服务器直接用）

本目录**自包含**，需上传以下 **3 个脚本文件**：

| 文件 | 用途 | Python 依赖 |
|---|---|---|
| `mctier_cli.py` | **主脚本**：信令注册 + 组网 + 生命周期管理 | `websockets`、`cryptography` |
| `webrtc_reply.py` | **WebRTC 应答器**：offer→answer、ICE 交换、健康包回送 | `aiortc` |
| `chat_probe.py` | **聊天探测端口**：监听虚拟 IP:14540 响应 GUI 延迟探测 | 无（仅标准库） |

### 环境要求

| 项 | 要求 | 说明 |
|---|---|---|
| Python | **≥ 3.8**（推荐 3.10+） | 仅用到 `asyncio.run` 等常规特性，无新版语法 |
| pip 包 | `websockets ≥ 10`、`cryptography ≥ 3.4`、`aiortc ≥ 1.4` | 见下方安装命令 |
| 系统库（aiortc 前置） | `libopus-dev`、`libsrtp2-dev` | aiortc 编译/运行需要，**装 aiortc 前先装** |
| `easytier-core` 二进制 | 组网功能需要（PATH 里或 `--easytier-bin` 指定） | 不装可用 `--skip-network` 仅测信令 |
| root 权限 | TUN 模式建网卡必须 sudo | `--skip-network` 免 root |

### 安装依赖

```bash
# 0. Debian/Ubuntu：先装 aiortc 的系统库前置
sudo apt install -y libopus-dev libsrtp2-dev

# 1. 安装 Python 依赖
pip3 install "websockets>=10" "cryptography>=3.4" "aiortc>=1.4"
# （Debian/Ubuntu 系统级 pip 受 PEP668 拦截时加：--break-system-packages）
# （或用 venv：python3 -m venv .venv && . .venv/bin/activate 再 pip install）

# 2. 运行（--skip-network 可先只测信令，不装 easytier-core）
python3 mctier_cli.py \
    --lobby QQ123 --password 12345678a \
    --signaling wss://host:8446 \
    --peer tcp://host:11010

# 组网功能需另外准备 easytier-core（PATH 中可用 --easytier-bin 指定路径）
# 强制 TUN 模式：必须 sudo 运行（创建 TUN 网卡需 root），宿主机可 ping 虚拟 IP；
# 非 root 会明确报错退出（如只需信令，加 --skip-network 可免 root）
```

## 全部参数（29 个）

### 必填（3 个）

| 参数 | 说明 |
|---|---|
| `--lobby` | 大厅名称（**不带** `MCTier-` 前缀，脚本自动加） |
| `--signaling`（别名 `--signaling-server`） | 信令服务器地址，如 `wss://host:8446` |
| `--peer`（别名 `--tcp-server`） | EasyTier TCP 节点地址，如 `tcp://host:11010` |

### 可选（26 个）

| 参数 | 默认值 | 说明 |
|---|---|---|
| `--password` | `""`（无密码大厅） | 非空须 8-32 **字节**且同时含字母和数字（与原项目 Rust 校验一致） |
| `--create` | 关（即 join 模式） | 创建大厅，成为房主 |
| `--player-name` | `服务器` | 大厅成员列表中显示的名字 |
| `--ipv4` | 空（candidate 自动分配） | 固定虚拟 IP（`10.126.126.0/24`，可带 `/24` 后缀） |
| `--hostname` | 本机主机名 | EasyTier 主机名 |
| **`--encryption-algorithm`** | `aes-256-gcm` | **easytier 加密算法（官方强制开启，P2P 升级的关键开关）** |
| `--latency-first` / `--no-latency-first` | **开** | 延迟优先选路（中继→P2P 自动升级） |
| `--multi-thread` / `--no-multi-thread` | **开** | easytier 多线程（官方默认开） |
| `--multi-thread-count` | `2` | 多线程线程数（官方默认 2） |
| `--dev-name` | `MCTier_Net` | TUN 网卡名（与官方客户端一致） |
| `--instance-name` | `mctier-<unix秒>-<随机数>` | easytier 实例名（官方格式，自动生成） |
| `--config-dir` | `config_<实例名>` | easytier 独立配置目录（官方格式） |
| `--as-exit-node` | **关** | **作为出口节点**：允许其他节点通过本机访问网络（easytier `--enable-exit-node`） |
| `--exit-nodes` | 空 | 出口节点虚拟 IP 列表，如 `--exit-nodes 10.126.126.1`（easytier `--exit-nodes`） |
| `--proxy-networks` | 空 | 子网代理 CIDR 列表（共享本地局域网），如 `--proxy-networks 192.168.1.0/24`（easytier `--proxy-networks`） |
| `--socks5` | 关 | SOCKS5 代理端口，如 `--socks5 1080`（easytier `--socks5`，独立应用层代理通道，可单独用） |
| `--port-forward` | 空 | 端口转发规则 `proto://bind/dst`，如 `tcp://0.0.0.0:5678/10.126.126.1:5678`（easytier `--port-forward`） |
| `--proxy-forward-by-system` | **关** | 通过系统内核转发子网代理数据包（easytier `--proxy-forward-by-system`） |
| `--identity-file` | `~/.mctier_cli/identity.key` | P-256 身份密钥；**同文件 = 同 clientId = 同虚拟 IP 恒定** |
| `--easytier-bin` | `easytier-core` | easytier-core 路径或 PATH 命令名 |
| `--skip-network` | 关 | 不启动 easytier-core，仅运行信令（调试用） |
| `--auto-reconnect` / `--no-auto-reconnect` | **开** | 自动重连开关（语义见下文） |
| `--client-version` | `3.11.0` | 上报的客户端版本号 |
| `--log-level` | `INFO` | `ERROR` / `WARNING` / `INFO` / `DEBUG` |
| `--log-file` | **`None`（不落盘）** | 日志文件路径；默认**不写硬盘**，显式指定才写入 |
| `--daemon` | 关 | 双 fork 转入后台运行 |

## 重连逻辑（双模式）

### `--auto-reconnect` 开启（默认）= 自定义模式：固定 6s

| 事件 | 行为 |
|---|---|
| 被踢出大厅 | 6s 后重连（重新加入） |
| 断线 / 信令超时 / 心跳超时 | 6s 后重连 |
| 创建时被抢（lobby-taken） | 6s 后改为**加入**该大厅（不抢建、不退出） |
| 大厅被房主关闭（lobby-gone，恢复/创建模式） | 6s 后转为 **create 接管** |
| join 模式「大厅不存在」 | 按普通拒绝处理，**绝不擅自替用户创建** |
| 服务器宕机 | 每 120s 探测（TCP 节点 + 信令，缺一不可），恢复立即重连 |

闭环：`create ──被抢──→ join ──对方关房──→ create 接管`，6s 交替直到成功。

### `--no-auto-reconnect` 关闭 = 原项目三套退避

| 机制 | 触发场景 | 退避 |
|---|---|---|
| 1 | 初始注册阶段（从未连上） | 指数 `1→2→4→6s` 封顶，**最多 8 次 + 75s 总预算**，超限退出 |
| 2 | 已连接后普通断线 | 线性 `1→2→3→4→5s` 封顶，不封次数 |
| 3 | 已连接后可重试拒绝（身份竞态） | 指数 `1→2→4→8→10s` 封顶，不封次数 |
| — | 被踢 / 不可重试拒绝 | **直接退出**（原项目被踢不重连） |

连接稳定 6s 后重连计数归零（原项目 `websocketStableTimer` 语义）。

## 用法示例

```bash
# 加入大厅（标准用法）
python3 mctier_cli.py \
    --lobby QQ123 --password 12345678a \
    --signaling wss://yun123.dns.navy:8446 \
    --peer tcp://yun123.dns.navy:11010

# 创建大厅（成为房主，虚拟 IP 自动分配）
python3 mctier_cli.py --create \
    --lobby MyLobby --password 12345678a \
    --signaling wss://host:8446 --peer tcp://host:11010

# 后台运行（默认不写日志文件）+ 固定虚拟 IP + 关闭自动重连
python3 mctier_cli.py ... --daemon --ipv4 10.126.126.200 --no-auto-reconnect

# 后台运行并写日志到指定文件
python3 mctier_cli.py ... --daemon --log-file /tmp/mctier.log

# 仅测试信令（不启动 easytier-core）
python3 mctier_cli.py ... --skip-network

# 自定义 easytier 参数（如关闭加密、指定线程数）
python3 mctier_cli.py ... --encryption-algorithm none --multi-thread-count 4

# 出口节点（全部默认关闭，按需开启）：
# 本机作为出口节点（其他成员可经本机上网）
python3 mctier_cli.py ... --as-exit-node
# 使用其他节点作为出口 + 共享本地局域网
python3 mctier_cli.py ... --exit-nodes 10.126.126.1 --proxy-networks 192.168.1.0/24
# 出口节点常用组合（成员通过本机 SOCKS5 上网）+ 内核转发
python3 mctier_cli.py ... --as-exit-node --socks5 1080 --proxy-forward-by-system
```

## 出口节点使用指南

> 六个出口参数全部默认关闭，开启后效果 1:1 对齐官方 GUI「出口节点 / 代理和转发」两面板。
> 注意：官方 GUI 是**两个独立开关**，勾"作为出口节点"不会自动开代理与转发，需按用途分别配。

### 最小配方：只帮组网成员上网（最常用）

只需 3 处配置，其他参数全不加：

> 💡 **常见误区**：帮成员上网**只开「作为出口节点」就够**，不需要开 SOCKS5/代理。
> 「代理和转发」是**二选一的另一种上网方式**（应用层代理 vs 路由级透明上网），
> 不是接力关系。本配方走的是路由级透明上网，全程不经过 SOCKS5。

**① 出口侧**（跑脚本的机器）：只加 1 个参数

```bash
python3 mctier_cli.py ... --as-exit-node
```

**② 出口侧系统层**（做 NAT 出网，**官方客户端同样不自动配置**——
原项目源码零 iptables/ip_forward，与此行为一致）：

```bash
# 开内核转发
sysctl -w net.ipv4.ip_forward=1

# NAT 伪装（把虚拟网段 10.126.126.0/24 的流量 masquerade 到出口网卡；
# eth0 换成本机实际出口网卡，ip route | grep default 查 dev 项）
iptables -t nat -A POSTROUTING -s 10.126.126.0/24 -o eth0 -j MASQUERADE
iptables -A FORWARD -s 10.126.126.0/24 -j ACCEPT
iptables -A FORWARD -d 10.126.126.0/24 -m state --state RELATED,ESTABLISHED -j ACCEPT
```

**③ 成员侧**：在官方 GUI「出口节点列表」填出口机的虚拟 IP（如 `10.126.126.220`）即可，
GUI 自动接管默认路由，所有流量透明走出口机；脚本成员等价写法 `--exit-nodes 10.126.126.220`。

```
流量走向：成员(10.126.126.51) → 虚拟网 → 出口机(10.126.126.220) → NAT 伪装 → 公网
```

**验证**：`cat /proc/sys/net/ipv4/ip_forward` 应为 1；`iptables -t nat -L -n -v`
中 MASQUERADE 行 pkts 随上网增长；成员 `curl https://ip.sb` 显示出口机的公网 IP。

### 场景速查表

| 想干什么 | 出口机参数 | 系统层 | 成员侧配置 |
|---|---|---|---|
| **帮成员上网**（推荐） | `--as-exit-node`（**不带**代理参数） | NAT 三连（见上） | GUI 出口节点列表填出口机虚拟 IP |
| 成员用应用层代理上网（不能改路由时的备选） | `--socks5 1080`（可不加 `--as-exit-node`） | 可不配 | 软件里配 SOCKS5 `出口IP:1080` |
| 成员访问出口机的局域网 | `--as-exit-node --proxy-networks 192.168.1.0/24` | NAT 三连 | `route add 192.168.1.0 mask 255.255.255.0 出口机虚拟IP` |
| 成员全流量走出口机 | 同上 | NAT 三连 | 默认路由指向出口机（GUI 填出口 IP 即可）|
| 本机走别人的出口 | `--exit-nodes <对方虚拟IP>` | 对方配 NAT | 本机配路由指向对方 |
| 本地端口转发进虚拟网 | `--port-forward tcp://0.0.0.0:5678/10.126.126.1:5678` | 不用 | 访问本机 5678 端口即达目标 |

> ⚠️ 全流量模式（改默认路由）会把整机网络挤断再走出口机，测完记得删默认路由
> （Windows：`route delete 0.0.0.0`），否则可能断网。

### 官方 GUI 两个开关的语义（源码确认，无联动）

| 开关 | 映射 | 语义 |
|---|---|---|
| **出口节点** → 作为出口节点 | `--enable-exit-node` | 只宣告身份、接收出口流量；**不带**任何代理 |
| **代理和转发** → 启用 SOCKS5 / 系统转发 | `--socks5` / `--proxy-forward-by-system` | 应用层代理、内核转发，各自独立按需开 |

两者是**二选一的上网通道**（路由级透明上网 vs 应用层代理），帮成员上网走前者即可，
**不需要同时开**；同时开也不冲突（互不干扰，成员可任选通道）。

只开"作为出口节点"时成员流量到达本机后仍需 NAT 才能出公网（即最小配方第 ② 步）。

## 目录内容

| 文件 | 说明 |
|---|---|
| `mctier_cli.py` | **主脚本**：纯命令行客户端（约 1000 行，无 GUI 依赖） |
| `webrtc_reply.py` | **WebRTC 应答器**（aiortc）：offer→answer、ICE 交换、datachannel 健康包回送 |
| `chat_probe.py` | **聊天探测端口**：监听虚拟 IP:14540，响应 GUI 延迟探测（判"可达"） |
| `README.md` | 本说明文档 |

## 协议对齐要点（与原项目逐字校验）

**信令层**：
- 签名规范串：`MCTIER-SIGNALING-V3\n3\nchallenge\n大厅名\n虚拟IP`（P-256 ECDSA-SHA256）
- `clientId = SHA-256(X.509 DER 公钥)` 完整 64 位 hex
- challenge：64 位小写十六进制校验；握手 + 注册结果共享 **15s** 预算
- 帧上限 **256KB**；ping 15s / pong 超时 5s
- `register-success` 后 `entryMode` 切为 `auto`（同一 clientId 恢复原会话）
- 仅「客户端身份已在使用中」竞态可重试，其余注册拒绝不可重试

**组网层**：
- easytier 14 组启动参数与 GUI 实测命令逐项一致（含加密、延迟优先、多线程、实例名等）
- `--dhcp false`（原项目恒为静态地址）；`--rpc-portal 127.0.0.1:<随机>`（避免多实例冲突）
- `--listeners udp://0.0.0.0:<随机>` + `--default-protocol udp`

**应用层**：
- WebRTC 消息：`offer` / `answer` / `ice-candidate`，JSON 含 `from` / `to` 字段
- 语音健康通道 `mctier-voice-health-v1`，消息 `{"v":1,"packets":N}`（每 2s 回送）
- 聊天探测端口 **14540**（`CHAT_SERVER_PORT`），TCP connect 成功或 ConnectionRefused 均算可达

## 判定实验结论（2026-12-25）

与 Windows 图形客户端（MCTier 3.10.0）互连实测，三层修复前后的对比：

| 修复前 | 修复后 | 根因 |
|---|---|---|
| 卡中继不升 P2P | ✅ 1-2 秒自动升 P2P | 缺 `--encryption-algorithm aes-256-gcm` 等 6 组参数 |
| offer/ice 全丢弃，answer 发出 0 个 | ✅ answer→connected | 脚本"只发不收"不处理 WebRTC 信令 |
| 40-60 秒被对端关闭重连 | ✅ 连接稳定 | datachannel 不回健康包 `{"v":1,"packets":N}` |
| **显示"不可达"** | **✅ 显示"可达"** | **没开 14540 端口，GUI TCP 探测超时×3** |

**最终结果：Windows 显示 P2P + 可达，与官方图形客户端行为一致。判定实验闭环。**

## 挂起验证项

- 真·被房主踢出：需在 GUI 客户端实际操作验证
- 语音双向通话：WebRTC 音频链路已建立（RTCP 流动），实际收发需实测
- 文件传输通道：datachannel `file-transfer` 已打开，协议对接需实测