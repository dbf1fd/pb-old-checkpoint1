$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
[xml]$project = Get-Content -LiteralPath 'PBStealth.csproj'
$version = [string]$project.Project.PropertyGroup.Version
$dist = Join-Path $PSScriptRoot 'dist'
$out = Join-Path $dist "RuntimeApp-$version"
# Framework-dependent console+WinForms build: customer must install .NET 8 Desktop Runtime (x64).
Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $out -Force | Out-Null
dotnet publish PBStealth.csproj -c Release -r win-x64 --self-contained false `
    -p:DefineConstants=LEGACY_DEFAULT -p:AssemblyName=RuntimeBroker -p:OutputType=Exe `
    -p:PublishSingleFile=false -p:DebugType=None -p:DebugSymbols=false `
    -o $out --nologo
if ($LASTEXITCODE -ne 0) { throw 'Customer publish failed' }
Remove-Item -LiteralPath (Join-Path $out 'config.json') -Force -ErrorAction SilentlyContinue
Remove-Item -LiteralPath (Join-Path $out 'selftest.txt') -Force -ErrorAction SilentlyContinue
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'launcher.ps1') -Destination (Join-Path $out 'start.ps1') -Force
Write-Host "folder: $out"
Get-ChildItem -LiteralPath $out | ForEach-Object { "{0} {1}" -f $_.Name, $_.Length }
Get-FileHash -LiteralPath (Join-Path $out 'RuntimeBroker.dll') -Algorithm SHA256
Get-FileHash -LiteralPath (Join-Path $out 'RuntimeBroker.exe') -Algorithm SHA256