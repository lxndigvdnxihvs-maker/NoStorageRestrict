#!/usr/bin/env bash
# Build NoStorageRestrict.apk
# Requirements: JDK 17+, Android SDK (build-tools 34+, platform android-35)
# Usage:
#   export ANDROID_HOME=/path/to/android-sdk
#   bash build.sh
# Optional overrides: BUILD_TOOLS, PLATFORM_JAR, XPOSED_API_JAR
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "${BUILD_TOOLS:-}" ]; then
  BUILD_TOOLS="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -n 1 || true)"
fi
if [ -z "${PLATFORM_JAR:-}" ]; then
  PLATFORM_JAR="$(ls "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1 || true)"
fi
XPOSED_API_JAR="${XPOSED_API_JAR:-libs/api-82.jar}"

if [ -z "$BUILD_TOOLS" ] || [ ! -d "$BUILD_TOOLS" ]; then
  echo "ERROR: Android build-tools not found. Set ANDROID_HOME or BUILD_TOOLS." >&2
  exit 1
fi
if [ -z "$PLATFORM_JAR" ] || [ ! -f "$PLATFORM_JAR" ]; then
  echo "ERROR: android.jar not found. Set ANDROID_HOME or PLATFORM_JAR." >&2
  exit 1
fi

mkdir -p libs build/classes build/dex
if [ ! -f "$XPOSED_API_JAR" ]; then
  echo "Downloading Xposed API 82..."
  curl -fsSL -o "$XPOSED_API_JAR" \
    https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar
fi

rm -rf build/classes build/dex build/base.apk build/aligned.apk
mkdir -p build/classes build/dex

"$BUILD_TOOLS/aapt" package -f -M AndroidManifest.xml -S res \
  -I "$PLATFORM_JAR" -F build/base.apk

javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options \
  -cp "$XPOSED_API_JAR:$PLATFORM_JAR" -d build/classes \
  $(find src -name '*.java')

"$BUILD_TOOLS/d8" --lib "$PLATFORM_JAR" --min-api 29 --output build/dex \
  build/classes/com/example/nostoragerestrict/*.class

(cd build/dex && zip -q ../base.apk classes.dex)
zip -q -r build/base.apk assets

"$BUILD_TOOLS/zipalign" -f -p 4 build/base.apk build/aligned.apk

if [ ! -f build/ks.jks ]; then
  keytool -genkeypair -keystore build/ks.jks -alias key -keyalg RSA \
    -keysize 2048 -validity 10000 -storepass android -keypass android \
    -dname "CN=NoStorageRestrict" >/dev/null 2>&1
fi

"$BUILD_TOOLS/apksigner" sign --ks build/ks.jks --ks-pass pass:android \
  --key-pass pass:android --out build/NoStorageRestrict.apk build/aligned.apk

echo "Built build/NoStorageRestrict.apk"
