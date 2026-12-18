package com.rotarypumpers.meraki;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.PowerManager;
import java.io.*;
import java.util.UUID;

/** Temporary, local-only transfer of the pinned service-return utility. */
final class RemovalBundle implements AutoCloseable {
 static final String SHA="76392298f62ccc7024f95bd62d62e75938b5afeedc3ac0ab33d498c4c99ff168";
 static final long SIZE=7471264;
 private final File dir;
 private LocalFileServer server;
 private PowerManager.WakeLock wake;
 private WifiManager.WifiLock wifi;
 RemovalBundle(Context context,PhoneSetupNetwork network,String peer)throws Exception{
  Context app=context.getApplicationContext();dir=new File(app.getCacheDir(),"removal-"+UUID.randomUUID());
  if(!dir.mkdir())throw new IOException("Cannot prepare removal utility");
  try{
   File tool=new File(dir,"service-return");
   try(InputStream in=app.getAssets().open("phone-setup/service-return-armv7")){LocalBundle.copy(in,tool,12L<<20);}
   if(tool.length()!=SIZE||!SHA.equals(LocalBundle.sha(tool)))throw new IOException("Removal utility checksum failed");
   PowerManager p=(PowerManager)app.getSystemService(Context.POWER_SERVICE);
   WifiManager w=(WifiManager)app.getSystemService(Context.WIFI_SERVICE);
   wake=p.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Companion:removal");wake.setReferenceCounted(false);wake.acquire();
   wifi=w.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF,"Companion:removal");wifi.setReferenceCounted(false);wifi.acquire();
   server=new LocalFileServer(dir,network.local,peer);
  }catch(Exception e){close();throw e;}
 }
 String url(PhoneSetupNetwork n){return "http://"+n.local+":"+server.port()+"/service-return";}
 public void close(){
  if(server!=null)server.close();
  if(wake!=null&&wake.isHeld())wake.release();if(wifi!=null&&wifi.isHeld())wifi.release();
  File[] files=dir.listFiles();if(files!=null)for(File f:files)f.delete();dir.delete();
 }
}
