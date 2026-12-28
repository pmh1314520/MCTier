//! Lossless, session-local RGBA changes for the one-request-at-a-time WebView bridge.
//! This is not a network codec: WebRTC still handles inter prediction and packet loss.
//! Full: width, height, RGBA. Delta: width | 0x80000000, height, then sorted runs of
//! (pixel-buffer byte offset, byte count, RGBA). All integers are little-endian u32.

const HEADER: usize = 8;
const BLOCK: usize = 256 * 4;

#[derive(Default)]
pub struct FrameDelta {
    previous: Vec<u8>,
}

impl FrameDelta {
    pub fn pack(&mut self, frame: Vec<u8>) -> Vec<u8> {
        // A capture timeout is not a black frame, and must not clear our reference.
        if frame.is_empty() {
            return frame;
        }
        if frame.len() <= HEADER
            || self.previous.len() != frame.len()
            || frame[..HEADER] != self.previous[..HEADER]
        {
            self.previous.clone_from(&frame);
            return frame;
        }

        let pixels = &frame[HEADER..];
        let old = &self.previous[HEADER..];
        if pixels == old {
            return Vec::new();
        }
        // Compare bytes, not hashes: isolated glyph/cursor changes cannot be missed.
        // Combine adjacent changes to limit the number of copies in the renderer.
        let mut runs: Vec<(usize, usize)> = Vec::new();
        let mut size = HEADER;
        for (index, (next, prev)) in pixels.chunks(BLOCK).zip(old.chunks(BLOCK)).enumerate() {
            if next == prev {
                continue;
            }
            let offset = index * BLOCK;
            if let Some((_, end)) = runs.last_mut().filter(|(_, end)| *end == offset) {
                *end += next.len();
            } else {
                runs.push((offset, offset + next.len()));
                size += 8;
            }
            size += next.len();
            // Busy game/scene change: avoid serializing many runs or copying them through JS.
            if size >= frame.len() / 2 || runs.len() > 2048 {
                self.previous.clone_from(&frame);
                return frame;
            }
        }
        let mut patch = Vec::with_capacity(size);
        patch.extend_from_slice(&frame[..HEADER]);
        patch[3] |= 0x80;
        for (start, end) in runs {
            patch.extend_from_slice(&(start as u32).to_le_bytes());
            patch.extend_from_slice(&((end - start) as u32).to_le_bytes());
            patch.extend_from_slice(&pixels[start..end]);
        }
        self.previous = frame;
        patch
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn frame(w: u32, h: u32, value: u8) -> Vec<u8> {
        let mut data = [w.to_le_bytes(), h.to_le_bytes()].concat();
        data.resize(HEADER + (w * h * 4) as usize, value);
        data
    }

    #[test]
    fn static_timeouts_rotation_and_new_sessions_require_the_right_base() {
        let mut delta = FrameDelta::default();
        let first = frame(160, 90, 1);
        assert_eq!(delta.pack(first.clone()), first);
        assert!(delta.pack(vec![]).is_empty());
        assert!(delta.pack(first.clone()).is_empty());
        let rotated = frame(90, 160, 1);
        assert_eq!(delta.pack(rotated.clone()), rotated);
        assert_eq!(FrameDelta::default().pack(first.clone()), first);
        let busy = frame(90, 160, 2);
        assert_eq!(delta.pack(busy.clone()), busy);
        assert!(delta.pack(busy).is_empty());
    }

    #[test]
    fn sparse_changes_include_last_partial_block_and_merge_adjacent_runs() {
        let mut delta = FrameDelta::default();
        let mut base = delta.pack(frame(162, 90, 1));
        let mut changed = base.clone();
        changed[HEADER] = 10;
        changed[HEADER + BLOCK] = 20;
        *changed.last_mut().unwrap() = 30;
        let patch = delta.pack(changed.clone());
        assert_eq!(patch[3], 0x80);
        assert_eq!(
            patch.len(),
            HEADER + 16 + 2 * BLOCK + (base.len() - HEADER) % BLOCK
        );
        let mut index = HEADER;
        while index < patch.len() {
            let start = u32::from_le_bytes(patch[index..index + 4].try_into().unwrap()) as usize;
            let len = u32::from_le_bytes(patch[index + 4..index + 8].try_into().unwrap()) as usize;
            index += 8;
            base[HEADER + start..HEADER + start + len].copy_from_slice(&patch[index..index + len]);
            index += len;
        }
        assert_eq!(base, changed);
        assert!(delta.pack(changed).is_empty());
    }
}
