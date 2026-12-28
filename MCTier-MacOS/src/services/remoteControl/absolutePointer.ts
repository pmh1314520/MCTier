import type { RemoteInputEvent } from './RemoteControlService';

type Point = { x: number; y: number };
type Rect = { left: number; top: number; width: number; height: number };

/** CSS pixels throughout. Match object-fit: contain / object-position: center. */
export function videoPoint(rect: Rect, width: number, height: number, x: number, y: number, drag = false): Point | null {
  if (![rect.left, rect.top, rect.width, rect.height, width, height, x, y].every(Number.isFinite) ||
      Math.min(rect.width, rect.height, width, height) <= 0) return null;
  const scale = Math.min(rect.width / width, rect.height / height);
  const w = width * scale, h = height * scale;
  const nx = (x - rect.left - (rect.width - w) / 2) / w;
  const ny = (y - rect.top - (rect.height - h) / 2) / h;
  if (!drag && (nx < -1e-9 || nx > 1 + 1e-9 || ny < -1e-9 || ny > 1 + 1e-9)) return null;
  return { x: Math.min(1, Math.max(0, nx)), y: Math.min(1, Math.max(0, ny)) };
}

/** Ignore clicks that start in a letterbox. A drag must always release, even
 * over a black bar, over the tools or on window blur. */
export class AbsolutePointer {
  private buttons = new Set<number>();
  private last: Point = { x: 0, y: 0 };
  constructor(private send: (event: RemoteInputEvent) => void) {}

  get dragging() { return this.buttons.size > 0; }
  down(button: number, point: Point | null) {
    if (!point || !Number.isInteger(button) || button < 0 || button > 2 || this.buttons.has(button)) return;
    this.buttons.add(button);
    this.last = point;
    this.send({ kind: 'down', button, ...point });
  }
  move(point: Point | null) {
    if (!point) return;
    this.last = point;
    this.send({ kind: 'move', ...point });
  }
  up(button: number, point: Point | null) {
    if (!this.buttons.delete(button)) return;
    this.last = point ?? this.last;
    this.send({ kind: 'up', button, ...this.last });
  }
  release() {
    for (const button of this.buttons) this.up(button, null);
  }
}
