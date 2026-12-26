$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
dotnet build plugins\Example\Example.csproj -c Release --nologo
Write-Host "plugin: $PSScriptRoot\plugins\ExamplePlugin.dll"
