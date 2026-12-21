# release.ps1 - full customer-build pipeline with sanity checks.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\release.ps1
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..\PBStealth")   # -> PBStealth/
# Set-Location does not move the process cwd in PS 5.1, so the [IO.File] calls
# below would resolve against the launch directory. Keep both in sync.
[Environment]::CurrentDirectory = (Get-Location).Path

function Get-Sha([string]$path) {
  if (-not (Test-Path $path)) { return "MISSING" }
  (Get-FileHash $path -Algorithm SHA256).Hash.Substring(0, 12)
}
function Find-InBytes([string]$path, [string]$needle) {
  if (-not (Test-Path $path)) { return $false }
  $b = [IO.File]::ReadAllBytes($path)
  return ($b.Length -gt 0) -and ([Text.Encoding]::UTF8.GetString($b).Contains($needle) -or
    [Text.Encoding]::Unicode.GetString($b).Contains($needle))
}

Write-Host "== 0. native license core =="
$nativeSrc = Join-Path $PSScriptRoot "..\native\license_core"
$nativeDll = Join-Path $nativeSrc "target\release\pbstealth_license_core.dll"
if (-not (Test-Path $nativeDll)) {
  if (Get-Command cargo -ErrorAction SilentlyContinue) {
    & cargo build --release --offline --manifest-path (Join-Path $nativeSrc "Cargo.toml")
    if ($LASTEXITCODE -ne 0) { throw "native license core build failed" }
  } else { throw "missing native license core dll (cargo not found)" }
}

Write-Host "== 1. build dev =="
& powershell -ExecutionPolicy Bypass -File .\build-old.ps1
if ($LASTEXITCODE -ne 0) { throw "build-old failed" }

$devDll = "bin\Release-old\net8.0-windows\PBStealth.dll"
Write-Host "`n== 2. sanity: dev dll =="
if (-not (Find-InBytes $devDll "GuardGate")) {
  throw "dev dll is STALE - GuardGate marker missing (stale obj? run: dotnet clean)"
}
Write-Host "  ok: GuardGate present"

Write-Host "`n== 3. obfuscate =="
& powershell -ExecutionPolicy Bypass -File .\protect.ps1
if ($LASTEXITCODE -ne 0) { throw "protect failed" }

$protDll = "bin\Release-old-protected\PBStealth.dll"
$protExe = "bin\Release-old-protected\PBStealth.exe"

Write-Host "`n== 4. sanity: protected dll =="
$devHash = Get-Sha $devDll
$protHash = Get-Sha $protDll
if ($protHash -eq "MISSING") { throw "protected dll missing - obfuscar failed silently" }
if ($devHash -eq $protHash) { throw "protected dll identical to dev dll - obfuscar did not run on the FRESH build" }
Write-Host "  ok: dev $devHash != protected $protHash"

Write-Host "`n== 5. encrypt + pack (gzip + AES-256-GCM payload) =="
$packedDll  = "bin\Release-old-protected\PBStealth.dll"
$hostDir    = Join-Path $PSScriptRoot "..\PBStealthHost"
$payload    = Join-Path $hostDir "payload.bin"
$packScript = Join-Path $PSScriptRoot "pack-pc.mjs"
& node $packScript $packedDll $payload
if ($LASTEXITCODE -ne 0) { throw "pack-pc failed" }
if (-not (Test-Path $payload)) { throw "payload.bin missing" }
$payloadBytes = [IO.File]::ReadAllBytes($payload)
if ($payloadBytes.Length -lt 36 -or [Text.Encoding]::ASCII.GetString($payloadBytes, 0, 8) -ne "PBVAULT1") {
  throw "payload.bin header invalid"
}
Write-Host "  ok: payload.bin $($payloadBytes.Length) bytes (PBVAULT1 / AES-256-GCM)"

Write-Host "`n== 6. single-file self-contained loader host =="
# One exe, no .NET install for the customer. The obfuscated PBStealth.dll is
# never shipped as plain IL: the host decrypts payload.bin in memory and loads
# the assembly with AssemblyLoadContext.
$version = (Select-String -Path "Program.cs" -Pattern 'public const string Version = "([^"]+)"' | Select-Object -First 1).Matches[0].Groups[1].Value
if (-not $version) { throw "could not read Program.Version" }
$hostOut = "bin\Release-packed"
Remove-Item -Recurse -Force $hostOut -ErrorAction SilentlyContinue
& dotnet publish $hostDir -c Release -r win-x64 --self-contained true `
  -p:PublishSingleFile=true -p:EnableCompressionInSingleFile=true `
  -p:IncludeNativeLibrariesForSelfExtract=true -p:DebugType=none -p:DebugSymbols=false `
  -p:Version=$version -p:FileVersion=$version -p:AssemblyVersion="$version.0" -p:InformationalVersion=$version `
  -o $hostOut -nologo -v q | Out-Null
if ($LASTEXITCODE -ne 0) { throw "host publish failed" }
$single = Join-Path $hostOut "PBStealthHost.exe"
if (-not (Test-Path $single)) { throw "packed host exe missing" }
if (Find-InBytes $single "BrowserLocator") { throw "packed exe exposes plain symbols" }
if (Find-InBytes $single "PBStealth.Native.license_core.dll") { throw "packed exe contains plaintext PBStealth payload" }
if (Find-InBytes $single "PBStealth.brand.png") { throw "packed exe contains plaintext PBStealth payload" }
Write-Host "  ok: packed exe obfuscated + encrypted, $([math]::Round((Get-Item $single).Length / 1MB, 1)) MB, version $version"

Write-Host "`n== 7. artifacts =="
foreach ($f in @($devDll, "bin\Release-old\net8.0-windows\PBStealth.exe", $protDll, $protExe, $single, $payload)) {
  $t = (Get-Item $f).LastWriteTime.ToString("yyyy-MM-dd HH:mm")
  Write-Host ("  {0}  {1}  sha:{2}" -f $t, $f, (Get-Sha $f))
}
Write-Host "`nPACKED SINGLE FILE (customer): $single    <- one exe, no .NET needed, encrypted payload"
Write-Host "FOLDER BUILD:                  $protExe (+ dll, deps.json, runtimeconfig.json, config.json)"
Write-Host "TEST BUILD:                    bin\Release-old\net8.0-windows\PBStealth.exe"
