package com.rotarypumpers.meraki;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.util.regex.*;

/** Uses the same verified service-return actions as the desktop recovery kit. */
final class RemovalMachine implements RemovalWorkflow.Machine {
 private final Context context;private final String host;private final boolean clean;
 private final PhoneSetupNetwork network;private final LocalSetupShell shell;
 private RemovalBundle bundle;private RemovalToolStager stager;private boolean staged;
 RemovalMachine(Context c,String host,boolean clean)throws Exception{
  this.clean=clean;context=c.getApplicationContext();this.host=PhoneSetupEngine.address(host);network=new PhoneSetupNetwork(c);
  if(!network.sameNetwork(host))throw new IOException("Connect to the same home Wi-Fi as the Meraki");
  shell=new LocalSetupShell(host,network.wifi,180000);
  try{
   String uid=shell.command("id -u",10000).trim();
   requireRoot(uid);
  }catch(Exception e){shell.close();throw e;}
 }
 public String stamp()throws Exception{
  return shell.command("cat /sys/class/net/wlan0/address\ncat /proc/sys/kernel/random/boot_id",10000);
 }
 private void stage()throws Exception{
  if(staged)return;
  bundle=new RemovalBundle(context,network,host);
  String memory=shell.command("cat /proc/meminfo");
  long available=-1,free=0,buffers=0;
  for(String line:memory.split("\n")){
   String[] fields=line.trim().split("\\s+");
   if(fields.length>=2)try{
    long n=Long.parseLong(fields[1]);
    if(fields[0].equals("MemAvailable:"))available=n;
    if(fields[0].equals("MemFree:"))free=n;
    if(fields[0].equals("Buffers:"))buffers=n;
   }catch(NumberFormatException ignored){}
  }
  if((available<0?free+buffers:available)<20480)throw new IOException("Not enough free memory for removal. Restart normally and resume.");
  stager=new RemovalToolStager(shell);
  stager.stage(path->PhoneSetupEngine.fetchVerified(shell,path,bundle.url(network),RemovalBundle.SIZE,RemovalBundle.SHA,"Removal utility"));
  staged=true;
 }
 static void requireRoot(String uid)throws IOException{
  if(!uid.equals("0"))throw new IOException("Removal requires the Meraki root shell; received uid="+(uid.matches("[0-9]{1,10}")?uid:"unavailable")+". No files were staged.");
 }
 static String safeStop(String output){
  String diagnostic="";
  for(String line:output.split("\n"))if(line.startsWith("RP_DISPLAY_DIAG ")){
   try{
    JSONObject j=new JSONObject(line.substring("RP_DISPLAY_DIAG ".length()));
    // Only the verified utility's bounded display observations are shown.
    diagnostic=" Display checks: "+j.toString();
    if(diagnostic.length()>6000)diagnostic=diagnostic.substring(0,6000)+" [truncated]";
   }catch(Exception ignored){}
  }
  for(String line:output.split("\n"))if(line.startsWith("RP_SERVICE_RETURN_STOP ")){
   String reason=line.substring("RP_SERVICE_RETURN_STOP ".length()).replaceAll("[0-9a-fA-F]{32,}","[redacted]");
   return (reason.length()>240?reason.substring(0,240):reason)+diagnostic;
  }
  return "No verified result from the removal utility";
 }
 public JSONObject action(String action)throws Exception{
  if(!java.util.Arrays.asList("clear-abandoned","plan","prepare","finish","verify").contains(action))throw new IOException("Invalid removal action");
  stage();
  // Clearing an abandoned receipt always uses the reviewed retained-recovery path.
  String retention=(!clean||action.equals("clear-abandoned"))?" --keep-recovery":"";
  String out=shell.command(RemovalWorkflow.TOOL+retention+" --action "+action+(action.equals("verify")?" --remove-tool":"")+" 2>&1");
  try{
   String[] lines=out.split("\n");return new JSONObject(lines[lines.length-1].trim());
  }catch(Exception e){throw new RemovalWorkflow.Failure(action,safeStop(out));}
 }
 public String backup()throws Exception{
  stage();
  try(RemovalBackupReceiver receiver=new RemovalBackupReceiver(context,network.local,host)){
   String out;
   try{out=shell.command(RemovalWorkflow.TOOL+" --keep-recovery --action backup --backup-url "+receiver.url+
    " --backup-pin "+receiver.pin+" --backup-token "+receiver.token+" --backup-key "+receiver.publicKey+" 2>&1");}
   catch(Exception e){throw new RemovalWorkflow.Failure("Backup",receiver.failureDetails());}
   try{
    JSONObject j=new JSONObject(out.substring(out.lastIndexOf('{')).trim());
    if(!"verified".equals(j.optString("status"))||!"backup".equals(j.optString("action")))throw new IOException();
   }catch(Exception e){throw new RemovalWorkflow.Failure("Backup",out.contains("RP_SERVICE_RETURN_STOP ")? "Machine backup stopped: "+safeStop(out):receiver.failureDetails()+" "+safeStop(out));}
   try{
    RemovalBackupReceiver.Receipt r=receiver.verified(out);
    return r.file.getName()+":"+r.sha;
   }catch(Exception e){throw new RemovalWorkflow.Failure("Backup",receiver.failureDetails());}
  }
 }
 public void close(){if(stager!=null)stager.close();shell.close();if(bundle!=null)bundle.close();}
}
