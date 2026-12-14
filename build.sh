#!/bin/sh
# Build using an installed Android platform 34 and build-tools 34.0.0.
set -eu
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}"
BT="$ANDROID_HOME/build-tools/34.0.0"; PLATFORM="$ANDROID_HOME/platforms/android-34/android.jar"
[ -f "$PLATFORM" ] && [ -x "$BT/aapt2" ] || { echo 'Install Android platform 34 and build-tools 34.0.0' >&2; exit 1; }
rm -rf build; mkdir -p build/stubs build/classes build/dex build/res
javac -encoding UTF-8 --release 8 -d build/stubs $(find stubs -name '*.java')
javac -encoding UTF-8 --release 8 -cp "$PLATFORM:build/stubs" -d build/classes $(find src/main/java -name '*.java')
"$BT/aapt2" compile --dir src/main/res -o build/res.zip
"$BT/aapt2" link -I "$PLATFORM" --manifest src/main/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 28 -A src/main/assets -o build/unsigned.apk build/res.zip
"$BT/d8" --min-api 26 --lib "$PLATFORM" --classpath build/stubs --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f btguard-debug.keystore ]; then keytool -genkeypair -keystore btguard-debug.keystore -storepass android -keypass android -alias btguard -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Bluetooth Media Guard Debug' >/dev/null 2>&1; fi
"$BT/apksigner" sign --ks btguard-debug.keystore --ks-pass pass:android --key-pass pass:android --out build/BluetoothMediaGuard.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/BluetoothMediaGuard.apk
printf '\nBuilt build/BluetoothMediaGuard.apk\n'
