package org.hdun.btmediaguard;
import android.app.ActivityThread; import android.provider.Settings; import com.android.bluetooth.avrcp.AvrcpNativeInterface; import de.robv.android.xposed.XposedBridge;
public class Simulation {
 static void yes(boolean b, String msg){if(!b)throw new AssertionError(msg);}
 static void set(String key, boolean val){Settings.Global.values.put(key,val?1:0);}
 public static void main(String[] args) throws Throwable {
  yes(Policy.forAndroidKey(126).equals(Policy.PLAY), "play"); yes(Policy.forAndroidKey(127).equals(Policy.PLAY), "pause");
  yes(Policy.forAndroidKey(86).equals(Policy.STOP), "stop"); yes(Policy.forAndroidKey(87).equals(Policy.NEXT), "next"); yes(Policy.forAndroidKey(88).equals(Policy.PREVIOUS), "previous");
  yes(Policy.forAvrcpKey(0x41).equals(Policy.VOLUME_UP), "raw up"); yes(Policy.forAvrcpKey(0x42).equals(Policy.VOLUME_DOWN), "raw down");
  yes(Policy.forAndroidKey(68)==null,"raw must not be Android key"); yes(Policy.enabled(Policy.PLAY),"default enabled");
  set(Policy.PLAY,false); yes(!Policy.enabled(Policy.PLAY),"play disabled"); set(Policy.PLAY,true);
  ActivityThread.app=null; yes(!Policy.enabled(Policy.PLAY),"no context must fail open");
  java.lang.reflect.Method setup=BtGuard.class.getDeclaredMethod("hookSamsungVolume",ClassLoader.class);setup.setAccessible(true);setup.invoke(null,Simulation.class.getClassLoader());
  yes(XposedBridge.last!=null,"hook installed"); AvrcpNativeInterface n=new AvrcpNativeInterface(); n.mAvrcpService=new AvrcpNativeInterface.Service();
  yes(Policy.enabled(Policy.VOLUME_UP,n),"receiver context must work without ActivityThread");
  yes(XposedBridge.fire(n,"address",42,false).early && n.lastVolume==33 && n.sendCount==1,"default block up + restore");
  yes(XposedBridge.fire(n,"address",20,false).early && n.sendCount==2,"default block down");
  set(Policy.VOLUME_UP,false); yes(!XposedBridge.fire(n,"address",42,false).early && n.sendCount==2,"allow up");
  yes(XposedBridge.fire(n,"address",20,false).early && n.sendCount==3,"block down");
  set(Policy.VOLUME_UP,true); set(Policy.VOLUME_DOWN,false);
  yes(XposedBridge.fire(n,"address",42,false).early && n.sendCount==4,"block up");
  yes(!XposedBridge.fire(n,"address",20,false).early,"allow down");
  set(Policy.VOLUME_UP,false); yes(!XposedBridge.fire(n,"address",42,false).early,"both disabled");
  set(Policy.VOLUME_UP,true); set(Policy.VOLUME_DOWN,true);
  yes(!XposedBridge.fire(n,"address",33,false).early && n.sendCount==4,"unchanged passes without resync");
  yes(!XposedBridge.fire(n,"address",128,false).early,"invalid range passes");
  ActivityThread.app=new android.app.Application(); n.mAvrcpService=null;
  yes(XposedBridge.fire(n,"address",42,false).early,"both enabled fail closed if volume unknown");
  set(Policy.VOLUME_DOWN,false); yes(!XposedBridge.fire(n,"address",42,false).early,"single direction fails open when unknown");
  // Exercise restricted modes and their fail-open handling with known sample addresses.
  String a="AA:BB:CC:DD:EE:FF", b="11:22:33:44:55:66";
  yes(a.equals(DeviceScope.normalize("aa:bb:cc:dd:ee:ff")),"normalize address");
  yes(DeviceScope.normalize("not-an-address")==null,"reject invalid address");
  String ah=DeviceScope.hashAddress(a), bh=DeviceScope.hashAddress(b);
  yes(ah.length()==64 && !ah.equals(bh),"stable separate device hashes");
  java.util.Set<String> selected=new java.util.HashSet<>(); selected.add(ah);
  String encoded=DeviceScope.serialize(selected);
  yes(DeviceScope.parseHashes(encoded).equals(selected),"list roundtrip");
  yes(DeviceScope.parseHashes("broken")==null,"malformed list rejected");
  yes(DeviceScope.shouldBlock(null,null),"all mode blocks unknown");
  Settings.Global.strings.put(DeviceScope.LIST_KEY,encoded);
  Settings.Global.values.put(DeviceScope.MODE_KEY,DeviceScope.ONLY_SELECTED);
  yes(DeviceScope.shouldBlock(null,a) && !DeviceScope.shouldBlock(null,b) && !DeviceScope.shouldBlock(null,null),"blocklist and unknown");
  n.mAvrcpService=new AvrcpNativeInterface.Service(); int count=n.sendCount;
  yes(XposedBridge.fire(n,a,42,false).early && n.sendCount==count+1,"Samsung selected volume blocked");
  yes(!XposedBridge.fire(n,b,42,false).early && n.sendCount==count+1,"Samsung unselected volume allowed");
  yes(!XposedBridge.fire(n,"unknown",42,false).early,"Samsung unknown allowed");
  Settings.Global.values.put(DeviceScope.MODE_KEY,DeviceScope.EXCEPT_SELECTED);
  yes(!DeviceScope.shouldBlock(null,a) && DeviceScope.shouldBlock(null,b) && !DeviceScope.shouldBlock(null,null),"allowlist and unknown");
  yes(!XposedBridge.fire(n,a,42,false).early && XposedBridge.fire(n,b,42,false).early,"Samsung allowlist volume");
  Settings.Global.strings.put(DeviceScope.LIST_KEY,"none");
  yes(DeviceScope.shouldBlock(null,a),"empty allowlist blocks known");
  Settings.Global.values.put(DeviceScope.MODE_KEY,DeviceScope.ONLY_SELECTED);
  yes(!DeviceScope.shouldBlock(null,a),"empty blocklist allows known");
  Settings.Global.strings.put(DeviceScope.LIST_KEY,"bad");
  yes(!DeviceScope.shouldBlock(null,a),"bad list fails open");
  Settings.Global.values.put(DeviceScope.MODE_KEY,99);
  yes(!DeviceScope.shouldBlock(null,a),"bad mode fails open");
  DeviceScope.pushOrigin(new Object[]{a, 3, true}); yes(a.equals(DeviceScope.currentOrigin()),"origin capture");
  DeviceScope.pushOrigin(new Object[]{"not an address"}); yes(DeviceScope.currentOrigin()==null,"nested unknown masks origin");
  DeviceScope.popOrigin(); yes(a.equals(DeviceScope.currentOrigin()),"nested origin restored");
  DeviceScope.popOrigin(); yes(DeviceScope.currentOrigin()==null,"origin cleared");
  yes(a.equals(DeviceScope.addressFrom(new byte[]{(byte)0xaa,(byte)0xbb,(byte)0xcc,(byte)0xdd,(byte)0xee,(byte)0xff})),"binary address");
  ThemePalette dark=ThemePalette.forUiMode(0x20), light=ThemePalette.forUiMode(0x10);
  yes(dark.dark && !light.dark,"theme follows night mode");
  yes(ThemePalette.forUiMode(0x21).dark,"uiMode type bits must not affect night selection");
  yes(!ThemePalette.forUiMode(0).dark,"undefined night mode defaults to light");
  yes(dark.background!=light.background && dark.surface!=light.surface,"theme colors switch");
  System.out.println("PASS: controls, per-device policies, Samsung volume, and system theme selection");
 }
}
