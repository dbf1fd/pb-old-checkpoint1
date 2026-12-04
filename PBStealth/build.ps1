$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
dotnet build -c Release --nologo
Write-Host ""
Write-Host "exe: $PSScriptRoot\bin\Release\net8.0-windows\PBStealth.exe"
