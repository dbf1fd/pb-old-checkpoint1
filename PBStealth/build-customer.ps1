$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
[xml]$project = Get-Content -LiteralPath 'PBStealth.csproj'
$version = [string]$project.Project.PropertyGroup.Version
$stage = Join-Path $PSScriptRoot 'obj/customer-publish'
# Customer startup uses the activation gate and payload pipeline in LegacyMain.
dotnet publish PBStealth.csproj -c Release -r win-x64 --self-contained true `
    -p:DefineConstants=LEGACY_DEFAULT -p:PublishSingleFile=true `
    -p:EnableCompressionInSingleFile=true `
    -p:IncludeNativeLibrariesForSelfExtract=true -p:DebugType=None -p:DebugSymbols=false `
    -o $stage --nologo
if ($LASTEXITCODE -ne 0) { throw 'Customer publish failed' }
$dist = Join-Path $PSScriptRoot 'dist'
New-Item -ItemType Directory -Path $dist -Force | Out-Null
$exe = Join-Path $dist "PBStealth-$version.exe"
Copy-Item -LiteralPath (Join-Path $stage 'PBStealth.exe') -Destination $exe -Force
Get-FileHash -LiteralPath $exe -Algorithm SHA256
