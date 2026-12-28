<#
.SYNOPSIS
    从固定的 EasyTier v2.7.2 源码构建不依赖 Npcap 的 Windows 内核。
.DESCRIPTION
    保留上游默认功能，但不编译 MCTier 未使用且会引入 Packet.dll 的 faketcp。
    校验 Git commit、Cargo.lock、PE 导入表和版本后才复制 core / cli。
    需要 Node.js、Git、Rust MSVC、protoc、LLVM 和 7-Zip。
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
Assert-Tool node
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
    $prepare = Join-Path $PSScriptRoot 'prepare-easytier.mjs'
    node $prepare prepare $srcDir
    if ($LASTEXITCODE -ne 0) { throw 'EasyTier 源码或 UDP 重连补丁校验失败。' }

    # 记录实际 commit，便于把产物与源码对应起来。
    $commit = (& git -C $srcDir rev-parse HEAD).Trim()
    Write-Host "  commit: $commit"

    if ($commit -ne $EasyTierCommit) { throw "EasyTier tag commit 不符：$commit" }
    $features = 'cli,wireguard,websocket,smoltcp,tun,socks5,kcp,quic,magic-dns,zstd,lzo,upnp,icmp-proxy,management,endpoint-discovery,extended-services,linux-netlink,tcp-hole-punch'
    $buildDir = Join-Path $srcDir 'target'
    if ($env:CARGO_TARGET_DIR) {
        $buildDir = if ([IO.Path]::IsPathRooted($env:CARGO_TARGET_DIR)) { $env:CARGO_TARGET_DIR } else { Join-Path $srcDir $env:CARGO_TARGET_DIR }
    }

    Write-Host "正在获取 pnet_datalink $PnetDatalinkVersion 源码 ..."
    $cratePath = Join-Path $WorkDir 'pnet_datalink.crate'
    Invoke-WebRequest -Uri $PnetDatalinkUrl -OutFile $cratePath -MaximumRedirection 3
    $crateDir = Join-Path $WorkDir 'crate'
    New-Item -ItemType Directory -Path $crateDir -Force | Out-Null
    tar -xzf $cratePath -C $crateDir
    if ($LASTEXITCODE -ne 0) { throw '解压 pnet_datalink 源码失败。' }

    $vendorRoot = Join-Path $srcDir 'vendor'
    $vendorDir = Join-Path $vendorRoot 'pnet_datalink'
    New-Item -ItemType Directory -Path $vendorRoot -Force | Out-Null
    Copy-Item -Recurse -Path (Join-Path $crateDir "pnet_datalink-$PnetDatalinkVersion") -Destination $vendorDir

    Write-Host '正在应用去 Npcap 补丁 ...'
    # git apply 在仓库子目录里运行时会把补丁路径解析到仓库根目录，目标不存在时
    # 只打印 "Skipped patch" 并返回 0（实测 Git for Windows 2.x），补丁被静默跳过。
    # 因此必须在仓库根目录运行，并用 --directory 把路径锚定到 vendor 子目录。
    Push-Location $srcDir
    try {
        # --check 先行：宁可在这里明确失败，也不要打进半个补丁再去构建。
        git apply --check --directory=vendor/pnet_datalink $PatchFile
        if ($LASTEXITCODE -ne 0) { throw '补丁无法应用（上游源码版本可能已变化）。' }
        git apply --directory=vendor/pnet_datalink $PatchFile
        if ($LASTEXITCODE -ne 0) { throw '应用补丁失败。' }
    } finally {
        Pop-Location
    }
    # 双保险：git apply 的静默跳过不报错，构建前逐文件确认补丁内容真实落盘。
    foreach ($patchedFile in @(
        (Join-Path $vendorDir 'src\bindings\winpcap.rs'),
        (Join-Path $vendorDir 'src\winpcap.rs')
    )) {
        if (-not (Select-String -LiteralPath $patchedFile -Pattern 'MCTier patch:' -Quiet)) {
            throw "补丁校验失败：$patchedFile 未包含补丁内容（git apply 可能被静默跳过）。"
        }
    }
    Write-Host '  补丁已应用。' -ForegroundColor Green

    $rootManifest = Join-Path $srcDir 'Cargo.toml'
    $patchStanza = @(
        '',
        '# MCTier: 用打过补丁的 pnet_datalink 替换上游版本，移除对 Npcap Packet.dll',
        '# 的静态链接依赖。详见 patches/pnet_datalink-0.35.0-no-npcap.patch。',
        '[patch.crates-io]',
        'pnet_datalink = { path = "vendor/pnet_datalink" }',
        ''
    ) -join [Environment]::NewLine
    Add-Content -LiteralPath $rootManifest -Value $patchStanza -Encoding UTF8

    Write-Host ''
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
