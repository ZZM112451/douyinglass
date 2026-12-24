#!/bin/bash
# Build 耳机时光 without Gradle/Android Studio: javac + aapt2 + d8.
# Downloads JDK 17 and Android SDK pieces into ./tools on first run.
set -euo pipefail
cd "$(dirname "$0")"
KEYSTORE_PASS="${KEYSTORE_PASS:-change-me-please}"

if [ ! -x tools/jdk/bin/java ]; then
  echo "Downloading JDK 17..."
  mkdir -p tools/jdk
  curl -L --fail -o tools/jdk.tar.gz \
    "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse"
  tar -xzf tools/jdk.tar.gz -C tools/jdk --strip-components=1
fi
export JAVA_HOME="$PWD/tools/jdk"
export PATH="$JAVA_HOME/bin:$PATH"

SDK="$PWD/tools/android-sdk"
BT="$SDK/build-tools/34.0.0"
if [ ! -x "$BT/aapt2" ]; then
  echo "Downloading Android build-tools + platform 34..."
  mkdir -p "$BT" "$SDK/platforms"
  curl -L --fail -o tools/build-tools.zip \
    "https://dl.google.com/android/repository/build-tools_r34-linux.zip"
  curl -L --fail -o tools/platform.zip \
    "https://dl.google.com/android/repository/platform-34-ext7_r03.zip"
  rm -rf /tmp/earbud-bt && mkdir -p /tmp/earbud-bt
  unzip -q tools/build-tools.zip -d /tmp/earbud-bt
  cp -r /tmp/earbud-bt/android-14/* "$BT/"
  unzip -q tools/platform.zip -d "$SDK/platforms"
fi
ANDROID_JAR="$SDK/platforms/android-34/android.jar"

mkdir -p app/res/mipmap-xxxhdpi
base64 -d app/icon.b64 > app/res/mipmap-xxxhdpi/ic_launcher.png
cp app/res/mipmap-xxxhdpi/ic_launcher.png app/res/mipmap-xxxhdpi/ic_launcher_round.png
rm -rf build && mkdir -p build/classes build/dex build/res
"$BT/aapt2" compile --dir app/res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$ANDROID_JAR" \
  --manifest app/AndroidManifest.xml \
  --min-sdk-version 26 --target-sdk-version 34 build/res.zip

find app/src -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 \
  -bootclasspath "$ANDROID_JAR" -d build/classes @build/sources.txt

"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex \
  $(find build/classes -name '*.class')

cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

if [ ! -f keystore.jks ]; then
  keytool -genkeypair -keystore keystore.jks -alias earbud \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KEYSTORE_PASS" -keypass "$KEYSTORE_PASS" \
    -dname "CN=Earbud Time" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks keystore.jks \
  --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:$KEYSTORE_PASS" \
  --out earbud-tracker.apk build/aligned.apk
"$BT/apksigner" verify earbud-tracker.apk
ls -lh earbud-tracker.apk
echo "Done: earbud-tracker.apk"
