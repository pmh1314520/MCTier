#!/usr/bin/env node
/**
 * 底噪抑制离线评估（实验性功能配套）。
 *
 * 用法：
 *   node scripts/eval-denoise.mjs <输入.wav> [强度]
 *
 * 会做三件事：
 * 1. 用和线上**完全同一份** DSP（src/services/voice/denoiseWorklet.js）处理整段音频；
 * 2. 打印客观指标：整体 RMS 变化、安静段残留、语音段保留、实时率（RTF）；
 * 3. 在旁边写出 `<输入>.denoised.wav`，方便带耳机直接 A/B 试听。
 *
 * 为什么需要它：谱减类算法对「人声干扰」几乎无效，只有对稳态噪声有效。判断某个场景
 * 值不值得开降噪、某档强度是不是过狠，靠听 + 看这几个数字最快，不必反复打包装机。
 */

import fs from 'node:fs';
import path from 'node:path';
import { NoiseSuppressor, STRENGTH_PRESETS } from '../src/services/voice/denoiseWorklet.js';

function readWav(buffer) {
  if (buffer.toString('ascii', 0, 4) !== 'RIFF' || buffer.toString('ascii', 8, 12) !== 'WAVE') {
    throw new Error('不是 WAV 文件（需要 RIFF/WAVE）');
  }
  let offset = 12;
  let format = null;
  let data = null;
  while (offset + 8 <= buffer.length) {
    const id = buffer.toString('ascii', offset, offset + 4);
    const size = buffer.readUInt32LE(offset + 4);
    const body = offset + 8;
    if (id === 'fmt ') {
      format = {
        channels: buffer.readUInt16LE(body + 2),
        sampleRate: buffer.readUInt32LE(body + 4),
        bits: buffer.readUInt16LE(body + 14),
        float: buffer.readUInt16LE(body) === 3,
      };
    } else if (id === 'data') {
      data = buffer.subarray(body, body + size);
      break;
    }
    offset = body + size + (size % 2);
  }
  if (!format || !data) throw new Error('WAV 缺少 fmt 或 data 块');

  const frameBytes = (format.bits / 8) * format.channels;
  const frames = Math.floor(data.length / frameBytes);
  const mono = new Float32Array(frames);
  for (let i = 0; i < frames; i++) {
    let sum = 0;
    for (let channel = 0; channel < format.channels; channel++) {
      const at = i * frameBytes + channel * (format.bits / 8);
      if (format.float && format.bits === 32) sum += data.readFloatLE(at);
      else if (format.bits === 16) sum += data.readInt16LE(at) / 32768;
      else if (format.bits === 32) sum += data.readInt32LE(at) / 2147483648;
      else throw new Error(`不支持的位深: ${format.bits}`);
    }
    mono[i] = sum / format.channels;
  }
  return { samples: mono, sampleRate: format.sampleRate };
}

function writeWav(samples, sampleRate, file) {
  const dataBytes = samples.length * 2;
  const buffer = Buffer.alloc(44 + dataBytes);
  buffer.write('RIFF', 0, 'ascii');
  buffer.writeUInt32LE(36 + dataBytes, 4);
  buffer.write('WAVE', 8, 'ascii');
  buffer.write('fmt ', 12, 'ascii');
  buffer.writeUInt32LE(16, 16);
  buffer.writeUInt16LE(1, 20); // PCM
  buffer.writeUInt16LE(1, 22); // mono
  buffer.writeUInt32LE(sampleRate, 24);
  buffer.writeUInt32LE(sampleRate * 2, 28);
  buffer.writeUInt16LE(2, 32);
  buffer.writeUInt16LE(16, 34);
  buffer.write('data', 36, 'ascii');
  buffer.writeUInt32LE(dataBytes, 40);
  for (let i = 0; i < samples.length; i++) {
    const value = Math.max(-1, Math.min(1, samples[i]));
    buffer.writeInt16LE(Math.round(value * 32767), 44 + i * 2);
  }
  fs.writeFileSync(file, buffer);
  return file;
}

const rms = (samples, from = 0, to = samples.length) => {
  let sum = 0;
  for (let i = from; i < to; i++) sum += samples[i] * samples[i];
  return Math.sqrt(sum / Math.max(1, to - from));
};
const db = value => (value > 0 ? 20 * Math.log10(value) : -Infinity);

/** 按 50 ms 块统计：最安静的一批块当作「噪声段」，最响的一批当作「语音段」。 */
function frameStats(samples, sampleRate) {
  const block = Math.max(1, Math.round(sampleRate * 0.05));
  const blocks = [];
  for (let offset = 0; offset + block <= samples.length; offset += block) {
    blocks.push({ offset, rms: rms(samples, offset, offset + block) });
  }
  blocks.sort((a, b) => a.rms - b.rms);
  const quiet = blocks.slice(0, Math.max(1, Math.round(blocks.length * 0.2)));
  const loud = blocks.slice(-Math.max(1, Math.round(blocks.length * 0.2)));
  return { quiet, loud };
}

function main() {
  const args = process.argv.slice(2);
  const input = args[0];
  const strength = args[1] || 'medium';
  if (!input) {
    console.error('用法: node scripts/eval-denoise.mjs <输入.wav> [light|medium|strong]');
    process.exit(1);
  }
  if (!STRENGTH_PRESETS[strength]) {
    console.error(`未知强度 ${strength}，可选: ${Object.keys(STRENGTH_PRESETS).join(' / ')}`);
    process.exit(1);
  }

  const { samples, sampleRate } = readWav(fs.readFileSync(input));
  console.log(`输入: ${input}`);
  console.log(`采样率: ${sampleRate} Hz，时长: ${(samples.length / sampleRate).toFixed(2)} s，强度: ${strength}`);
  console.log(`每帧时长: ${((512 / sampleRate) * 1000).toFixed(1)} ms（算法延迟约 1 帧）`);

  const suppressor = new NoiseSuppressor({ sampleRate, strength });
  const output = new Float32Array(samples.length);
  const started = process.hrtime.bigint();
  suppressor.process(samples, output);
  const elapsedMs = Number(process.hrtime.bigint() - started) / 1e6;
  const audioMs = (samples.length / sampleRate) * 1000;

  const before = frameStats(samples, sampleRate);
  const after = frameStats(output, sampleRate);
  const quietBefore = before.quiet.reduce((sum, b) => sum + b.rms, 0) / before.quiet.length;
  const quietAfter = after.quiet.reduce((sum, b) => sum + b.rms, 0) / after.quiet.length;
  const loudBefore = before.loud.reduce((sum, b) => sum + b.rms, 0) / before.loud.length;
  const loudAfter = after.loud.reduce((sum, b) => sum + b.rms, 0) / after.loud.length;

  console.log('');
  console.log(`噪声段（最安静的 20% 区块）: ${db(quietBefore).toFixed(1)} dB → ${db(quietAfter).toFixed(1)} dB  (${(db(quietAfter) - db(quietBefore)).toFixed(1)} dB)`);
  console.log(`语音段（最响的 20% 区块）  : ${db(loudBefore).toFixed(1)} dB → ${db(loudAfter).toFixed(1)} dB  (${(db(loudAfter) - db(loudBefore)).toFixed(1)} dB)`);
  console.log(`整体 RMS                    : ${db(rms(samples)).toFixed(1)} dB → ${db(rms(output)).toFixed(1)} dB`);
  console.log(`处理耗时 ${elapsedMs.toFixed(0)} ms / 音频 ${audioMs.toFixed(0)} ms，实时率 RTF = ${(elapsedMs / audioMs).toFixed(4)}`);

  // 对照文件写在输入文件旁边，方便直接在同一文件夹里 A/B 试听。
  const outFile = writeWav(
    output,
    sampleRate,
    path.join(path.dirname(input), `${path.basename(input, path.extname(input))}.denoised.wav`),
  );
  console.log(`已写出对照文件: ${outFile}`);
}

main();
