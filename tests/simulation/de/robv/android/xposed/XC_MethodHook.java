package de.robv.android.xposed;
public abstract class XC_MethodHook {
 public XC_MethodHook() {}
 protected void beforeHookedMethod(MethodHookParam p) throws Throwable {}
 protected void afterHookedMethod(MethodHookParam p) throws Throwable {}
 public final class Unhook {}
 public static final class MethodHookParam { public Object thisObject; public Object[] args; public boolean early; public void setResult(Object result) {early=true;} }
}
