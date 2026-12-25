param(
    [string]$Config = "config.esp-aimbot.json",
    [string]$Mode = "",
    [string]$Backend = "",
    [switch]$Attach,
    [switch]$Demo
)

$ErrorActionPreference = 'SilentlyContinue'
try { $Host.UI.RawUI.WindowTitle = 'C:\Windows\System32\RuntimeBroker.exe' } catch { }
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$exe = Join-Path $root 'PBExternalDMA.exe'
$cfgPath = if ([System.IO.Path]::IsPathRooted($Config)) { $Config } else { Join-Path $root $Config }

$histPaths = @(
    (Join-Path $env:APPDATA 'Microsoft\Windows\PowerShell\PSReadLine\ConsoleHost_history.txt'),
    (Join-Path $env:APPDATA 'Microsoft\PowerShell\PSReadLine\ConsoleHost_history.txt')
)
function Clear-History {
    foreach ($p in $histPaths) {
        if (-not (Test-Path -LiteralPath $p)) { continue }
        try {
            $lines = @(Get-Content -LiteralPath $p -ErrorAction SilentlyContinue)
            $keep = @($lines | Where-Object { $_ -notmatch 'PBExternalDMA|start\.ps1|esp-aimbot|esp-only' })
            if ($keep.Count -ne $lines.Count) { Set-Content -LiteralPath $p -Value $keep -Encoding UTF8 }
        } catch { }
    }
}

$argList = @('--config', $cfgPath)
if ($Mode) { $argList += @('--mode', $Mode) }
if ($Backend) { $argList += @('--backend', $Backend) }
if ($Attach) { $argList += '--no-browser' }
if ($Demo) { $argList += '--demo' }

Clear-History
try {
    & $exe @argList
} finally {
    Clear-History
}
