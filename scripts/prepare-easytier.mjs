// Prepare pristine, pinned sources in a NEW directory. Never patch a caller's checkout.
// The local cache stamp below detects stale builds, not a publisher signature.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const revision = '2d5d1c9ee8538dbed4e3111f4f19e73a279a7d3c';
const upstream = 'https://github.com/EasyTier/EasyTier.git';
const patch = fileURLToPath(new URL('../patches/easytier-2.7.2-udp-rejoin.patch', import.meta.url));
const source = 'easytier-core/src/gateway/proxy/udp_proxy_engine.rs';
const patchedSha = '46d7d4af431b9371c5d173af8d8f0b558ce7a8a06d915011f76f0576b01622a5';
const sha256 = file => createHash('sha256').update(readFileSync(file)).digest('hex');
const git = (...args) => execFileSync('git', args, { encoding: 'utf8', windowsHide: true }).trim();

function prepare(dir, local) {
  if (existsSync(dir)) throw new Error(`Destination must not exist: ${dir}`);
  if (local && git('-C', resolve(local), 'rev-parse', 'HEAD') !== revision) {
    throw new Error(`Expected EasyTier ${revision} in ${local}`);
  }
  const origin = local ? ['--no-hardlinks', '--', resolve(local)] : ['--depth', '1', '--branch', 'v2.7.2', '--', upstream];
  git('clone', '--quiet', '--config', 'core.autocrlf=false', '--no-checkout', ...origin, dir);
  const run = (...args) => git('-C', dir, ...args);
  if (run('rev-parse', 'HEAD') !== revision) throw new Error('EasyTier revision mismatch');
  run('checkout', '--quiet', '--detach', revision);
  run('apply', '--check', '--index', '--whitespace=error', patch);
  run('apply', '--whitespace=error', patch);
  if (run('diff', '--name-only') !== source || sha256(join(dir, source)) !== patchedSha ||
      run('ls-files', '--others', '--exclude-standard')) {
    throw new Error('Unexpected changes in patched EasyTier sources');
  }
  console.log(`EasyTier ${revision} + UDP reconnect patch; ${source} SHA-256 ${patchedSha}`);
}

// Linux and macOS rebuild if either executable or the patch has changed.
function stamp(dir) {
  return [revision, patchedSha, sha256(patch), sha256(join(dir, 'easytier-core')),
    sha256(join(dir, 'easytier-cli'))].join('\n') + '\n';
}

const [action, directory, localSource] = process.argv.slice(2);
if (!directory || !['prepare', 'record', 'verify'].includes(action)) {
  throw new Error('Usage: node prepare-easytier.mjs prepare <new-dir> [local-source] | record/verify <bin-dir>');
}
const dir = resolve(directory);
const manifest = join(dir, '.mctier-easytier');
if (action === 'prepare') prepare(dir, localSource);
if (action === 'record') writeFileSync(manifest, stamp(dir));
if (action === 'verify') {
  if (!existsSync(manifest) || !existsSync(join(dir, 'easytier-core')) || !existsSync(join(dir, 'easytier-cli')) ||
      readFileSync(manifest, 'utf8') !== stamp(dir)) process.exitCode = 1;
}
