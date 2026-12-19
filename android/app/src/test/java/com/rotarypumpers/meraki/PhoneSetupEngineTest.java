package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.SecurePairing;
import org.junit.Test;
import java.io.IOException;
import java.util.*;
import static org.junit.Assert.*;

public class PhoneSetupEngineTest {
 static final String NONCE="0123456789abcdef01234567";
 static String idleSamples(String pid)throws Exception{
  StringBuilder b=new StringBuilder();
  b.append(new org.json.JSONObject().put("type","metadata").put("display_sha256",PhoneSetupEngine.DISPLAY).put("pid",pid)).append('\n');
  int[] r=new int[112];r[33]=0x101;r[80]=0x3556;r[81]=0x312e;r[82]=0x342e;r[67]=120;r[49]=122;r[61]=60;
  for(int i=0;i<10;i++)b.append(new org.json.JSONObject().put("type","sample").put("seq",i).put("registers",new org.json.JSONArray(r))).append('\n');
  return b.append("RP_IDLE_RC=0").toString();
 }
 static class Machine implements PhoneSetupEngine.Shell {
  String mode;List<String> commands=new ArrayList<>();boolean activated,aborted,disconnected;int fetches;
  Machine(String m){mode=m;}
  public String command(String c)throws Exception{
   commands.add(c);
   if(disconnected)throw new IOException("Wi-Fi disconnected");
   if(mode.equals("wifi")&&c.contains("--stage")){disconnected=true;throw new IOException("Wi-Fi disconnected");}
   if(c.startsWith("if command -v setsid"))return "setsid";
  if(c.startsWith("id -u"))return "0\narmv7l\n773";
   if(c.equals("sha256sum /proc/773/exe"))return (mode.equals("incompatible")?"0".repeat(64):PhoneSetupEngine.DISPLAY)+"  /proc/773/exe";
   if(c.equals("sha256sum /customer/demo.sh"))return PhoneSetupEngine.STOCK+"  /customer/demo.sh";
   if(c.startsWith("pidof "))return mode.equals("busy")?"844":"";
   if(c.equals("base64 /customer/demo.sh"))return "synthetic";
   if(c.contains("RP_FETCH_RC=")){
    fetches++;
    if(mode.equals("truncated")||(mode.equals("partial")&&fetches<=2))return "RP_FETCH_RC=0 SIZE=13032";
    return c.contains("rp-capture-armv7")?"RP_FETCH_RC=0 SIZE=70532":"RP_FETCH_RC=0 SIZE=7602336";
   }
   if(c.startsWith("sha256sum /tmp/"))return (c.endsWith("-idle")?"78cff842c85a653fd174918bc43544a385792205f59373eb61760d7b6dd1b2fa":"18259ffa8b142de6d19a5eb6ec10251b9b4aeb0aadaa9a8fca903281a1a07e51")+"  "+c.substring(10);
   if(c.startsWith("chmod 700 ")&&c.contains("RP_CHMOD_OK"))return mode.equals("chmodfail")?"":"RP_CHMOD_OK";
   if(c.contains("RP_IDLE_RC="))return mode.equals("idleerror")?"RP_CAPTURE_ERROR: cannot open process memory read-only\nRP_IDLE_RC=2":idleSamples("773");
   if(c.contains("--self-test"))return PhoneSetupEngine.SELF;
   if(c.contains("--plan"))return "{\"release\":\"beta-0.3.0\",\"supported_profile\":\"120-or-220\",\"operator_confirmed_mcu_required\":\"5.1.4\",\"storage_headroom_ok\":true,\"memory_headroom_ok\":true,\"install_preflight\":{\"ready\":true,\"kind\":\"fresh\",\"check\":\"Stock startup\",\"reason\":\"No retained recovery directory\"},\"state\":\"not installed or recovery unavailable\",\"detail\":\"lstat /customer/rotarypumpers-beta-recovery: no such file or directory\"}";
   if(c.contains("--stage"))return result(mode.equals("stagefail")?"failed":"verified","stage");
   if(c.startsWith("cat /customer/"))return "{\"protocol\":\"rp-secure-stream-v1\",\"certificate_sha256\":\""+"a".repeat(64)+"\",\"token\":\""+"b".repeat(64)+"\",\"port\":9443}";
   if(c.contains("--activate")){activated=true;return result("verified","activate");}
   if(c.contains("--abort-")){aborted=true;return result("verified",c.contains("abort-first")?"abort-first-install":"abort-prepared");}
   if(c.contains("--confirm-live"))return result("verified","confirm-live");
   return "";
  }
  String result(String status,String action){return "{\"action\":\""+action+"\",\"result\":\""+status+"\",\"machine_settings_modified\":false,\"running_services_changed\":false,\"reboot_performed\":false}";}
  public void close(){}
 }
 static class Services implements PhoneSetupEngine.Services{
  String mode;boolean saved,paired;
  Services(String m){mode=m;}
  public String installerUrl(){return "http://192.168.1.70:1234/installer";}
  public String payloadUrl(){return "http://192.168.1.70:1234/payload";}
  public String installerSha(){return "18259ffa8b142de6d19a5eb6ec10251b9b4aeb0aadaa9a8fca903281a1a07e51";}
  public void saveBackup(String b,String sha,String d)throws Exception{if(mode.equals("backup"))throw new IOException("Backup failed");saved=true;}
  public void verifyService(SecurePairing p)throws Exception{if(mode.equals("start"))throw new IOException("Unavailable");}
  public void savePairing(SecurePairing p){paired=true;}
  public void progress(String s){}
 }
 @Test public void successfulFirstInstall()throws Exception{
  Machine m=new Machine("ok");Services s=new Services("ok");
  PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);
  assertTrue(s.saved&&s.paired&&m.activated);assertFalse(m.aborted);
 }
 @Test public void incompatibleAndBusyAreRefused()throws Exception{
  try{PhoneSetupEngine.check(new Machine("incompatible"));fail();}catch(IOException expected){}
  Machine m=new Machine("busy");Services s=new Services("busy");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}catch(IOException expected){}
  assertFalse(s.saved);assertFalse(m.activated);
 }
 @Test public void backupFailureDoesNotStage()throws Exception{
  Machine m=new Machine("backup");Services s=new Services("backup");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}catch(IOException expected){}
  assertFalse(m.commands.stream().anyMatch(c->c.contains("--stage")));assertFalse(m.activated);
 }
 @Test public void failedStageAttemptsGuardedRollback()throws Exception{
  Machine m=new Machine("stagefail");Services s=new Services("stagefail");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}catch(IOException expected){}
  assertTrue(m.aborted);assertFalse(m.activated);assertFalse(s.paired);
 }
 @Test public void lostWifiDoesNotRepeatWrites()throws Exception{
  Machine m=new Machine("wifi");Services s=new Services("wifi");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}catch(IOException expected){}
  assertEquals(1,m.commands.stream().filter(c->c.contains("--stage")).count());assertFalse(s.paired);assertFalse(m.aborted);
 }
 @Test public void unconfirmedStartupDoesNotPairOrRetry()throws Exception{
  Machine m=new Machine("start");Services s=new Services("start");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}catch(IOException expected){}
  assertTrue(m.activated);assertFalse(s.paired);assertFalse(m.aborted);
 }
 @Test public void stockIdleRecorderFailureIsNotReportedAsBusy()throws Exception{
  // Build 118 discarded this stock recorder error and reported only “busy or ...”.
  Machine m=new Machine("idleerror");Services s=new Services("idleerror");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}
  catch(PhoneSetupEngine.SetupFailure e){
   assertEquals("Stock idle recorder",e.check);
   assertTrue(e.value.startsWith("cannot open process memory read-only; samples=0"));
   assertFalse(e.details().contains("token"));
  }
  assertTrue(s.saved);assertFalse(m.activated);
  assertFalse(m.commands.stream().anyMatch(c->c.contains("--stage")));
 }
 @Test public void idlePermissionFailureIsDistinct()throws Exception{
  Machine m=new Machine("chmodfail");Services s=new Services("ok");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Idle recorder permissions",e.check);}
  assertFalse(m.activated);
 }
 @Test public void idleValuesAndUntrustedOutputAreSafe()throws Exception{
  int[] r=new int[112];r[33]=0x141;r[6]=1;
  String row=new org.json.JSONObject().put("type","sample").put("registers",new org.json.JSONArray(r)).toString();
  assertTrue(PhoneSetupEngine.idleValues(row).contains("state r33=0x0141"));
  assertEquals("Recorder did not complete (no recognized reason)",PhoneSetupEngine.captureReason("secret=abc"));
 }

 @Test public void stockIdleSamplesAcceptStandbyAndRejectRealActivity()throws Exception{
  String ok=idleSamples("773");
  PhoneSetupEngine.verifyIdleSamples(ok,"773");
  // Standby flags other than the activity mask are allowed.
  PhoneSetupEngine.verifyIdleSamples(ok.replace("257,","8449,"),"773");
  String busy=ok.replace("257,","321,"); // grinder bit 0x40
  try{PhoneSetupEngine.verifyIdleSamples(busy,"773");fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Stock idle registers",e.check);assertTrue(e.value.contains("0x0141"));}
 }
 @Test public void incompleteOrWrongIdentityNeverPasses()throws Exception{
  for(String output:new String[]{idleSamples("774"),idleSamples("773").replace("RP_IDLE_RC=0","RP_IDLE_RC=3")}){
   try{PhoneSetupEngine.verifyIdleSamples(output,"773");fail();}
   catch(PhoneSetupEngine.SetupFailure expected){assertEquals("Stock idle recorder",expected.check);}
  }
 }

 @Test public void partialDownloadRetriesBeforeStageOnly()throws Exception{
  Machine m=new Machine("partial");Services svc=new Services("ok");
  PhoneSetupEngine.install(m,svc,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);
  assertEquals(4,m.fetches);assertTrue(m.activated);
 }
 @Test public void truncatedDownloadStopsAfterThreeRetries()throws Exception{
  Machine m=new Machine("truncated");Services svc=new Services("ok");
  try{PhoneSetupEngine.install(m,svc,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Idle recorder size",e.check);assertEquals("received 13032 of 70532 bytes",e.value);}
  assertEquals(4,m.fetches);assertFalse(m.activated);
  assertFalse(m.commands.stream().anyMatch(c->c.contains("--stage")));
 }
 @Test public void payloadSizeFailureIncludesOnlySafeDetails()throws Exception{
  try{PhoneSetupEngine.verifiedAction("RP_BETA_INSTALL_STOP: payload size mismatch: rp-secure-link-armv7 received 13032 of 6684796 bytes","stage");fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Payload size",e.check);assertTrue(e.value.contains("13032 of 6684796 bytes"));}
 }

 @Test public void verifiedNewPairingIsSavedEvenIfStartupConfirmationFails()throws Exception{
  Machine m=new Machine("confirmfail"){
   @Override public String command(String c)throws Exception{
    if(c.contains("--confirm-live"))return result("failed","confirm-live");
    return super.command(c);
   }
  };
  Services s=new Services("ok");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Startup confirmation",e.check);}
  assertTrue(s.paired);assertFalse(m.aborted);
 }
 @Test public void failedVerificationLeavesPreviousPairingUntouchedAndNamesCheck()throws Exception{
  Machine m=new Machine("start");Services s=new Services("start");
  try{PhoneSetupEngine.install(m,s,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Secure Link startup",e.check);assertFalse(e.details().contains("token"));}
  assertFalse(s.paired);
  assertFalse(m.commands.stream().anyMatch(c->c.contains("--confirm-live")));
 }
 @Test public void recoveryReadsOnlyPhoneExportAndRejectsInvalidData()throws Exception{
  Machine m=new Machine("ok");
  SecurePairing p=PairingRecovery.read(m,"192.168.1.79");
  assertEquals("a".repeat(64),p.pin);
  assertEquals(Collections.singletonList("cat /customer/rotarypumpers-beta-recovery/pairing/phone-pairing.json"),m.commands);
  Machine bad=new Machine("ok"){@Override public String command(String c){return "{bad";}};
  try{PairingRecovery.read(bad,"192.168.1.79");fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Phone pairing file",e.check);assertFalse(e.details().contains("{bad"));}
 }
 @Test public void controllerVersionIsDecodedLittleEndianAndMustBeConsistent()throws Exception{
  int[] r=new int[112];r[80]=0x3556;r[81]=0x312e;r[82]=0x342e;r[67]=120;r[49]=122;r[61]=60;
  assertEquals("V5.1.4",PhoneSetupEngine.decodeMcu(new org.json.JSONArray(r)));
  PhoneSetupEngine.Electrical e=PhoneSetupEngine.verifyIdleSamples(idleSamples("773"),"773");
  assertEquals("V5.1.4",e.mcu);assertEquals(Integer.valueOf(120),e.factory);assertEquals(Integer.valueOf(122),e.volts);assertEquals(Integer.valueOf(60),e.hz);
  assertTrue(PhoneSetupEngine.supported(e));
  String changed=idleSamples("773").replaceFirst("13654,","12374,");
  assertNull(PhoneSetupEngine.verifyIdleSamples(changed,"773").mcu);
  r[80]=0xffff;assertNull(PhoneSetupEngine.decodeMcu(new org.json.JSONArray(r)));
  for(PhoneSetupEngine.Electrical bad:new PhoneSetupEngine.Electrical[]{
   null,new PhoneSetupEngine.Electrical(null,120,122,60),new PhoneSetupEngine.Electrical("V5.1.3",120,122,60),
   new PhoneSetupEngine.Electrical("V5.1.4",220,122,50),new PhoneSetupEngine.Electrical("V5.1.4",120,230,50),new PhoneSetupEngine.Electrical("V5.1.4",120,122,55),
   new PhoneSetupEngine.Electrical("V5.1.4",120,0,60),new PhoneSetupEngine.Electrical("V5.1.4",120,150,60)}){
   try{PhoneSetupEngine.requireSupported(bad);fail();}catch(PhoneSetupEngine.SetupFailure expected){assertEquals("Electrical compatibility",expected.check);}
  }
  PhoneSetupEngine.requireSupported(e);
  assertTrue(PhoneSetupEngine.supported(new PhoneSetupEngine.Electrical("V5.1.4",220,230,50)));
  assertTrue(PhoneSetupEngine.supported(new PhoneSetupEngine.Electrical("V5.1.4",120,122,50)));
  assertTrue(PhoneSetupEngine.supported(new PhoneSetupEngine.Electrical("V5.1.4",220,230,60)));
  for(int[] v:new int[][]{{120,85},{120,135},{220,198},{220,254}})
   assertTrue(PhoneSetupEngine.supported(new PhoneSetupEngine.Electrical("V5.1.4",v[0],v[1],50)));
  for(int[] v:new int[][]{{120,84},{120,136},{220,197},{220,255}})
   assertFalse(PhoneSetupEngine.supported(new PhoneSetupEngine.Electrical("V5.1.4",v[0],v[1],50)));
  assertFalse(PhoneSetupEngine.supported(new PhoneSetupEngine.Electrical("V5.1.3",220,230,50)));
  assertFalse(PhoneSetupEngine.supported(new PhoneSetupEngine.Electrical("V5.1.4",220,230,50,197,230)));
 }

 @Test public void liveElectricalSummaryUsesOnlyDetectedFields() {
  int[] r=new int[112];r[80]=0x3556;r[81]=0x312e;r[82]=0x342e;
  r[67]=120;r[49]=122;r[61]=60;r[104]=0x4142;
  com.rotarypumpers.meraki.core.Sample sample=new com.rotarypumpers.meraki.core.Sample(1,r,new int[13],"test");
  PhoneSetupEngine.Electrical e=PhoneSetupEngine.fromLive(sample);
  assertEquals("Controller V5.1.4 · 120 V machine · 122 V / 60 Hz",e.summary());
  assertEquals(0x4142,sample.registers[104]);
  assertNull(PhoneSetupEngine.fromLive(new com.rotarypumpers.meraki.core.Sample(1,new int[72],new int[13],"test")));
  assertNull(PhoneSetupEngine.fromLive(null));
 }
 @Test public void liveSummaryDisplaysSupported220Voltage() {
  int[] r=new int[112];r[80]=0x3556;r[81]=0x312e;r[82]=0x342e;r[67]=220;r[49]=230;r[61]=50;
  PhoneSetupEngine.Electrical e=PhoneSetupEngine.fromLive(new com.rotarypumpers.meraki.core.Sample(1,r,new int[13],"test"));
  assertEquals("Controller V5.1.4 · 220 V machine · 230 V / 50 Hz",e.summary());
  assertTrue(PhoneSetupEngine.supported(e));
 }

 @Test public void retainedRecoveryPlanIsAcceptedAndFailuresNameTheCheck()throws Exception{
  org.json.JSONObject plan=new org.json.JSONObject()
   .put("release","beta-0.3.0").put("supported_profile","120-or-220").put("operator_confirmed_mcu_required","5.1.4")
   .put("storage_headroom_ok",true).put("memory_headroom_ok",true).put("state","installed")
   .put("install_preflight",new org.json.JSONObject().put("ready",true).put("kind","retained")
    .put("check","Retained recovery").put("reason","Stock startup and retained pairing verified"));
  PhoneSetupEngine.requireInstallPlan(plan);
  plan.getJSONObject("install_preflight").put("ready",false).put("check","Retained pairing").put("reason","Retained private pairing could not be verified");
  try{PhoneSetupEngine.requireInstallPlan(plan);fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Retained pairing",e.check);assertTrue(e.value.contains("private pairing"));}
  plan.put("storage_headroom_ok",false).put("available_bytes",100).put("required_stage_bytes",200);
  try{PhoneSetupEngine.requireInstallPlan(plan);fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Machine storage",e.check);assertTrue(e.value.contains("100"));assertTrue(e.value.contains("200"));}
 }
 @Test public void unrecognizedRecoveryPlanIsNeverAccepted()throws Exception{
  org.json.JSONObject plan=new org.json.JSONObject()
   .put("release","beta-0.3.0").put("supported_profile","120-or-220").put("operator_confirmed_mcu_required","5.1.4")
   .put("storage_headroom_ok",true).put("memory_headroom_ok",true).put("state","installed");
  try{PhoneSetupEngine.requireInstallPlan(plan);fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Installer preflight",e.check);}
 }

 @Test public void lostConfirmationResponseUsesVerifiedReadback()throws Exception{
  Machine m=new Machine("ok"){
   @Override public String command(String c)throws Exception{
    if(c.contains("--confirm-live"))throw new IOException("Response lost");
    if(c.contains("--status"))return "{\"state\":\"installed\",\"selected_release\":\"beta-0.3.0\",\"startup_selected\":\"companion\",\"startup_confirmed\":true,\"payload_verified\":true,\"pairing_verified\":true,\"transaction_pending\":false,\"staging_pending\":false}";
    return super.command(c);
   }
  };
  Services svc=new Services("ok");
  PhoneSetupEngine.install(m,svc,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);
  assertTrue(svc.paired);assertTrue(m.activated);
  assertEquals(1,m.commands.stream().filter(c->c.contains("--stage")).count());
 }
 @Test public void unconfirmedStartupReadbackNeverReportsReady()throws Exception{
  Machine m=new Machine("ok"){
   @Override public String command(String c)throws Exception{
    if(c.contains("--confirm-live"))return "RP_BETA_INSTALL_STOP: startup selection changed";
    if(c.contains("--status"))return "{\"state\":\"installed\",\"selected_release\":\"beta-0.3.0\",\"startup_selected\":\"stock\",\"startup_confirmed\":false}";
    return super.command(c);
   }
  };
  Services svc=new Services("ok");
  try{PhoneSetupEngine.install(m,svc,"192.168.1.79",PhoneSetupEngine.check(m).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);fail();}
  catch(PhoneSetupEngine.SetupFailure e){assertEquals("Startup confirmation",e.check);assertEquals("Secure Link verified; installer: startup selection changed",e.value);}
  assertTrue(svc.paired);assertFalse(m.aborted);
 }

 @Test public void freshInstallReplacesOldPairingAndReconnectsAfterRestart()throws Exception{
  final String host="192.168.1.79";
  final SecurePairing[] stored={new SecurePairing(host,"e".repeat(64),"f".repeat(64))};
  Machine machine=new Machine("ok"){
   @Override public String command(String command)throws Exception{
    if(command.startsWith("cat /customer/"))return "{\"protocol\":\"rp-secure-stream-v1\",\"certificate_sha256\":\""+ "c".repeat(64)+"\",\"token\":\""+ "d".repeat(64)+"\",\"port\":9443}";
    return super.command(command);
   }
  };
  Services services=new Services("ok"){
   @Override public void verifyService(SecurePairing p)throws Exception{
    if(!p.pin.equals("c".repeat(64))||!p.token.equals("d".repeat(64)))throw new IOException("Wrong pairing");
   }
   @Override public void savePairing(SecurePairing p){stored[0]=p;paired=true;}
  };
  PhoneSetupEngine.install(machine,services,host,PhoneSetupEngine.check(machine)
   .withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),NONCE);
  assertTrue(machine.activated&&services.paired);
  assertEquals("c".repeat(64),stored[0].pin);
  // A normal reboot retains the machine's new identity. Reconnect with the saved phone export.
  SecurePairing afterRestart=SecurePairing.decode(stored[0].encode());
  services.verifyService(afterRestart);
 }
}
