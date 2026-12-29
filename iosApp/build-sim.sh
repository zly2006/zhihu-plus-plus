#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
IOS_DIR="$ROOT_DIR/iosApp"
BUILD_DIR="$IOS_DIR/build/sim"
APP_BUNDLE="$BUILD_DIR/ZhihuIosApp.app"
FRAMEWORK_DIR="$ROOT_DIR/shared/build/bin/iosSimulatorArm64/debugFramework"
SDK_PATH="$(xcrun --sdk iphonesimulator --show-sdk-path)"

if [ ! -d "$FRAMEWORK_DIR/Shared.framework" ]; then
  echo "Shared.framework not found at $FRAMEWORK_DIR; run :shared:linkDebugFrameworkIosSimulatorArm64 first." >&2
  exit 1
fi

rm -rf "$APP_BUNDLE"
mkdir -p "$APP_BUNDLE"

xcrun --sdk iphonesimulator swiftc \
  -target arm64-apple-ios26.0-simulator \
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
    --platform iphonesimulator \
    --minimum-deployment-target 16.0 \
    --app-icon AppIcon \
    --output-partial-info-plist "$BUILD_DIR/assetcatalog_generated_info.plist" >/dev/null
  /usr/libexec/PlistBuddy -c "Merge $BUILD_DIR/assetcatalog_generated_info.plist" "$APP_BUNDLE/Info.plist"
fi

# Copy Compose Multiplatform resources bundled for iOS Simulator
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

codesign --force --sign - --timestamp=none "$APP_BUNDLE"
echo "BUILT_APP=$APP_BUNDLE"
