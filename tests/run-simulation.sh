#!/bin/sh
set -eu
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}"
PLATFORM="$ANDROID_HOME/platforms/android-34/android.jar"
[ -d build/classes ] && [ -d build/stubs ] || { echo 'Run ./build.sh first' >&2; exit 1; }
mkdir -p build/simclasses
javac -encoding UTF-8 --release 8 -cp "build/classes:build/stubs:$PLATFORM" -d build/simclasses $(find tests/simulation -name '*.java')
java -cp "build/simclasses:build/classes:build/stubs:$PLATFORM" org.hdun.btmediaguard.Simulation
