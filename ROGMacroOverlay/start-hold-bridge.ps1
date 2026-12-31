param(
    [string]$Serial,
    [string]$AdbPath = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path -LiteralPath $AdbPath)) {
    throw "adb.exe not found: $AdbPath. Pass -AdbPath with your Android SDK adb.exe path."
}
$adb = $AdbPath
$deviceLines = & $adb devices
if ($LASTEXITCODE -ne 0) { throw "ADB could not list connected devices." }
$onlineDevices = @($deviceLines | ForEach-Object {
    if ($_ -match '^([^\s]+)\s+device\s*$') { $Matches[1] }
})
if ([string]::IsNullOrWhiteSpace($Serial)) {
    if ($onlineDevices.Count -eq 0) {
        throw "No authorized ADB device. Connect your phone/emulator and accept USB debugging, then retry."
    }
    if ($onlineDevices.Count -ne 1) {
        throw "Multiple devices connected. Run with -Serial <device>: $($onlineDevices -join ', ')"
    }
    $device = $onlineDevices[0]
} else {
    $device = $Serial
    if ($onlineDevices -notcontains $device) {
        throw "Device '$device' is not connected and authorized. Check 'adb devices' first."
    }
}

$apkLines = & $adb -s $device shell pm path com.yorur.rogmacro
if ($LASTEXITCODE -ne 0) { throw "Could not read the installed APK path on $device." }
$apkLine = [string]($apkLines | Where-Object { $_ -match '^package:.*base\.apk\s*$' } | Select-Object -First 1)
if (-not $apkLine) { $apkLine = [string]($apkLines | Select-Object -First 1) }
$apkLine = $apkLine.Trim()
if (-not $apkLine.StartsWith("package:")) {
    throw "com.yorur.rogmacro is not installed on $device"
}
$apkPath = $apkLine.Substring(8)
if ($apkPath -notmatch '^/[A-Za-z0-9_./+=-]+\.apk$') {
    throw "Unexpected installed APK path: $apkPath"
}

# Stop any previous TouchBridgeServer instance
& $adb -s $device shell "pkill -f TouchBridgeServer 2>/dev/null; true" | Out-Null
Start-Sleep -Milliseconds 300

# Launch daemon in background detached from adb shell
& $adb -s $device shell "nohup sh -c 'CLASSPATH=$apkPath /system/bin/app_process / com.yorur.rogmacro.TouchBridgeServer >/data/local/tmp/rog_bridge.log 2>&1' </dev/null >/dev/null 2>&1 &"
if ($LASTEXITCODE -ne 0) { throw "Could not launch Hold Bridge on $device." }
Start-Sleep -Milliseconds 900

Write-Host "=== BRIDGE STATUS ==="
& $adb -s $device shell "cat /data/local/tmp/rog_bridge.log"
if ($LASTEXITCODE -ne 0) { throw "Could not read Hold Bridge startup log." }
$bridgePid = & $adb -s $device shell "pgrep -f '[c]om.yorur.rogmacro.TouchBridgeServer'"
if ($LASTEXITCODE -ne 0 -or -not $bridgePid) {
    throw "Hold Bridge exited. Check the startup log above; this device may deny access to its touch input device."
}
Write-Host "Hold Bridge running on $device (PID $bridgePid). Enable Accessibility, confirm Hold Bridge is connected in the app, then select HOLD."
