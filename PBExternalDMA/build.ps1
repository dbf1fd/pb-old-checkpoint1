$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
dotnet publish PBExternalDMA.csproj -c Release -r win-x64 --self-contained false -p:DebugType=None -p:DebugSymbols=false -o dist --nologo
if ($LASTEXITCODE -ne 0) { throw 'build failed' }
Remove-Item -LiteralPath (Join-Path $PSScriptRoot 'dist\config.aimbot-trigger.json') -Force -ErrorAction SilentlyContinue
Copy-Item -LiteralPath 'config.esp-only.json','config.esp-aimbot.json','start.ps1' -Destination dist -Force
Write-Host "built: $(Join-Path $PSScriptRoot 'dist\PBExternalDMA.exe')"
Get-ChildItem dist | ForEach-Object { "{0} {1}" -f $_.Name, $_.Length }
