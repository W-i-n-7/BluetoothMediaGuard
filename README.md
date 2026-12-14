# Bluetooth Media Guard

**[Download the latest APK](https://github.com/W-i-n-7/BluetoothMediaGuard/releases/latest)**

> **AI-generated project:** This entire project, including its code and documentation, was generated with AI. It has limited real-device testing. Review the code and use it at your own risk.

An Android Vector/Xposed module that stops supported Bluetooth devices from controlling media playback and volume. Choose which buttons to block and apply the rules to all devices, a blocklist, or all devices except an allowlist.

## Features

- Toggle play/pause, stop, next, previous, volume up, and volume down individually.
- Choose paired devices or enter a Bluetooth address manually.
- Restart the Bluetooth process from the app; follows your system's light or dark theme.
- Designed to leave phone-side controls available.

## Requirements

- Rooted Android device with [Vector](https://github.com/JingMatrix/Vector) and its required Zygisk setup.
- A compatible Bluetooth stack. Reported working on a Galaxy S23 Ultra (SM-S918B), Android 14 / One UI 6.1, with a JBL GO 2; other setups may behave differently.

## Installation

1. Install the APK. This is an Xposed module APK, **not** a Magisk or KernelSU module ZIP.
2. Enable Bluetooth Media Guard in Vector and set its scope to the system Bluetooth app, `com.android.bluetooth`.
3. Reboot or use **Restart Bluetooth** in the app to load the module. Restarting disconnects Bluetooth devices; avoid doing it during a call.
4. Open the app, grant root when requested, select the controls to block, and optionally configure a device rule. Test at a low volume.

## Important limitations

- If the module cannot identify which device sent a command, per-device rules allow it. Some Bluetooth stacks may not provide the sender for playback commands; these rules are not a security boundary.
- Some speakers change their own volume before the phone can restore it, causing a brief change or repeated pulsing while a button is held.
- Device rules are stored as deterministic hashes in Android global settings. They are not secret and may remain after uninstalling.
- If Bluetooth behaves unexpectedly, disable the module in Vector and reboot.

## Build

Requires JDK 17+, Android SDK Platform 34, Build Tools 34.0.0, and a POSIX shell with `zip`.

```sh
export ANDROID_HOME=/path/to/android-sdk
./build.sh
```

The APK is written to `build/BluetoothMediaGuard.apk`. The build script creates a local debug keystore if needed; keep it private. Builds signed with a different key cannot update an existing installation. Use your own secure release-signing process for published APKs.

This independent project is not affiliated with Google, Samsung, JBL, or Vector.
