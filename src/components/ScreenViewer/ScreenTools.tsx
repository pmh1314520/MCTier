import React, { useRef, useState } from 'react';
import { tl } from '../../i18n';
import './ScreenTools.css';

type Props = {
  title: string;
  onStop: () => void;
  remote?: boolean;
  active?: boolean;
  onOpen?: () => void;
  children?: React.ReactNode;
};

/** Sibling of the input surface: neither dragging the handle nor dismissing
 * the menu can become a click on the remote computer. */
export function ScreenTools({ title, remote, active, onOpen, onStop, children }: Props) {
  const [open, setOpen] = useState(false);
  const [anchor, setAnchor] = useState({ x: 1, y: 0.35 });
  const drag = useRef<{ id: number; x: number; y: number; start: typeof anchor; moved: boolean } | null>(null);
  const handle = useRef<HTMLButtonElement>(null);
  const toggle = () => {
    if (!open) onOpen?.();
    setOpen(!open);
  };
  const label = remote ? tl('远控工具', 'Remote tools') : tl('观看工具', 'Viewing tools');
  const left = `${anchor.x * 100}%`, top = `${anchor.y * 100}%`;
  return (
    <div className="screen-tools" onContextMenu={e => e.preventDefault()}
      onKeyDown={e => {
        if (!open) return;
        // Keep Tab inside the popover, not on the hidden lobby underneath it.
        if (e.key === 'Tab') {
          const buttons = e.currentTarget.querySelectorAll<HTMLButtonElement>('.screen-tools-menu button:not(:disabled)');
          const first = buttons[0], last = buttons[buttons.length - 1];
          if (first && last && e.target === (e.shiftKey ? first : last)) {
            e.preventDefault();
            (e.shiftKey ? last : first).focus();
          }
        }
        if (e.key === 'Escape') {
          e.stopPropagation();
          setOpen(false);
          requestAnimationFrame(() => handle.current?.focus());
        }
      }}>
      {open && <div className="screen-tools-dismiss" onClick={() => setOpen(false)} />}
      <div className="screen-tools-track">
        <button ref={handle} className="screen-tools-handle" type="button" aria-expanded={open} hidden={open}
          aria-label={label} title={`${label} · ${tl('拖动可移动', 'Drag to move')}`}
          data-active={active} style={{ left, top }}
          onPointerDown={e => {
            if (e.button !== 0 || !e.isPrimary) return;
            drag.current = { id: e.pointerId, x: e.clientX, y: e.clientY, start: anchor, moved: false };
            e.currentTarget.setPointerCapture(e.pointerId);
          }}
          onPointerMove={e => {
            const d = drag.current;
            if (!d || e.pointerId !== d.id || !(e.buttons & 1)) return;
            const dx = e.clientX - d.x, dy = e.clientY - d.y;
            if (!d.moved && Math.hypot(dx, dy) < 5) return;
            d.moved = true;
            setOpen(false);
            const bounds = e.currentTarget.parentElement?.getBoundingClientRect();
            if (!bounds) return;
            const clamp = (value: number) => Math.min(1, Math.max(0, value));
            setAnchor({ x: clamp(d.start.x + dx / Math.max(1, bounds.width)), y: clamp(d.start.y + dy / Math.max(1, bounds.height)) });
          }}
          onPointerCancel={() => { drag.current = null; }}
          onClick={e => {
            if (e.detail === 0 || !drag.current?.moved) toggle();
            drag.current = null;
          }}>
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" aria-hidden="true">
              <rect x="2" y="4" width="20" height="14" rx="3" />
              <path d="M8 21h8M12 18v3M7 11h.1m4.9 0h.1m4.9 0h.1" />
          </svg>
        </button>
      </div>
      {open && (
        <div className="screen-tools-menu" role="group" aria-label={label} style={{
          left, top, transform: `translate(-${left}, -${top})`,
        }}>
          <div className="screen-tools-heading">
            <strong>{title}</strong>
            <button type="button" autoFocus aria-label={tl('收起工具', 'Hide tools')} onClick={() => setOpen(false)}>×</button>
          </div>
          {children && <div className="screen-tools-actions" onClick={event => {
            if ((event.target as Element).closest('button')) setOpen(false);
          }}>{children}</div>}
          <button type="button" className="screen-tools-stop" onClick={onStop}>
            {remote ? tl('结束远控', 'End control') : tl('停止观看', 'Stop watching')}
          </button>
        </div>
      )}
    </div>
  );
}
