param([switch]$Once)
$ErrorActionPreference = 'SilentlyContinue'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
$e = [char]27
$H = "$e[H"; $K = "$e[K"; $R = "$e[0m"
$troupe = "C:\Users\YoruDekD\Documents\PB-old-checkpoint1\troupe\src\troupe.mjs"
$W = 100
$cRed=F 255 70 80; $cGrn=F 70 215 120; $cGold=F 255 210 90; $cWhite=F 240 248 255; $cDim=F 110 135 125; $cCyan=F 90 220 255; $cPink=F 255 110 200
function F([int]$r,[int]$g,[int]$b) { "$e[38;2;$r;$g;$b" + "m" }
function BG([int]$r,[int]$g,[int]$b) { "$e[48;2;$r;$g;$b" + "m" }
function Bold { "$e[1m" }
function Rep([string]$s,[int]$n) { if ($n -le 0) { return '' } ; $sb = New-Object System.Text.StringBuilder; for ($i=0;$i -lt $n;$i++){ [void]$sb.Append($s) }; $sb.ToString() }
function PadR([string]$s,[int]$n) { if ($s.Length -ge $n) { return $s.Substring(0,$n) } ; return $s + (' ' * ($n - $s.Length)) }
$snow = @(); $glyphs = @('*','+','.','*','+','.')
for ($i=0; $i -lt 20; $i++) { $snow += @{ x = Get-Random -Minimum 0 -Maximum 94; y = [double](Get-Random -Minimum 0 -Maximum 200)/100.0; sp = (Get-Random -Minimum 35 -Maximum 95)/100.0; g = $glyphs[$i % $glyphs.Count] } }
$statusText = ''; $logText = ''; $lastFetch = [datetime]::MinValue; $tick = 0; $start = Get-Date
if (-not $Once) { [Console]::Write("$e[?25l") }
function Refresh { $script:statusText = (& node $troupe status 2>$null | Out-String); $script:logText = (& node $troupe log 6 2>$null | Out-String); $script:lastFetch = Get-Date }
Refresh
try {
while ($true) {
  if (-not $Once -and ((Get-Date) - $lastFetch).TotalSeconds -gt 2.5) { Refresh }
  $tick++
  foreach ($s in $snow) { $s.y += $s.sp; if ($s.y -ge 3.0) { $s.y -= 3.0; $s.x = Get-Random -Minimum 0 -Maximum 94 } }
  $out = New-Object System.Collections.Generic.List[string]
  $top = "$R   " + $cGold + [char]0x2554
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc = if($m -eq 0){$cGold}elseif($m -eq 1){$cWhite}else{$cRed}; $top += $cc + [char]0x2550 }
  $top += "$R$cGold" + [char]0x2557 + $R; $out.Add($top)
  $title = "*  TROUPE  //  CHARACTER  AGENTS  *"
  $field = 94; $leftPad = [int](($field - $title.Length)/2)
  $sbT = New-Object System.Text.StringBuilder
  [void]$sbT.Append("$R   " + $cGold + [char]0x2551 + "$R ")
  for ($i=0; $i -lt $field; $i++) {
    $ch=' '; $j=$i-$leftPad; if ($j -ge 0 -and $j -lt $title.Length) { $ch = $title.Substring($j,1) }
    if ($ch -eq ' ') { [void]$sbT.Append(' ') }
    elseif ($ch -eq '*') { $ph=($i+$tick)%3; $cc=if($ph -eq 0){$cGold}elseif($ph -eq 1){$cWhite}else{$cRed}; [void]$sbT.Append((Bold)+$cc+$ch+$R) }
    else { $ph=[int](($i*1.4)+$tick)%2; $cc=if($ph -eq 0){$cGold}else{$cRed}; [void]$sbT.Append((Bold)+$cc+$ch+$R) }
  }
  [void]$sbT.Append("$R " + $cGold + [char]0x2551 + "$R"); $out.Add($sbT.ToString())
  $div = "$R   " + $cGrn + [char]0x2560
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc=if($m -eq 0){$cGold}elseif($m -eq 1){$cWhite}else{$cGrn}; $div += $cc + [char]0x2500 }
  $div += "$R$cGrn" + [char]0x2563 + $R; $out.Add($div)
  $skyBG = BG 10 20 48
  for ($ry=0; $ry -lt 2; $ry++) {
    $cells = New-Object 'string[]' 94; for ($x=0; $x -lt 94; $x++) { $cells[$x] = ' ' }
    foreach ($s in $snow) { if ([int][Math]::Floor($s.y) -eq $ry) { $col = if($s.g -eq '*'){F 235 245 255}elseif($s.g -eq '+'){F 180 215 255}else{F 130 160 210}; $cells[$s.x] = $col + $s.g + $R + $skyBG } }
    $row = "$R   " + $cGrn + [char]0x2551 + "$R " + $skyBG; for ($x=0; $x -lt 94; $x++) { $row += $cells[$x] }
    $row += "$R " + $cGrn + [char]0x2551 + "$R"; $out.Add($row)
  }
  $out.Add("$R")
  $lines = ($statusText -split "`r?`n") | Where-Object { $_.Trim() }
  $first = $true
  foreach ($ln in $lines) {
    if ($first) { $first = $false; $out.Add("$R   " + (Bold) + $cGold + " CAST" + $R + " " + $cDim + (Rep ([string][char]0x2500) 84) + $R); continue }
    $parts = ($ln -replace '\s+', ' ').Trim() -split ' '
    $name = $parts[0]; $rest = ($ln.Substring([Math]::Min($name.Length + 1, $ln.Length))).Trim()
    $isWorking = $rest -match 'working'; $isIdle = $rest -match 'idle'
    if ($isWorking) { $c = $cGold; $spin = @([char]0x280B,[char]0x2819,[char]0x2839,[char]0x2838,[char]0x283C,[char]0x2834)[$tick % 6] }
    elseif ($isIdle) { $c = $cGrn; $spin = [char]0x25CF } else { $c = (F 130 130 140); $spin = 'x' }
    $sp = if ($isWorking) { $spin } else { ' ' }
    $out.Add("$R   $c" + [char]0x258C + "$R " + (Bold) + $c + (PadR $name 9) + "$R " + (PadR $rest 82) + " $c$sp$R")
  }
  $out.Add("$R")
  $out.Add("$R   " + (Bold) + $cGold + " LIVE LOG" + $R + " " + $cDim + (Rep ([string][char]0x2500) 81) + $R)
  $llines = ($logText -split "`r?`n") | Where-Object { $_ -match '^\d{2}:\d{2}:\d{2}' }
  foreach ($ln in ($llines | Select-Object -Last 7)) {
    $short = $ln.Substring(0, [Math]::Min(92, $ln.Length))
    $isIn = $short -match '<-'; $isOut = $short -match '-> '
    $cc = if ($isIn) { $cCyan } elseif ($isOut) { $cPink } else { $cDim }
    $out.Add("$R   $cc" + (PadR $short 92) + "$R")
  }
  $out.Add("$R")
  $bBot = "$R   " + $cGold + [char]0x255A
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc=if($m -eq 0){$cGold}elseif($m -eq 1){$cWhite}else{$cRed}; $bBot += $cc + [char]0x2550 }
  $bBot += "$R$cGold" + [char]0x255D + $R; $out.Add($bBot)
  $clock = (Get-Date).ToString('HH:mm:ss')
  $out.Add("$R  " + $cRed + "ho ho ho  *  troupe  *  herdr  *  " + $R + $cGold + $clock + $R + "  " + $cDim + "status refresh 2.5s" + $R)
  [Console]::Write($H + (($out | ForEach-Object { "$_$K" }) -join "`n") + $R)
  if ($Once) { break }
  Start-Sleep -Milliseconds 110
}
} finally { if (-not $Once) { [Console]::Write($R + "$e[?25h") } }
