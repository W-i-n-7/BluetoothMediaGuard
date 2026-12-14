package de.robv.android.xposed;
import java.lang.reflect.Member;
public final class XposedBridge {
 public static XC_MethodHook last;
 public static XC_MethodHook.Unhook hookMethod(Member m, XC_MethodHook callback) {last=callback;return null;}
 public static void log(String message) {}
 public static XC_MethodHook.MethodHookParam fire(Object obj, Object... args) throws Throwable {XC_MethodHook.MethodHookParam p=new XC_MethodHook.MethodHookParam();p.thisObject=obj;p.args=args;last.beforeHookedMethod(p);return p;}
}
