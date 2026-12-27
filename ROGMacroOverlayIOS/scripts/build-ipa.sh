#!/usr/bin/env bash
set -euo pipefail

# Builds standalone unsigned IPA (ROGMacroOverlayIOS-unsigned.ipa) on macOS / Codemagic.
# Requires: Xcode + xcodegen (brew install xcodegen)

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if ! command -v xcodegen >/dev/null 2>&1; then
  echo "Installing xcodegen via Homebrew..."
  brew install xcodegen
fi

rm -rf build ROGMacroOverlayIOS.xcodeproj
xcodegen generate

xcodebuild \
  -project ROGMacroOverlayIOS.xcodeproj \
  -scheme ROGMacroOverlayIOS \
  -configuration Release \
  -sdk iphoneos \
  -derivedDataPath build/derived \
  CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO \
  CODE_SIGN_IDENTITY="" \
  build

APP_PATH="build/derived/Build/Products/Release-iphoneos/ROGMacroOverlayIOS.app"
if [ ! -d "$APP_PATH" ]; then
  echo "Error: Built .app not found at $APP_PATH"
  exit 1
fi

mkdir -p build/Payload
cp -R "$APP_PATH" build/Payload/
(cd build && zip -qry ROGMacroOverlayIOS-unsigned.ipa Payload)
rm -rf build/Payload

echo "Built IPA: $ROOT/build/ROGMacroOverlayIOS-unsigned.ipa"
shasum -a 256 build/ROGMacroOverlayIOS-unsigned.ipa
