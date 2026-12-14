package org.hdun.btmediaguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Launcher controls. Settings are saved via su; no app-level secure-settings permission. */
public final class MainActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<Switch> switches = new ArrayList<>();
    private TextView status;
    private Button restart, modeButton, devicesButton;
    private boolean changingProgrammatically;
    private int ink, muted, green;
    private ThemePalette palette;

    @Override protected void onCreate(Bundle saved) {
        palette = ThemePalette.forUiMode(getResources().getConfiguration().uiMode);
        setTheme(palette.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(saved);
        ink = palette.ink; muted = palette.muted; green = palette.accent;
        getWindow().setStatusBarColor(palette.background);
        getWindow().setNavigationBarColor(palette.background);
        getWindow().getDecorView().setSystemUiVisibility(palette.dark ? 0 :
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(palette.background);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(28));
        scroll.addView(root);
        setContentView(scroll);

        TextView title = text("Bluetooth Media Guard", 30, ink, true);
        title.setPadding(0, dp(8), 0, dp(8));
        root.addView(title);
        TextView subtitle = text("Choose which Bluetooth commands to block. Phone controls are not directly blocked.", 15, muted, false);
        subtitle.setLineSpacing(dp(3), 1f);
        root.addView(subtitle);

        TextView label = text("BLOCK BLUETOOTH CONTROLS", 11, green, true);
        label.setPadding(0, dp(24), 0, dp(9)); root.addView(label);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(3), dp(16), dp(3));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(palette.surface); bg.setCornerRadius(dp(16));
        card.setBackground(bg); root.addView(card);
        addSwitch(card, "Play / pause", Policy.PLAY);
        addSwitch(card, "Stop", Policy.STOP);
        addSwitch(card, "Next track", Policy.NEXT);
        addSwitch(card, "Previous track", Policy.PREVIOUS);
        addSwitch(card, "Volume up", Policy.VOLUME_UP);
        addSwitch(card, "Volume down", Policy.VOLUME_DOWN);

        TextView devicesLabel = text("DEVICE RULE", 11, green, true);
        devicesLabel.setPadding(0, dp(24), 0, dp(9)); root.addView(devicesLabel);
        modeButton = new Button(this);
        modeButton.setAllCaps(false); modeButton.setTextColor(ink);
        root.addView(modeButton, new LinearLayout.LayoutParams(-1, dp(54)));
        modeButton.setOnClickListener(v -> chooseDeviceMode());
        devicesButton = new Button(this);
        devicesButton.setAllCaps(false); devicesButton.setText("Manage selected devices"); devicesButton.setTextColor(ink);
        root.addView(devicesButton, new LinearLayout.LayoutParams(-1, dp(54)));
        devicesButton.setOnClickListener(v -> manageDevices());
        updateModeSummary();
        TextView scopeNote = text("Device rules apply to the switches above. When the source device cannot be identified, restricted rules allow the command.", 13, muted, false);
        scopeNote.setLineSpacing(dp(2), 1f); scopeNote.setPadding(0, dp(9), 0, 0); root.addView(scopeNote);

        TextView notes = text("Changes apply on the next Bluetooth command. Root access is required to save changes and restart Bluetooth.", 13, muted, false);
        notes.setLineSpacing(dp(2), 1f); notes.setPadding(0, dp(16), 0, dp(8)); root.addView(notes);
        status = text("Ready", 13, green, false); status.setPadding(0, dp(3), 0, dp(12)); root.addView(status);
        restart = new Button(this);
        restart.setText("Restart Bluetooth"); restart.setAllCaps(false);
        restart.setTextColor(palette.buttonText); restart.setTextSize(15); restart.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable buttonBg = new GradientDrawable(); buttonBg.setColor(palette.button); buttonBg.setCornerRadius(dp(12));
        restart.setBackground(buttonBg); restart.setMinHeight(dp(52));
        root.addView(restart, new LinearLayout.LayoutParams(-1, dp(54)));
        restart.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Restart Bluetooth?")
            .setMessage("Connected Bluetooth devices will disconnect. Avoid restarting during a call. If Bluetooth does not return, reboot your phone.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restart", (dialog, which) -> restartBluetooth())
            .show());
        TextView foot = text("After installing or updating the module, restart Bluetooth or reboot to load the new version.", 12, muted, false);
        foot.setLineSpacing(dp(2), 1f); foot.setPadding(0, dp(14), 0, 0); root.addView(foot);
    }
    private void addSwitch(LinearLayout parent, String title, String key) {
        Switch control = new Switch(this);
        control.setText(title); control.setTextSize(16); control.setTextColor(ink);
        control.setGravity(Gravity.CENTER_VERTICAL); control.setPadding(0, dp(14), 0, dp(14));
        control.setChecked(Policy.read(this, key));
        control.setContentDescription("Block " + title);
        parent.addView(control, new LinearLayout.LayoutParams(-1, -2));
        switches.add(control);
        control.setOnCheckedChangeListener((button, checked) -> {
            if (changingProgrammatically) return;
            saveSetting(button, key, checked);
        });
    }
    private void saveSetting(CompoundButton control, String key, boolean value) {
        setBusy(true, "Saving…");
        worker.execute(() -> {
            String v = value ? "1" : "0";
            // key is a compile-time constant; values are restricted to 0 or 1.
            String command = "settings put global " + key + " " + v + " && [ \"$(settings get global " + key + ")\" = \"" + v + "\" ]";
            Result result = runRoot(command);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (!result.ok) {
                    changingProgrammatically = true; control.setChecked(!value); changingProgrammatically = false;
                    setBusy(false, "Could not save. Grant root access and try again.");
                } else setBusy(false, "Saved. The next Bluetooth command uses this setting.");
            });
        });
    }
    private int getDeviceMode() {
        try { return Settings.Global.getInt(getContentResolver(), DeviceScope.MODE_KEY, DeviceScope.ALL); }
        catch (Throwable e) { return -1; }
    }
    private Set<String> getDeviceHashes() {
        try { return DeviceScope.parseHashes(Settings.Global.getString(getContentResolver(), DeviceScope.LIST_KEY)); }
        catch (Throwable e) { return null; }
    }
    private void updateModeSummary() {
        int mode = getDeviceMode();
        Set<String> hashes = getDeviceHashes();
        String label = mode == DeviceScope.ALL ? "All devices" :
            mode == DeviceScope.ONLY_SELECTED ? "Only selected" :
            mode == DeviceScope.EXCEPT_SELECTED ? "All except selected" : "Unavailable";
        modeButton.setText("Device rule: " + label + (hashes == null ? "" : "  ·  " + hashes.size() + " selected"));
    }
    private void chooseDeviceMode() {
        String[] options = {"All devices", "Block only selected devices (blocklist)", "Block all except selected devices (allowlist)"};
        int current = getDeviceMode();
        new AlertDialog.Builder(this).setTitle("Choose device rule")
            .setSingleChoiceItems(options, current >= 0 && current <= 2 ? current : -1, (dialog, which) -> {
                dialog.dismiss();
                saveDeviceSetting(DeviceScope.MODE_KEY, Integer.toString(which), "Device rule saved.");
            }).setNegativeButton("Cancel", null).show();
    }
    private void manageDevices() {
        String[] options = {"Choose paired devices", "Add Bluetooth address manually", "Clear selected devices"};
        new AlertDialog.Builder(this).setTitle("Manage selected devices")
            .setItems(options, (dialog, which) -> {
                if (which == 0) showPairedDevices();
                else if (which == 1) showManualAddress();
                else new AlertDialog.Builder(this).setTitle("Clear selected devices?")
                    .setMessage("This removes all saved device selections. It does not unpair devices.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear", (d, w) -> saveDeviceSetting(DeviceScope.LIST_KEY, "none", "Device list cleared."))
                    .show();
            }).setNegativeButton("Close", null).show();
    }
    private void showPairedDevices() {
        try {
            BluetoothManager manager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null) { showInfo("Bluetooth unavailable", "This phone did not provide a Bluetooth adapter."); return; }
            List<BluetoothDevice> devices = new ArrayList<>(adapter.getBondedDevices());
            devices.removeIf(device -> DeviceScope.normalize(device.getAddress()) == null);
            if (devices.isEmpty()) { showInfo("No paired devices", "Turn Bluetooth on and pair a device, or add its Bluetooth address manually."); return; }
            Set<String> saved = getDeviceHashes();
            if (saved == null) { showInfo("Device list unavailable", "Clear the selected list, then try again."); return; }
            Collections.sort(devices, Comparator.comparing(d -> {
                try { String name = d.getName(); return name == null ? "" : name.toLowerCase(java.util.Locale.ROOT); }
                catch (Throwable e) { return ""; }
            }));
            String[] labels = new String[devices.size()]; String[] hashes = new String[devices.size()]; boolean[] selected = new boolean[devices.size()];
            for (int i = 0; i < devices.size(); i++) {
                BluetoothDevice device = devices.get(i);
                String address = DeviceScope.normalize(device.getAddress());
                hashes[i] = DeviceScope.hashAddress(address);
                String name = device.getName();
                labels[i] = (name == null || name.trim().isEmpty() ? "Unnamed device" : name) + "\n" + (address == null ? "Address unavailable" : address);
                selected[i] = hashes[i] != null && saved.contains(hashes[i]);
            }
            new AlertDialog.Builder(this).setTitle("Select paired devices")
                .setMultiChoiceItems(labels, selected, (dialog, which, checked) -> selected[which] = checked)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    Set<String> next = new HashSet<>(saved);
                    for (int i = 0; i < hashes.length; i++) {
                        if (hashes[i] == null) continue;
                        if (selected[i]) next.add(hashes[i]); else next.remove(hashes[i]);
                    }
                    saveDeviceList(next);
                }).show();
        } catch (SecurityException e) {
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 301);
            } else showInfo("Bluetooth access needed", "Allow Nearby devices access, or add the Bluetooth address manually.");
        } catch (Throwable e) { showInfo("Could not load paired devices", "Try again with Bluetooth on, or add the Bluetooth address manually."); }
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode != 301) return;
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) showPairedDevices();
        else showInfo("Bluetooth access not granted", "You can still add a Bluetooth address manually.");
    }
    private void showManualAddress() {
        EditText input = new EditText(this);
        input.setSingleLine(true); input.setHint("AA:BB:CC:DD:EE:FF"); input.setTextColor(ink);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Add Bluetooth address")
            .setMessage("Enter the device's Bluetooth address. Only a hash is stored; addresses are not logged.")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Add", null).create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String hash = DeviceScope.hashAddress(input.getText().toString());
            if (hash == null) { input.setError("Use AA:BB:CC:DD:EE:FF format"); return; }
            Set<String> saved = getDeviceHashes();
            if (saved == null) { input.setError("Clear the selected list before adding devices"); return; }
            saved.add(hash); dialog.dismiss(); saveDeviceList(saved);
        }));
        dialog.show();
    }
    private void saveDeviceList(Set<String> hashes) {
        if (hashes.size() > 100) { showInfo("Too many devices", "Select no more than 100 devices."); return; }
        try { saveDeviceSetting(DeviceScope.LIST_KEY, DeviceScope.serialize(hashes), "Device list saved."); }
        catch (Throwable e) { showInfo("Invalid device list", "Clear the selected list and try again."); }
    }
    private void saveDeviceSetting(String key, String value, String success) {
        // Defense in depth: only the two known keys and shell-safe generated values are permitted.
        if (!(key.equals(DeviceScope.MODE_KEY) || key.equals(DeviceScope.LIST_KEY)) || !value.matches("[a-z0-9,]+")) {
            showInfo("Could not save", "The device rule was invalid."); return;
        }
        setBusy(true, "Saving…");
        worker.execute(() -> {
            String command = "settings put global " + key + " " + value + " && [ \"$(settings get global " + key + ")\" = \"" + value + "\" ]";
            Result result = runRoot(command);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                updateModeSummary();
                setBusy(false, result.ok ? success : "Could not save. Grant root access and try again.");
            });
        });
    }
    private void showInfo(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK", null).show();
    }

    private void restartBluetooth() {
        setBusy(true, "Requesting Bluetooth restart…");
        worker.execute(() -> {
            Result result = runRoot("pids=$(pidof com.android.bluetooth); [ -n \"$pids\" ] || exit 3; kill $pids");
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false, result.ok ? "Restart requested. Reconnect your Bluetooth device." : "Restart failed. Grant root access or reboot instead.");
            });
        });
    }
    private void setBusy(boolean busy, String message) {
        for (Switch control : switches) control.setEnabled(!busy);
        restart.setEnabled(!busy); restart.setAlpha(busy ? 0.6f : 1f);
        modeButton.setEnabled(!busy); devicesButton.setEnabled(!busy);
        status.setText(message);
    }
    private Result runRoot(String command) {
        try {
            Process p = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            try (InputStream in = p.getInputStream(); ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                byte[] bytes = new byte[512]; int n;
                while ((n = in.read(bytes)) != -1) { if (buffer.size() < 4096) buffer.write(bytes, 0, Math.min(n, 4096 - buffer.size())); }
            }
            return new Result(p.waitFor() == 0);
        } catch (Exception e) { return new Result(false); }
    }
    private static final class Result { final boolean ok; Result(boolean ok) { this.ok = ok; } }
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    @Override protected void onDestroy() { super.onDestroy(); worker.shutdown(); }
}
