




















$ErrorActionPreference = "Stop"

$projDir  = Split-Path -Parent $MyInvocation.MyCommand.Path
$rootDir  = Split-Path -Parent $projDir

$publishDir = Join-Path $projDir "publish"              
$releaseDir = Join-Path $projDir "desktop-release"   
$zipFile    = Join-Path $rootDir "PalmTV-release.zip"




function Remove-Tree([string]$p) { if (Test-Path $p) { try { [IO.Directory]::Delete($p, $true) } catch { } } }
Remove-Tree $publishDir
Remove-Tree $releaseDir
if (Test-Path $zipFile) { [IO.File]::Delete($zipFile) }
New-Item -ItemType Directory -Force $releaseDir | Out-Null










dotnet publish "$projDir/WinPalmTV.csproj" `
    -c Release `
    -r win-x64 `
    --self-contained true `
    -p:PublishSingleFile=true `
    -p:PublishReadyToRun=false `
    -p:PublishTrimmed=false `
    -p:IncludeNativeLibrariesForSelfExtract=false `
    -o $publishDir



Copy-Item (Join-Path $publishDir "*") $releaseDir -Recurse -Force
Get-ChildItem $releaseDir -Recurse -Filter *.pdb | Remove-Item -Force -ErrorAction Ignore

foreach ($dead in @("player.served.html", "player.html", "keygen_bg.wasm", "RJq7sO71JF.wasm")) {
    $p = Join-Path $releaseDir $dead
    if (Test-Path $p) { Remove-Item $p -Force; Write-Host "  剔除已作废资产: $dead" }
}










Write-Host "  （已跳过 proxy.exe：2026-11-05 起桌面不再使用 Go 代理）"










$libvlcDst = Join-Path $releaseDir "libvlc"
if (-not (Test-Path (Join-Path $libvlcDst "libvlc.dll"))) {
    $pkgRoot = Join-Path $env:USERPROFILE ".nuget\packages\videolan.libvlc.windows"
    $pkgBuild = Get-ChildItem $pkgRoot -Directory -ErrorAction Ignore |
                 Sort-Object Name -Descending |
                 ForEach-Object { Join-Path $_.FullName "build\x64" } |
                 Where-Object { Test-Path $_ } | Select-Object -First 1
    if (-not $pkgBuild) { throw "libvlc\win-x64 缺失, 且找不到 NuGet 包(build\x64): $pkgRoot" }
    New-Item -ItemType Directory -Force $libvlcDst | Out-Null
    Copy-Item (Join-Path $pkgBuild "*") $libvlcDst -Recurse -Force -Exclude 'include', '*.lib'
    Write-Host "  libvlc 已从 NuGet 补齐(扁平): $pkgBuild"
}



foreach ($arch in @("win-x64", "win-arm64", "win-x86")) {
    $p = Join-Path $libvlcDst $arch
    if (Test-Path $p) { try { [IO.Directory]::Delete($p, $true) } catch { }; Write-Host "  剔除按架构子目录: libvlc\$arch" }
}





$pruneDirs = @(
    "lua", "hrtfs", "include",
    "plugins\access_output", "plugins\stream_out", "plugins\visualization",
    "plugins\services_discovery", "plugins\text_renderer", "plugins\gui"
)
$pruneFiles = @("plugins\codec\libx264*", "plugins\codec\libx265*", "plugins\codec\libschroedinger*",
                "plugins\codec\libtheora*", "plugins\codec\libtwolame*")
foreach ($d in $pruneDirs) { Remove-Tree (Join-Path $libvlcDst $d) }
foreach ($f in $pruneFiles) {
    Get-ChildItem (Join-Path $libvlcDst $f) -ErrorAction Ignore | ForEach-Object { [IO.File]::Delete($_.FullName) }
}
Get-ChildItem $libvlcDst -Recurse -Include *.lib, *.exp -ErrorAction Ignore | ForEach-Object { [IO.File]::Delete($_.FullName) }

$pluginsDat = Join-Path $libvlcDst "plugins\plugins.dat"
if (Test-Path $pluginsDat) { [IO.File]::Delete($pluginsDat) }
Write-Host "  libvlc 已精简：编码器 / 流输出 / 视觉特效 / 字幕渲染 / 界面 / Lua / HRTF + 插件缓存"


$must = @(
    "WinPalmTV.exe",
    "libvlc\libvlc.dll", "libvlc\plugins",
    "PalmTVCore.dll"
)

$missing = @($must | Where-Object { -not (Test-Path (Join-Path $releaseDir $_)) })
if ($missing.Count -gt 0) { throw ("发布包自检失败, 缺少: " + ($missing -join ', ')) }
Write-Host ("发布包自检通过: {0} 项齐全" -f $must.Count)






$dll = Get-Item (Join-Path $releaseDir "PalmTVCore.dll")
Write-Host ("  原生核: PalmTVCore.dll {0:N0} B, 构建于 {1:yyyy-MM-dd HH:mm}" -f $dll.Length, $dll.LastWriteTime)
$nativeNewest = Get-ChildItem (Join-Path $rootDir "common\native\src") -Filter *.c -File -ErrorAction Ignore |
                Sort-Object LastWriteTime -Descending | Select-Object -First 1
if ($nativeNewest -and $nativeNewest.LastWriteTime -gt $dll.LastWriteTime) {
    Write-Host ("  ⚠️ PalmTVCore.dll 比原生源旧：源 {0} {1:yyyy-MM-dd HH:mm} > DLL {2:yyyy-MM-dd HH:mm}" -f `
        $nativeNewest.Name, $nativeNewest.LastWriteTime, $dll.LastWriteTime) -ForegroundColor Yellow
    Write-Host "     ⇒ 先重编原生核再发布： powershell -ExecutionPolicy Bypass -File common\build\build-palmtv-core.ps1 -WithSign" -ForegroundColor Yellow
    Write-Host "       （否则 cKey / 江苏签名仍是旧的 ⇒ 发布版可能「界面正常但所有台取流失败」）" -ForegroundColor Yellow
}





$shouldNotShip = @("tv-icon.ico", "copyright.png", "iptv-local.m3u") |
                 Where-Object { Test-Path (Join-Path $releaseDir $_) }
if ($shouldNotShip) {
    foreach ($f in $shouldNotShip) { [IO.File]::Delete((Join-Path $releaseDir $f)) }
    Write-Host ("  剔除已改为内置的文件: " + ($shouldNotShip -join ', '))
}







$logoSrc = Join-Path $projDir "logos\real"
$logoPng = @(Get-ChildItem $logoSrc -Filter *.png -File -ErrorAction Ignore)
if ($logoPng.Count -lt 1) { throw "台标源缺失: $logoSrc\*.png（发布版会退化成文字台标）" }
$logoDat = Join-Path $releaseDir "logos.dat"
$ms = New-Object System.IO.MemoryStream
$bw = New-Object System.IO.BinaryWriter($ms)
$bw.Write([Text.Encoding]::ASCII.GetBytes("PLOGO1`n"))   
$bw.Write([int]$logoPng.Count)
foreach ($f in $logoPng) {
    $nm = [Text.Encoding]::UTF8.GetBytes($f.BaseName)     
    $bw.Write([uint16]$nm.Length); $bw.Write($nm)
    $b = [IO.File]::ReadAllBytes($f.FullName)
    $bw.Write([int]$b.Length); $bw.Write($b)
}
$bw.Flush()
[IO.File]::WriteAllBytes($logoDat, $ms.ToArray())
$bw.Dispose(); $ms.Dispose()
if (-not (Test-Path $logoDat)) { throw "logos.dat 生成失败" }


$lbytes = [IO.File]::ReadAllBytes($logoDat)
if ([Text.Encoding]::ASCII.GetString($lbytes, 0, 7) -ne "PLOGO1`n") { throw "logos.dat 自检失败: magic 不正确" }
$lcnt = [BitConverter]::ToInt32($lbytes, 7)
if ($lcnt -ne $logoPng.Count) { throw "logos.dat 自检失败: 条数 $lcnt ≠ 源文件数 $($logoPng.Count)" }
$loff = 11
for ($i = 0; $i -lt $lcnt; $i++) {
    if ($loff + 2 -gt $lbytes.Length) { throw "logos.dat 自检失败: 第 $i 条 nameLen 越界" }
    $nl = [BitConverter]::ToUInt16($lbytes, $loff); $loff += 2
    if ($loff + $nl + 4 -gt $lbytes.Length) { throw "logos.dat 自检失败: 第 $i 条 name/dataLen 越界" }
    $loff += $nl
    $dl = [BitConverter]::ToInt32($lbytes, $loff); $loff += 4
    if ($dl -le 0 -or $loff + $dl -gt $lbytes.Length) { throw "logos.dat 自检失败: 第 $i 条 data 越界 (dl=$dl)" }
    $loff += $dl
}
if ($loff -ne $lbytes.Length) { throw "logos.dat 自检失败: 解析末位 $loff ≠ 文件长度 $($lbytes.Length)" }
Write-Host ("  台标: {0} 张 → logos.dat ({1} KB)  ✔ 容器自检通过" -f $logoPng.Count, [math]::Round((Get-Item $logoDat).Length / 1KB, 1))

if (Test-Path (Join-Path $releaseDir "logos")) { throw "发布包不应包含散装 logos\ 目录（应只有 logos.dat）" }















$cacheSrc = Join-Path $rootDir "common\assets"













Write-Host "  （已跳过 CMG 素材：2026-11-05 起桌面不再需要 eb_prog.bin / reloc_table.bin）"

if (Test-Path (Join-Path $releaseDir "sapi_cache")) { throw "发布包不应包含 sapi_cache\（素材已并入 libvlc\）" }

if (Test-Path (Join-Path $libvlcDst "CMGPlayer.json")) {
    [IO.File]::Delete((Join-Path $libvlcDst "CMGPlayer.json"))
    Write-Host "  剔除 libvlc\CMGPlayer.json（应由运行期生成, 不随包）"
}




$stray = @("eb_prog.bin", "reloc_table.bin", "CMGPlayer.json") |
         Where-Object { Test-Path (Join-Path $releaseDir $_) }
if ($stray) {
    foreach ($f in $stray) { [IO.File]::Delete((Join-Path $releaseDir $f)) }
    Write-Host ("  剔除 exe 同目录的重复资产(内核只用 libvlc\ 那份): " + ($stray -join ', '))
}


Remove-Tree $publishDir




Remove-Item -Force $zipFile -ErrorAction Ignore
Add-Type -AssemblyName System.IO.Compression.FileSystem
[IO.Compression.ZipFile]::CreateFromDirectory($releaseDir, $zipFile,
    [IO.Compression.CompressionLevel]::Optimal, $false)


Remove-Tree $releaseDir

$size = [math]::Round((Get-Item $zipFile).Length / 1MB, 1)
Write-Host ""
Write-Host "ZIP 发布完成: $zipFile ($size MB)"
Write-Host ""
Write-Host "运行: 解压 ZIP 到任意目录, 双击 WinPalmTV.exe"
Write-Host "要求: Windows 10+ x64 (WebView2 系统自带)"
