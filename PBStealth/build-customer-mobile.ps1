$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
[xml]$project = Get-Content -LiteralPath 'PBStealth.csproj'
$version = [string]$project.Project.PropertyGroup.Version
$dist = Join-Path $PSScriptRoot 'dist'
$out = Join-Path $dist "PC-BYPASSMOBILE-$version"
# Framework-dependent console+WinForms build with ONLY mobile bypass flow (no ESP/Aim/UI).
Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $out -Force | Out-Null
dotnet publish PBStealth.csproj -c Release -r win-x64 --self-contained false `
    -p:DefineConstants=MOBILE_ONLY -p:AssemblyName=RuntimeBroker -p:OutputType=Exe `
    -p:PublishSingleFile=false -p:DebugType=None -p:DebugSymbols=false `
    -o $out --nologo
if ($LASTEXITCODE -ne 0) { throw 'Mobile-only publish failed' }

# Protect RuntimeBroker.dll with Obfuscar (string encryption + symbol/field renaming)
$obfTool = Join-Path $env:USERPROFILE '.dotnet\tools\obfuscar.console.exe'
if (Test-Path -LiteralPath $obfTool) {
    $coreRef = Get-ChildItem 'C:\Program Files\dotnet\packs\Microsoft.NETCore.App.Ref' -Directory | Sort-Object Name -Descending | Select-Object -First 1
    $desktopRef = Get-ChildItem 'C:\Program Files\dotnet\packs\Microsoft.WindowsDesktop.App.Ref' -Directory | Sort-Object Name -Descending | Select-Object -First 1
    $refs = "$($desktopRef.FullName)\ref\net8.0;$($coreRef.FullName)\ref\net8.0"
    $obfOut = Join-Path $out '_obf'
    $obfXml = Join-Path $out '_obf.xml'
    @"
<?xml version="1.0"?>
<Obfuscator>
  <Var name="InPath" value="$out" />
  <Var name="OutPath" value="$obfOut" />
  <Var name="ExtraFrameworkFolders" value="$refs" />
  <Var name="HideStrings" value="true" />
  <Var name="KeepPublicApi" value="true" />
  <Var name="RenameProperties" value="false" />
  <Var name="RenameEvents" value="false" />
  <Var name="RenameFields" value="true" />
  <Module file="`$(InPath)\RuntimeBroker.dll" />
</Obfuscator>
"@ | Set-Content -LiteralPath $obfXml -Encoding utf8
    & $obfTool $obfXml | Select-Object -Last 3
    if ($LASTEXITCODE -ne 0) { throw 'Obfuscar failed for Mobile build' }
    Move-Item -LiteralPath (Join-Path $obfOut 'RuntimeBroker.dll') -Destination (Join-Path $out 'RuntimeBroker.dll') -Force
    Remove-Item -Recurse -Force $obfOut,$obfXml -ErrorAction SilentlyContinue
    Write-Host 'obfuscar: protected RuntimeBroker.dll (HideStrings + RenameFields)'
} else {
    Write-Warning 'obfuscar.console.exe not found — DLL left unprotected'
}

Remove-Item -LiteralPath (Join-Path $out 'config.json') -Force -ErrorAction SilentlyContinue
Remove-Item -LiteralPath (Join-Path $out 'selftest.txt') -Force -ErrorAction SilentlyContinue
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'launcher.ps1') -Destination (Join-Path $out 'start.ps1') -Force
Write-Host "folder: $out"
Get-ChildItem -LiteralPath $out | ForEach-Object { "{0} {1}" -f $_.Name, $_.Length }
Get-FileHash -LiteralPath (Join-Path $out 'RuntimeBroker.dll') -Algorithm SHA256
Get-FileHash -LiteralPath (Join-Path $out 'RuntimeBroker.exe') -Algorithm SHA256
