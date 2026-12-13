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

Write-Host "`n== 5. artifacts =="
foreach ($f in @($devDll, "bin\Release-old\net8.0-windows\PBStealth.exe", $protDll, $protExe)) {
  $t = (Get-Item $f).LastWriteTime.ToString("yyyy-MM-dd HH:mm")
  Write-Host ("  {0}  {1}  sha:{2}" -f $t, $f, (Get-Sha $f))
}
Write-Host "`nCUSTOMER BUILD: $protExe (+ dll, deps.json, runtimeconfig.json, config.json)"
Write-Host "TEST BUILD:     bin\Release-old\net8.0-windows\PBStealth.exe"
