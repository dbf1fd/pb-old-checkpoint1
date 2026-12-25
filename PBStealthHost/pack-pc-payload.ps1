# Encrypts PBStealth\bin\Release-old-protected\PBStealth.dll (GZip + AES-256-GCM PBVAULT1)
# into PBStealthHost\build\pc-payload.bin and uploads to Cloudflare EMERGENCY_KV "payload:pc:latest".
param([switch]$NoUpload)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$dllPath = Join-Path $root "PBStealth\bin\Release-old-protected\PBStealth.dll"
if (-not (Test-Path $dllPath)) {
    throw "Missing $dllPath - run PBStealth\protect.ps1 first."
}

$buildDir = Join-Path $PSScriptRoot "build"
New-Item -ItemType Directory -Force -Path $buildDir | Out-Null
$outPath = Join-Path $buildDir "pc-payload.bin"

$js = @"
const fs = require('fs');
const zlib = require('zlib');
const crypto = require('crypto');
const plain = fs.readFileSync(process.argv[2]);
const compressed = zlib.gzipSync(plain, { level: 9 });
const magic = Buffer.from('PBVAULT1', 'ascii');
const aad = Buffer.from('pbstealth:pc:v1', 'utf8');
const key = crypto.createHash('sha256').update('pbstealth-host-2f9c4e7a1b6d8053:yorur-pbstealth-pc-vault-2026', 'utf8').digest();
const iv = crypto.randomBytes(12);
const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
cipher.setAAD(aad);
const ct = Buffer.concat([cipher.update(compressed), cipher.final()]);
const tag = cipher.getAuthTag();
const packed = Buffer.concat([magic, iv, ct, tag]);
fs.writeFileSync(process.argv[3], packed);
const sha = crypto.createHash('sha256').update(packed).digest('hex');
console.log('PC payload: ' + plain.length + 'B -> ' + packed.length + 'B (GZip + AES-256-GCM) sha256=' + sha);
"@

$js | node - $dllPath $outPath
if ($LASTEXITCODE -ne 0) { throw "node encrypt failed" }

if ($NoUpload) {
    Write-Host "Local payload ready: $outPath"
    return
}

Push-Location "C:\Users\YoruDekD\Documents\discoard\license-server\live-download"
try {
    npx wrangler kv key put --binding=EMERGENCY_KV --remote "payload:pc:latest" --path="$outPath"
    if ($LASTEXITCODE -ne 0) { throw "wrangler kv key put failed" }
} finally {
    Pop-Location
}
Write-Host "Uploaded payload:pc:latest to Cloudflare EMERGENCY_KV."
