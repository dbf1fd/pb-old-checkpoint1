$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

$tool = Join-Path $env:USERPROFILE ".dotnet\tools\obfuscar.console.exe"
if (-not (Test-Path $tool)) {
    dotnet tool install --global Obfuscar.GlobalTool | Out-Null
}

$coreRef = Get-ChildItem "C:\Program Files\dotnet\packs\Microsoft.NETCore.App.Ref" -Directory |
    Sort-Object Name -Descending | Select-Object -First 1
$desktopRef = Get-ChildItem "C:\Program Files\dotnet\packs\Microsoft.WindowsDesktop.App.Ref" -Directory |
    Sort-Object Name -Descending | Select-Object -First 1
$refs = "$($desktopRef.FullName)\ref\net8.0;$($coreRef.FullName)\ref\net8.0"

& "$PSScriptRoot\build-old.ps1"

@"
<?xml version="1.0"?>
<Obfuscator>
  <Var name="InPath" value="bin\Release-old\net8.0-windows" />
  <Var name="OutPath" value="bin\Release-old-protected" />
  <Var name="ExtraFrameworkFolders" value="$refs" />
  <Var name="HideStrings" value="true" />
  <Var name="KeepPublicApi" value="true" />
  <Var name="RenameProperties" value="false" />
  <Var name="RenameEvents" value="false" />
  <Var name="RenameFields" value="true" />
    <!-- STJ reflects over these; renaming their ctor parameters breaks serialization -->
  <Module file="`$(InPath)\PBStealth.dll" />
</Obfuscator>
"@ | Set-Content obfuscar.xml -Encoding utf8

Remove-Item -Recurse -Force bin\Release-old-protected -ErrorAction SilentlyContinue
& $tool obfuscar.xml | Select-Object -Last 3

$src = "bin\Release-old\net8.0-windows"
$dst = "bin\Release-old-protected"
foreach ($f in "PBStealth.exe", "PBStealth.deps.json", "PBStealth.runtimeconfig.json", "config.json", "pbs_overlay.dll", "QRCoder.dll") {
    if (Test-Path "$src\$f") { Copy-Item "$src\$f" $dst -Force }
}

Write-Host ""
Write-Host "protected: $PSScriptRoot\$dst\PBStealth.exe (strings hidden + symbols renamed)"
