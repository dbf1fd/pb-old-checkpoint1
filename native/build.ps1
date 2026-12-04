$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

$vswhere = "${env:ProgramFiles(x86)}\Microsoft Visual Studio\Installer\vswhere.exe"
$vsPath = & $vswhere -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath
if (-not $vsPath) { throw "MSVC build tools not found" }

$cmake = Join-Path $vsPath "Common7\IDE\CommonExtensions\Microsoft\CMake\CMake\bin\cmake.exe"
if (-not (Test-Path $cmake)) { throw "cmake not found next to MSVC" }

if (-not (Test-Path "third_party\imgui\imgui.cpp")) {
    git clone --depth 1 --branch docking https://github.com/ocornut/imgui.git third_party/imgui
}

& $cmake -S . -B build -G "Visual Studio 17 2022" -A x64
& $cmake --build build --config Release --parallel

Write-Host ""
Write-Host "exe: $PSScriptRoot\build\Release\shootingpoint_runtime.exe"
