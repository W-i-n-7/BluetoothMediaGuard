package org.hdun.btmediaguard;

import android.app.Application;
import android.content.Context;
import android.provider.Settings;

/** Settings are non-secret global toggles, read by the Bluetooth process. */
public final class Policy {
    public static final String PLAY = "btmediaguard_play_pause";
    public static final String STOP = "btmediaguard_stop";
    public static final String NEXT = "btmediaguard_next";
    public static final String PREVIOUS = "btmediaguard_previous";
    public static final String VOLUME_UP = "btmediaguard_volume_up";
    public static final String VOLUME_DOWN = "btmediaguard_volume_down";
    private Policy() {}

    // Fail open if the Bluetooth process cannot obtain a context or read settings.
    static boolean enabled(String key) { return enabled(key, null); }
    static boolean enabled(String key, Object receiver) {
        if (key == null) return false;
        try {
            Context context = resolveContext(receiver);
            return context != null && Settings.Global.getInt(context.getContentResolver(), key, 1) == 1;
        } catch (Throwable e) { return false; }
    }
    static Context resolveContext(Object receiver) {
        Context context = contextFrom(receiver);
        if (context == null) {
            try {
                Class<?> at = Class.forName("android.app.ActivityThread");
                context = (Application) at.getMethod("currentApplication").invoke(null);
            } catch (Throwable ignored) {}
        }
        return context;
    }
    private static Context contextFrom(Object receiver) {
        if (receiver instanceof Context) return (Context) receiver;
        if (receiver == null) return null;
        String[] names = {"mContext", "mApplicationContext", "mAvrcpService", "mService"};
        for (String name : names) {
            Class<?> c = receiver.getClass();
            while (c != null) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField(name); f.setAccessible(true);
                    Object value = f.get(receiver);
                    if (value instanceof Context) return (Context) value;
                    break;
                } catch (NoSuchFieldException e) { c = c.getSuperclass(); }
                catch (Throwable e) { break; }
            }
        }
        return null;
    }
    public static boolean read(Context context, String key) {
        try { return Settings.Global.getInt(context.getContentResolver(), key, 1) == 1; }
        catch (Throwable e) { return false; }
    }
    static String forAndroidKey(int key) {
        switch (key) {
            case 24: return VOLUME_UP;
            case 25: return VOLUME_DOWN;
            case 79: case 85: case 126: case 127: return PLAY;
            case 86: return STOP;
            case 87: return NEXT;
            case 88: return PREVIOUS;
            default: return null;
        }
    }
    static String forAvrcpKey(int key) {
        switch (key) {
            case 0x41: case 24: return VOLUME_UP;
            case 0x42: case 25: return VOLUME_DOWN;
            case 0x44: case 0x46: case 79: case 85: case 126: case 127: return PLAY;
            case 0x45: case 86: return STOP;
            case 0x4b: case 87: return NEXT;
            case 0x4c: case 88: return PREVIOUS;
            default: return null;
        }
    }
    static boolean blocksDirection(int requested, int current, boolean up, boolean down) {
        if (requested > current) return up;
        if (requested < current) return down;
        return false;
    }
}
