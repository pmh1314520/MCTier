<#
.SYNOPSIS
    从固定的 EasyTier v2.7.2 源码构建不依赖 Npcap 的 Windows 内核。
.DESCRIPTION
    保留上游默认功能，但不编译 MCTier 未使用且会引入 Packet.dll 的 faketcp。
    校验 Git commit、Cargo.lock、PE 导入表和版本后才复制 core / cli。
    需要 Git、Rust MSVC、protoc、LLVM 和 7-Zip。
#>
param(
    # 构建完成后保留临时目录，便于排查构建失败。
    [switch]$KeepWorkDir,
    # 只构建与校验，不复制到 resources/binaries。
    [switch]$NoInstall
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

# 与 THIRD_PARTY_NOTICES.md 中登记的版本保持一致；改这里就要同步改那里。
$EasyTierTag = 'v2.7.2'
$EasyTierRepo = 'https://github.com/EasyTier/EasyTier.git'
$EasyTierCommit = '2d5d1c9ee8538dbed4e3111f4f19e73a279a7d3c'
$RepoRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$TargetDir = Join-Path $RepoRoot 'src-tauri\resources\binaries'
$WorkDir = Join-Path ([System.IO.Path]::GetTempPath()) ('mctier-easytier-' + [Guid]::NewGuid().ToString('N'))

function Assert-Tool([string]$Name) {
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "未找到必需工具: $Name"
    }
}

# 读取 PE 导入表中的 DLL 名称。用它做构建后门禁，比"能不能跑起来"更早、更确定：
# 静态导入由加载器在进程启动时解析，只要名字还在表里就一定是硬依赖。
function Get-PeImportedDlls([string]$Path) {
    $bytes = [System.IO.File]::ReadAllBytes($Path)
    $peOffset = [System.BitConverter]::ToInt32($bytes, 0x3c)
    if ([System.Text.Encoding]::ASCII.GetString($bytes, $peOffset, 2) -ne 'PE') {
        throw "不是有效的 PE 文件: $Path"
    }
    $coff = $peOffset + 4
    $sectionCount = [System.BitConverter]::ToUInt16($bytes, $coff + 2)
    $optionalSize = [System.BitConverter]::ToUInt16($bytes, $coff + 16)
    $optional = $coff + 20
    $isPe32Plus = [System.BitConverter]::ToUInt16($bytes, $optional) -eq 0x20b
    $dataDirs = $optional + $(if ($isPe32Plus) { 112 } else { 96 })
    $importRva = [System.BitConverter]::ToUInt32($bytes, $dataDirs + 8)

    $sections = @()
    $sectionBase = $optional + $optionalSize
    for ($i = 0; $i -lt $sectionCount; $i++) {
        $s = $sectionBase + $i * 40
        $sections += [pscustomobject]@{
            VirtualSize    = [System.BitConverter]::ToUInt32($bytes, $s + 8)
            VirtualAddress = [System.BitConverter]::ToUInt32($bytes, $s + 12)
            RawSize        = [System.BitConverter]::ToUInt32($bytes, $s + 16)
            RawAddress     = [System.BitConverter]::ToUInt32($bytes, $s + 20)
        }
    }

    $convert = {
        param([uint32]$Rva)
        foreach ($s in $sections) {
            $span = [Math]::Max($s.VirtualSize, $s.RawSize)
            if ($Rva -ge $s.VirtualAddress -and $Rva -lt ($s.VirtualAddress + $span)) {
                return $s.RawAddress + ($Rva - $s.VirtualAddress)
            }
        }
        return -1
    }

    $names = @()
    if ($importRva -ne 0) {
        $descriptor = & $convert $importRva
        for ($i = 0; $descriptor -ge 0; $i++) {
            $entry = $descriptor + $i * 20
            if (($entry + 20) -gt $bytes.Length) { break }
            $nameRva = [System.BitConverter]::ToUInt32($bytes, $entry + 12)
            $lookup = [System.BitConverter]::ToUInt32($bytes, $entry)
            if ($nameRva -eq 0 -and $lookup -eq 0) { break }
            $nameOffset = & $convert $nameRva
            if ($nameOffset -lt 0) { continue }
            $end = $nameOffset
            while ($end -lt $bytes.Length -and $bytes[$end] -ne 0) { $end++ }
            $names += [System.Text.Encoding]::ASCII.GetString($bytes, $nameOffset, $end - $nameOffset)
        }
    }
    return $names
}

Assert-Tool git
Assert-Tool cargo
Assert-Tool 7z

Write-Host 'MCTier: 构建不依赖 Npcap 的 EasyTier' -ForegroundColor Cyan
Write-Host "  EasyTier 版本: $EasyTierTag"
Write-Host "  目标提交: $EasyTierCommit"
Write-Host "  临时目录: $WorkDir"
Write-Host ''

New-Item -ItemType Directory -Path $WorkDir -Force | Out-Null
try {
    $srcDir = Join-Path $WorkDir 'EasyTier'
    Write-Host "正在克隆 EasyTier $EasyTierTag ..."
    git clone --depth 1 --branch $EasyTierTag $EasyTierRepo $srcDir
    if ($LASTEXITCODE -ne 0) { throw 'git clone 失败。' }

    # 记录实际 commit，便于把产物与源码对应起来。
    $commit = (& git -C $srcDir rev-parse HEAD).Trim()
    Write-Host "  commit: $commit"

    if ($commit -ne $EasyTierCommit) { throw "EasyTier tag commit 不符：$commit" }
    $features = 'cli,wireguard,websocket,smoltcp,tun,socks5,kcp,quic,magic-dns,zstd,lzo,upnp,icmp-proxy,management,endpoint-discovery,extended-services,linux-netlink,tcp-hole-punch'
    $buildDir = Join-Path $srcDir 'target'
    if ($env:CARGO_TARGET_DIR) {
        $buildDir = if ([IO.Path]::IsPathRooted($env:CARGO_TARGET_DIR)) { $env:CARGO_TARGET_DIR } else { Join-Path $srcDir $env:CARGO_TARGET_DIR }
    }
    Write-Host '正在构建（release，首次可能需要数分钟）...'
    Push-Location $srcDir
    try {
        cargo build --locked --release -p easytier --bin easytier-core --bin easytier-cli --no-default-features --features $features
        if ($LASTEXITCODE -ne 0) { throw 'cargo build 失败。' }
    } finally {
        Pop-Location
    }

    Write-Host ''
    Write-Host '正在校验产物不再导入 packet.dll ...'
    $built = @{}
    $failed = @()
    foreach ($name in @('easytier-core.exe', 'easytier-cli.exe')) {
        $path = Join-Path $buildDir "release\$name"
        if (-not (Test-Path -LiteralPath $path)) { throw "构建产物缺失: $name" }
        $imports = Get-PeImportedDlls $path
        $offenders = @($imports | Where-Object { $_ -match '(?i)packet|pcap' })
        if ($offenders.Count -gt 0) {
            $failed += "${name}: 仍然导入 $($offenders -join ', ')"
            continue
        }
        $version = & $path --version
        if ($LASTEXITCODE -ne 0 -or $version -notmatch ' 2\.7\.2(?:-|$)') { throw "${name} 版本不符: $version" }
        $hash = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToUpperInvariant()
        Write-Host ("  [OK] {0,-20} SHA-256 {1}" -f $name, $hash) -ForegroundColor Green
        $built[$name] = $path
    }
    if ($failed.Count -gt 0) {
        $failed | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
        throw '产物仍依赖 Npcap，已中止。'
    }

    if ($NoInstall) {
        Write-Host ''
        Write-Host "已按 -NoInstall 跳过复制。产物位于: $buildDir\release" -ForegroundColor Yellow
    } else {
        New-Item -ItemType Directory -Force -Path $TargetDir | Out-Null
        foreach ($name in @('easytier-core.exe', 'easytier-cli.exe')) {
            Copy-Item -LiteralPath $built[$name] -Destination (Join-Path $TargetDir $name) -Force
        }
        # 发布包里同时带 -x86_64-pc-windows-msvc 后缀的同名副本，一并同步，
        # 避免两者版本不一致造成排查困难。
        Copy-Item -LiteralPath $built['easytier-core.exe'] -Destination (Join-Path $TargetDir 'easytier-core-x86_64-pc-windows-msvc.exe') -Force
        Copy-Item -LiteralPath $built['easytier-cli.exe'] -Destination (Join-Path $TargetDir 'easytier-cli-x86_64-pc-windows-msvc.exe') -Force
        Write-Host ''
        Write-Host "已复制到: $TargetDir" -ForegroundColor Green
    }

    Write-Host ''
    Write-Host "完成。EasyTier $EasyTierTag ($commit)，已移除 Npcap 依赖。" -ForegroundColor Green
    Write-Host '如产物 SHA-256 有变化，请同步更新 THIRD_PARTY_NOTICES.md。'
} finally {
    if ($KeepWorkDir -or $NoInstall) {
        Write-Host "已保留临时目录: $WorkDir" -ForegroundColor Yellow
    } else {
        $item = Get-Item -LiteralPath $WorkDir -Force -ErrorAction SilentlyContinue
        $tempRoot = [IO.Path]::GetFullPath([IO.Path]::GetTempPath()).TrimEnd('\')
        if ($item -and $item.PSIsContainer -and $item.Parent.FullName -eq $tempRoot -and $item.Name -match '^mctier-easytier-[0-9a-f]{32}$' -and (($item.Attributes -band [System.IO.FileAttributes]::ReparsePoint) -eq 0)) {
            Remove-Item -LiteralPath $WorkDir -Recurse -Force -ErrorAction SilentlyContinue
        }
    }
}
