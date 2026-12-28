#!/usr/bin/env bash
# Kept under its original filename for existing build commands. Official ZIPs
# do not contain the MCTier UDP reconnect fix, so build both tools from source.
set -Eeuo pipefail

ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
PREPARE="${ROOT}/scripts/prepare-easytier.mjs"
DEST="${ROOT}/src-tauri/resources/binaries/linux"
[[ "$(uname -sm)" == 'Linux x86_64' ]] || { echo 'Requires Linux x86_64' >&2; exit 1; }
[[ $# == 0 || ( $# == 1 && "$1" == '--force' ) ]] || { echo 'Usage: fetch-binaries.sh [--force]' >&2; exit 2; }

if [[ $# == 0 && -x "${DEST}/easytier-core" && -x "${DEST}/easytier-cli" ]] &&
   node "${PREPARE}" verify "${DEST}"; then
  echo 'Using local EasyTier build with verified checksums.'
  exit 0
fi

work="$(mktemp -d "${TMPDIR:-/tmp}/mctier-easytier.XXXXXXXX")"
trap 'rm -rf -- "$work"' EXIT
node "${PREPARE}" prepare "${work}/source"
(
  cd "${work}/source"
  export CARGO_TARGET_DIR="${work}/target"
  cargo build --locked --release -p easytier --bin easytier-core --bin easytier-cli
)
for name in easytier-core easytier-cli; do
  bin="${work}/target/release/${name}"
  file -b "$bin" | grep -Eq '^ELF 64-bit .*x86-64'
  version="$("$bin" --version)"
  [[ "$version" == "$name 2.7.2-2d5d1c9e"* ]] || { echo "Unexpected version: $version" >&2; exit 1; }
  echo "$version"
  sha256sum "$bin"
done
mkdir -p -- "$DEST"
for name in easytier-core easytier-cli; do
  install -m 0755 -- "${work}/target/release/${name}" "${DEST}/${name}"
done
node "${PREPARE}" record "$DEST"
