package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.SecurePairing;
import java.io.IOException;
import java.util.function.Consumer;

/** Offline demonstration only. The production activity enables it solely in the demo build. */
final class PhoneSetupDemo implements PhoneSetupEngine.Shell {
 private final String scenario;
 private boolean disconnected;
 PhoneSetupDemo(String s){scenario=s==null?"":s;}
 public String command(String c)throws Exception{
  if(disconnected)throw new IOException("Wi-Fi disconnected.");
  if(c.startsWith("if command -v setsid"))return "setsid";
  if(c.startsWith("id -u"))return "0\narmv7l\n773";
  if(c.equals("sha256sum /proc/773/exe"))return PhoneSetupEngine.DISPLAY+"  /proc/773/exe";
  if(c.equals("sha256sum /customer/demo.sh"))return PhoneSetupEngine.STOCK+"  /customer/demo.sh";
  if(c.startsWith("pidof "))return "";
  if(c.equals("base64 /customer/demo.sh"))return "simulated";
  if(c.contains("RP_FETCH_RC="))return c.contains("rp-capture-armv7")?"RP_FETCH_RC=0 SIZE=70532":"RP_FETCH_RC=0 SIZE=7602336";
  if(c.startsWith("sha256sum /tmp/"))return (c.endsWith("-idle")?"78cff842c85a653fd174918bc43544a385792205f59373eb61760d7b6dd1b2fa":LocalBundle.INSTALLER_SHA)+"  "+c.substring(10);
  if(c.startsWith("chmod 700 ")&&c.contains("RP_CHMOD_OK"))return "RP_CHMOD_OK";
  if(c.contains("RP_IDLE_RC="))return "busy".equals(scenario)?"RP_CAPTURE_ERROR: cannot open process memory read-only\nRP_IDLE_RC=2":idleSamples("773");
  if(c.contains("--self-test"))return PhoneSetupEngine.SELF;
  if(c.contains("--plan"))return "{\"release\":\"beta-0.3.0\",\"supported_profile\":\"120-or-220\",\"operator_confirmed_mcu_required\":\"5.1.4\",\"storage_headroom_ok\":true,\"memory_headroom_ok\":true,\"install_preflight\":{\"ready\":true,\"kind\":\"fresh\",\"check\":\"Stock startup\",\"reason\":\"No retained recovery directory\"},\"state\":\"not installed or recovery unavailable\",\"detail\":\"lstat /customer/rotarypumpers-beta-recovery: no such file or directory\"}";
  if(c.contains("--stage")){if("wifi".equals(scenario)){disconnected=true;throw new IOException("Wi-Fi disconnected.");}return result("stage","stagefail".equals(scenario)?"failed":"verified");}
  if(c.startsWith("cat /customer/"))return "{\"protocol\":\"rp-secure-stream-v1\",\"certificate_sha256\":\""+"a".repeat(64)+"\",\"token\":\""+"b".repeat(64)+"\",\"port\":9443}";
  for(String a:new String[]{"activate","confirm-live","abort-prepared","abort-first-install"})if(c.contains("--"+a))return result(a,"verified");
  return "";
 }
 static String idleSamples(String pid)throws Exception{
  StringBuilder b=new StringBuilder();
  b.append(new org.json.JSONObject().put("type","metadata").put("display_sha256",PhoneSetupEngine.DISPLAY).put("pid",pid)).append('\n');
  int[] r=new int[112];r[33]=0x101;r[80]=0x3556;r[81]=0x312e;r[82]=0x342e;r[67]=120;r[49]=122;r[61]=60;
  for(int i=0;i<10;i++)b.append(new org.json.JSONObject().put("type","sample").put("seq",i).put("registers",new org.json.JSONArray(r))).append('\n');
  return b.append("RP_IDLE_RC=0").toString();
 }
 private String result(String a,String r){return "{\"action\":\""+a+"\",\"result\":\""+r+"\",\"machine_settings_modified\":false,\"running_services_changed\":false,\"reboot_performed\":false}";}
 PhoneSetupEngine.Services services(Consumer<String> progress){
  return new PhoneSetupEngine.Services(){
   public String installerUrl(){return "http://192.168.1.70:1234/installer";}
   public String payloadUrl(){return "http://192.168.1.70:1234/payload";}
   public String installerSha(){return LocalBundle.INSTALLER_SHA;}
   public void saveBackup(String b,String s,String d)throws Exception{if("backup".equals(scenario))throw new IOException("Backup failed. Nothing was installed.");}
   public void verifyService(SecurePairing p){}
   public void savePairing(SecurePairing p){}
   public void progress(String text){progress.accept(text);try{Thread.sleep(600);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
  };
 }
 public void close(){}
}
