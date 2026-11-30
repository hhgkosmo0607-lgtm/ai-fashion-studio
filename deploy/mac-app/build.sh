#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
APP_DIR="${APP_DIR:-$HOME/Applications}"
APP="$APP_DIR/AI Fashion Studio.app"
BUILD_DIR="$(mktemp -d)"
trap 'rm -rf "$BUILD_DIR"' EXIT

mkdir -p "$BUILD_DIR/AI Fashion Studio.app/Contents/MacOS" "$APP_DIR"
CONTENTS="$BUILD_DIR/AI Fashion Studio.app/Contents"
swiftc -O -swift-version 5 -target arm64-apple-macos13 \
  -framework AppKit -framework WebKit \
  "$SCRIPT_DIR/AIFashionStudio.swift" -o "$CONTENTS/MacOS/AIFashionStudio"
cp "$SCRIPT_DIR/Info.plist" "$CONTENTS/Info.plist"
plutil -replace AIFSProjectPath -string "$PROJECT_ROOT" "$CONTENTS/Info.plist"
codesign --force --deep --sign - "$BUILD_DIR/AI Fashion Studio.app"
rm -rf "$APP"
mv "$BUILD_DIR/AI Fashion Studio.app" "$APP"
echo "설치됨: $APP"
echo "열기: open \"$APP\""
