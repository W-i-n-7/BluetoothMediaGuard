package com.android.bluetooth.avrcp;
public class AvrcpNativeInterface {
 public Object mAvrcpService; public int sendCount=0, lastVolume=-1;
 public void setVolume(String address,int vol,boolean b) {}
 public void sendVolumeChanged(String address,int vol){ sendCount++;lastVolume=vol; }
 public static class Service extends android.content.Context { public Object mVolumeManager=new Manager(); }
 public static class Manager { public int getStreamVolume(){return 38;} public static int systemToAvrcpVolume(int v){return 33;} }
}
