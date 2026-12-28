# Sherpa-ONNX static bindings for MCTier

Apache-2.0; see LICENSE. Source: [sherpa-onnx-sys 1.13.8](https://crates.io/crates/sherpa-onnx-sys/1.13.8).
MCTier changes (2026-12-27): static desktop-only build script and manifest;
the FFI declarations are unchanged. The wrapper and the native archive stay
at 1.13.8. Android uses its own AAR, not this crate.

Requires curl and tar with bzip2 support. For offline builds point
SHERPA_ONNX_ARCHIVE_DIR to a folder of official release archives, not an
unpacked library. The build verifies the pinned SHA-256 before extraction.
On upgrades check every platform hash against the official GitHub release
assets, refresh the bindings, link list and Windows staging script together.
