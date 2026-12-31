param([switch]$Once)
$ErrorActionPreference = 'SilentlyContinue'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
$e = [char]27
$H = "$e[H"; $K = "$e[K"; $R = "$e[0m"
$hcPath = Join-Path $env:LOCALAPPDATA 'Programs\herdr-core\hc.exe'
$lanes = [ordered]@{
  't6' = @{ name='t-page'; lane='JS transport: page <-> content <-> background' }
  't7' = @{ name='t-host'; lane='Android native port: pbgecko <-> MainActivity' }
  't8' = @{ name='t-net';  lane='API guard: policy / license / heartbeat' }
  't9' = @{ name='t-pc';   lane='PC C#: CDP WebSocket + guard transport' }
}
function F([int]$r,[int]$g,[int]$b) { "$e[38;2;$r;$g;$b" + "m" }
function BG([int]$r,[int]$g,[int]$b) { "$e[48;2;$r;$g;$b" + "m" }
function Bold { "$e[1m" }
function Rep([string]$s,[int]$n) { if ($n -le 0) { return '' } ; $sb = New-Object System.Text.StringBuilder; for ($i=0;$i -lt $n;$i++){ [void]$sb.Append($s) }; $sb.ToString() }
function PadR([string]$s,[int]$n) { if ($s.Length -ge $n) { return $s.Substring(0,$n) } ; return $s + (' ' * ($n - $s.Length)) }
$W = 100
$BRAILLE = @([char]0x280B,[char]0x2819,[char]0x2839,[char]0x2838,[char]0x283C,[char]0x2834,[char]0x2826,[char]0x2827,[char]0x2807,[char]0x280F)
$snowGlyphs = @('*','+','.','*','+','.')
$snow = @()
for ($i = 0; $i -lt 22; $i++) {
  $snow += @{ x = Get-Random -Minimum 0 -Maximum 94; y = [double](Get-Random -Minimum 0 -Maximum 300) / 100.0; sp = (Get-Random -Minimum 35 -Maximum 95) / 100.0; g = $snowGlyphs[$i % $snowGlyphs.Count] }
}
$cached = @(); $lastFetch = [datetime]::MinValue; $start = Get-Date; $tick = 0
if (-not $Once) { [Console]::Write("$e[?25l") }
$tree = @(
  '              *              ','             / \             ','            /   \            ',
  '           /  o  \           ','          /       \          ','         /  *   o  \         ',
  '        /___________\        ','       /   o    *    \       ','      /_______________\      ',
  '     /  *    o     *   \     ','    /___________________\    ','         |   o   |           ',
  '         |_______|           '
)
try {
while ($true) {
  $now = Get-Date
  if ($Once -or ($now - $lastFetch).TotalSeconds -gt 1.2) {
    try { $raw = (& $hcPath ls 2>$null | Out-String); $cached = @((($raw) | ConvertFrom-Json).terminals); $lastFetch = $now } catch {}
  }
  $tick++
  foreach ($s in $snow) { $s.y += $s.sp; if ($s.y -ge 3.0) { $s.y -= 3.0; $s.x = Get-Random -Minimum 0 -Maximum 94 } }
  $byPane = @{}; foreach ($a in $cached) { if ($a.address) { $byPane[$a.address] = $a } }
  $cRed=F 255 70 80; $cGrn=F 70 215 120; $cGold=F 255 210 90; $cWhite=F 240 248 255; $cDim=F 110 135 115
  $out = New-Object System.Collections.Generic.List[string]
  $borderTop = "$R   " + $cRed + [char]0x2554
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc = if($m -eq 0){$cRed}elseif($m -eq 1){$cWhite}else{$cGrn}; $borderTop += $cc + [char]0x2550 }
  $borderTop += "$R$cRed" + [char]0x2557 + $R; $out.Add($borderTop)
  $title = "*  MERRY CHRISTMAS  *  PBSTEALTH TRANSPORT TEAM  *"
  $field = 94; $leftPad = [int](($field - $title.Length) / 2)
  $sbT = New-Object System.Text.StringBuilder
  [void]$sbT.Append("$R   " + $cRed + [char]0x2551 + "$R ")
  for ($i=0; $i -lt $field; $i++) {
    $ch=' '; $j=$i-$leftPad; if ($j -ge 0 -and $j -lt $title.Length) { $ch = $title.Substring($j,1) }
    if ($ch -eq ' ') { [void]$sbT.Append(' ') }
    elseif ($ch -eq '*') { $ph=($i+$tick)%3; $cc=if($ph -eq 0){$cGold}elseif($ph -eq 1){$cWhite}else{$cRed}; [void]$sbT.Append((Bold)+$cc+$ch+$R) }
    else { $ph=[int](($i*1.7)+$tick)%2; $cc=if($ph -eq 0){$cGrn}else{$cRed}; [void]$sbT.Append((Bold)+$cc+$ch+$R) }
  }
  [void]$sbT.Append("$R " + $cRed + [char]0x2551 + "$R"); $out.Add($sbT.ToString())
  $div = "$R   " + $cGrn + [char]0x2560
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc=if($m -eq 0){$cRed}elseif($m -eq 1){$cWhite}else{$cGrn}; $div += $cc + [char]0x2500 }
  $div += "$R$cGrn" + [char]0x2563 + $R; $out.Add($div)
  $skyBG = BG 10 20 48
  for ($ry=0; $ry -lt 3; $ry++) {
    $cells = New-Object 'string[]' 94; for ($x=0; $x -lt 94; $x++) { $cells[$x] = ' ' }
    foreach ($s in $snow) { if ([int][Math]::Floor($s.y) -eq $ry) { $col=if($s.g -eq '*'){F 235 245 255}elseif($s.g -eq '+'){F 180 215 255}else{F 130 160 210}; $cells[$s.x] = $col + $s.g + $R + $skyBG } }
    $row = "$R   " + $cGrn + [char]0x2551 + "$R " + $skyBG; for ($x=0; $x -lt 94; $x++) { $row += $cells[$x] }
    $row += "$R " + $cGrn + [char]0x2551 + "$R"; $out.Add($row)
  }
  $out.Add("$R")
  $rowIdx = 0
  foreach ($paneId in $lanes.Keys) {
    $meta = $lanes[$paneId]; $ag = $byPane[$paneId]
    $status = 'offline'
    if ($ag) { if ($ag.state -eq 'live') { $st=[string]$ag.status; if ($st -eq 'working') { $status='working' } elseif ($st -eq 'idle' -or -not $st) { $status='idle' } else { $status='unknown' } } elseif ($ag.state -eq 'finished') { $status='done' } else { $status='unknown' } }
    switch ($status) { 'working' { $rgb=@(255,200,60); $badge='WORKING' } 'idle' { $rgb=@(70,220,130); $badge='IDLE' } 'blocked' { $rgb=@(255,80,90); $badge='BLOCKED' } 'done' { $rgb=@(70,220,130); $badge='DONE' } default { $rgb=@(150,160,175); $badge='OFFLINE' } }
    $col = F $rgb[0] $rgb[1] $rgb[2]
    $br = if ($status -eq 'working') { $BRAILLE[$tick % $BRAILLE.Count] } elseif ($status -eq 'idle' -or $status -eq 'done') { $BRAILLE[0] } else { 'x' }
    $leftPadN = 62
    $plain1 = " $([char]0x258C) " + (PadR $meta.name 8) + " " + (PadR "[$badge]" 9) + " " + (PadR $paneId 7) + " " + $br
    $l1 = "$R   $col" + [char]0x258C + "$R " + (Bold) + $col + (PadR $meta.name 8) + "$R " + $col + (PadR "[$badge]" 9) + "$R " + $cDim + (PadR $paneId 7) + "$R  $col$br$R"
    $l1 += (' ' * [Math]::Max(0, $leftPadN - $plain1.Length))
    $plain2 = " $([char]0x258C) " + $meta.lane
    $l2 = "$R   $col" + [char]0x258C + "$R " + $cDim + $meta.lane + $R; $l2 += (' ' * [Math]::Max(0, $leftPadN - $plain2.Length))
    $barW = 38
    if ($status -eq 'working') {
      $head = ($tick * 2) % ($barW - 8); $bar = ''
      for ($i=0; $i -lt $barW; $i++) {
        if ($i -ge $head -and $i -lt ($head + 8)) { $shade = 1.0 - ([Math]::Abs($i - ($head + 3.5)) / 4.0); $bar += (F ([int](150 + 105*$shade)) ([int](170 + 60*$shade)) ([int](180 + 40*$shade))) + [char]0x2588 }
        elseif ($i -lt 12) { $bar += (F 120 40 45) + [char]0x2588 }
        else { $bar += (F 25 40 32) + [char]0x2591 }
      }
      $eta = 'working...'
    } elseif ($status -eq 'idle' -or $status -eq 'done') {
      $pulse = [int](185 + 50 * [Math]::Sin($tick / 5.0)); $bar = (F ([int](($pulse * 0.45))) $pulse ([int]($pulse * 0.5))) + (Rep ([string][char]0x2588) $barW); $eta = 'ready'
    } else { $bar = (F 35 45 55) + (Rep ([string][char]0x2591) $barW); $eta = 'waiting' }
    $plain3len = 3 + $barW + 1 + $eta.Length
    $l3 = "$R   $col" + [char]0x258C + "$R " + $bar + "$R " + $cDim + $eta + $R; $l3 += (' ' * [Math]::Max(0, $leftPadN - $plain3len))
    $l4 = (' ' * $leftPadN)
    $block = @($l1, $l2, $l3, $l4)
    for ($bi=0; $bi -lt 4; $bi++) {
      $tIdx = $rowIdx + $bi; $treeCol = ' ' * 26
      if ($tIdx -lt $tree.Count) {
        $tl = PadR $tree[$tIdx] 28; $tc = ''
        for ($ci=0; $ci -lt $tl.Length; $ci++) {
          $ch = $tl.Substring($ci, 1)
          if ($ch -eq ' ' -or $ch -eq '|' -or $ch -eq '_' -or $ch -eq '/' -or $ch -eq '\') {
            if ($ch -eq '|' -or $ch -eq '_') { $tc += (F 140 95 45) + $ch } elseif ($ch -eq ' ') { $tc += ' ' } else { $tc += (F 55 175 95) + $ch + $R }
          } elseif ($ch -eq '*') { $tw = ($ci + $tick) % 3; $cc = if ($tw -eq 0) { F 255 225 120 } elseif ($tw -eq 1) { F 255 170 60 } else { F 255 245 200 }; $tc += (Bold) + $cc + $ch + $R }
          elseif ($ch -eq 'o') { $oc = @(@(255,70,80), @(255,210,90), @(90,210,255), @(255,120,180))[($ci + $tick) % 4]; $tc += (Bold) + (F $oc[0] $oc[1] $oc[2]) + '*' }
          else { $tc += $ch }
        }
        $treeCol = $tc
      }
      $out.Add($block[$bi] + $treeCol)
    }
    $rowIdx += 4
  }
  $out.Add("$R")
  $bBot = "$R   " + $cRed + [char]0x255A
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc=if($m -eq 0){$cRed}elseif($m -eq 1){$cWhite}else{$cGrn}; $bBot += $cc + [char]0x2550 }
  $bBot += "$R$cRed" + [char]0x255D + $R; $out.Add($bBot)
  $wave = ''; $letters = 'ho ho ho  *  transport lanes live  *  4 agents  *  herdr'
  for ($i=0; $i -lt $letters.Length; $i++) {
    $ph = [Math]::Sin(($i / 3.0) + ($tick / 4.0)); $c1 = if ([Math]::Sin($i / 3.0 + $tick / 4.0) -gt 0) { @(255,80,90) } else { @(70,215,120) }
    $wave += (F $c1[0] $c1[1] $c1[2]) + $letters.Substring($i,1)
  }
  $clock = (Get-Date).ToString('HH:mm:ss'); $up = [int](((Get-Date) - $start).TotalSeconds)
  $out.Add("$R " + $wave + "$R  " + $cGold + "$clock" + "$R  " + $cDim + "up ${up}s" + $R)
  $frame = $H + (($out | ForEach-Object { "$_$K" }) -join "`n") + $R
  [Console]::Write($frame)
  if ($Once) { break }
  Start-Sleep -Milliseconds 90
}
} finally { if (-not $Once) { [Console]::Write($R + "$e[?25h") } }
