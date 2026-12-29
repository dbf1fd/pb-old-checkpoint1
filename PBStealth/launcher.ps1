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
$traceNeedles = $needles + @('powershell.exe', 'powershell_ise.exe', 'pwsh.exe')

function Test-TraceHit([string]$text) {
    if (-not $text) { return $false }
    foreach ($n in $traceNeedles) {
        if ($n -and $text -like "*$n*") { return $true }
    }
    return $false
}

function ConvertFrom-Rot13([string]$s) {
    $chars = $s.ToCharArray()
    for ($i = 0; $i -lt $chars.Length; $i++) {
        $c = $chars[$i]
        if ($c -ge 'a' -and $c -le 'z') { $chars[$i] = [char](97 + ((([int]$c - 97) + 13) % 26)) }
        elseif ($c -ge 'A' -and $c -le 'Z') { $chars[$i] = [char](65 + ((([int]$c - 65) + 13) % 26)) }
    }
    return -join $chars
}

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

function Clear-RegistryMatches([string]$key, [switch]$Rot13) {
    try {
        if (-not (Test-Path -LiteralPath $key)) { return }
        $item = Get-Item -LiteralPath $key -ErrorAction Stop
        foreach ($v in @($item.GetValueNames())) {
            if (-not $v -or $v -like 'MRUList*') { continue }
            $name = if ($Rot13) { ConvertFrom-Rot13 $v } else { $v }
            $hit = Test-TraceHit $name
            if (-not $hit -and -not $Rot13) {
                try { $hit = Test-TraceHit ([string]$item.GetValue($v)) } catch { }
            }
            if ($hit) {
                Remove-ItemProperty -LiteralPath $key -Name $v -Force -ErrorAction SilentlyContinue
            }
        }
    } catch { }
}

function Clear-UserTraces {
    # UserAssist: ROT13-encoded value names of Explorer-launched programs
    $ua = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Explorer\UserAssist'
    foreach ($g in @('{F4E57C4B-2036-45F0-A9AB-443BCFE33D9F}', '{CEBFF5CD-ACE2-4F4F-9178-9926F41749EA}')) {
        Clear-RegistryMatches ($ua + '\' + $g + '\Count') -Rot13
    }
    # MUICache friendly names + RunMRU (commands typed into Win+R)
    Clear-RegistryMatches 'HKCU:\Software\Classes\Local Settings\Software\Microsoft\Windows\Shell\MuiCache'
    Clear-RegistryMatches 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Explorer\RunMRU'
    # Recent shortcuts
    $recent = Join-Path $env:APPDATA 'Microsoft\Windows\Recent'
    Get-ChildItem -LiteralPath $recent -File -ErrorAction SilentlyContinue | Where-Object { Test-TraceHit $_.Name } | ForEach-Object {
        Remove-Item -LiteralPath $_.FullName -Force -ErrorAction SilentlyContinue
    }
}

function Clear-AdminTraces {
    # Machine-level traces need elevation. Only runs when the launcher is already admin (never prompts).
    $isAdmin = $false
    try {
        $id = [Security.Principal.WindowsIdentity]::GetCurrent()
        $isAdmin = (New-Object Security.Principal.WindowsPrincipal($id)).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
    } catch { }
    if (-not $isAdmin) { return }
    try {
        $bam = 'HKLM:\SYSTEM\CurrentControlSet\Services\bam\State\UserSettings'
        if (Test-Path -LiteralPath $bam) {
            Get-ChildItem -LiteralPath $bam -ErrorAction SilentlyContinue | ForEach-Object {
                Clear-RegistryMatches ($bam + '\' + $_.PSChildName)
            }
        }
    } catch { }
}

function Remove-AppFiles {
    # Trace cleanup only. Never delete .exe/.dll/.pf: ntfs USN journal records the
    # delete timestamp, which endpoint checkers flag even for old files.
    Clear-HistoryFile
    Clear-UserTraces
    Clear-AdminTraces
}

if ($CleanOnly) {
    Remove-AppFiles
    exit 0
}

Clear-HistoryFile
$exe = Join-Path $root 'RuntimeCore.exe'
$dll = Join-Path $root 'RuntimeCore.dll'
if (-not (Test-Path -LiteralPath $exe)) { $exe = Join-Path $root 'RuntimeBroker.exe' }
if (-not (Test-Path -LiteralPath $dll)) { $dll = Join-Path $root 'RuntimeBroker.dll' }
if (-not (Test-Path -LiteralPath $exe)) { $exe = Join-Path $root 'RuntimeHost.exe' }
if (-not (Test-Path -LiteralPath $dll)) { $dll = Join-Path $root 'RuntimeHost.dll' }
$dotnetPath = $null
try {
    $dc = Get-Command dotnet.exe -ErrorAction SilentlyContinue
    if ($dc) { $dotnetPath = $dc.Source }
    if (-not $dotnetPath) {
        foreach ($cand in @((Join-Path $env:ProgramFiles 'dotnet\dotnet.exe'), (Join-Path ${env:ProgramFiles(x86)} 'dotnet\dotnet.exe'))) {
            if ($cand -and (Test-Path -LiteralPath $cand)) { $dotnetPath = $cand; break }
        }
    }
} catch { }
try {
    $psi = $null
    # Prefer the Microsoft-signed dotnet host: every window is then owned by a
    # Valid-signed process, so WDA/capture-exclusion overlay checks skip it.
    if ($dotnetPath -and (Test-Path -LiteralPath $dll)) {
        $psi = New-Object System.Diagnostics.ProcessStartInfo
        $psi.FileName = $dotnetPath
        $psi.Arguments = '"' + $dll + '" --platform ' + $Platform
        $psi.WorkingDirectory = $root
        $psi.UseShellExecute = $false
        $psi.CreateNoWindow = $true
    } elseif (Test-Path -LiteralPath $exe) {
        # loader is a GUI-subsystem exe, so wait explicitly for it to exit before cleanup
        $psi = New-Object System.Diagnostics.ProcessStartInfo
        $psi.FileName = $exe
        $psi.Arguments = "--platform $Platform"
        $psi.WorkingDirectory = $root
        $psi.UseShellExecute = $false
    }
    if ($psi) {
        # newly extracted exe can be briefly locked by Defender real-time scan -> retry Access Denied
        $proc = $null
        for ($try = 0; $try -lt 20 -and -not $proc; $try++) {
            try {
                $proc = [System.Diagnostics.Process]::Start($psi)
            } catch {
                Start-Sleep -Milliseconds 300
            }
        }
        if ($proc) {
            $proc.WaitForExit()
        } else {
            # Console is hidden and the loader never started: say why instead of exiting silently
            try {
                Add-Type -AssemblyName System.Windows.Forms
                $msg = @"
PBStealth: เริ่มโปรแกรมไม่สำเร็จ

Windows Security (Defender) อาจบล็อกไฟล์โปรแกรม (RuntimeBroker.exe)

วิธีแก้:
1) เปิด Windows Security > Virus & threat protection > Protection history
2) เลือกรายการล่าสุด > Actions > Allow on device
3) รันคำสั่งเดิมอีกครั้ง

กด Yes เพื่อเปิด Windows Security ตอนนี้ / No เพื่อออก
"@
                $r = [System.Windows.Forms.MessageBox]::Show($msg, 'PBStealth', [System.Windows.Forms.MessageBoxButtons]::YesNo, [System.Windows.Forms.MessageBoxIcon]::Error)
                if ($r -eq [System.Windows.Forms.DialogResult]::Yes) { Start-Process 'windowsdefender://threatprotection' -ErrorAction SilentlyContinue }
            } catch { }
        }
    } else {
        exit 1
    }
} finally {
    Remove-AppFiles
}
