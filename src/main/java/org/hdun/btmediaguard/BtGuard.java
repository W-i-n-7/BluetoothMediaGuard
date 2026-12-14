package org.hdun.btmediaguard;

import android.bluetooth.BluetoothDevice;
import android.media.AudioManager;
import android.util.Log;
import android.view.KeyEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Blocks Bluetooth-originated media commands without hooking applications or system_server. */
public final class BtGuard implements IXposedHookLoadPackage {
    private static final String TAG = "BtMediaGuard: ";
    private static final ThreadLocal<Integer> restoreAvrcp = new ThreadLocal<>();
    private static final java.util.concurrent.atomic.AtomicBoolean missingOriginLogged = new java.util.concurrent.atomic.AtomicBoolean();
    private static void log(String msg) { Log.i("BtMediaGuard", msg); XposedBridge.log(TAG + msg); }

    private static boolean deviceRuleAllowsBlock(Object receiver, String address) {
        boolean blocked = DeviceScope.shouldBlock(receiver, address);
        if (!blocked && address == null && missingOriginLogged.compareAndSet(false, true))
            log("device rule allowed a command: source unknown or settings unavailable");
        return blocked;
    }

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!"com.android.bluetooth".equals(lp.packageName)) return;
        log("loaded into " + lp.packageName + " / " + lp.processName);
        if (!hookKeys(lp.classLoader, "com.android.bluetooth.avrcp.AvrcpNativeInterface"))
            if (!hookKeys(lp.classLoader, "com.android.bluetooth.avrcp.AvrcpTargetService"))
                log("WARNING: AVRCP key hook not installed");
        hookMediaOrigin(lp.classLoader);
        hookFrameworkMediaDispatch(lp.classLoader);
        hookSamsungVolume(lp.classLoader);
        hookClassicVolume(lp.classLoader);
        hookLeVolume(lp.classLoader);
    }

    // Bluetooth AVRCP operation IDs. Also accept common Android KeyEvent equivalents.
    static boolean blockedKey(int k) {
        switch (k) {
            case 0x41: case 0x42: // volume up/down
            case 0x44: case 0x45: case 0x46: // play, stop, pause
            case 0x4b: case 0x4c: // forward, backward
            case 24: case 25: case 79: case 85: case 86: case 87: case 88:
            case 126: case 127:
                return true;
            default: return false;
        }
    }
    private static boolean hookKeys(ClassLoader loader, String name) {
        try {
            Class<?> c = Class.forName(name, false, loader);
            Method m = c.getDeclaredMethod("sendMediaKeyEvent", int.class, boolean.class);
            if (m.getReturnType() != void.class) throw new IllegalStateException("unexpected return type");
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    int key = (Integer) p.args[0];
                    if (Policy.enabled(Policy.forAvrcpKey(key), p.thisObject) && deviceRuleAllowsBlock(p.thisObject, DeviceScope.currentOrigin())) { log("blocked AVRCP key " + key); p.setResult(null); }
                }
            });
            log("installed " + name + "#sendMediaKeyEvent");
            return true;
        } catch (Throwable t) { log("could not install key hook on " + name + ": " + t); return false; }
    }
    // Capture an explicit source only for the synchronous duration of an AVRCP callback.
    // Never infer origin from the active audio route; another device may send controls.
    private static void hookMediaOrigin(ClassLoader loader) {
        String[] classes = {"com.android.bluetooth.avrcp.AvrcpNativeInterface", "com.android.bluetooth.avrcp.AvrcpTargetService"};
        int count = 0;
        for (String name : classes) {
            try {
                Class<?> c = Class.forName(name, false, loader);
                for (Method method : c.getDeclaredMethods()) {
                    if (!method.getName().equals("sendMediaKeyEvent")) continue;
                    Class<?>[] types = method.getParameterTypes();
                    boolean address = false, key = false, press = false;
                    for (Class<?> type : types) {
                        if (type == String.class || type == BluetoothDevice.class || type == byte[].class) address = true;
                        if (type == int.class) key = true;
                        if (type == boolean.class) press = true;
                    }
                    log("device media candidate " + method.toGenericString());
                    if (!address || !key || !press || Modifier.isAbstract(method.getModifiers()) || Modifier.isNative(method.getModifiers())) continue;
                    try {
                        XposedBridge.hookMethod(method, new XC_MethodHook() {
                            @Override protected void beforeHookedMethod(MethodHookParam p) { DeviceScope.pushOrigin(p.args); }
                            @Override protected void afterHookedMethod(MethodHookParam p) { DeviceScope.popOrigin(); }
                        });
                        count++;
                    } catch (Throwable t) { log("device media origin hook failed: " + t.getClass().getSimpleName()); }
                }
            } catch (Throwable t) { log("device media origin class unavailable: " + t.getClass().getSimpleName()); }
        }
        log("device media origin hooks installed=" + count);
    }

    // KeyEvent values are different from raw AVRCP operation IDs: do not mix them.
    static boolean blockedAndroidKey(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_VOLUME_UP: case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_HEADSETHOOK: case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP: case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                return true;
            default: return false;
        }
    }

    // Vendor stacks may bypass the AOSP AVRCP callback. Intercept the Android
    // framework dispatch functions *only inside the Bluetooth process*.
    private static void hookFrameworkMediaDispatch(ClassLoader loader) {
        String[][] targets = {
            {"android.media.AudioManager", "dispatchMediaKeyEvent"},
            {"android.media.MediaCommunicationManager", "dispatchMediaKeyEvent"},
            {"android.media.session.MediaSessionLegacyHelper", "sendMediaButtonEvent"},
            {"android.media.session.MediaSessionManager", "dispatchMediaKeyEvent"},
            {"android.media.session.MediaSessionManager", "dispatchMediaKeyEventAsSystemService"},
            {"android.media.session.MediaSessionManager", "dispatchMediaKeyEventToSessionAsSystemService"},
            {"android.media.session.MediaSessionManager", "dispatchVolumeKeyEvent"},
            {"android.media.session.MediaSessionManager", "dispatchVolumeKeyEventAsSystemService"},
            {"android.media.session.MediaSessionManager", "dispatchVolumeKeyEventToSessionAsSystemService"}
        };
        for (String[] target : targets) {
            try {
                Class<?> c = Class.forName(target[0], false, loader);
                int installed = 0;
                for (final Method method : c.getDeclaredMethods()) {
                    if (!method.getName().equals(target[1])) continue;
                    Class<?>[] types = method.getParameterTypes();
                    if (types.length == 0 || types[0] != KeyEvent.class) continue;
                    final Class<?> result = method.getReturnType();
                    if (result != void.class && result != boolean.class) continue;
                    XposedBridge.hookMethod(method, new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            if (!(p.args[0] instanceof KeyEvent)) return;
                            KeyEvent event = (KeyEvent) p.args[0];
                            if (!Policy.enabled(Policy.forAndroidKey(event.getKeyCode()), p.thisObject)) return;
                            if (!deviceRuleAllowsBlock(p.thisObject, DeviceScope.currentOrigin())) return;
                            log("blocked framework key=" + event.getKeyCode() + " action=" + event.getAction()
                                + " via " + method.getDeclaringClass().getName() + "." + method.getName());
                            p.setResult(result == boolean.class ? Boolean.TRUE : null);
                        }
                    });
                    installed++;
                }
                log("framework hook " + target[0] + "." + target[1] + " installed=" + installed);
            } catch (Throwable t) { log("framework hook unavailable " + target[0] + "." + target[1] + ": " + t); }
        }
    }

    // Diagnostics only: do not blanket-block volume writes, because Bluetooth may
    // write phone-originated volume updates or connection-time synchronization.
    private static void hookVolumeDiagnostics(ClassLoader loader) {
        try {
            Class<?> c = Class.forName("android.media.AudioManager", false, loader);
            for (final Method method : c.getDeclaredMethods()) {
                String n = method.getName();
                if (!n.equals("setStreamVolume") && !n.equals("adjustStreamVolume")) continue;
                Class<?>[] types = method.getParameterTypes();
                if (types.length != 3 || types[0] != int.class || types[1] != int.class || types[2] != int.class) continue;
                XposedBridge.hookMethod(method, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        if (!Integer.valueOf(AudioManager.STREAM_MUSIC).equals(p.args[0])) return;
                        String origin = "unknown";
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            String cls = frame.getClassName();
                            if (cls.startsWith("com.android.bluetooth.") || cls.startsWith("com.samsung.android.bluetooth.")) {
                                origin = cls + "." + frame.getMethodName(); break;
                            }
                        }
                        log("volume diagnostic method=" + method.getName() + " stream=" + p.args[0]
                            + " value=" + p.args[1] + " flags=" + p.args[2] + " origin=" + origin);
                    }
                });
                log("volume diagnostic hook installed: " + n);
            }
        } catch (Throwable t) { log("volume diagnostic unavailable: " + t); }
    }

    // Samsung One UI 6.1: native AVRCP delivers remote changes here before the
    // target service posts its asynchronous fine-volume update. Do not hook the
    // later AudioManager write: it also handles phone-side and connection changes.
    private static void hookSamsungVolume(ClassLoader loader) {
        try {
            Class<?> nativeClass = Class.forName("com.android.bluetooth.avrcp.AvrcpNativeInterface", false, loader);
            Method setVolume = nativeClass.getDeclaredMethod("setVolume", String.class, int.class, boolean.class);
            if (setVolume.getReturnType() != void.class) throw new IllegalStateException("unexpected setVolume return type");
            XposedBridge.hookMethod(setVolume, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!(p.args[0] instanceof String) || !(p.args[1] instanceof Integer)) return;
                    int incoming = (Integer) p.args[1];
                    if (incoming < 0 || incoming > 127) return;
                    if (!deviceRuleAllowsBlock(p.thisObject, DeviceScope.addressFrom(p.args[0]))) return;
                    boolean up = Policy.enabled(Policy.VOLUME_UP, p.thisObject);
                    boolean down = Policy.enabled(Policy.VOLUME_DOWN, p.thisObject);
                    if (!up && !down) return;
                    int unchanged;
                    try {
                        Object service = field(p.thisObject, "mAvrcpService");
                        Object manager = field(service, "mVolumeManager");
                        int current = (Integer) invoke(manager, "getStreamVolume", new Class<?>[]{});
                        unchanged = (Integer) invokeStatic(manager.getClass(), "systemToAvrcpVolume", new Class<?>[]{int.class}, current);
                        if (unchanged < 0 || unchanged > 127) throw new IllegalStateException("invalid converted volume");
                    } catch (Throwable t) {
                        // With a single direction selected we cannot determine whether it should be blocked.
                        if (up && down) { p.setResult(null); log("blocked Samsung AVRCP volume; direction and resync unavailable"); }
                        else log("Samsung volume direction unavailable; allowing request");
                        return;
                    }
                    if (!Policy.blocksDirection(incoming, unchanged, up, down)) return;
                    p.setResult(null);
                    try {
                        invoke(p.thisObject, "sendVolumeChanged", new Class<?>[]{String.class, int.class}, p.args[0], unchanged);
                        log("blocked Samsung AVRCP volume=" + incoming + "; phone volume kept, resync=" + unchanged);
                    } catch (Throwable t) {
                        log("blocked Samsung AVRCP volume; remote resync unavailable: " + t.getClass().getSimpleName());
                    }
                }
            });
            log("installed Samsung AVRCP volume hook");
        } catch (Throwable t) { log("Samsung AVRCP volume hook unavailable: " + t.getClass().getSimpleName()); }
    }

    private static void hookClassicVolume(ClassLoader loader) {
        try {
            final Class<?> c = Class.forName("com.android.bluetooth.avrcp.AvrcpVolumeManager", false, loader);
            Method method = c.getDeclaredMethod("setVolume", BluetoothDevice.class, int.class);
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    restoreAvrcp.remove();
                    try {
                        int incoming = (Integer) p.args[1];
                        if (incoming < 0 || incoming > 127 || p.args[0] == null) return;
                        if (!deviceRuleAllowsBlock(p.thisObject, DeviceScope.addressFrom(p.args[0]))) return;
                        AudioManager audio = (AudioManager) field(p.thisObject, "mAudioManager");
                        int current = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                        int unchanged;
                        try { unchanged = (Integer) invokeStatic(c, "systemToAvrcpVolume", new Class<?>[]{int.class}, current); }
                        catch (Throwable noConverter) {
                            int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                            unchanged = Math.round(current * 127f / max);
                        }
                        unchanged = Math.max(0, Math.min(127, unchanged));
                        if (!Policy.blocksDirection(incoming, unchanged, Policy.enabled(Policy.VOLUME_UP, p.thisObject), Policy.enabled(Policy.VOLUME_DOWN, p.thisObject))) return;
                        p.args[1] = unchanged;
                        restoreAvrcp.set(unchanged);
                        log("blocked AVRCP absolute volume " + incoming + "; retaining " + current);
                    } catch (Throwable t) { log("classic volume interception failed: " + t); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Integer unchanged = restoreAvrcp.get(); restoreAvrcp.remove();
                    if (unchanged == null) return;
                    try {
                        Object nativeInterface = field(p.thisObject, "mNativeInterface");
                        String address = ((BluetoothDevice) p.args[0]).getAddress();
                        invoke(nativeInterface, "sendVolumeChanged", new Class<?>[]{String.class, int.class}, address, unchanged);
                    } catch (Throwable t) { log("could not restore remote absolute volume: " + t); }
                }
            });
            log("installed AVRCP absolute volume hook");
        } catch (Throwable t) { log("WARNING: AVRCP volume hook not installed: " + t); }
    }
    private static void hookLeVolume(ClassLoader loader) {
        try {
            Class<?> c = Class.forName("com.android.bluetooth.vc.VolumeControlService", false, loader);
            Method m = c.getDeclaredMethod("handleVolumeControlChanged", BluetoothDevice.class, int.class, int.class, boolean.class, boolean.class);
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!Boolean.TRUE.equals(p.args[4])) return; // Do not interfere with phone-originated changes.
                    if (!deviceRuleAllowsBlock(p.thisObject, DeviceScope.addressFrom(p.args[0]))) return;
                    try {
                        int stream = (Integer) invoke(p.thisObject, "getBluetoothContextualVolumeStream", new Class<?>[]{});
                        if (stream != AudioManager.STREAM_MUSIC) return;
                        int group = (Integer) p.args[1];
                        if (group < 0) return;
                        int volume = (Integer) invoke(p.thisObject, "getGroupVolume", new Class<?>[]{int.class}, group);
                        if (volume < 0 || volume > 255) return; // Initial device connection: leave alone.
                        boolean mute = (Boolean) invoke(p.thisObject, "getGroupMute", new Class<?>[]{int.class}, group);
                        int requested = (Integer) p.args[2];
                        if (!Policy.blocksDirection(requested, volume, Policy.enabled(Policy.VOLUME_UP, p.thisObject), Policy.enabled(Policy.VOLUME_DOWN, p.thisObject))) return;
                        // Discard autonomous changes, then resynchronize the Bluetooth group.
                        p.setResult(null);
                        invoke(p.thisObject, "setGroupVolume", new Class<?>[]{int.class, int.class}, group, volume);
                        if (mute != (Boolean) p.args[3])
                            invoke(p.thisObject, mute ? "muteGroup" : "unmuteGroup", new Class<?>[]{int.class}, group);
                        log("blocked LE Audio autonomous volume update for group " + group);
                    } catch (Throwable t) { log("LE Audio volume interception failed: " + t); }
                }
            });
            log("installed LE Audio volume hook");
        } catch (Throwable t) { log("WARNING: LE Audio volume hook not installed: " + t); }
    }
    private static Field findField(Class<?> c, String name) throws Exception {
        while (c != null) { try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (NoSuchFieldException e) { c = c.getSuperclass(); } }
        throw new NoSuchFieldException(name);
    }
    private static Object field(Object obj, String name) throws Exception { return findField(obj.getClass(), name).get(obj); }
    private static Method findMethod(Class<?> c, String name, Class<?>[] types) throws Exception {
        while (c != null) { try { Method m = c.getDeclaredMethod(name, types); m.setAccessible(true); return m; }
            catch (NoSuchMethodException e) { c = c.getSuperclass(); } }
        throw new NoSuchMethodException(name);
    }
    private static Object invoke(Object obj, String name, Class<?>[] types, Object... args) throws Exception {
        return findMethod(obj.getClass(), name, types).invoke(obj, args);
    }
    private static Object invokeStatic(Class<?> c, String name, Class<?>[] types, Object... args) throws Exception {
        Method m = findMethod(c, name, types); if (!Modifier.isStatic(m.getModifiers())) throw new IllegalStateException(name); return m.invoke(null, args);
    }
}
