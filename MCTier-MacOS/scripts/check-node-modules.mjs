#!/usr/bin/env node
/**
 * 判断 `node_modules` 是否与 `package-lock.json` 一致，供一键构建脚本决定
 * 是否真的需要跑 `npm ci`。
 *
 * 背景：`npm ci` 会**先删掉 node_modules** 再重新下载。一键构建把它当成固定步骤，
 * 于是在离线、镜像不可达、registry 被拦的环境里，脚本会把本来好好的一份依赖删空，
 * 然后失败退出——仓库直接变成「连 npm run build 都跑不起来」的坏状态，只能人工
 * 再跑一次 `npm ci` 才能恢复。
 *
 * 因此构建脚本改成：先问这里「依赖是否已经可用」，可用就完全跳过安装（既快又不
 * 依赖网络）；确实要装时也先把旧目录挪去备份，装失败就还原。
 *
 * 判定依据：npm 安装成功后会写 `node_modules/.package-lock.json`，它记录了实际
 * 落盘的每个包及其版本。只要 `package-lock.json` 里要求的每个包都在其中有同版本，
 * 就认为依赖可用。
 *
 * 退出码：
 *   0 = 依赖可用，可以跳过安装
 *   1 = 依赖缺失或版本不一致，需要安装（原因打到 stdout）
 *
 * 用法：node check-node-modules.mjs [项目根目录]
 */

import fs from 'node:fs';
import path from 'node:path';

const reason = (message) => {
  console.log(`依赖状态: ${message}`);
  process.exit(1);
};

const readJson = (file) => {
  try {
    return JSON.parse(fs.readFileSync(file, 'utf8'));
  } catch (error) {
    return reason(`${file} 无法解析（${error.message}）`);
  }
};

const root = path.resolve(process.argv[2] ?? process.cwd());
const lockPath = path.join(root, 'package-lock.json');
const modulesPath = path.join(root, 'node_modules');
const installedLockPath = path.join(modulesPath, '.package-lock.json');

if (!fs.existsSync(lockPath)) reason('找不到 package-lock.json，无法判断依赖是否一致');
if (!fs.existsSync(modulesPath)) reason('node_modules 不存在');
if (!fs.existsSync(installedLockPath)) {
  reason('node_modules/.package-lock.json 不存在（依赖没装过，或被 `npm ci` 清理后中断）');
}

const wanted = readJson(lockPath).packages ?? {};
const installed = readJson(installedLockPath).packages ?? {};

/**
 * 这个条目是否可能装在本机。
 *
 * npm 只会安装与本机 `os` / `cpu` 匹配的包（`@esbuild/darwin-arm64` 这类平台专用
 * 二进制就是这样按需挑的）。把这些「本来就不该存在」的条目当成缺依赖，会让判定
 * 永远为假，跳过安装的逻辑就失效了。
 */
const platformAllowed = (entry) => {
  const allows = (list, value) => {
    if (!Array.isArray(list) || list.length === 0) return true;
    const excluded = list.some((item) => item.startsWith('!') && item.slice(1) === value);
    if (excluded) return false;
    const positive = list.filter((item) => !item.startsWith('!'));
    return positive.length === 0 || positive.includes(value) || positive.includes('any');
  };
  return allows(entry.os, process.platform) && allows(entry.cpu, process.arch);
};

const missing = [];
for (const [key, entry] of Object.entries(wanted)) {
  // 只比对真正安装到 node_modules 的包；跳过根项目和 workspace 条目。
  if (!key.startsWith('node_modules/')) continue;
  if (entry.link) continue;
  const actual = installed[key];
  if (!actual) {
    // 可选项（optionalDependencies）允许缺席；平台不匹配的包也允许缺席。
    if (entry.optional === true || !platformAllowed(entry)) continue;
    missing.push(key);
  } else if (entry.version && actual.version !== entry.version) {
    missing.push(`${key}（期望 ${entry.version}，实际 ${actual.version}）`);
  }
  if (missing.length === 5) break;
}

if (missing.length > 0) {
  const sample = missing.slice(0, 5).join(', ');
  reason(`有依赖缺失或版本不一致：${sample}${missing.length === 5 ? ' 等' : ''}`);
}

console.log('依赖状态: 与 package-lock.json 一致');
