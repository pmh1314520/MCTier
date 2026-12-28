// MCTier desktop-only builder for the Apache-2.0 sherpa-onnx-sys bindings.
// Unlike the upstream downloader, never reuse an unverified extracted library.
use sha2::{Digest, Sha256};
use std::{
    env, fs, io,
    path::{Path, PathBuf},
    process::Command,
};

type Result<T> = std::result::Result<T, Box<dyn std::error::Error>>;
const VERSION: &str = env!("CARGO_PKG_VERSION");

fn artifact(os: &str, arch: &str) -> Result<(&'static str, &'static str)> {
    // Digests from the official v1.13.8 release assets, not from the download.
    match (os, arch) {
        ("windows", "x86_64") => Ok((
            "win-x64-static-MT-Release-lib",
            "56ffcf3c454c1f14f7bc9887286cc8143e7e542dc632804e1c447d5f8d534eaf",
        )),
        ("windows", "aarch64") => Ok((
            "win-arm64-static-MT-Release-lib",
            "609988769f805ca2a602622174ac737edf6dce8a50efa2da9da2d915947da31b",
        )),
        ("linux", "x86_64") => Ok((
            "linux-x64-static-lib",
            "e1fdc5b67530e15741ef897fa5ffff297056f3bf0c6d829a27af9225a4c4b5a6",
        )),
        ("linux", "aarch64") => Ok((
            "linux-aarch64-static-lib",
            "77983e3cf29aa60f2e531d249dbd01d15596530550c8db2e9e02fc6a655da6bb",
        )),
        ("macos", "x86_64") => Ok((
            "osx-x64-static-lib",
            "a3f88da3e54c850a12d61431e73f8affcd1f13738b75b768847dd79541835b4b",
        )),
        ("macos", "aarch64") => Ok((
            "osx-arm64-static-lib",
            "9091bf160dc7fdacedbc906b212badf53c2993f4e5277a0e03998e96c31d60da",
        )),
        _ => Err(format!("Unsupported Sherpa desktop target: {os}/{arch}").into()),
    }
}

fn verify(path: &Path, expected: &str) -> Result<()> {
    let mut sha = Sha256::new();
    io::copy(&mut fs::File::open(path)?, &mut sha)?;
    if format!("{:x}", sha.finalize()) != expected {
        return Err(format!("SHA-256 mismatch: {}", path.display()).into());
    }
    Ok(())
}

fn stage_archive(out: &Path, name: &str, sha: &str) -> Result<PathBuf> {
    if let Some(dir) = env::var_os("SHERPA_ONNX_ARCHIVE_DIR") {
        let archive = PathBuf::from(dir).join(name).canonicalize()?;
        verify(&archive, sha)?;
        return Ok(archive);
    }
    // OUT_DIR is <target>/[triple/]<profile>/build/<pkg>/out.
    let mut target = out.ancestors().nth(4).ok_or("invalid OUT_DIR")?;
    if target.file_name() == Some(env::var("TARGET")?.as_ref()) {
        target = target.parent().ok_or("invalid target dir")?;
    }
    let cache = target.join("sherpa-onnx-prebuilt");
    fs::create_dir_all(&cache)?;
    let archive = cache.join(name);
    if !archive.exists() {
        let url =
            format!("https://github.com/k2-fsa/sherpa-onnx/releases/download/v{VERSION}/{name}");
        let tmp = tempfile::tempdir_in(&cache)?;
        let part = tmp.path().join("download");
        let status = Command::new("curl")
            .args([
                "-q",
                "--proto",
                "=https",
                "--proto-redir",
                "=https",
                "-fsSL",
                "--connect-timeout",
                "30",
                "--max-time",
                "600",
                "--retry",
                "3",
                "-o",
            ])
            .arg(&part)
            .arg(url)
            .status()?;
        if !status.success() {
            return Err(format!("download failed: {name} ({status})").into());
        }
        verify(&part, sha)?;
        fs::rename(part, &archive)?;
    }
    verify(&archive, sha)?;
    Ok(archive)
}

fn main() -> Result<()> {
    if !cfg!(feature = "static") || cfg!(feature = "shared") {
        return Err("MCTier uses the static Sherpa desktop ABI only".into());
    }
    let os = env::var("CARGO_CFG_TARGET_OS")?;
    let (platform, sha) = artifact(&os, &env::var("CARGO_CFG_TARGET_ARCH")?)?;
    let out = PathBuf::from(env::var_os("OUT_DIR").ok_or("missing OUT_DIR")?);
    let stem = format!("sherpa-onnx-v{VERSION}-{platform}");
    println!("cargo:rerun-if-env-changed=SHERPA_ONNX_ARCHIVE_DIR");
    println!("cargo:rerun-if-changed=build.rs");
    let archive = stage_archive(&out, &format!("{stem}.tar.bz2"), sha)?;
    println!("cargo:rerun-if-changed={}", archive.display());
    let tmp = tempfile::tempdir_in(&out)?;
    let status = Command::new("tar")
        .arg("-xf")
        .arg(&archive)
        .arg("-C")
        .arg(tmp.path())
        .status()?;
    if !status.success() {
        return Err(format!("failed to unpack {stem} ({status})").into());
    }
    let libs = tmp.path().join(&stem).join("lib");
    if !libs.is_dir() {
        return Err(format!("missing lib directory in {stem}").into());
    }
    let installed = out.join("lib");
    if installed.exists() {
        let old = tempfile::tempdir_in(&out)?;
        fs::rename(&installed, old.path().join("lib"))?;
    }
    fs::rename(libs, &installed)?;
    println!("cargo:rustc-link-search=native={}", installed.display());
    emit_static_link_directives(&os);
    Ok(())
}

const SHERPA_ONNX_STATIC_LIBS: &[&str] = &[
    "sherpa-onnx-c-api",
    "sherpa-onnx-core",
    "kaldi-decoder-core",
    "sherpa-onnx-kaldifst-core",
    "sherpa-onnx-fstfar",
    "sherpa-onnx-fst",
    "kaldi-native-fbank-core",
    "kissfft-float",
    "piper_phonemize",
    "espeak-ng",
    "ucd",
    "onnxruntime",
    "ssentencepiece_core",
];

fn emit_static_link_directives(target_os: &str) {
    for lib in SHERPA_ONNX_STATIC_LIBS {
        println!("cargo:rustc-link-lib=static={lib}");
    }

    match target_os {
        "linux" => {
            println!("cargo:rustc-link-lib=dylib=stdc++");
            println!("cargo:rustc-link-lib=dylib=m");
            println!("cargo:rustc-link-lib=dylib=pthread");
            println!("cargo:rustc-link-lib=dylib=dl");
        }
        "macos" | "ios" => {
            println!("cargo:rustc-link-lib=dylib=c++");
            println!("cargo:rustc-link-lib=framework=Foundation");
        }
        _ => {}
    }
}
