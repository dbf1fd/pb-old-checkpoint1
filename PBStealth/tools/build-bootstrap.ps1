param(
    [string]$Version = "",
    [string]$LoaderDir = "",
    [string[]]$Platforms = @("powershell", "pc-bypassmobile"),
    [string]$OutDir = ""
)
# Builds the /ps and /ps/mobile bootstrap scripts:
#   bootstrap.ps1 (template) + base64(zip of LoaderDir files + launcher.ps1 as start.ps1)
# Usage:
#   powershell -File PBStealth\tools\build-bootstrap.ps1 -Version 0.8.87 -LoaderDir PBStealth\dist\Loader-0.8.86
$ErrorActionPreference = "Stop"
$pbRoot = Split-Path -Parent $PSScriptRoot
if (-not $OutDir) { $OutDir = Join-Path $pbRoot "dist" }
if (-not $Version) {
    [xml]$proj = Get-Content -LiteralPath (Join-Path $pbRoot "PBStealth.csproj")
    $Version = ([string]($proj.Project.PropertyGroup | Select-Object -First 1).Version).Trim()
}
if (-not $LoaderDir) { $LoaderDir = Join-Path $OutDir "Loader-$Version" }
$LoaderDir = (Resolve-Path -LiteralPath $LoaderDir).Path
$templatePath = Join-Path $pbRoot "bootstrap.ps1"
$launcherPath = Join-Path $pbRoot "launcher.ps1"
if (-not (Test-Path -LiteralPath $templatePath)) { throw "missing template: $templatePath" }
if (-not (Test-Path -LiteralPath $launcherPath)) { throw "missing launcher: $launcherPath" }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$outNames = @{
    "powershell"      = "pbstealth-powershell-$Version.ps1"
    "pc-bypassmobile" = "PC-BYPASSMOBILE-powershell-$Version.ps1"
}
foreach ($p in $Platforms) { if (-not $outNames.ContainsKey($p)) { throw "unknown platform: $p (use powershell or pc-bypassmobile)" } }

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

# ---- pack loader files + current launcher.ps1 (as start.ps1) into one zip, in memory only ----
$loaderFiles = @(Get-ChildItem -LiteralPath $LoaderDir -File | Where-Object { $_.Name -ne "start.ps1" } | Sort-Object Name)
if ($loaderFiles.Count -eq 0) { throw "no loader files in $LoaderDir" }
if (-not ($loaderFiles | Where-Object { $_.Name -eq "RuntimeBroker.exe" })) { throw "RuntimeBroker.exe not found in $LoaderDir" }

$ms = New-Object System.IO.MemoryStream
$zip = $null
try {
    $zip = New-Object System.IO.Compression.ZipArchive($ms, [System.IO.Compression.ZipArchiveMode]::Create, $true)
    foreach ($f in $loaderFiles) {
        [void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $f.FullName, $f.Name, [System.IO.Compression.CompressionLevel]::Optimal)
    }
    $startBytes = [IO.File]::ReadAllBytes($launcherPath)
    $entry = $zip.CreateEntry("start.ps1", [System.IO.Compression.CompressionLevel]::Optimal)
    $entry.LastWriteTime = (Get-Item -LiteralPath $launcherPath).LastWriteTime
    $es = $entry.Open()
    try { $es.Write($startBytes, 0, $startBytes.Length) } finally { $es.Dispose() }
    $zip.Dispose(); $zip = $null
    $zipBytes = $ms.ToArray()
} finally {
    if ($zip) { $zip.Dispose() }
    $ms.Dispose()
}

$b64 = [Convert]::ToBase64String($zipBytes)
$sb = New-Object System.Text.StringBuilder
for ($i = 0; $i -lt $b64.Length; $i += 4000) {
    [void]$sb.Append($b64.Substring($i, [Math]::Min(4000, $b64.Length - $i))).Append("`r`n")
}
$b64Wrapped = $sb.ToString().TrimEnd()

# ---- emit one ps1 per platform ----
$template = [IO.File]::ReadAllText($templatePath, [Text.Encoding]::UTF8)
if ($template.IndexOf("@@PAYLOAD_B64@@") -lt 0) { throw "template is missing @@PAYLOAD_B64@@" }
if ($template.IndexOf("@@PLATFORM@@") -lt 0) { throw "template is missing @@PLATFORM@@" }
$utf8Bom = New-Object System.Text.UTF8Encoding($true)

foreach ($p in $Platforms) {
    $text = $template.Replace("@@PLATFORM@@", $p).Replace("@@PAYLOAD_B64@@", $b64Wrapped)
    $text = ($text -replace "`r`n", "`n") -replace "`n", "`r`n"
    $tok = $null; $errs = $null
    [void][System.Management.Automation.Language.Parser]::ParseInput($text, [ref]$tok, [ref]$errs)
    if ($errs -and $errs.Count -gt 0) { throw ("parse errors in generated script (" + $p + "): " + (($errs | ForEach-Object Message | Select-Object -First 3) -join "; ")) }
    $outPath = Join-Path $OutDir $outNames[$p]
    [IO.File]::WriteAllText($outPath, $text, $utf8Bom)
    $sha = (Get-FileHash -LiteralPath $outPath -Algorithm SHA256).Hash.ToLowerInvariant()
    Write-Host ("{0}  {1} B  sha256={2}" -f $outPath, (Get-Item -LiteralPath $outPath).Length, $sha)
}
Write-Host ("payload zip: {0} B  entries: {1}" -f $zipBytes.Length, ((@($loaderFiles | ForEach-Object { $_.Name }) + "start.ps1") -join ", "))
