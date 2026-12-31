$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$exe = Join-Path $PSScriptRoot "bin\Release\net8.0-windows\PBStealth.exe"
if (!(Test-Path $exe)) { dotnet build -c Release --nologo }
& $exe @args
