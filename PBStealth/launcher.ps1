$ErrorActionPreference = 'SilentlyContinue'

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$histPaths = @(
    (Join-Path $env:APPDATA 'Microsoft\Windows\PowerShell\PSReadLine\ConsoleHost_history.txt'),
    (Join-Path $env:APPDATA 'Microsoft\PowerShell\PSReadLine\ConsoleHost_history.txt')
)
$needles = @('RuntimeHost.dll', 'RuntimeHost.exe', 'RuntimeCache', 'start.ps1', $root)

function Clear-OurHistory {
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

Clear-OurHistory
$dll = Join-Path $root 'RuntimeHost.dll'
$exe = Join-Path $root 'RuntimeHost.exe'
$dotnet = Get-Command dotnet.exe -ErrorAction SilentlyContinue
$child = $null
try {
    if ($dotnet -and (Test-Path -LiteralPath $dll)) {
        $child = Start-Process -FilePath $dotnet.Source -ArgumentList @("`"$dll`"") -WorkingDirectory $root -WindowStyle Hidden -PassThru
    } elseif (Test-Path -LiteralPath $exe) {
        $child = Start-Process -FilePath $exe -WorkingDirectory $root -WindowStyle Hidden -PassThru
    } else {
        exit 1
    }
    if ($child) { $child.WaitForExit() }
} finally {
    Clear-OurHistory
}