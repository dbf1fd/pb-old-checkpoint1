#!/usr/bin/env bash
# Build PBStealthIOS on macOS (Xcode + XcodeGen + node).
# Usage: ./scripts/build.sh [development|ad-hoc|enterprise|unsigned]
#   unsigned -> dist/PBStealthIOS-unsigned.ipa (for TrollStore / self-sign with AltStore etc.)
set -euo pipefail
cd "$(dirname "$0")/.."

METHOD="${1:-development}"

# 1. regenerate obfuscated + AES-encrypted webview.bin from PBStealthMobile/js_src and pin its hash
if [ -d ../PBStealthMobile ]; then
  ( cd ../PBStealthMobile && node scripts/obfuscate.mjs )
fi
node scripts/sync-webview.mjs

# 2. Xcode project
command -v xcodegen >/dev/null 2>&1 || { echo "xcodegen missing: brew install xcodegen"; exit 1; }
xcodegen generate

mkdir -p dist
BUILD_DIR="build"
ARCHIVE="${BUILD_DIR}/PBStealthIOS.xcarchive"

if [ "${METHOD}" = "unsigned" ]; then
  xcodebuild -project PBStealthIOS.xcodeproj -scheme PBStealthIOS -configuration Release \
    -sdk iphoneos -derivedDataPath "${BUILD_DIR}/dd" \
    CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" \
    CONFIGURATION_BUILD_DIR="${PWD}/${BUILD_DIR}/unsigned" build
  rm -rf "${BUILD_DIR}/Payload" "dist/PBStealthIOS-unsigned.ipa"
  mkdir -p "${BUILD_DIR}/Payload"
  cp -R "${BUILD_DIR}/unsigned/PBStealthIOS.app" "${BUILD_DIR}/Payload/"
  ( cd "${BUILD_DIR}" && zip -qry "../dist/PBStealthIOS-unsigned.ipa" Payload )
  echo "IPA -> dist/PBStealthIOS-unsigned.ipa"
  exit 0
fi

if [ -z "${TEAM_ID:-}" ]; then
  echo "TEAM_ID env var required (Apple Developer Team ID). Example: TEAM_ID=ABCDE12345 ./scripts/build.sh development"
  exit 1
fi

# export options: inject TEAM_ID into the chosen plist
OPTS="${BUILD_DIR}/ExportOptions-${METHOD}.plist"
sed "s/YOURTEAMID/${TEAM_ID}/" "scripts/ExportOptions-${METHOD}.plist" > "${OPTS}"

xcodebuild -project PBStealthIOS.xcodeproj -scheme PBStealthIOS -configuration Release \
  -destination 'generic/platform=iOS' -archivePath "${ARCHIVE}" archive \
  DEVELOPMENT_TEAM="${TEAM_ID}" CODE_SIGN_STYLE=Automatic

xcodebuild -exportArchive -archivePath "${ARCHIVE}" \
  -exportOptionsPlist "${OPTS}" -exportPath dist

echo "IPA -> dist/PBStealthIOS.ipa (${METHOD})"
