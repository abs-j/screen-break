#!/bin/bash
# Builds build/ScreenBreak.app. Pass --dmg to also create dist/ScreenBreak-<version>.dmg.
# Set SIGN_IDENTITY to a Developer ID name to sign with it instead of ad-hoc ("-").
set -euo pipefail
cd "$(dirname "$0")"

VERSION=$(cat VERSION)
BUILD=$(date +%Y%m%d%H%M)
SIGN_IDENTITY=${SIGN_IDENTITY:--}
APP=build/ScreenBreak.app

[ -f Resources/AppIcon.icns ] || { swiftc scripts/make-icon.swift -o /tmp/make-icon && /tmp/make-icon Resources \
  && iconutil -c icns Resources/AppIcon.iconset -o Resources/AppIcon.icns && rm -rf Resources/AppIcon.iconset; }

swift build -c release 2>&1 | grep -v -e xcrun -e "XCTest paths"

rm -rf "$APP"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
cp .build/release/ScreenBreak "$APP/Contents/MacOS/"
cp Resources/AppIcon.icns "$APP/Contents/Resources/"

cat > "$APP/Contents/Info.plist" <<PL
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleIdentifier</key><string>com.local.screenbreak</string>
<key>CFBundleName</key><string>ScreenBreak</string>
<key>CFBundleDisplayName</key><string>ScreenBreak</string>
<key>CFBundleExecutable</key><string>ScreenBreak</string>
<key>CFBundleIconFile</key><string>AppIcon</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>CFBundleShortVersionString</key><string>$VERSION</string>
<key>CFBundleVersion</key><string>$BUILD</string>
<key>LSUIElement</key><true/>
<key>LSMinimumSystemVersion</key><string>13.0</string>
<key>LSApplicationCategoryType</key><string>public.app-category.healthcare-fitness</string>
<key>NSHumanReadableCopyright</key><string>Copyright © 2026 ScreenBreak</string>
<key>NSHighResolutionCapable</key><true/>
</dict></plist>
PL

codesign --force --options runtime --sign "$SIGN_IDENTITY" "$APP"
codesign --verify --strict "$APP"
echo "Built $APP ($VERSION)"

if [ "${1:-}" = "--dmg" ]; then
  DMG="dist/ScreenBreak-$VERSION.dmg"
  STAGE=$(mktemp -d)
  mkdir -p dist
  cp -R "$APP" "$STAGE/"
  ln -s /Applications "$STAGE/Applications"
  rm -f "$DMG"
  hdiutil create -quiet -volname "ScreenBreak" -srcfolder "$STAGE" -ov -format UDZO "$DMG"
  rm -rf "$STAGE"
  echo "Created $DMG"
fi
