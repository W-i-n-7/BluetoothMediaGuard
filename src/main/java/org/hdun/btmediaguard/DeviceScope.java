package org.hdun.btmediaguard;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.provider.Settings;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import android.util.Log;

/** Device filtering. Hashes are pseudonymous, not secret; no raw addresses are stored in Settings. */
final class DeviceScope {
    static final String MODE_KEY = "btmediaguard_device_mode";
    static final String LIST_KEY = "btmediaguard_device_hashes";
    static final int ALL = 0, ONLY_SELECTED = 1, EXCEPT_SELECTED = 2;
    private static final ThreadLocal<ArrayDeque<String>> ORIGINS = new ThreadLocal<>();
    private static final AtomicBoolean UNKNOWN_LOGGED = new AtomicBoolean();
    private DeviceScope() {}

    static String normalize(String address) {
        if (address == null) return null;
        String a = address.trim().toUpperCase(Locale.ROOT);
        return a.matches("[0-9A-F]{2}(:[0-9A-F]{2}){5}") ? a : null;
    }
    static String addressFrom(Object candidate) {
        try {
            if (candidate instanceof BluetoothDevice) return normalize(((BluetoothDevice) candidate).getAddress());
            if (candidate instanceof String) return normalize((String) candidate);
            if (candidate instanceof byte[] && ((byte[]) candidate).length == 6) {
                byte[] bytes = (byte[]) candidate; StringBuilder out = new StringBuilder();
                for (int i = 0; i < bytes.length; i++) {
                    if (i != 0) out.append(':');
                    out.append(String.format(Locale.ROOT, "%02X", bytes[i] & 0xff));
                }
                return normalize(out.toString());
            }
        } catch (Throwable ignored) {}
        return null;
    }
    static String hashAddress(String address) {
        String normalized = normalize(address); if (normalized == null) return null;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(("btmediaguard:v1:" + normalized).getBytes("UTF-8"));
            StringBuilder out = new StringBuilder(64);
            for (byte b : digest) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            return out.toString();
        } catch (Exception e) { return null; }
    }
    static Set<String> parseHashes(String value) {
        Set<String> out = new HashSet<>();
        if (value == null || value.isEmpty() || value.equals("none")) return out;
        for (String h : value.split(",", -1)) {
            if (!h.matches("[0-9a-f]{64}")) return null;
            out.add(h);
        }
        return out;
    }
    static String serialize(Set<String> values) {
        java.util.TreeSet<String> sorted = new java.util.TreeSet<>(values);
        if (sorted.isEmpty()) return "none";
        StringBuilder s = new StringBuilder();
        for (String h : sorted) {
            if (!h.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("invalid hash");
            if (s.length() > 0) s.append(','); s.append(h);
        }
        return s.toString();
    }
    static void pushOrigin(Object[] args) {
        String address = null;
        if (args != null) for (Object value : args) { address = addressFrom(value); if (address != null) break; }
        ArrayDeque<String> stack = ORIGINS.get();
        if (stack == null) { stack = new ArrayDeque<>(); ORIGINS.set(stack); }
        stack.push(address == null ? "" : address);
    }
    static void popOrigin() {
        ArrayDeque<String> stack = ORIGINS.get();
        if (stack == null || stack.isEmpty()) return;
        stack.pop(); if (stack.isEmpty()) ORIGINS.remove();
    }
    static String currentOrigin() {
        ArrayDeque<String> stack = ORIGINS.get();
        return stack == null || stack.isEmpty() || stack.peek().isEmpty() ? null : stack.peek();
    }
    static boolean shouldBlock(Object receiver, String address) {
        try {
            Context context = Policy.resolveContext(receiver);
            if (context == null) return false;
            int mode = Settings.Global.getInt(context.getContentResolver(), MODE_KEY, ALL);
            if (mode == ALL) return true;
            if (mode != ONLY_SELECTED && mode != EXCEPT_SELECTED) return false;
            String normalized = normalize(address);
            if (normalized == null) {
                if (UNKNOWN_LOGGED.compareAndSet(false, true))
                    Log.i("BtMediaGuard", "device source unknown; restricted rule allows the command");
                return false;
            }
            Set<String> selected = parseHashes(Settings.Global.getString(context.getContentResolver(), LIST_KEY));
            if (selected == null) return false;
            String hash = hashAddress(normalized); if (hash == null) return false;
            return mode == ONLY_SELECTED ? selected.contains(hash) : !selected.contains(hash);
        } catch (Throwable ignored) { return false; }
    }
}
