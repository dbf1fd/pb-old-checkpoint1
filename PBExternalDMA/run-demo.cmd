@echo off
cd /d "%~dp0"
if not exist dist\PBExternalDMA.exe (
  powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1
  if errorlevel 1 pause & exit /b 1
)
dist\PBExternalDMA.exe --config config.esp-only.json --demo
pause
