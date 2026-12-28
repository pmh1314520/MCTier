import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const MODULE_DIRS = ['src-tauri/src/modules'];

export function rustModulePath(name) {
  for (const dir of MODULE_DIRS) {
    const candidate = path.join(root, dir, `${name}.rs`);
    if (fs.existsSync(candidate)) return candidate;
  }
  throw new Error(`找不到 Rust 模块 ${name}.rs；已搜索: ${MODULE_DIRS.join(', ')}`);
}

export function readRustModule(name) {
  return fs.readFileSync(rustModulePath(name), 'utf8');
}

export function readRepoFile(...segments) {
  return fs.readFileSync(path.join(root, ...segments), 'utf8');
}

export { root as repoRoot };
