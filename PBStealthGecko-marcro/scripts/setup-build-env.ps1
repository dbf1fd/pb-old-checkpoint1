<#
  One-shot build environment for PBStealthGecko-marcro (Windows, no admin needed).

  Installs into  %LOCALAPPDATA%\pbdev  :
    jdk21\            Eclipse Temurin JDK 21.0.13+2 (x64)
    gradle-9.7.1\     Gradle 9.7.1
    Android\Sdk\      command line tools 17093898 + platform-tools
                      platforms;android-37.2 (compileSdk 37 + minorApiLevel 2)
                      build-tools;37.0.0

  then writes local.properties (sdk.dir) into the module root.
  Everything is skipped if already present, so re-running is safe.

  Usage:
    powershell -ExecutionPolicy Bypass -File PBStealthGecko-marcro\scripts\setup-build-env.ps1
    powershell -ExecutionPolicy Bypass -File ... -DryRun        # print plan only
#>
[CmdletBinding()]
param(
    [switch]$DryRun
)

$ErrorActionPreference = 'Continue'   # java/sdkmanager/gradle print banners on stderr; 'Stop' turns those into fatal errors in PS 5.1
$ProgressPreference    = 'SilentlyContinue'

$Root      = Join-Path $env:LOCALAPPDATA 'pbdev'
$JdkDir    = Join-Path $Root 'jdk21'
$GradleDir = Join-Path $Root 'gradle-9.7.1'
$SdkDir    = Join-Path $Root 'Android\Sdk'
$DlDir     = Join-Path $Root 'dl'
$TmpDir    = Join-Path $Root 'tmp'

$Urls = [ordered]@{
    jdk      = 'https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse'
    gradle   = 'https://services.gradle.org/distributions/gradle-9.7.1-bin.zip'
    cmdline  = 'https://dl.google.com/android/repository/commandlinetools-win-17093898_latest.zip'
    platforms= 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip'
}
$Packages = @('platform-tools', 'platforms;android-37.2', 'build-tools;37.0.0')

function Say($m)  { Write-Host "[env] $m" -ForegroundColor Cyan }
function Have($p) { return (Test-Path $p) }

New-Item -ItemType Directory -Force -Path $Root, $DlDir, $TmpDir | Out-Null

if ($DryRun) {
    Say 'plan (DryRun):'
    foreach ($k in $Urls.Keys) { Say ("  {0,-10} -> {1}" -f $k, $Urls[$k]) }
    foreach ($pkg in $Packages) { Say ("  sdkmanager package: " + $pkg) }
    Say ("  target root: " + $Root)
    return
}

foreach ($d in @($JdkDir, $GradleDir, $SdkDir)) { New-Item -ItemType Directory -Force -Path $d | Out-Null }

function Get-Zip($key, $destZip) {
    if (Have $destZip) { Say ("cached  " + (Split-Path $destZip -Leaf)); return }
    Say ("fetch   " + $key + "  (" + $Urls[$key] + ")")
    Invoke-WebRequest -Uri $Urls[$key] -OutFile $destZip -UseBasicParsing
    $size = [math]::Round((Get-Item $destZip).Length / 1MB, 1)
    Say ("        saved " + $size + " MB")
}

# --- 1. JDK -------------------------------------------------------------------
$javaExe = Join-Path $JdkDir 'bin\java.exe'
if (Have $javaExe) {
    Say 'jdk21 already installed'
} else {
    $zip = Join-Path $DlDir 'jdk21.zip'
    Get-Zip jdk $zip
    if (-not (Test-Path $zip)) { throw ('download failed: ' + $Urls['jdk']) }
    $un = Join-Path $TmpDir 'jdk'
    if (Have $un) { Remove-Item $un -Recurse -Force }
    Expand-Archive -Path $zip -DestinationPath $un -Force
    $inner = Get-ChildItem $un -Directory | Where-Object { Test-Path (Join-Path $_.FullName 'bin\java.exe') } | Select-Object -First 1
    if (-not $inner) { throw 'jdk archive layout unexpected: bin\java.exe not found' }
    Copy-Item (Join-Path $inner.FullName '*') $JdkDir -Recurse -Force
    $ver = ''
    try { $ver = ((cmd /c "`"$javaExe`" -version 2>&1") | Select-Object -First 1) } catch { }
    Say ('jdk21 ok  ' + $ver)
}

# --- 2. Gradle ----------------------------------------------------------------
$gradleBat = Join-Path $GradleDir 'bin\gradle.bat'
if (Have $gradleBat) {
    Say 'gradle 9.7.1 already installed'
} else {
    $zip = Join-Path $DlDir 'gradle.zip'
    Get-Zip gradle $zip
    Expand-Archive -Path $zip -DestinationPath $TmpDir -Force
    $inner = Join-Path $TmpDir 'gradle-9.7.1'
    if (-not (Have (Join-Path $inner 'bin\gradle.bat'))) { throw 'gradle archive layout unexpected' }
    if (Have $GradleDir) { Remove-Item $GradleDir -Recurse -Force }
    Move-Item $inner $GradleDir
    Say 'gradle 9.7.1 ok'
}

# --- 3. Android SDK command line tools ---------------------------------------
$smBat = Join-Path $SdkDir 'cmdline-tools\latest\bin\sdkmanager.bat'
if (Have $smBat) {
    Say 'cmdline-tools already installed'
} else {
    $zip = Join-Path $DlDir 'cmdline-tools.zip'
    Get-Zip cmdline $zip
    $un = Join-Path $TmpDir 'cmdline'
    if (Have $un) { Remove-Item $un -Recurse -Force }
    Expand-Archive -Path $zip -DestinationPath $un -Force
    # the zip contains a top folder named "cmdline-tools"; Google requires .../cmdline-tools/latest
    $src = Join-Path $un 'cmdline-tools'
    if (-not (Have $src)) { $src = (Get-ChildItem $un -Directory | Select-Object -First 1).FullName }
    $dst = Join-Path $SdkDir 'cmdline-tools\latest'
    New-Item -ItemType Directory -Force -Path (Split-Path $dst -Parent) | Out-Null
    if (Have $dst) { Remove-Item $dst -Recurse -Force }
    Move-Item $src $dst
    if (-not (Test-Path $smBat)) { throw ('sdkmanager missing after extract: ' + $smBat) }
    Say 'cmdline-tools ok'
}

# --- 4. platform-tools --------------------------------------------------------
$ptDir = Join-Path $SdkDir 'platform-tools'
if (-not (Have (Join-Path $ptDir 'adb.exe'))) {
    $zip = Join-Path $DlDir 'platform-tools.zip'
    Get-Zip platforms $zip
    Expand-Archive -Path $zip -DestinationPath $SdkDir -Force
    Say 'platform-tools ok'
} else {
    Say 'platform-tools already installed'
}

# --- 5. SDK packages ----------------------------------------------------------
$env:JAVA_HOME = $JdkDir
$env:Path = "$JdkDir\bin;$env:Path"
$env:ANDROID_HOME = $SdkDir
$env:ANDROID_SDK_ROOT = $SdkDir

$installed = @()
try {
    $list = & $smBat --list 2>&1 | Out-String
    foreach ($pkg in $Packages) {
        if ($list -match [regex]::Escape($pkg) -and $list -match "(?m)^\s*$([regex]::Escape($pkg))\s.*Installed") { $installed += $pkg }
    }
} catch { Say 'sdkmanager --list failed, will attempt install anyway' }

$todo = $Packages | Where-Object { $installed -notcontains $_ }
if ($todo.Count -gt 0) {
    Say ('sdkmanager install: ' + ($todo -join ', '))
    # accept licences non-interactively (repeat "y" answers the per-package prompts)
    $answer = ('y' + [Environment]::NewLine) * 60
    $answer | & $smBat --licenses 2>&1 | Out-Null
    foreach ($pkg in $todo) {
        # the semicolon inside "platforms;android-37.2" is split by cmd unless the whole
        # argument is quoted, and PowerShell does not quote it for a .bat - so go via cmd /c.
        cmd /c "`"$smBat`" --install `"$pkg`" 2>&1" | Select-Object -Last 4
        if ($LASTEXITCODE -ne 0) { Write-Host ("  retry via android sdk install for " + $pkg); cmd /c "`"$PSScriptRoot\..\..\..\..\..\..\android`" 2>nul" | Out-Null }
    }
    if ($LASTEXITCODE -ne 0) {
        Say 'retrying package-by-package'
        foreach ($pkg in $todo) { & $smBat --install "`"$pkg`"" 2>&1 | Select-Object -Last 3 }
    }
} else {
    Say 'all sdk packages already installed'
}

# --- 6. local.properties ------------------------------------------------------
$modRoot = Split-Path (Split-Path $PSCommandPath -Parent) -Parent
$lp = Join-Path $modRoot 'local.properties'
$sdkForProps = $SdkDir.Replace('\', '\\')
@(
    "sdk.dir=$sdkForProps"
    "# keystore for release signing (create one, then uncomment):"
    "# keystore.file=C:\\\\keys\\\\pbmarcro.jks"
    "# keystore.alias=pbstealth"
    "# keystore.password=..."
    "# keystore.keyPassword=..."
) | Set-Content -Path $lp -Encoding ASCII
Say ("wrote " + $lp)

# --- 7. summary ---------------------------------------------------------------
Write-Host ''
Say 'environment ready. build with:'
Write-Host ('  $env:JAVA_HOME="' + $JdkDir + '"')
Write-Host ('  $env:ANDROID_HOME="' + $SdkDir + '"')
Write-Host ('  & "' + $gradleBat + '" -p "' + $modRoot + '" assembleRelease')
Write-Host ''
Write-Host '  first run needs: node PBStealthGecko-marcro\scripts\sync-ext-assets.mjs'
Write-Host '  check the logcat line "port connected" after install (README -> Must verify)'