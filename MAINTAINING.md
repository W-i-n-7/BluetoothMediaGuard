# Bluetooth Media Guard — maintenance notes

These notes describe the 4.0 project and the build and release workflow. The entire project, including its code and documentation, is AI-generated and has limited real-device testing.

## Project status

- Package: `org.hdun.btmediaguard`.
- Version 4.0: `versionCode` 8; minimum Android API 26; target API 28; built with SDK 34.
- Reported working: Galaxy S23 Ultra (SM-S918B), Android 14 / One UI 6.1, using a JBL GO 2. The user also confirmed per-device filtering in 4.0-test1. Compatibility on other stacks is not established.
- The app is a Vector/Xposed module APK, not a Magisk or KernelSU module ZIP. Scope it to the system app `com.android.bluetooth`.
- UI: separate switches for play/pause, stop, next, previous, volume up, and volume down; device blocklist/allowlist; a root-powered Bluetooth restart button; system light/dark theme.

## Repository structure

- `src/main/AndroidManifest.xml`: package, version, permissions and Xposed metadata.
- `src/main/assets/xposed_init`: legacy Xposed module entry point.
- `src/main/java/org/hdun/btmediaguard/BtGuard.java`: Bluetooth-process hooks and logging.
- `Policy.java`: control switches, key mapping and volume-direction policy.
- `DeviceScope.java`: device modes, address normalization and pseudonymous device hashes.
- `MainActivity.java`: app UI, paired-device selection, settings writes and Bluetooth restart.
- `ThemePalette.java`: system-following light/dark palette.
- `src/main/res/`: Android resources, including Xposed scope.
- `stubs/`: compile-time Xposed API signatures; the real API is provided by the framework at runtime.
- `tests/run-simulation.sh` and `tests/simulation/`: host-side mock tests. These do not replace device tests.
- `build.sh`: compiles, packages, aligns, signs and verifies the APK without Gradle.

Commit `src/`, `stubs/`, `tests/`, `build.sh`, the public `README.md` and `.gitignore`. Do **not** commit `build/`, APKs or signing keys. GitHub's Android `.gitignore` preset covers `build/`, APKs, `.keystore` and `.jks`; also ignore `*.p12`, `*.pfx`, `*.pk8` and `*.key`. Ignore rules do not remove files already tracked or exposed in history.

## Dependencies on Kubuntu

```bash
sudo apt update
sudo apt install openjdk-17-jdk zip unzip
# Optional: sudo apt install adb
```

Install Android SDK Platform 34 and Build Tools 34.0.0 with Android Studio's SDK Manager or the [Android command-line tools](https://developer.android.com/studio). With the command-line tools already installed:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"  # Adjust to the local SDK path.
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
  "platforms;android-34" "build-tools;34.0.0"
```

## Build and test

From the repository root:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
./build.sh
./tests/run-simulation.sh
```

The script produces `build/BluetoothMediaGuard.apk` and the aligned unsigned input `build/aligned.apk`. It removes and recreates `build/` on each run. The script creates `btguard-debug.keystore` if absent and signs with a hardcoded debug alias and password; it is not a secure release-signing setup. Never commit the keystore.

For a separate private release key, sign the aligned file **after** running the build. `apksigner` will prompt for its password:

```bash
"$ANDROID_HOME/build-tools/34.0.0/apksigner" sign \
  --ks "$HOME/.android/btmediaguard/release.p12" \
  --ks-key-alias btguard-release \
  --out build/BluetoothMediaGuard-release.apk \
  build/aligned.apk

"$ANDROID_HOME/build-tools/34.0.0/apksigner" verify --verbose --print-certs \
  build/BluetoothMediaGuard-release.apk
```

Adjust the keystore path and alias. Protect and back up the key and password; do not put either in the repository. The original test/build key was supplied separately to the owner. Its default password is weak, so the file itself must be protected. Use the same signing identity for updates: an APK signed with a different key cannot normally update the existing installation, so changing keys requires uninstalling the old app and may remove app data. Global settings can remain after uninstall.

## Release checklist

1. Update `versionName` and increment `versionCode` in `src/main/AndroidManifest.xml`. For 4.0, the user requested test names (`4.0-test1`, etc.) until the feature was confirmed, followed by `4.0`.
2. Build, run the simulations and verify the APK certificate. Test on real hardware; simulations only cover mocked behavior.
3. Install or update the APK, enable the module in Vector, select `com.android.bluetooth`, and reboot or use the app's **Restart Bluetooth** button. The restart disconnects devices; avoid it during calls.
4. Test each switch, phone-side controls, selected and unselected devices, both device-list modes, reconnect behavior, light/dark themes and volume at a low level. Test playback and volume separately.
5. Publish the signed APK as a GitHub Release asset. The public README can link to the latest release page with `../../releases/latest`. Keep the AI-generated disclosure prominent.

## Behavior and limitations

- Default mode targets all supported devices; switches default to enabled when settings are absent. Blocklist targets only selected devices; allowlist targets all except selected devices. Empty blocklist targets none; empty allowlist targets all identifiable devices.
- In restricted modes, commands from an unknown sender are allowed rather than attributed to the wrong device. Playback origin detection depends on the device-bearing callback and synchronous execution; some stacks may not expose a usable origin. These rules are not a security boundary.
- Samsung's AVRCP volume path intercepts `AvrcpNativeInterface.setVolume(String, int, boolean)` and tries to restore the prior volume. A speaker can change its own volume before receiving the correction, producing brief pulsing when a button is held. Other AVRCP/LE paths are less tested; LE group events can lack a device address.
- The GUI saves values using root `settings put global`; the Bluetooth process reads them on subsequent commands. Switches and device modes are non-secret global settings. Device addresses are stored as deterministic SHA-256 hashes, not raw addresses; hashes remain linkable/guessable and are not secret. Settings may survive uninstall. Paired-device access may require Bluetooth/Nearby devices permission; manual address entry is available. A manually entered device not shown in the paired list cannot be removed individually; clearing the list removes all selections.
- Keep phone-originated changes and Bluetooth connection synchronization in mind when changing volume hooks; broad interception may block legitimate actions. Disabling the module and rebooting is the fallback if Bluetooth behaves unexpectedly.

## Troubleshooting

Confirm module enablement and the `com.android.bluetooth` scope, then restart Bluetooth or reboot after installing an update. Toggling a scope or pressing apply does not necessarily restart the already-running Bluetooth process.

On the tested setup, logs are in Vector/LSPosed's module logs. From `adb shell` followed by `su`:

```sh
grep 'BtMediaGuard:' /data/adb/lspd/log/modules_*.log | tail -100
```

Look for module loading, Samsung volume hook installation, blocked events, and `device media origin hooks installed=`. A zero origin-hook count means no matching callback was found; a nonzero count alone does not guarantee origin detection. Log locations can vary; review logs for private information before sharing.

The app has a restart button. If needed, from a root shell:

```sh
kill $(pidof com.android.bluetooth)
```

This disconnects Bluetooth devices and interrupts active audio or calls. If Bluetooth does not recover, reboot.
