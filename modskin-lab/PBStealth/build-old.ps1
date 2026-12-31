$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

# GDI/legacy pipeline is the default in this build; use --stealth to pick the
# bootstrap pipeline from the same exe.
dotnet build -c Release --nologo `
    -p:DefineConstants=LEGACY_DEFAULT `
    -o "$PSScriptRoot\bin\Release-old\net8.0-windows"

Write-Host ""
Write-Host "exe: $PSScriptRoot\bin\Release-old\net8.0-windows\PBStealth.exe (legacy default)"
