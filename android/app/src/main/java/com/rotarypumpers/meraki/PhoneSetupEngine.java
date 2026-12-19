package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.SecurePairing;
import org.json.JSONObject;
import java.io.IOException;
import java.util.Locale;

/** First-install workflow. All remote commands are fixed templates. */
final class PhoneSetupEngine {
 interface Shell extends AutoCloseable { String command(String command)throws Exception; void close(); }
 interface Services {
  String installerUrl(); String payloadUrl(); String installerSha();
  void saveBackup(String startup,String sha,String display)throws Exception;
  void verifyService(SecurePairing pairing)throws Exception;
  void savePairing(SecurePairing pairing)throws Exception;
  void progress(String text);
 }
 static final String DISPLAY="434068e7deb042ec6d6b98d004ce83f8dc2a1a178c4df927335c662369346281";
 static final String STOCK="a73659ce00c36521248fcd73514b3b79e8ba0ec388a04a00f552159ef19e9226";
 static final long INSTALLER_SIZE=7602336L;
 static final String SELF="RP_BETA_INSTALL_SELF_TEST_OK version=0.2.4 device_access=no cold_switch=yes";
 static final class Electrical {
  final String mcu;final Integer factory,volts,hz,minVolts,maxVolts;
  Electrical(String m,Integer f,Integer v,Integer h){this(m,f,v,h,v,v);}
  Electrical(String m,Integer f,Integer v,Integer h,Integer min,Integer max){mcu=m;factory=f;volts=v;hz=h;minVolts=min;maxVolts=max;}
  String summary(){return "Controller "+(mcu==null?"unavailable":mcu)+" · "+(factory==null?"unknown":factory+" V machine")+
   " · "+(volts==null?"—":volts+" V")+" / "+(hz==null?"—":hz+" Hz");}
 }
 static final class Check {
  final String display,startup,pid;final Electrical electrical;
  Check(String d,String s,String p){this(d,s,p,null);}
  Check(String d,String s,String p,Electrical e){display=d;startup=s;pid=p;electrical=e;}
  Check withElectrical(Electrical e){return new Check(display,startup,pid,e);}
 }
 static String address(String s)throws Exception{
  String a=com.rotarypumpers.meraki.core.MachineAddress.privateIpv4(s);
  if(!a.matches("[0-9.]+"))throw new IOException("Invalid local address");
  return a;
 }
 static String hashLine(String line,String path)throws Exception{
  if(!line.matches("[0-9a-f]{64}  "+java.util.regex.Pattern.quote(path)))throw new IOException("Could not read machine identity");
  return line.substring(0,64);
 }
 static Check check(Shell shell)throws Exception{
  String discover="for attempt in 1 2 3 4; do roots=''; for d in /proc/[0-9]*; do p=${d##*/}; x=$(readlink \"$d/exe\" 2>/dev/null); case \"$x\" in /customer/demo_v9|/new_customer/demo_v9) ;; *) continue;; esac; t=$(awk '/^Tgid:/{print $2}' \"$d/status\" 2>/dev/null); q=$(awk '/^PPid:/{print $2}' \"$d/status\" 2>/dev/null); [ \"$t\" = \"$p\" ] && [ -n \"$q\" ] || continue; px=$(readlink /proc/$q/exe 2>/dev/null); case \"$px\" in /customer/demo_v9|/new_customer/demo_v9) continue;; esac; roots=\"$roots $p\"; done; set -- $roots; if [ \"$#\" -eq 1 ]; then echo \"$1\"; break; fi; if [ \"$attempt\" -eq 4 ]; then echo none; else sleep 1; fi; done";
  String raw=shell.command("id -u\nuname -m\n"+discover).trim();
  String[] identity=raw.split("\\s+");
  if(identity.length!=3||!identity[0].equals("0")||!identity[1].equals("armv7l")||!identity[2].matches("[0-9]{1,8}"))
   throw new SetupFailure("Machine identity","Expected root, armv7l and one display process; received "+safePlanText(raw.replace('\n',' ')),
    "This machine does not match the supported stock display.");
  String path="/proc/"+identity[2]+"/exe";
  String display;
  try{display=hashLine(shell.command("sha256sum "+path),path);}
  catch(Exception e){throw new SetupFailure("Display checksum","Checksum could not be read","The display identity could not be verified.");}
  if(!display.equals(DISPLAY))throw new SetupFailure("Display checksum",display,"Display build is not supported by this package.");
  String startup;
  try{startup=hashLine(shell.command("sha256sum /customer/demo.sh"),"/customer/demo.sh");}
  catch(Exception e){throw new SetupFailure("Stock startup","Checksum could not be read","Startup could not be verified.");}
  if(!startup.equals(STOCK))throw new SetupFailure("Stock startup",startup,
   "Startup is already modified or unrecognized. Use the existing machine connection or recovery kit.");
  return new Check(display,startup,identity[2]);
 }
 static void verifiedAction(String out,String action)throws Exception{
  java.util.regex.Matcher size=java.util.regex.Pattern.compile("RP_BETA_INSTALL_STOP: payload size mismatch: (rp-[a-z0-9-]+) received ([0-9]+) of ([0-9]+) bytes").matcher(out);
  if(size.find())throw new SetupFailure("Payload size",size.group(1)+": received "+size.group(2)+" of "+size.group(3)+" bytes","A payload transfer was incomplete.");
  JSONObject j=new JSONObject(out.trim());
  if(!action.equals(j.optString("action"))||!"verified".equals(j.optString("result"))
    ||j.optBoolean("machine_settings_modified",true)||j.optBoolean("running_services_changed",true)||j.optBoolean("reboot_performed",true))
   throw new IOException("Machine did not confirm "+action);
 }
 /** Safe, user-visible diagnostics. Never include shell commands, tokens or pairing data. */
 static final class SetupFailure extends IOException {
  final String check, value;
  SetupFailure(String check,String value,String message){super(message);this.check=check;this.value=value;}
  String details(){return "Check: "+check+"\nRead: "+value;}
 }
 static String confirmationReason(String output){
  String[] allowed={"unknown action","not a pending first installation on this boot","not a first installation eligible for live confirmation","startup selection changed",
   "expected Companion services are not running","running executable checksum mismatch","another Companion release is running"};
  for(String reason:allowed)if(output.contains("RP_BETA_INSTALL_STOP: "+reason))return "Secure Link verified; installer: "+reason;
  return "Secure Link verified and pairing saved; installer did not return a verified confirmation";
 }
 static String safeFailure(Exception e){
  // Exception messages can contain machine data. Report only fixed categories.
  for(Throwable t=e;t!=null;t=t.getCause()){
   if(t instanceof java.security.cert.CertificateException)return "Machine certificate did not match the new pairing";
   if(t instanceof java.net.SocketTimeoutException)return "Secure Link did not respond in time";
   if(t instanceof java.net.ConnectException)return "Secure Link refused the connection";
   if(t instanceof javax.net.ssl.SSLException)return "Secure TLS handshake failed";
  }
  return "Secure Link response or version was not accepted";
 }
 static String captureReason(String output){
  // Only accept fixed recorder messages. Never surface arbitrary shell output.
  String[] reasons={"unsupported display executable SHA256","cannot inspect executable","cannot inspect memory mappings",
   "cannot open process memory read-only","short or failed process-memory read","invalid application pointer or cache bounds",
   "cache changed throughout bounded retries","process disappeared","process identity changed","identity changed during sample",
   "identity changed during verification","cache mapping changed","idle trial stopped: grinder, water, brew, steam or pump active"};
  for(String reason:reasons)if(output.contains("RP_CAPTURE_ERROR: "+reason))return reason;
  return "Recorder did not complete (no recognized reason)";
 }
 static String idleValues(String json)throws Exception{
  JSONObject row=new JSONObject(json.trim());
  if(!"sample".equals(row.optString("type")))throw new IOException("Invalid idle sample");
  org.json.JSONArray r=row.getJSONArray("registers");
  if(r.length()!=112)throw new IOException("Invalid register count");
  return String.format(Locale.US,"r6=%d, water r16=%d, brew r22=%d, steam r24=%d, state r33=0x%04X, pump r52=%d",
   r.getInt(6),r.getInt(16),r.getInt(22),r.getInt(24),r.getInt(33),r.getInt(52));
 }
 /** Only downloads made before staging may be retried. Size is checked first. */
 static void fetchVerified(Shell s,String path,String url,long expected,String sha,String label)throws Exception{
  java.util.regex.Pattern status=java.util.regex.Pattern.compile("RP_FETCH_RC=([0-9]+) SIZE=([0-9]+)");
  for(int attempt=0;attempt<4;attempt++){
   String response=s.command("wget -q -T 120 -O "+path+" "+url+"; rc=$?; "+
    "if [ -f "+path+" ]; then n=$(wc -c < "+path+"); else n=0; fi; "+
    "printf 'RP_FETCH_RC=%s SIZE=%s\\n' \"$rc\" \"$n\"");
   java.util.regex.Matcher m=status.matcher(response.trim().replaceAll("SIZE=\\s+","SIZE="));
   if(!m.matches())throw new SetupFailure(label+" download","Size response unavailable","Could not verify the download size. Nothing was installed.");
   int rc=Integer.parseInt(m.group(1));long received=Long.parseLong(m.group(2));
   if(received>0&&received<expected&&attempt<3)continue;
   if(received!=expected)throw new SetupFailure(label+" size","received "+received+" of "+expected+" bytes",
    "The download was incomplete. Nothing was installed.");
   if(rc!=0)throw new SetupFailure(label+" download","wget exit "+rc,"The download failed. Nothing was installed.");
   String actual=hashLine(s.command("sha256sum "+path),path);
   if(!sha.equals(actual))throw new SetupFailure(label+" checksum",actual,"The download checksum did not match. Nothing was installed.");
   return;
  }
  throw new IOException("Download did not complete.");
 }
 static Electrical verifyIdle(Shell s,String capture,String payload,String pid)throws Exception{
  fetchVerified(s,capture,payload+"/rp-capture-armv7",70532L,
   "78cff842c85a653fd174918bc43544a385792205f59373eb61760d7b6dd1b2fa","Idle recorder");
  if(!s.command("chmod 700 "+capture+" && echo RP_CHMOD_OK").equals("RP_CHMOD_OK"))
   throw new SetupFailure("Idle recorder permissions","chmod failed","Could not prepare the idle recorder. Nothing was installed.");
  // Read the same stock cache directly. Give slow displays a bounded 25 seconds
  // and retain the samples, instead of discarding the recorder's rejection details.
  String result=s.command(capture+" "+pid+" 500 10 2>&1 & p=$!; "+
   "(sleep 25; kill \"$p\" 2>/dev/null) & w=$!; wait \"$p\"; rc=$?; "+
   "kill \"$w\" 2>/dev/null; wait \"$w\" 2>/dev/null; printf '\\nRP_IDLE_RC=%s\\n' \"$rc\"");
  return verifyIdleSamples(result,pid);
 }
 /** Each 16-bit register holds two ASCII bytes, low byte first. */
 static String decodeMcu(org.json.JSONArray r){
  if(r==null||r.length()<83)return null;
  StringBuilder text=new StringBuilder();
  for(int i=80;i<=82;i++){
   Object value=r.opt(i);
   if(!(value instanceof Number))return null;
   int word=((Number)value).intValue();if(word<0||word>65535)return null;
   text.append((char)(word&255)).append((char)((word>>>8)&255));
  }
  String version=text.toString();
  return version.matches("V[0-9]\\.[0-9]\\.[0-9]")?version:null;
 }
 static Electrical verifyIdleSamples(String output,String pid)throws Exception{
  int count=0;boolean identity=false,complete=false,consistent=true,frequencyConsistent=true,factoryConsistent=true,voltageValid=true;
  String unsafe=null,mcu=null;Integer factory=null,hz=null;
  java.util.ArrayList<Integer> volts=new java.util.ArrayList<>();
  for(String line:output.split("\n")){
   line=line.trim();
   if(line.equals("RP_IDLE_RC=0")){complete=true;continue;}
   if(!line.startsWith("{"))continue;
   JSONObject row;
   try{row=new JSONObject(line);}catch(Exception e){throw new SetupFailure("Stock idle samples","Invalid sample","The machine's idle state could not be confirmed. Nothing was installed.");}
   if("metadata".equals(row.optString("type"))){
    identity=DISPLAY.equals(row.optString("display_sha256"))&&pid.equals(row.optString("pid"));
   }else if("sample".equals(row.optString("type"))){
    org.json.JSONArray r=row.getJSONArray("registers");
    if(r.length()!=112||row.getInt("seq")!=count)throw new SetupFailure("Stock idle samples","Invalid sample sequence","The machine's idle state could not be confirmed. Nothing was installed.");
    String version=decodeMcu(r);
    if(version==null||(count>0&&!version.equals(mcu)))consistent=false;
    if(count==0)mcu=version;
    Integer f=word(r,67),v=word(r,49),h=word(r,61);
    if(f==null||(count>0&&!f.equals(factory)))factoryConsistent=false;
    if(h==null||(count>0&&!h.equals(hz)))frequencyConsistent=false;
    if(count==0){factory=f;hz=h;}
    if(v==null||v<1||v>300)voltageValid=false;else volts.add(v);
    if(r.getInt(6)!=0||r.getInt(16)!=0||r.getInt(22)!=0||r.getInt(24)!=0||
       (r.getInt(33)&0x5240)!=0||r.getInt(52)!=0)unsafe=idleValues(line);
    count++;
   }
  }
  if(unsafe!=null)throw new SetupFailure("Stock idle registers",unsafe,"The display reported activity. Keep the machine idle before trying again.");
  if(!complete||!identity||count!=10)
   throw new SetupFailure("Stock idle recorder",captureReason(output)+"; samples="+count+", identity="+identity+", completed="+complete,
    "The machine's idle state could not be confirmed. Nothing was installed.");
  java.util.Collections.sort(volts);
  Integer measured=voltageValid&&!volts.isEmpty()?volts.get(volts.size()/2):null;
  return new Electrical(consistent?mcu:null,factoryConsistent?factory:null,measured,frequencyConsistent?hz:null,
   measured==null?null:volts.get(0),measured==null?null:volts.get(volts.size()-1));
 }
 static Electrical fromLive(com.rotarypumpers.meraki.core.Sample sample){
  if(sample==null||sample.registers.length<112)return null;
  org.json.JSONArray r=new org.json.JSONArray();
  for(int value:sample.registers)r.put(value);
  String mcu=decodeMcu(r);Integer factory=word(r,67),volts=word(r,49),hz=word(r,61);
  if(volts==null||volts<1||volts>300)volts=null;
  return new Electrical(mcu,factory,volts,hz);
 }
 static Integer word(org.json.JSONArray r,int index){
  Object value=r.opt(index);if(!(value instanceof Number))return null;
  int n=((Number)value).intValue();return n>=0&&n<=65535?n:null;
 }
 // Apply the same inclusive limits to every idle sample in the installer.
 static boolean supported(Electrical e){
  if(e==null||!"V5.1.4".equals(e.mcu)||e.factory==null||e.hz==null||
     (e.hz!=50&&e.hz!=60)||e.minVolts==null||e.maxVolts==null||
     e.minVolts>e.maxVolts)return false;
  if(e.factory==120)return e.minVolts>=85&&e.maxVolts<=135;
  if(e.factory==220)return e.minVolts>=198&&e.maxVolts<=254;
  return false;
 }
 static void requireSupported(Electrical e)throws SetupFailure{
  if(!supported(e))throw new SetupFailure("Electrical compatibility",e==null?"No consistent readings":e.summary(),
   "This package requires controller V5.1.4, a 120 V or 220 V factory setting, 50 or 60 Hz, and mains within 85–135 V or 198–254 V respectively. Nothing was installed.");
 }
 /** Interpret the verified installer's structured plan. Never accept an unknown state. */
 static void requireInstallPlan(JSONObject plan)throws SetupFailure{
  if(!"beta-0.3.0".equals(plan.optString("release")))
   throw new SetupFailure("Installer release","Unexpected release","This installer does not match the package. Nothing was installed.");
  if(!"120-or-220".equals(plan.optString("supported_profile"))||!"5.1.4".equals(plan.optString("operator_confirmed_mcu_required")))
   throw new SetupFailure("Installer compatibility","Profile or controller mismatch","This installer does not match the machine. Nothing was installed.");
  if(!plan.optBoolean("storage_headroom_ok",false))
   throw new SetupFailure("Machine storage","Available "+plan.optLong("available_bytes",-1)+" bytes; required "+plan.optLong("required_stage_bytes",-1)+" bytes","There is not enough verified storage. Nothing was installed.");
  if(!plan.optBoolean("memory_headroom_ok",false))
   throw new SetupFailure("Machine memory","Insufficient or unreadable memory headroom","Nothing was installed.");
  if(!plan.optString("preflight_error","").isEmpty())
   throw new SetupFailure("Machine identity",safePlanText(plan.optString("preflight_error")),"Machine identity check failed. Nothing was installed.");
  if(!plan.optString("startup_error","").isEmpty()||plan.optBoolean("transaction_pending",false)||plan.optBoolean("staging_pending",false))
   throw new SetupFailure("Installer transaction","Startup or a pending transaction needs review","Nothing was installed.");
  JSONObject ready=plan.optJSONObject("install_preflight");
  if(ready==null||!ready.optBoolean("ready",false))
   throw new SetupFailure(ready==null?"Installer preflight":safePlanText(ready.optString("check","Installer preflight")),
    ready==null?"Readiness result missing":safePlanText(ready.optString("reason","Readiness not confirmed")),
    "Machine preflight did not pass. Nothing was installed.");
  String kind=ready.optString("kind"), state=plan.optString("state");
  boolean fresh=kind.equals("fresh")&&state.equals("not installed or recovery unavailable")&&
   "lstat /customer/rotarypumpers-beta-recovery: no such file or directory".equals(plan.optString("detail"));
  boolean retained=kind.equals("retained")&&(state.equals("installed")||state.equals("uninstalled"));
  if(!fresh&&!retained)
   throw new SetupFailure("Recovery state","Readiness "+safePlanText(kind)+"; state "+safePlanText(state),
    "The retained recovery state could not be confirmed. Nothing was installed.");
 }
 static String safePlanText(String s){
  // Only bounded plain text from the checksum-verified installer is shown.
  return s==null?"unavailable":s.replaceAll("[^A-Za-z0-9 /:.,_-]","?").substring(0,Math.min(180,s.length()));
 }
 // A response can be lost after the installer committed confirmation.
 // Accept a read-back only when startup, release and pairing all verify.
 static void confirmStartup(Shell s,Services svc,SecurePairing pairing,String tool)throws Exception{
  String confirmation="";
  try{
   confirmation=s.command(tool+" --confirm-live");
   verifiedAction(confirmation,"confirm-live");
   return;
  }catch(Exception failure){
   try{
    JSONObject status=new JSONObject(s.command(tool+" --status"));
    if("installed".equals(status.optString("state"))&&"beta-0.3.0".equals(status.optString("selected_release"))&&
      "companion".equals(status.optString("startup_selected"))&&status.optBoolean("startup_confirmed",false)&&
      status.optBoolean("payload_verified",false)&&status.optBoolean("pairing_verified",false)&&
      !status.optBoolean("transaction_pending",true)&&!status.optBoolean("staging_pending",true)){
     svc.verifyService(pairing);
     return;
    }
   }catch(Exception ignored){}
   throw new SetupFailure("Startup confirmation",confirmationReason(confirmation),
    "Phone pairing was saved. Keep the backup and do not reinstall.");
  }
 }
 static SecurePairing install(Shell s,Services svc,String host,Check prior,String nonce)throws Exception{
  host=address(host);
  if(!nonce.matches("[0-9a-f]{24}")||!svc.installerSha().matches("[0-9a-f]{64}")||
    !svc.installerUrl().matches("http://[0-9.]+:[0-9]+/installer")||
    !svc.payloadUrl().matches("http://[0-9.]+:[0-9]+/payload"))throw new IOException("Invalid local setup session");
  svc.progress(SetupProgress.CHECK.message);
  Check current=check(s);
  if(!current.display.equals(prior.display)||!current.startup.equals(prior.startup))throw new IOException("Machine changed. Check it again.");
  String busy=s.command("pidof rp-settings-service-059-armv7 rp-secure-link-armv7 || true");
  if(!busy.trim().isEmpty())throw new IOException("Companion services are already running.");
  String detach=s.command("if command -v setsid >/dev/null 2>&1; then echo setsid; elif command -v nohup >/dev/null 2>&1; then echo nohup; else echo unavailable; fi").trim();
  if(!detach.equals("setsid")&&!detach.equals("nohup"))throw new IOException("The machine cannot safely start background services.");
  svc.progress(SetupProgress.BACKUP.message);
  String boot=s.command("base64 /customer/demo.sh");
  svc.saveBackup(boot,current.startup,current.display);
  String tool="/tmp/rp-phone-"+nonce;
  String capture=tool+"-idle";
  boolean downloaded=false, staged=false, activated=false, starting=false;
  try{
   svc.progress(SetupProgress.COPY.message);
   svc.progress("Checking that the machine is idle");
   {
    Electrical electrical=verifyIdle(s, capture, svc.payloadUrl(), current.pid);
    requireSupported(electrical);
    if(prior.electrical==null||!electrical.mcu.equals(prior.electrical.mcu)||
      !electrical.factory.equals(prior.electrical.factory)||!electrical.hz.equals(prior.electrical.hz))
     throw new SetupFailure("Electrical compatibility","Readings changed since compatibility check","Check compatibility again. Nothing was installed.");
   }
   fetchVerified(s,tool,svc.installerUrl(),INSTALLER_SIZE,svc.installerSha(),"Installer");
   downloaded=true;
   if(!s.command("chmod 700 "+tool+" && "+tool+" --self-test").equals(SELF))throw new IOException("Installer check failed.");
   JSONObject plan;
   try{plan=new JSONObject(s.command(tool+" --plan"));}
   catch(Exception e){throw new SetupFailure("Installer plan","No valid plan returned","Machine preflight could not be read. Nothing was installed.");}
   requireInstallPlan(plan);
   svc.progress(SetupProgress.INSTALL.message);
   // A failed stage can leave a journal. The guarded abort only accepts an unchanged stock startup.
   staged=true;
   verifiedAction(s.command(tool+" --stage --source "+svc.payloadUrl()+" --machine-profile 120-or-220 --mcu-version 5.1.4 --electrical-capture "+capture+""),"stage");
   SecurePairing pairing=PairingRecovery.read(s,host);
   svc.progress(SetupProgress.START.message);
   verifiedAction(s.command(tool+" --activate"),"activate");
   activated=true;
   starting=true;
   s.command(detach+" /bin/sh /customer/rotarypumpers-beta/current/service.sh </dev/null >/dev/null 2>&1 &");
   svc.progress(SetupProgress.PAIR.message);
   try{svc.verifyService(pairing);}
   catch(Exception e){throw new SetupFailure("Secure Link startup",safeFailure(e),"The installed service could not verify this phone. Use Pair this phone; do not reinstall.");}
   try{svc.savePairing(pairing);}
   catch(Exception e){throw new SetupFailure("Phone pairing storage","Verified pairing could not be saved on this phone","The service answered, but the phone could not save its pairing. Use Pair this phone.");}
   svc.progress(SetupProgress.CONFIRM.message);
   confirmStartup(s,svc,pairing,tool);
   return pairing;
  }catch(Exception failure){
   if(staged&&!starting){
    try{
     if(activated)verifiedAction(s.command(tool+" --abort-first-install"),"abort-first-install");
     else verifiedAction(s.command(tool+" --abort-prepared"),"abort-prepared");
     if(failure instanceof SetupFailure){
      SetupFailure detail=(SetupFailure)failure;
      throw new SetupFailure(detail.check,detail.value,"Installation stopped. Stock startup restored. No automatic retry.");
     }
     throw new IOException("Installation stopped. Stock startup restored. No automatic retry.",failure);
    }catch(IOException rollback){
     if(rollback.getMessage().startsWith("Installation stopped."))throw rollback;
     throw new IOException("Installation stopped; recovery could not be confirmed. Keep the backup and use the recovery kit.",failure);
    }catch(Exception rollback){throw new IOException("Installation stopped; recovery could not be confirmed. Keep the backup and use the recovery kit.",failure);}
   }
   if(starting&&failure instanceof SetupFailure)throw failure;
   if(starting)throw new SetupFailure("Service launch","Launch or connection did not complete","Keep the backup. Use Pair this phone to check the installed service; do not reinstall.");
   throw failure;
  }finally{try{s.command("rm -f "+tool+" "+capture);}catch(Exception ignored){}}
 }
}
