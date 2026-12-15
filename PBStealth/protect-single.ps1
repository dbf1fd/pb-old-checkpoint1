# protect-single.ps1 - obfuscate the win-x64 build that feeds the single-file exe.
# Called by release.ps1 after the RID build; output goes to bin\single-obf.
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
[Environment]::CurrentDirectory = (Get-Location).Path

$tool = Join-Path $env:USERPROFILE ".dotnet\tools\obfuscar.console.exe"
if (-not (Test-Path $tool)) { dotnet tool install --global Obfuscar.GlobalTool | Out-Null }

$coreRef = Get-ChildItem "C:\Program Files\dotnet\packs\Microsoft.NETCore.App.Ref" -Directory |
    Sort-Object Name -Descending | Select-Object -First 1
$desktopRef = Get-ChildItem "C:\Program Files\dotnet\packs\Microsoft.WindowsDesktop.App.Ref" -Directory |
    Sort-Object Name -Descending | Select-Object -First 1
$refs = "$($desktopRef.FullName)\ref\net8.0;$($coreRef.FullName)\ref\net8.0"

@"
<?xml version="1.0"?>
<Obfuscator>
  <Var name="InPath" value="bin\Release\net8.0-windows\win-x64" />
  <Var name="OutPath" value="bin\single-obf" />
  <Var name="ExtraFrameworkFolders" value="$refs" />
  <Var name="HideStrings" value="true" />
  <Var name="KeepPublicApi" value="true" />
  <Var name="RenameProperties" value="false" />
  <Var name="RenameEvents" value="false" />
  <Var name="RenameFields" value="true" />
    <!-- STJ reflects over these; renaming their ctor parameters breaks serialization -->
  <Module file="`$(InPath)\PBStealth.dll" />
</Obfuscator>
"@ | Set-Content obfuscar.single.xml -Encoding utf8

Remove-Item -Recurse -Force bin\single-obf -ErrorAction SilentlyContinue
& $tool obfuscar.single.xml | Select-Object -Last 2
if (-not (Test-Path "bin\single-obf\PBStealth.dll")) { throw "single obfuscation produced no dll" }
