#!/usr/bin/env bash
set -euo pipefail

# Gradle-free debug APK build for the native Java Smart Room app.
# Defaults match the user-local toolchain used for the first verified build;
# override JAVA_HOME or ANDROID_HOME when building elsewhere.

APP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$APP_DIR/.." && pwd)"
WORKSPACE_DIR="$(cd "$PROJECT_DIR/../.." && pwd)"

export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk17}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}"
export PATH="$JAVA_HOME/bin:$PATH"

BUILD_TOOLS="$ANDROID_HOME/build-tools/34.0.0"
ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
SRC_DIR="$APP_DIR/app/src/main"
BUILD_DIR="$APP_DIR/build"
RELEASE_APK="$PROJECT_DIR/releases/SmartRoomEnergySaver-debug.apk"
DELIVERY_APK="$WORKSPACE_DIR/your_files/SmartRoomEnergySaver-debug.apk"

for required in \
  "$JAVA_HOME/bin/java" \
  "$JAVA_HOME/bin/javac" \
  "$JAVA_HOME/bin/keytool" \
  "$ANDROID_JAR" \
  "$BUILD_TOOLS/aapt2" \
  "$BUILD_TOOLS/d8" \
  "$BUILD_TOOLS/zipalign" \
  "$BUILD_TOOLS/apksigner"; do
  if [ ! -e "$required" ]; then
    echo "Missing required build tool: $required" >&2
    echo "Install JDK 17 and Android SDK platform 34/build-tools 34.0.0, or set JAVA_HOME/ANDROID_HOME." >&2
    exit 1
  fi
done

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex" \
  "$(dirname "$RELEASE_APK")" "$(dirname "$DELIVERY_APK")"

echo "Compiling Android resources..."
"$BUILD_TOOLS/aapt2" compile \
  --dir "$SRC_DIR/res" \
  -o "$BUILD_DIR/resources.zip"

echo "Linking APK resources and manifest..."
"$BUILD_TOOLS/aapt2" link \
  -o "$BUILD_DIR/app-unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$SRC_DIR/AndroidManifest.xml" \
  --java "$BUILD_DIR/gen" \
  --min-sdk-version 24 \
  --target-sdk-version 34 \
  --version-code 1 \
  --version-name 1.0 \
  "$BUILD_DIR/resources.zip"

echo "Compiling Java sources..."
find "$SRC_DIR/java" "$BUILD_DIR/gen" -name '*.java' > "$BUILD_DIR/sources.txt"
javac \
  -encoding UTF-8 \
  -source 8 \
  -target 8 \
  -classpath "$ANDROID_JAR" \
  -d "$BUILD_DIR/classes" \
  @"$BUILD_DIR/sources.txt"

echo "Creating classes.dex..."
find "$BUILD_DIR/classes" -name '*.class' > "$BUILD_DIR/classes.txt"
"$BUILD_TOOLS/d8" \
  --lib "$ANDROID_JAR" \
  --min-api 24 \
  --output "$BUILD_DIR/dex" \
  @"$BUILD_DIR/classes.txt"

(
  cd "$BUILD_DIR/dex"
  zip -q "$BUILD_DIR/app-unsigned.apk" classes.dex
)

echo "Aligning APK..."
"$BUILD_TOOLS/zipalign" -f -p 4 \
  "$BUILD_DIR/app-unsigned.apk" \
  "$BUILD_DIR/app-aligned.apk"

DEBUG_KEYSTORE="${DEBUG_KEYSTORE:-$APP_DIR/.debug.keystore}"
if [ ! -f "$DEBUG_KEYSTORE" ]; then
  echo "Generating local debug signing key..."
  keytool -genkeypair \
    -keystore "$DEBUG_KEYSTORE" \
    -storepass android \
    -keypass android \
    -alias androiddebugkey \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Android Debug,O=Smart Room Energy Saver,C=PK" >/dev/null
fi

echo "Signing debug APK..."
"$BUILD_TOOLS/apksigner" sign \
  --ks "$DEBUG_KEYSTORE" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out "$RELEASE_APK" \
  "$BUILD_DIR/app-aligned.apk"

cp "$RELEASE_APK" "$DELIVERY_APK"

echo "Verifying APK signature..."
"$BUILD_TOOLS/apksigner" verify --verbose "$RELEASE_APK"

echo
echo "Built: $RELEASE_APK"
echo "Copied: $DELIVERY_APK"
ls -lh "$RELEASE_APK" "$DELIVERY_APK"
sha256sum "$RELEASE_APK" "$DELIVERY_APK"
