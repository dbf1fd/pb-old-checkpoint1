<#
  Repeatable release build for PBStealthGecko-marcro.

    powershell -ExecutionPolicy Bypass -File PBStealthGecko-marcro\scripts\build.ps1
    ... -Emu      -> also x86_64 for emulator testing (-PuniversalTest)
    ... -SkipKeystore

  Steps: ensure env (pbdev) -> generate a dev keystore if none configured ->
         sync bridge assets -> gradle assembleRelease -> apksigner verify + SHA-256.
  Nothing here uploads or publishes anything.
#>
[CmdletBinding()]
param(
    [switch]$Emu,
    [switch]$SkipKeystore
)
$ErrorActionPreference = 'Continue'   # gradle/keytool report progress on stderr; 'Stop' would abort the script

$mod   = Split-Path (Split-Path $PSCommandPath -Parent) -Parent
$root  = Split-Path (Split-Path $mod -Parent) -Parent      # workspace root
$dev   = Join-Path $env:LOCALAPPDATA 'pbdev'
$java  = Join-Path $dev 'jdk21'
$gradle= Join-Path $dev 'gradle-9.7.1\bin\gradle.bat'
$sdk   = Join-Path $dev 'Android\Sdk'

if (-not (Test-Path $java)) { Write-Host "missing $java - run scripts\setup-build-env.ps1 first" -ForegroundColor Red; exit 2 }
if (-not (Test-Path $gradle)) { Write-Host "missing $gradle - run scripts\setup-build-env.ps1 first" -ForegroundColor Red; exit 2 }
if (-not (Test-Path (Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'))) {
    Write-Host "missing sdkmanager - run scripts\setup-build-env.ps1 first" -ForegroundColor Red; exit 2
}

$env:JAVA_HOME = $java
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$env:Path = "$java\bin;$env:Path"

# --- keystore (dev only; production must reuse the original signing key) --------
$ksDir  = Join-Path $dev 'keys'
$ksPath = Join-Path $ksDir 'pbmarcro-dev.jks'
if (-not $SkipKeystore) {
    New-Item -ItemType Directory -Force -Path $ksDir | Out-Null
    if (-not (Test-Path $ksPath)) {
        Write-Host "[build] creating dev keystore $ksPath"
        & "$java\bin\keytool.exe" -genkeypair -v -keystore $ksPath -storepass pbmarcro-dev `
            -keypass pbmarcro-dev -alias pbstealth -keyalg RSA -keysize 2048 -validity 10000 `
            -dname "CN=PB Assist Dev, OU=dev, O=dev, L=dev, S=dev, C=TH" 2>&1 | Select-Object -Last 2
    }
}

$lp = Join-Path $mod 'local.properties'
# NOTE: a filtered pipeline can collapse to a scalar string, and "+=" on a string concatenates
# instead of appending a line - that silently produced a single-line local.properties before.
$props = [System.Collections.Generic.List[string]]::new()
if (Test-Path $lp) {
    foreach ($l in @(Get-Content $lp)) {
        if ($l -match '^\s*(#|sdk\.dir=|keystore\.)') { continue }
        if ($l.Trim().Length -gt 0) { $props.Add($l.Trim()) }
    }
}
$props.Add("sdk.dir=" + $sdk.Replace('\','\\'))
if (-not $SkipKeystore -and (Test-Path $ksPath)) {
    $props.Add("keystore.file=" + $ksPath.Replace('\','\\'))
    $props.Add("keystore.password=pbmarcro-dev")
    $props.Add("keystore.alias=pbstealth")
    $props.Add("keystore.keyPassword=pbmarcro-dev")
}
[System.IO.File]::WriteAllText($lp, (($props -join "`r`n") + "`r`n"), [System.Text.Encoding]::ASCII)
$verify = @(Get-Content $lp)
if ($verify.Count -lt 2 -or $verify[0] -notmatch '^sdk\.dir=') {
    Write-Host "[build] WARNING: local.properties malformed ($($verify.Count) line(s))" -ForegroundColor Yellow
} else {
    Write-Host "[build] local.properties ok ($($verify.Count) lines)"
}
Write-Host "[build] local.properties updated"

# --- bridge assets ------------------------------------------------------------
$sync = Join-Path $mod 'scripts\sync-ext-assets.mjs'
Write-Host "[build] staging extension assets"
$nodeCmd = (Get-Command node -ErrorAction SilentlyContinue)
if (-not $nodeCmd) {
    foreach ($cand in @(
        (Join-Path $env:LOCALAPPDATA 'Zed\node\node-v24.11.0-win-x64\node.exe'),
        'C:\Program Files\nodejs\node.exe')) {
        if (Test-Path $cand) { $nodeCmd = [pscustomobject]@{ Source = $cand }; break }
    }
}
if ($nodeCmd) { & $nodeCmd.Source $sync | ForEach-Object { Write-Host "   $_" } }
else { Write-Host "   node not found - assets must already be staged (see README)" -ForegroundColor Yellow }

# --- build --------------------------------------------------------------------
$task = 'assembleRelease'
$argList = @("-p", $mod, $task, '--console=plain')
if ($Emu) { $argList += '-PuniversalTest' }
Write-Host "[build] gradle $($argList -join ' ')"
& $gradle @argList
if ($LASTEXITCODE -ne 0) { Write-Host "[build] GRADLE FAILED ($LASTEXITCODE)" -ForegroundColor Red; exit $LASTEXITCODE }

# --- verify -------------------------------------------------------------------
$outDir = Join-Path $mod 'app\build\outputs\apk\release'
$apks = Get-ChildItem $outDir -Filter '*.apk' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending
if (-not $apks) { Write-Host "[build] no apk produced" -ForegroundColor Red; exit 3 }
$apk = $apks[0].FullName
$bt = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory | Sort-Object Name -Descending | Select-Object -First 1
$signer = Join-Path $bt.FullName 'apksigner.bat'
Write-Host ("[build] apk   " + $apk + "  " + [math]::Round((Get-Item $apk).Length/1MB,1) + " MB")
if (Test-Path $signer) {
    & $signer verify --print-certs $apk 2>&1 | Select-Object -First 8 | ForEach-Object { Write-Host ("   " + $_) }
}
Write-Host ("[build] sha256 " + (Get-FileHash $apk -Algorithm SHA256).Hash)
Write-Host "[build] OK  (nothing uploaded)"