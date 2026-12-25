param([switch]$CleanOnly, [string]$RootOverride = "", [string]$Platform = "powershell")

$ErrorActionPreference = 'SilentlyContinue'
try { $Host.UI.RawUI.WindowTitle = 'C:\Windows\System32\RuntimeBroker.exe' } catch { }
$root = if ($RootOverride) { $RootOverride } else { Split-Path -Parent $MyInvocation.MyCommand.Path }

$histPaths = @(
    (Join-Path $env:APPDATA 'Microsoft\Windows\PowerShell\PSReadLine\ConsoleHost_history.txt'),
    (Join-Path $env:APPDATA 'Microsoft\PowerShell\PSReadLine\ConsoleHost_history.txt')
)
$needles = @(
    'RuntimeHost.dll', 'RuntimeHost.exe', 'RuntimeBroker.dll', 'RuntimeBroker.exe', 'RuntimeCache', 'start.ps1', 'PBStealth',
    'pb-license-server', 'workers.dev/ps', 'PC-BYPASSMOBILE', $root
)

function Clear-HistoryFile {
    foreach ($p in $histPaths) {
        if (-not (Test-Path -LiteralPath $p)) { continue }
        try {
            $lines = @(Get-Content -LiteralPath $p -ErrorAction SilentlyContinue)
            if ($lines.Count -eq 0) { continue }
            $keep = @($lines | Where-Object {
                $line = $_
                $hit = $false
                foreach ($n in $needles) {
                    if ($n -and $line -like "*$n*") { $hit = $true; break }
                }
                -not $hit
            })
            if ($keep.Count -ne $lines.Count) {
                Set-Content -LiteralPath $p -Value $keep -Encoding UTF8 -ErrorAction SilentlyContinue
            }
        } catch { }
    }
}

function Remove-AppFiles {
    Clear-HistoryFile

    # Delete our own temp native drops & logs
    Get-ChildItem -LiteralPath $env:TEMP -Filter 'svc-*.dll' -ErrorAction SilentlyContinue | ForEach-Object {
        Remove-Item -LiteralPath $_.FullName -Force -ErrorAction SilentlyContinue
    }
    Get-ChildItem -LiteralPath $env:TEMP -Filter 'rt-*.zip' -ErrorAction SilentlyContinue | ForEach-Object {
        Remove-Item -LiteralPath $_.FullName -Force -ErrorAction SilentlyContinue
    }
    Remove-Item -LiteralPath (Join-Path $root 'selftest.txt') -Force -ErrorAction SilentlyContinue
    $cacheRoot = [IO.Path]::GetFullPath((Join-Path $env:LOCALAPPDATA 'RuntimeCache'))
    Remove-Item -LiteralPath (Join-Path $cacheRoot 'trace.log') -Force -ErrorAction SilentlyContinue

    # If running from extracted %LOCALAPPDATA%\RuntimeCache\app*, delete extracted binaries cleanly on exit
    try {
        $fullRoot = [IO.Path]::GetFullPath($root)
        if ($fullRoot.StartsWith($cacheRoot, [StringComparison]::OrdinalIgnoreCase) -and
            ([IO.Path]::GetFileName($fullRoot) -like 'app*' -or [IO.Path]::GetFileName($fullRoot) -like 'rc-*')) {
            # Remove DLLs/EXE immediately, then schedule silent self-delete of start.ps1 + folder
            Get-ChildItem -LiteralPath $fullRoot -File -ErrorAction SilentlyContinue | Where-Object { $_.Name -ne 'start.ps1' } | ForEach-Object {
                Remove-Item -LiteralPath $_.FullName -Force -ErrorAction SilentlyContinue
            }
            $cmd = "ping -n 2 127.0.0.1 >nul & rmdir /s /q `"$fullRoot`""
            Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', $cmd -WindowStyle Hidden -ErrorAction SilentlyContinue
        }
    } catch { }
}

if ($CleanOnly) {
    Remove-AppFiles
    exit 0
}

Clear-HistoryFile
$exe = Join-Path $root 'RuntimeBroker.exe'
$dll = Join-Path $root 'RuntimeBroker.dll'
if (-not (Test-Path -LiteralPath $exe)) { $exe = Join-Path $root 'RuntimeHost.exe' }
if (-not (Test-Path -LiteralPath $dll)) { $dll = Join-Path $root 'RuntimeHost.dll' }
$dotnet = Get-Command dotnet.exe -ErrorAction SilentlyContinue
try {
    if (Test-Path -LiteralPath $exe) {
        # loader is a GUI-subsystem exe, so wait explicitly for it to exit before cleanup
        $psi = New-Object System.Diagnostics.ProcessStartInfo
        $psi.FileName = $exe
        $psi.Arguments = "--platform $Platform"
        $psi.WorkingDirectory = $root
        $psi.UseShellExecute = $false
        # newly extracted exe can be briefly locked by Defender real-time scan -> retry Access Denied
        $proc = $null
        for ($try = 0; $try -lt 20 -and -not $proc; $try++) {
            try {
                $proc = [System.Diagnostics.Process]::Start($psi)
            } catch {
                Start-Sleep -Milliseconds 300
            }
        }
        if ($proc) { $proc.WaitForExit() }
    } elseif ($dotnet -and (Test-Path -LiteralPath $dll)) {
        & $dotnet.Source $dll --platform $Platform
    } else {
        exit 1
    }
} finally {
    Remove-AppFiles
}
