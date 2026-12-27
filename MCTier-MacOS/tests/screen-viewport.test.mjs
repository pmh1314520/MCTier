import test from 'node:test';
import assert from 'node:assert/strict';
import { build } from 'esbuild';
import { fileURLToPath } from 'node:url';

const module = await build({ entryPoints: [fileURLToPath(new URL('../src/services/remoteControl/absolutePointer.ts', import.meta.url))],
  bundle: true, format: 'esm', write: false });
const { videoPoint, AbsolutePointer } = await import(`data:text/javascript,${encodeURIComponent(module.outputFiles[0].text)}`);

test('centered video coordinates round-trip across phones, desktop windows and fractional CSS pixels', () => {
  const sizes = [[2400, 1080], [1080, 2400], [1920, 1080], [3440, 1440], [1024, 768], [1920, 1200], [1001, 583]];
  for (const [vw, vh] of sizes) for (const [w, h] of sizes) for (const dpi of [1, 1.25, 1.5, 2]) {
    const rect = { left: 23.25, top: 11.5, width: w / dpi, height: h / dpi };
    const width = Math.min(rect.width, rect.height * vw / vh);
    const height = Math.min(rect.height, rect.width * vh / vw);
    const left = rect.left + (rect.width - width) / 2;
    const top = rect.top + (rect.height - height) / 2;
    for (const x of [0, 0.5, 1]) for (const y of [0, 0.5, 1]) {
      const point = videoPoint(rect, vw, vh, left + width * x, top + height * y);
      assert.ok(point && Math.abs(point.x - x) < 1e-8 && Math.abs(point.y - y) < 1e-8);
    }
    assert.equal(videoPoint(rect, vw, vh, left - 1, top), null);
    assert.equal(videoPoint(rect, vw, vh, left, top + height + 1), null);
  }
});

test('unready frames and black bar clicks are inert; dragging out, cancellation and blur release once', () => {
  const rect = { left: 0, top: 0, width: 2400, height: 1080 };
  const sent = [], mouse = new AbsolutePointer(e => sent.push(e));
  mouse.down(0, videoPoint(rect, 0, 0, 100, 200));
  mouse.down(0, videoPoint(rect, 1920, 1080, 200, 130));
  mouse.down(0, videoPoint(rect, 1920, 1080, NaN, 130));
  mouse.up(0, { x: 0, y: 0 });
  assert.deepEqual(sent, []);
  const point = videoPoint(rect, 1920, 1080, 1200, 540);
  mouse.down(0, point);
  mouse.up(0, videoPoint(rect, 1920, 1080, 2250, 540, true));
  mouse.down(2, point);
  mouse.release(); mouse.release();
  assert.deepEqual(sent, [
    { kind: 'down', button: 0, x: 0.5, y: 0.5 }, { kind: 'up', button: 0, x: 1, y: 0.5 },
    { kind: 'down', button: 2, x: 0.5, y: 0.5 }, { kind: 'up', button: 2, x: 0.5, y: 0.5 },
  ]);
});
