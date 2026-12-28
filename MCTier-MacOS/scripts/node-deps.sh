#!/usr/bin/env bash
# macOS 一键构建的 Node 依赖策略。
#
# 单独成文件的原因：build.sh 会一路往下跑（校验工具链、构建 EasyTier、调 Tauri），
# 没法对整个脚本做单元测试；而这段「要不要装依赖、装失败怎么收场」恰恰是最容易把
# 用户环境搞坏的部分，必须能单独验证。
#
# 被 build.sh source，使用前需设置：
#   ROOT        仓库根目录
#   SCRIPT_DIR  MCTier-macOS/scripts
# 可选环境变量：
#   MCTIER_SKIP_NPM_INSTALL=1  跳过安装（依赖已就位时用，例如 CI 命中缓存）

if ! declare -F fail >/dev/null 2>&1; then
  fail() {
    printf '错误: %s\n' "$*" >&2
    exit 1
  }
fi

# 依赖是否与 package-lock.json 一致（判定细节见 check-node-modules.mjs）。
node_dependencies_ready() {
  node "${SCRIPT_DIR}/check-node-modules.mjs" "${ROOT}"
}

# 安装依赖：先把现有 node_modules 挪去备份，装失败就还原，绝不把仓库留在
# 「依赖被删空、下一步连 npm run build 都跑不起来」的状态。
ensure_node_dependencies() {
  local root="${ROOT:?ROOT 未设置}"
  local script_dir="${SCRIPT_DIR:?SCRIPT_DIR 未设置}"

  if [[ "${MCTIER_SKIP_NPM_INSTALL:-0}" == "1" ]]; then
    printf '按 MCTIER_SKIP_NPM_INSTALL=1 跳过依赖安装。\n'
    node_dependencies_ready || fail '已跳过依赖安装，但 node_modules 与 package-lock.json 不一致，构建无法继续。'
    return 0
  fi

  if node_dependencies_ready; then
    printf 'Node 依赖已就绪，跳过 npm ci。\n'
    return 0
  fi

  printf '安装 Node 依赖（npm ci）...\n'
  local backup=''
  if [[ -d "${root}/node_modules" ]]; then
    backup="${root}/node_modules.mctier-backup.$$"
    mv "${root}/node_modules" "${backup}"
    printf '已把现有 node_modules 暂存为 %s；安装失败会自动还原。\n' "$(basename "${backup}")"
  fi

  # 在线安装；失败再试纯缓存安装（之前成功装过的话本机 npm 缓存足够，无需网络）。
  if ! npm ci --no-audit --no-fund; then
    printf '警告: 在线安装依赖失败，尝试仅用本机缓存离线安装（npm ci --offline）...\n' >&2
    if ! npm ci --offline --no-audit --no-fund; then
      rm -rf "${root}/node_modules"
      if [[ -n "${backup}" ]]; then
        mv "${backup}" "${root}/node_modules"
        printf '警告: 依赖安装失败，已还原安装前的 node_modules（仓库状态未被破坏）。\n' >&2
      fi
      {
        printf '错误: 安装 Node 依赖失败（npm registry 不可达或返回错误）。可任选一种方式恢复：\n'
        printf '  1) 换镜像后重试：npm config set registry https://registry.npmmirror.com\n'
        printf '  2) 走本机缓存离线安装：npm ci --offline\n'
        printf '  3) 依赖已可用时显式跳过：MCTIER_SKIP_NPM_INSTALL=1 ./MCTier-macOS/build-dmg.command\n'
      } >&2
      return 1
    fi
  fi

  if [[ -n "${backup}" ]]; then
    rm -rf "${backup}"
  fi
  return 0
}
