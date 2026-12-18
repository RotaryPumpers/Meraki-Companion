package com.rotarypumpers.meraki;

import android.content.Context;
import com.rotarypumpers.meraki.core.MachinePackageVerifier;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Serves only verified, bundled files to the selected local machine while setup runs. */
final class LocalBundle implements AutoCloseable {
 static final String INSTALLER_SHA="01f225fb176dd595e35438122050a01dde547cc9aa7631c4c9038a9d422cf1c4";
 private static final String PACKAGE_SHA="9524f8fea3ae17f62300a1cce2cf1f71b9e81f79fef3c6c6edc805df7f2ebfe5";
 private final File dir;
 private LocalFileServer server;
 private final Context context;
 private android.os.PowerManager.WakeLock wake;
 private android.net.wifi.WifiManager.WifiLock wifi;
 private volatile boolean closed;
 private String base;
 static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.US,"%02x",x&255));return s.toString();}
 static String sha(File f)throws Exception{
  MessageDigest h=MessageDigest.getInstance("SHA-256");
  try(InputStream in=new FileInputStream(f)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)h.update(b,0,n);}return hex(h.digest());
 }
 static void copy(InputStream in,File f,long max)throws Exception{
  try(OutputStream out=new FileOutputStream(f)){byte[] b=new byte[32768];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>max)throw new IOException("File too large.");out.write(b,0,n);}}
 }
 LocalBundle(Context c)throws Exception{
  context=c.getApplicationContext();
  dir=new File(c.getCacheDir(),"phone-setup-"+UUID.randomUUID());
  if(!dir.mkdirs())throw new IOException("Cannot prepare private workspace.");
  try{
   File installer=new File(dir,"installer"),pkg=new File(dir,"package.zip");
   try(InputStream in=c.getAssets().open("phone-setup/installer-armv7")){copy(in,installer,12L<<20);}
   try(InputStream in=c.getAssets().open("phone-setup/RP-Machine-beta-0.3.0.zip")){copy(in,pkg,110L<<20);}
   if(!sha(installer).equals(INSTALLER_SHA)||!sha(pkg).equals(PACKAGE_SHA)||!MachinePackageVerifier.verify(pkg).equals("beta-0.3.0"))throw new IOException("Bundled software verification failed.");
   File payload=new File(dir,"payload");if(!payload.mkdir())throw new IOException("Cannot prepare payload.");
   try(ZipFile z=new ZipFile(pkg)){
    Enumeration<? extends ZipEntry> entries=z.entries();
    while(entries.hasMoreElements()){
     ZipEntry e=entries.nextElement();String n=e.getName();
     if(n.equals("release.sig"))continue;
     if(!n.equals("release.json")&&!n.matches("rp-[a-z0-9-]+"))throw new IOException("Invalid payload name.");
     try(InputStream in=z.getInputStream(e)){copy(in,new File(payload,n),12L<<20);}
    }
   }
   pkg.delete();
  }catch(Exception e){close();throw e;}
 }
 void start(String local,String machine)throws Exception{
  PhoneSetupEngine.address(local);PhoneSetupEngine.address(machine);
  try{
   android.os.PowerManager power=(android.os.PowerManager)context.getSystemService(Context.POWER_SERVICE);
   android.net.wifi.WifiManager manager=(android.net.wifi.WifiManager)context.getSystemService(Context.WIFI_SERVICE);
   if(power==null||manager==null)throw new IOException("Could not keep the transfer awake.");
   wake=power.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK,"Companion:setup-transfer");
   wake.setReferenceCounted(false);wake.acquire();
   wifi=manager.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF,"Companion:setup-transfer");
   wifi.setReferenceCounted(false);wifi.acquire();
   server=new LocalFileServer(dir,local,machine);
   base="http://"+local+":"+server.port();
  }catch(Exception e){close();throw e;}
 }
 String installer(){return base+"/installer";}
 String payload(){return base+"/payload";}
 public void close(){
  closed=true;if(server!=null)server.close();
  if(wifi!=null&&wifi.isHeld())wifi.release();
  if(wake!=null&&wake.isHeld())wake.release();
  delete(dir);
 }
 private static void delete(File f){if(f==null)return;if(f.isDirectory()){File[] files=f.listFiles();if(files!=null)for(File x:files)delete(x);}f.delete();}
}
