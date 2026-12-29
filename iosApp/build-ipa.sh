#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
IOS_DIR="$ROOT_DIR/iosApp"
BUILD_DIR="$IOS_DIR/build/ipa"
PAYLOAD_DIR="$BUILD_DIR/Payload"
APP_BUNDLE="$PAYLOAD_DIR/ZhihuIosApp.app"
IPA_PATH="$BUILD_DIR/ZhihuIosApp-iosArm64-release.ipa"
FRAMEWORK_DIR="$ROOT_DIR/shared/build/bin/iosArm64/releaseFramework"
SDK_PATH="$(xcrun --sdk iphoneos --show-sdk-path)"

if [ ! -d "$FRAMEWORK_DIR/Shared.framework" ]; then
  echo "Shared.framework not found at $FRAMEWORK_DIR; run :shared:linkReleaseFrameworkIosArm64 first." >&2
  exit 1
fi

rm -rf "$BUILD_DIR"
mkdir -p "$APP_BUNDLE"

xcrun --sdk iphoneos swiftc \
  -O \
  -target arm64-apple-ios16.0 \
  -sdk "$SDK_PATH" \
  -F "$FRAMEWORK_DIR" \
  -framework Shared \
  -framework UIKit \
  -framework SwiftUI \
  -framework Foundation \
  -framework Metal \
  -framework QuartzCore \
  -framework CoreGraphics \
  -framework CoreText \
  -framework CoreFoundation \
  -framework Security \
  -framework SystemConfiguration \
  -lsqlite3 \
  -lz \
  -Xlinker -dead_strip \
  -parse-as-library \
  -o "$APP_BUNDLE/ZhihuIosApp" \
  "$IOS_DIR/ZhihuIosApp.swift"

cp "$IOS_DIR/Info.plist" "$APP_BUNDLE/Info.plist"

if [ -d "$IOS_DIR/Assets.xcassets" ]; then
  xcrun actool "$IOS_DIR/Assets.xcassets" \
    --compile "$APP_BUNDLE" \
    --platform iphoneos \
    --minimum-deployment-target 16.0 \
    --app-icon AppIcon \
    --output-partial-info-plist "$BUILD_DIR/assetcatalog_generated_info.plist" >/dev/null
  /usr/libexec/PlistBuddy -c "Merge $BUILD_DIR/assetcatalog_generated_info.plist" "$APP_BUNDLE/Info.plist"
fi

# Copy Compose Multiplatform resources bundled for iOS
COMPOSE_RES_DIR="$ROOT_DIR/shared/build/compose/ios/Shared/compose-resources"
PREPARED_COMMON_RES="$ROOT_DIR/shared/build/generated/compose/resourceGenerator/preparedResources/commonMain/composeResources"
if [ -d "$COMPOSE_RES_DIR" ]; then
  cp -R "$COMPOSE_RES_DIR" "$APP_BUNDLE/compose-resources"
elif [ -d "$FRAMEWORK_DIR/Shared.framework/compose-resources" ]; then
  cp -R "$FRAMEWORK_DIR/Shared.framework/compose-resources" "$APP_BUNDLE/compose-resources"
elif [ -d "$PREPARED_COMMON_RES" ]; then
  mkdir -p "$APP_BUNDLE/compose-resources/composeResources/zhihu.shared.generated.resources"
  cp -R "$PREPARED_COMMON_RES/." "$APP_BUNDLE/compose-resources/composeResources/zhihu.shared.generated.resources/"
fi

strip -x "$APP_BUNDLE/ZhihuIosApp" || true
codesign --force --sign - --timestamp=none "$APP_BUNDLE"

(cd "$BUILD_DIR" && zip -9 -qry "$IPA_PATH" Payload)

echo "BUILT_APP=$APP_BUNDLE"
echo "BUILT_IPA=$IPA_PATH"
du -sh "$APP_BUNDLE" "$IPA_PATH"
ls -lh "$APP_BUNDLE/ZhihuIosApp" "$IPA_PATH"
