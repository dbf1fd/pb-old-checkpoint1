$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

dotnet build -c Release --nologo

$out = "$PSScriptRoot\bin\Release\net8.0-windows"
$dll = "$PSScriptRoot\..\native\build\Release\pbs_overlay.dll"
if (Test-Path $dll) {
    Copy-Item $dll $out -Force
    Write-Host "overlay dll: copied pbs_overlay.dll"
} else {
    Write-Host "overlay dll: not built (native/build.ps1) - overlay will fall back to --legacy"
}

Write-Host ""
Write-Host "exe: $out\PBStealth.exe"
