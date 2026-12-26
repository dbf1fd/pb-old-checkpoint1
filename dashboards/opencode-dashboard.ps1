param([switch]$Once)
$ErrorActionPreference = 'SilentlyContinue'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
$e = [char]27
$H = "$e[H"; $K = "$e[K"; $R = "$e[0m"
function F([int]$r,[int]$g,[int]$b) { "$e[38;2;$r;$g;$b" + "m" }
function BG([int]$r,[int]$g,[int]$b) { "$e[48;2;$r;$g;$b" + "m" }
function Bold { "$e[1m" }
function Rep([string]$s,[int]$n) { if ($n -le 0) { return '' } ; $sb = New-Object System.Text.StringBuilder; for ($i=0;$i -lt $n;$i++){ [void]$sb.Append($s) }; $sb.ToString() }
function PadR([string]$s,[int]$n) { if ($s.Length -ge $n) { return $s.Substring(0,$n) } ; return $s + (' ' * ($n - $s.Length)) }
function FmtTok([double]$n) { if ($n -ge 1e9) { return ("{0:N2}b" -f ($n / 1e9)) }; if ($n -ge 1e6) { return ("{0:N1}m" -f ($n / 1e6)) }; if ($n -ge 1e3) { return ("{0:N1}k" -f ($n / 1e3)) }; return ("{0:N0}" -f $n) }
function FmtInt([double]$n) { return ("{0:N0}" -f $n) }
function TokSum($t) { if (-not $t) { return 0 }; $s = [double]$t.input + [double]$t.output + [double]$t.reasoning; if ($t.cache) { $s += [double]$t.cache.read + [double]$t.cache.write }; return $s }
$W = 100
$life = $null; $today = $null; $lastFetch = [datetime]::MinValue; $start = Get-Date; $tick = 0; $refreshSec = 20
$snowGlyphs = @('*','+','.','*','+','.')
$snow = @()
for ($i = 0; $i -lt 22; $i++) { $snow += @{ x = Get-Random -Minimum 0 -Maximum 94; y = [double](Get-Random -Minimum 0 -Maximum 200) / 100.0; sp = (Get-Random -Minimum 35 -Maximum 95) / 100.0; g = $snowGlyphs[$i % $snowGlyphs.Count] } }
$cRed=F 255 70 80; $cGrn=F 70 215 120; $cGold=F 255 210 90; $cCyan=F 90 220 255; $cPink=F 255 110 200; $cWhite=F 240 248 255; $cDim=F 110 135 125
function Fetch {
  try { $l = ((opencode stats --cost --models --json --limit 8 2>$null | Out-String) | ConvertFrom-Json); $t = ((opencode stats --cost --json --days 0 2>$null | Out-String) | ConvertFrom-Json); if ($l) { $script:life = $l }; if ($t) { $script:today = $t }; $script:lastFetch = Get-Date } catch {}
}
Fetch
if (-not $Once) { [Console]::Write("$e[?25l") }
try {
while ($true) {
  if (-not $Once -and ((Get-Date) - $lastFetch).TotalSeconds -gt $refreshSec) { Fetch }
  $tick++
  foreach ($s in $snow) { $s.y += $s.sp; if ($s.y -ge 3.0) { $s.y -= 3.0; $s.x = Get-Random -Minimum 0 -Maximum 94 } }
  $out = New-Object System.Collections.Generic.List[string]
  $top = "$R   " + $cRed + [char]0x2554
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc = if($m -eq 0){$cRed}elseif($m -eq 1){$cWhite}else{$cGrn}; $top += $cc + [char]0x2550 }
  $top += "$R$cRed" + [char]0x2557 + $R; $out.Add($top)
  $title = "*  OPENCODE  //  USAGE & COST  *"
  $field = 94; $leftPad = [int](($field - $title.Length) / 2)
  $sbT = New-Object System.Text.StringBuilder
  [void]$sbT.Append("$R   " + $cRed + [char]0x2551 + "$R ")
  for ($i=0; $i -lt $field; $i++) {
    $ch=' '; $j=$i-$leftPad; if ($j -ge 0 -and $j -lt $title.Length) { $ch = $title.Substring($j,1) }
    if ($ch -eq ' ') { [void]$sbT.Append(' ') }
    elseif ($ch -eq '*') { $ph=($i+$tick)%3; $cc=if($ph -eq 0){$cGold}elseif($ph -eq 1){$cCyan}else{$cPink}; [void]$sbT.Append((Bold)+$cc+$ch+$R) }
    else { $ph=[int](($i*1.3)+$tick)%2; $cc=if($ph -eq 0){$cCyan}else{$cPink}; [void]$sbT.Append((Bold)+$cc+$ch+$R) }
  }
  [void]$sbT.Append("$R " + $cRed + [char]0x2551 + "$R"); $out.Add($sbT.ToString())
  $div = "$R   " + $cGrn + [char]0x2560
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc=if($m -eq 0){$cRed}elseif($m -eq 1){$cWhite}else{$cGrn}; $div += $cc + [char]0x2500 }
  $div += "$R$cGrn" + [char]0x2563 + $R; $out.Add($div)
  $skyBG = BG 10 20 48
  for ($ry=0; $ry -lt 2; $ry++) {
    $cells = New-Object 'string[]' 94; for ($x=0; $x -lt 94; $x++) { $cells[$x] = ' ' }
    foreach ($s in $snow) { if ([int][Math]::Floor($s.y) -eq $ry) { $col=if($s.g -eq '*'){F 235 245 255}elseif($s.g -eq '+'){F 180 215 255}else{F 130 160 210}; $cells[$s.x] = $col + $s.g + $R + $skyBG } }
    $row = "$R   " + $cGrn + [char]0x2551 + "$R " + $skyBG; for ($x=0; $x -lt 94; $x++) { $row += $cells[$x] }
    $row += "$R " + $cGrn + [char]0x2551 + "$R"; $out.Add($row)
  }
  $out.Add("$R")
  if ($life) {
    $tok = $life.tokens; $totL = TokSum $tok; $totT = if ($today) { TokSum $today.tokens } else { 0 }
    $cachedPct = 0; if ($tok.input -gt 0 -and $tok.cache) { $cachedPct = 100.0 * [double]$tok.cache.read / ([double]$tok.cache.read + [double]$tok.input) }
    $costStr = '$' + ("{0:N2}" -f [double]$life.cost); $todayCost = if ($today) { '$' + ("{0:N2}" -f [double]$today.cost) } else { '$0.00' }; $todayTokens = if ($today) { FmtTok $totT } else { '0' }
    $iw = 29; $titles = @('COST  (lifetime)', 'TOKENS  (lifetime)', 'TOKENS  (today)'); $values = @("  $costStr   today $todayCost", ("  " + (FmtTok $totL) + "  total"), ("  " + $todayTokens + "  today")); $cols = @($cCyan, $cPink, $cGold)
    $tl1 = "$R   "; $tl2 = "$R   "; $tl3 = "$R   "
    for ($ti=0; $ti -lt 3; $ti++) {
      $gap = if ($ti -lt 2) { '  ' } else { '' }; $traw = $titles[$ti]; $vraw = $values[$ti]
      $tl1 += $cols[$ti] + [char]0x250C + ([string][char]0x2500) + "$R" + (Bold) + $cWhite + $traw + "$R" + $cols[$ti] + (Rep ([string][char]0x2500) ([Math]::Max(0, $iw - $traw.Length - 1))) + [char]0x2510 + "$R" + $gap
      $tl2 += $cols[$ti] + [char]0x2502 + "$R" + $cWhite + $vraw + (Rep ' ' ([Math]::Max(0, $iw - $vraw.Length))) + "$R" + $cols[$ti] + [char]0x2502 + "$R" + $gap
      $tl3 += $cols[$ti] + [char]0x2514 + (Rep ([string][char]0x2500) $iw) + [char]0x2518 + "$R" + $gap
    }
    $out.Add($tl1); $out.Add($tl2); $out.Add($tl3)
  }
  $out.Add("$R")
  if ($life) {
    $tok = $life.tokens
    $rows = @(
      @{ n='input';       v=[double]$tok.input;       c=$cCyan },
      @{ n='output';      v=[double]$tok.output;      c=$cGrn },
      @{ n='reasoning';   v=[double]$tok.reasoning;   c=$cGold },
      @{ n='cache read';  v=[double]$tok.cache.read;  c=$cPink },
      @{ n='cache write'; v=[double]$tok.cache.write; c=$cRed }
    )
    $maxV = 0; foreach ($rw in $rows) { if ($rw.v -gt $maxV) { $maxV = $rw.v } }; if ($maxV -le 0) { $maxV = 1 }
    $barW = 34
    foreach ($rw in $rows) {
      $frac = [double]$rw.v / $maxV; $fill = [int][Math]::Round($frac * $barW); if ($fill -gt $barW) { $fill = $barW }
      $bar = ''
      for ($i=0; $i -lt $fill; $i++) { if ($i -eq ($fill - 1) -and $tick -gt 0 -and (($tick % 2) -eq 0)) { $bar += (F 255 255 255) + [char]0x2588 } else { $bar += $rw.c + [char]0x2588 } }
      $bar += (F 24 34 52) + (Rep ([string][char]0x2591) ($barW - $fill))
      $out.Add("$R   " + $cDim + (PadR $rw.n 12) + "$R " + $bar + "$R  " + (F 235 245 255) + (PadR (FmtTok $rw.v) 9) + $R)
    }
    $cachedPct2 = 0; if ($tok.input -gt 0 -and $tok.cache) { $cachedPct2 = 100.0 * [double]$tok.cache.read / ([double]$tok.cache.read + [double]$tok.input) }
    $out.Add("$R   " + $cDim + "cached input " + "$R" + (F 70 215 120) + ("{0:N1}%" -f $cachedPct2) + "$R   " + $cDim + "sessions " + "$R" + (F 235 245 255) + "$($life.sessions)" + "$R   " + $cDim + "steps " + "$R" + (F 235 245 255) + (FmtInt ([double]$life.steps)) + "$R   " + $cDim + "prompts " + "$R" + (F 235 245 255) + (FmtInt ([double]$life.prompts)) + "$R")
    $out.Add("$R")
    $out.Add("$R   " + (Bold) + $cGold + " MODELS" + "$R " + $cDim + (Rep ([string][char]0x2500) 88) + $R)
    $models = @($life.models)
    if ($models.Count -gt 0) {
      $modelTotals = @()
      foreach ($m in $models) { $mt = TokSum $m.tokens; $label = "$($m.model.providerID)/$($m.model.id)"; if ($m.model.variant) { $label += "#$($m.model.variant)" }; $modelTotals += [pscustomobject]@{ label=$label; tokens=$mt; steps=[double]$m.steps; cost=[double]$m.cost } }
      $maxM = ($modelTotals | ForEach-Object { $_.tokens } | Measure-Object -Maximum).Maximum; if ($maxM -le 0) { $maxM = 1 }
      $n = 0
      foreach ($m in $modelTotals) {
        if ($n -ge 8) { break }; $n++
        $frac = $m.tokens / $maxM; $fill = [int][Math]::Round($frac * 22); $bar = ''
        for ($i=0; $i -lt 22; $i++) { if ($i -lt $fill) { $sh = 0.75 + 0.25 * [Math]::Sin(($i * 0.5) + ($tick / 4.0)); $bar += (F ([int](90 * $sh)) ([int](200 * $sh)) ([int](255 * $sh))) + [char]0x2588 } else { $bar += (F 24 34 52) + [char]0x2591 } }
        $lbl = PadR $m.label 40
        $out.Add("$R   " + (F 205 225 245) + "$lbl" + "$R " + $bar + "$R " + (F 235 245 255) + (PadR (FmtTok $m.tokens) 8) + "$R " + $cDim + (PadR ((FmtInt $m.steps) + " st") 9) + "$R " + (F 70 215 120) + ('$' + ("{0:N2}" -f $m.cost)) + $R)
      }
    }
  } else { $out.Add("$R   " + $cDim + "loading opencode stats ..." + $R) }
  $out.Add("$R")
  $bBot = "$R   " + $cRed + [char]0x255A
  for ($i=0; $i -lt ($W - 4); $i++) { $m=[Math]::Floor($i/4)%3; $cc=if($m -eq 0){$cRed}elseif($m -eq 1){$cWhite}else{$cGrn}; $bBot += $cc + [char]0x2550 }
  $bBot += "$R$cRed" + [char]0x255D + $R; $out.Add($bBot)
  $wave = ''; $letters = 'ho ho ho  *  opencode usage & cost  *  live  *  herdr'
  for ($i=0; $i -lt $letters.Length; $i++) { $ph = [Math]::Sin(($i / 3.0) + ($tick / 4.0)); $c1 = if ($ph -gt 0) { @(255,80,90) } else { @(70,215,120) }; $wave += (F $c1[0] $c1[1] $c1[2]) + $letters.Substring($i,1) }
  $clock = (Get-Date).ToString('HH:mm:ss'); $nextIn = [math]::Max(0, [int]($refreshSec - ((Get-Date) - $lastFetch).TotalSeconds))
  $out.Add("$R " + $wave + "$R  " + $cGold + $clock + "$R  " + $cDim + "refresh ${nextIn}s" + $R)
  [Console]::Write($H + (($out | ForEach-Object { "$_$K" }) -join "`n") + $R)
  if ($Once) { break }
  Start-Sleep -Milliseconds 110
}
} finally { if (-not $Once) { [Console]::Write($R + "$e[?25h") } }
