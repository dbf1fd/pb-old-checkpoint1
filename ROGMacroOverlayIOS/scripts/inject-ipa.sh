#!/usr/bin/env bash
set -euo pipefail

# Usage: ./scripts/inject-ipa.sh <input_game.ipa> <output_patched.ipa>
# Requires: unzip, zip, insert_dylib (https://github.com/tyilo/insert_dylib)

if [ "$#" -lt 2 ]; then
  echo "Usage: $0 <input_game.ipa> <output_patched.ipa>"
  exit 1
fi

INPUT_IPA="$1"
OUTPUT_IPA="$2"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
DYLIB="${SCRIPT_DIR}/../build/ROGMacroOverlay.dylib"
WOLF_IMG="${SCRIPT_DIR}/../../ROGMacroOverlay/Cyber_Wolf_Overlay_Pack/cyber_wolf_top_512x320.png"

if [ ! -f "$DYLIB" ]; then
  echo "Error: $DYLIB not found. Run 'make' first."
  exit 1
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

unzip -q "$INPUT_IPA" -d "$WORK"
APP_DIR="$(find "$WORK/Payload" -maxdepth 1 -name '*.app' | head -n 1)"
if [ -z "$APP_DIR" ]; then
  echo "Error: No .app bundle found inside $INPUT_IPA"
  exit 1
fi

EXEC_NAME="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$APP_DIR/Info.plist")"
EXEC_BIN="$APP_DIR/$EXEC_NAME"

mkdir -p "$APP_DIR/Frameworks"
cp "$DYLIB" "$APP_DIR/Frameworks/ROGMacroOverlay.dylib"
if [ -f "$WOLF_IMG" ]; then
  cp "$WOLF_IMG" "$APP_DIR/ic_wolf_top.png"
fi

insert_dylib --strip-codesig --inplace "@executable_path/Frameworks/ROGMacroOverlay.dylib" "$EXEC_BIN"

(cd "$WORK" && zip -qry "$OUTPUT_IPA" Payload)
echo "Patched IPA ready: $OUTPUT_IPA (sign with ESign / KSign / Sideloadly / codesign)"
