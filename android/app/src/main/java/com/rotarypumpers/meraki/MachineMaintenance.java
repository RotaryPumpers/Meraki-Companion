package com.rotarypumpers.meraki;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import com.rotarypumpers.meraki.core.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;

/** Private test workflow. Packages are verified locally and again on the machine. */
final class MachineMaintenance {
 static final int PICK_PACKAGE=5530;
 private final MainActivity a;
 private volatile String summary="";
 private ProgressDialog progress;
 private void progress(String title,int percent){ui(()->{
  if(progress==null){progress=new ProgressDialog(a);progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);progress.setCancelable(false);progress.show();}
  progress.setTitle(title);progress.setProgress(Math.max(0,Math.min(100,percent)));
 });}
 private void endProgress(){ui(()->{if(progress!=null){progress.dismiss();progress=null;}});}
 private static int compare(String a,String b){
  String[] x=a.replace("beta-","").split("[.]"),y=b.replace("beta-","").split("[.]");
  if(x.length!=3||y.length!=3)throw new IllegalArgumentException();
  for(int i=0;i<3;i++){int c=Integer.compare(Integer.parseInt(x[i]),Integer.parseInt(y[i]));if(c!=0)return c;}return 0;
 }
 MachineMaintenance(MainActivity a){this.a=a;}
 String summary(){return summary;}
 private JSONObject call(String op,File f)throws Exception{
  SecurePairing p=new SecureLinkCredentials(a).load();
  return new MachineMaintenanceTransport(p).request(op,f, n->progress("Sending machine package",n));
 }
 static final String UPDATE_TITLE="Update Companion on the machine";
 static final String UPDATE_DOWNLOAD="Downloading Companion for the machine";
 static final String UPDATE_SCOPE="This updates only Companion's own service on your Meraki. It never changes Meraki's firmware. Removing Companion restores the original startup files.";
 private void ui(Runnable r){a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed())r.run();});}
 private void message(String s){ui(()->LightDialogs.builder(a).setTitle("Companion on the machine").setMessage(s).setPositiveButton("Close",null).show());}
 void check(){
  new Thread(()->{
   try{
    JSONObject j=call("status",null);if(!"ok".equals(j.optString("status")))throw new IOException("Maintenance unavailable");
    String v=j.getString("version");JSONObject last=j.optJSONObject("last_result");
    String availability;
    try{Release r=latest();availability=compare(r.version,v)>0?"Update available":"Up to date";}
    catch(Exception unavailable){availability="Release status unavailable";}
    summary=v+" · "+availability;
    ui(()->LightDialogs.builder(a).setTitle("Companion on the machine").setMessage(summary+"\nFree space: "+j.optLong("free_bytes")/1048576+" MB")
      .setNegativeButton("Close",null).setPositiveButton(UPDATE_TITLE,(d,w)->choose()).show());
   }catch(Exception e){summary="Maintenance unavailable";message("Install beta-0.3.0 once with the setup kit to enable updates from the app. Check pairing and the home Wi-Fi if it is already installed.");}
  },"machine-status").start();
 }
 void choose(){
  new Thread(()->{
   try{
    progress(UPDATE_DOWNLOAD,0); File f=downloadLatest();String v=MachinePackageVerifier.verify(f); endProgress();
    confirmUpdate(f,v);
   }catch(Exception e){endProgress();ui(()->LightDialogs.builder(a).setTitle(UPDATE_TITLE).setMessage("No verified release is available. For a private test, select a signed machine package.")
    .setNegativeButton("Cancel",null).setPositiveButton("Select package",(d,w)->pick()).show());}
  },"machine-download").start();
 }
 void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);a.startActivityForResult(i,PICK_PACKAGE);}
 void selected(Uri uri){
  new Thread(()->{
   File f=null;try{
    f=File.createTempFile("rp-machine-",".zip",a.getCacheDir());
    try(InputStream in=a.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){copy(in,out);}
    String v=MachinePackageVerifier.verify(f);confirmUpdate(f,v);
   }catch(Exception e){if(f!=null)f.delete();message("The selected package could not be verified. Nothing was sent to the machine.");}
  },"machine-verify").start();
 }
 private void confirmUpdate(File f,String v){
  ui(()->LightDialogs.builder(a).setTitle(UPDATE_TITLE+"?")
   .setMessage(UPDATE_SCOPE+"\n\nVerified "+v+". Keep the machine idle. Companion will reconnect after the update and check the result.")
   .setNegativeButton("Cancel",(d,w)->f.delete()).setPositiveButton("Update",(d,w)->
    a.prepareMachineMaintenance(()->performUpdate(f),reason->{f.delete();message(reason);})).show());
 }
 private void performUpdate(File f){
  new Thread(()->{
   boolean sent=false;
   try{
    String target=MachinePackageVerifier.verify(f);
    JSONObject before=call("status",null);
    if(!"ok".equals(before.optString("status")))throw new IOException("Cannot read the current update status");
    String previous=String.valueOf(before.optJSONObject("last_result"));
    progress("Sending machine package",0);
    // Once the request begins, never retry it automatically.
    sent=true;
    JSONObject response=call("update",f);
    if(!"accepted".equals(response.optString("status"))){
     endProgress();message("Update refused: "+response.optString("reason","Machine not ready"));return;
    }
    progress("Waiting for verified update",100);
    for(int n=0;n<90;n++){
     Thread.sleep(2000);
     try{
      JSONObject current=call("status",null),last=current.optJSONObject("last_result");
      if(!"ok".equals(current.optString("status"))||last==null||previous.equals(last.toString()))continue;
      String op=last.optString("operation"),result=last.optString("status");
      if(op.equals("update")&&result.equals("healthy")&&target.equals(current.optString("version"))){
       summary=target+" · Up to date";endProgress();message("Machine update completed and health checked.");return;
      }
      if(op.equals("update")&&result.equals("rolled_back")){
       endProgress();message("Update rolled back. The previous version was restored.");return;
      }
      if(op.equals("maintenance")&&result.equals("failed_recovery_required")||
         op.equals("update")&&result.equals("failed_recovery_required")){
       endProgress();message("Update needs recovery. Keep the backup and use the recovery kit.");return;
      }
     }catch(Exception restarting){/* Reconnect for status only. */}
    }
    endProgress();message("Update result is unconfirmed. Keep the backup and check Companion on the machine before trying again.");
   }catch(Exception e){
    endProgress();message(sent?"Connection ended before the update result was confirmed. Keep the backup and check Companion on the machine before retrying.":"Update stopped before sending: "+e.getMessage());
   }finally{if(f!=null)f.delete();a.runOnUiThread(a::finishMachineMaintenance);}
  },"machine-maintenance").start();
 }
 private static void copy(InputStream in,OutputStream out)throws IOException{
  if(in==null)throw new IOException("No package");byte[] b=new byte[32768];long total=0;int n;
  while((n=in.read(b))!=-1){total+=n;if(total>110L*1024*1024)throw new IOException("Package too large");out.write(b,0,n);}
 }
 private static HttpURLConnection open(String url)throws Exception{
  for(int n=0;n<5;n++){
   URL u=new URL(url);String h=u.getHost().toLowerCase(Locale.US);
   if(!u.getProtocol().equals("https")||!(h.equals("api.github.com")||h.equals("github.com")||h.equals("release-assets.githubusercontent.com")||h.equals("objects.githubusercontent.com")))throw new IOException("Unexpected release host");
   HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(30000);c.setRequestProperty("User-Agent","Meraki-Companion");
   int code=c.getResponseCode();if(code>=300&&code<400){String next=c.getHeaderField("Location");c.disconnect();url=new URL(u,next).toString();continue;}
   if(code!=200){c.disconnect();throw new IOException("Release unavailable");}return c;
  }throw new IOException("Too many redirects");
 }
 private static final class Release {
  final String version,url,checksum;
  Release(String v,String u,String c){version=v;url=u;checksum=c;}
 }
 private Release latest()throws Exception{
  HttpURLConnection c=open("https://api.github.com/repos/RotaryPumpers/Meraki-Companion/releases?per_page=30");
  String json;try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>2000000)throw new IOException("Release list too large");out.write(b,0,n);}json=out.toString("UTF-8");
  }finally{c.disconnect();}
  JSONArray releases=new JSONArray(json);Release best=null;
  for(int i=0;i<releases.length();i++){JSONObject r=releases.getJSONObject(i);if(r.optBoolean("draft")||r.optBoolean("prerelease"))continue;
   JSONArray assets=r.optJSONArray("assets");if(assets==null)continue;
   java.util.Map<String,String> urls=new java.util.HashMap<>();
   for(int j=0;j<assets.length();j++){JSONObject asset=assets.getJSONObject(j);urls.put(asset.optString("name"),asset.optString("browser_download_url"));}
   for(String name:urls.keySet()){
    if(!name.matches("RP-Machine-beta-[0-9]+[.][0-9]+[.][0-9]+[.]zip"))continue;
    String v=name.substring("RP-Machine-".length(),name.length()-4),sum=urls.get(name+".sha256");
    if(sum!=null&&(best==null||compare(v,best.version)>0))best=new Release(v,urls.get(name),sum);
   }
  }
  if(best==null)throw new IOException("No published machine package with checksum");return best;
 }
 private File downloadLatest()throws Exception{
  Release r=latest();HttpURLConnection c=open(r.checksum);String expected;
  try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] b=new byte[256];int n;while((n=in.read(b))!=-1){if(out.size()+n>1024)throw new IOException("Invalid checksum");out.write(b,0,n);}
   expected=out.toString("UTF-8").trim().split("\\s+")[0].toLowerCase(Locale.US);
  }finally{c.disconnect();}
  if(!expected.matches("[0-9a-f]{64}"))throw new IOException("Invalid checksum");
  File f=File.createTempFile("rp-machine-",".zip",a.getCacheDir());
  try{c=open(r.url);long length=c.getContentLengthLong(),total=0;MessageDigest h=MessageDigest.getInstance("SHA-256");
   try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(f)){
    byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){total+=n;if(total>110L*1024*1024)throw new IOException("Package too large");h.update(b,0,n);out.write(b,0,n);if(length>0)progress(UPDATE_DOWNLOAD,(int)(100*total/length));}
   }finally{c.disconnect();}
   StringBuilder hex=new StringBuilder();for(byte b:h.digest())hex.append(String.format(Locale.US,"%02x",b&255));
   if(!hex.toString().equals(expected))throw new IOException("Release checksum mismatch");return f;
  }catch(Exception e){f.delete();throw e;}
 }
}
