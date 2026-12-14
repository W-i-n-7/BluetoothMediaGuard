# Bluetooth Media Guard

A Vector / Xposed module that blocks Bluetooth devices from controlling media playback and volume on an Android phone.

Bluetooth Media Guard is useful when a speaker, headset, or other Bluetooth device has buttons that are pressed accidentally. It is designed to leave the phone's own playback and volume controls available.

> **Status: 4.0.** Media blocking has been reported working on a Samsung Galaxy S23 Ultra (SM-S918B), Android 14 / One UI 6.1, with a JBL GO 2. The per-device rules in 4.0-test1 were reported working. Other devices and Bluetooth stacks may behave differently.

## Features

- Blocks Bluetooth play, pause, stop, next, and previous media commands.
- Attempts to block volume changes initiated by Bluetooth devices.
- Includes a Samsung-specific hook for the AVRCP absolute-volume callback used by the tested One UI build.
- Scopes its hooks to the system Bluetooth app rather than individual media apps.
- Provides switches for play/pause, stop, next, previous, volume up, and volume down.
- Includes a root-powered button to request a Bluetooth process restart after an update.
- Follows the system light or dark theme automatically.
- Select a blocklist or allowlist of Bluetooth devices. The same control switches apply to all devices targeted by the rule.

## Requirements

- A rooted Android device with a working [Vector framework](https://github.com/JingMatrix/Vector) installation and its required Zygisk setup.
- The Vector manager app, to enable the module and select its scope.
- A compatible Bluetooth stack. The Samsung-specific volume hook is based on the tested One UI 6.1 implementation and is not guaranteed to work on other builds.

The APK declares Android 8.0 (API 26) as its minimum version, but **the declared minimum is not a compatibility guarantee**. Only the device and software combination listed above has been reported working.

## Installation

1. Install the Bluetooth Media Guard APK normally. This is an **Xposed module APK**, not a Magisk or KernelSU module ZIP.
2. Open Vector and enable **Bluetooth Media Guard**.
3. Set the module's scope to the system **Bluetooth** app, package `com.android.bluetooth`. You may need to display system apps in Vector. Do not select Bluetooth MIDI or Bluetooth Agent instead.
4. Reboot the phone so the Bluetooth process loads the module.
5. Open **Bluetooth Media Guard** from your launcher and grant root when prompted. Enable the switches for the commands you want to block.
6. Optionally configure **Device rule** and **Manage selected devices** as described below. Reconnect your Bluetooth audio device and test its controls at a low volume. Also check the phone's own playback and volume controls.

After installing or updating the module, reboot or use **Restart Bluetooth** in the app. Changing a switch is intended to affect the next Bluetooth command once this version is loaded; it does not normally need another restart. If Bluetooth does not return normally after a restart, reboot. Toggling Bluetooth or applying a scope change may not restart the existing Bluetooth process.

### Per-device rules

1. In **Manage selected devices**, choose paired devices or enter a Bluetooth address manually. Access to paired devices may require Bluetooth/Nearby devices permission; if access is unavailable, use manual entry. The app does not scan for devices.
2. Choose a **Device rule**:
   - **All devices:** apply enabled switches to every supported device (default, preserving the old behavior).
   - **Block only selected devices (blocklist):** apply enabled switches only to selected devices.
   - **Block all except selected devices (allowlist):** apply enabled switches to devices outside the selected list.
3. Changes are intended to take effect with the next command after saving. Root access is required to save them. Restart Bluetooth or reboot after installing a new APK, then test selected and unselected devices separately.

An empty blocklist blocks no devices; an empty allowlist targets all **identifiable** devices. You can deselect an individual device in the paired-device chooser. A manually entered device that is not shown in the paired list cannot yet be removed individually; **Clear selected devices** removes the entire list without unpairing anything.

**Important:** In either restricted mode, commands whose sender cannot be identified are **allowed** rather than attributed to the wrong device. The playback hook depends on a device-bearing callback being available on the same thread; it may not be available on a given Bluetooth stack, so per-device play/pause and track blocking may not work even when all-device blocking works. The Samsung volume hook uses the address supplied by its callback. LE Audio group events may lack a device address. These rules are not a security boundary.

### Restart only the Bluetooth process

The app provides a **Restart Bluetooth** button with a confirmation prompt. As an alternative, a root shell can request a restart of the Bluetooth process:

```sh
kill $(pidof com.android.bluetooth)
```

This disconnects Bluetooth devices and can interrupt active audio or calls. If Bluetooth does not return normally, reboot. Avoid doing this during a call or another critical task.

## How it works

The module intercepts Bluetooth-originated media-key dispatch within the Bluetooth app process. On the tested Samsung build, it also intercepts incoming AVRCP absolute-volume updates before they are applied to the phone and attempts to send the current volume back to the Bluetooth device.

The module also contains fallback hooks for other Android AVRCP and LE Audio volume paths. Those paths have not been comprehensively tested across devices or vendors.

## Limitations

- **Speaker volume can briefly change.** Some devices change their own amplifier volume before notifying Android. The module can attempt to restore the previous level afterward, but it cannot necessarily prevent that initial change. Holding a volume button on the tested JBL GO 2 causes repeated brief changes and resets.
- A Bluetooth device may ignore the volume resynchronization request or use an independent hardware volume that Android cannot control.
- Automatic headset features, such as wear-detection pause, may send the same commands as physical buttons and can be blocked too.
- Different manufacturers may use different Bluetooth implementations, method signatures, or native paths. Some controls may bypass the hooks.
- Volume direction is inferred from the requested and current absolute volume. If only one direction is selected and the current volume cannot be read, the Samsung hook allows the request rather than blocking the wrong direction.
- Switches and device rules are stored in Android global settings so the app and Bluetooth process can both read them. Device entries are deterministic SHA-256 hashes of `btmediaguard:v1:` plus the uppercase Bluetooth address, not raw addresses. These hashes are pseudonymous, not secret: other apps may read them, link them or derive them from candidate addresses. Device names and raw addresses are displayed locally but are not written to global settings or intentionally logged. Settings can remain after uninstall; root is used to save changes.
- Device addresses or callback behavior can vary across devices and reconnects, so selected-device matching is not guaranteed.
- Test phone-side controls and volume behavior after installation and after reconnecting a device. If Bluetooth becomes unstable or volume behaves unexpectedly, disable the module in Vector and reboot.

## Build from source

### Prerequisites

- JDK 17 or newer, including `javac` and `keytool`
- Android SDK Platform 34
- Android SDK Build Tools 34.0.0
- A POSIX-compatible shell and `zip`
- `ANDROID_HOME` pointing to the Android SDK directory

From the project root:

```sh
export ANDROID_HOME=/path/to/android-sdk
./build.sh
```

The signed APK is written to:

```text
build/BluetoothMediaGuard.apk
```

The script creates a local **debug** keystore named `btguard-debug.keystore` if one does not exist. Keep your signing key private and do not commit it. APKs signed with different keys cannot be installed over one another; uninstalling the existing APK may be necessary. Use an appropriate private release-signing process for published releases.

After building, run the mock policy, theme, and Samsung callback tests with `./tests/run-simulation.sh`. These simulations do not replace testing on a real device.

The `stubs/` directory contains compile-time Xposed API signatures. These stubs are not packaged in the APK; the framework supplies the API at runtime.

## Troubleshooting

### The module is enabled but nothing happens

1. Confirm the scope is `com.android.bluetooth`.
2. Restart the Bluetooth process or reboot after installing or updating the APK.
3. Confirm that Vector itself is active and that the Bluetooth audio device is connected.
4. Open the app, check the switches, and allow root access when requested.
5. Check Vector's logs for `BtMediaGuard` messages.

On setups that store Vector logs under `/data/adb/lspd/log`, run this from a root shell:

```sh
grep 'BtMediaGuard:' /data/adb/lspd/log/modules_*.log | tail -50
```

On the tested Samsung build, `installed Samsung AVRCP volume hook` indicates that the Samsung-specific hook was installed. `blocked Samsung AVRCP volume` indicates that it intercepted an incoming volume update. `remote resync unavailable` means the phone-side update was blocked but the attempt to restore the speaker's volume failed. Log locations and behavior may vary by Vector version; review logs for private information before sharing them.

### Device filtering does not affect playback

In Vector's module logs, look for `device media origin hooks installed=` after restarting Bluetooth. A count of zero means no matching origin callback was found; even a nonzero count does not guarantee the callback carries the actual event synchronously. `device rule allowed a command: source unknown or settings unavailable` means a command was allowed because the sender or settings could not be determined. Volume and playback use different paths, so test both. Do not share private logs without reviewing them.

### Phone controls stop working or Bluetooth behaves unexpectedly

Disable Bluetooth Media Guard in Vector and reboot. If needed, uninstall the APK after disabling it. Avoid using other modules that hook the same Bluetooth controls while troubleshooting.

### Remove saved settings

The global settings can remain after uninstalling the app. To remove the module settings, run the following **in a root shell**:

```sh
for key in btmediaguard_play_pause btmediaguard_stop btmediaguard_next btmediaguard_previous btmediaguard_volume_up btmediaguard_volume_down btmediaguard_device_mode btmediaguard_device_hashes; do
  settings delete global "$key"
done
```

With no stored values, the module defaults to blocking each listed control for all supported devices.

## Disclaimer

This is an independent, experimental project. It is not affiliated with Samsung, JBL, Google, or Vector. Modifying system-process behavior carries risk; keep a recovery method available and use the module at your own discretion.
