#!/bin/bash
# Builds a universal (Apple silicon + Intel) LogicRemote.app and zips it.
set -euo pipefail
cd "$(dirname "$0")"

swift build -c release --arch arm64 --arch x86_64
BIN="$(swift build -c release --arch arm64 --arch x86_64 --show-bin-path)/LogicRemote"

APP="build/LogicRemote.app"
rm -rf build
mkdir -p "$APP/Contents/MacOS"
mkdir -p "$APP/Contents/Resources"
cp "$BIN" "$APP/Contents/MacOS/LogicRemote"
cp Info.plist "$APP/Contents/Info.plist"
cp Assets/AppIcon.icns "$APP/Contents/Resources/AppIcon.icns"

# Ad-hoc signature so macOS will run it (not notarized).
codesign --force --deep --sign - "$APP"

ditto -c -k --keepParent "$APP" build/LogicRemote.zip
echo "Built $APP and build/LogicRemote.zip"
