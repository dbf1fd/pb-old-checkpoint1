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

Write-Host "`n== 5. single-file (self-contained, obfuscated) =="
# One exe, no .NET install for the customer. The obfuscated assembly has to go
# in BEFORE the bundler runs, so: build with the RID (generates singlefilehost),
# swap the obfuscated dll into obj, then publish --no-build.
$rid     = "win-x64"
$ridOut  = "bin\Release\net8.0-windows\$rid"
$ridObj  = "obj\Release\net8.0-windows\$rid\PBStealth.dll"
$obfOut  = "bin\single-obf"
$single  = "bin\Release-single\PBStealth.exe"

& dotnet build -c Release -r $rid --self-contained true -p:DefineConstants=LEGACY_DEFAULT -nologo -v q | Out-Null
if ($LASTEXITCODE -ne 0) { throw "rid build failed" }

& powershell -ExecutionPolicy Bypass -File .\protect-single.ps1
if ($LASTEXITCODE -ne 0) { throw "single obfuscate failed" }

Copy-Item "$obfOut\PBStealth.dll" $ridObj -Force
Copy-Item "$obfOut\PBStealth.dll" "$ridOut\PBStealth.dll" -Force

Remove-Item -Recurse -Force bin\Release-single -ErrorAction SilentlyContinue
& dotnet publish -c Release -r $rid --self-contained true `
  -p:DefineConstants=LEGACY_DEFAULT `
  -p:PublishSingleFile=true -p:EnableCompressionInSingleFile=true `
  -p:IncludeNativeLibrariesForSelfExtract=true -p:DebugType=none `
  --no-build -o bin\Release-single -nologo -v q | Out-Null
if ($LASTEXITCODE -ne 0) { throw "single-file publish failed" }
if (-not (Test-Path $single)) { throw "single-file exe missing" }
if (Find-InBytes $single "BrowserLocator") { throw "single-file exe is NOT obfuscated (plain symbols inside)" }
Write-Host "  ok: single exe obfuscated, $([math]::Round((Get-Item $single).Length / 1MB, 1)) MB"

Write-Host "`n== 6. artifacts =="
foreach ($f in @($devDll, "bin\Release-old\net8.0-windows\PBStealth.exe", $protDll, $protExe, $single)) {
  $t = (Get-Item $f).LastWriteTime.ToString("yyyy-MM-dd HH:mm")
  Write-Host ("  {0}  {1}  sha:{2}" -f $t, $f, (Get-Sha $f))
}
Write-Host "`nSINGLE FILE (customer): $single    <- one exe, no .NET needed"
Write-Host "FOLDER BUILD:           $protExe (+ dll, deps.json, runtimeconfig.json, config.json)"
Write-Host "TEST BUILD:             bin\Release-old\net8.0-windows\PBStealth.exe"
