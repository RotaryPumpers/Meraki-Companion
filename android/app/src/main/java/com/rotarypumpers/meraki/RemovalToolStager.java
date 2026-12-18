package com.rotarypumpers.meraki;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/** Replaces only reviewed temporary tools, using a verified same-filesystem rename. */
final class RemovalToolStager implements AutoCloseable {
 interface Fetch {void download(String path)throws Exception;}
 private static final String R16="89441c6c770b36b66eff5a757e5e92b76fb1590c4d78e749f0e9ce56edf115a6";
 private static final String R15="0279b8401fc5c6680860702be55953715eb553a111f8589afecdf535c2fef22d";
 private static final String R10="1a5b7451737675af1ae8195ff4f19b26d219a0d3869e122b4e2b86c85346e03b";
 private static final String R7="4204d1ade8e8c2970402bff7908928284ae0b0ffe2ab56deebbe6db0e91530eb";
 private static final String R8="05beae61d40173045e02f6d3fba6e3c433deaad62c5f8c183d056188fd7ec233";
 private final PhoneSetupEngine.Shell shell;
 private final String path,sha;
 private final Set<String> approved;
 private final Set<Stamp> owned=new HashSet<>();
 private static final class Stamp {
  final String sha;
  Stamp(String s){sha=s;}
  public boolean equals(Object o){return o instanceof Stamp&&sha.equals(((Stamp)o).sha);}
  public int hashCode(){return sha.hashCode();}
 }
 RemovalToolStager(PhoneSetupEngine.Shell shell){
  this(shell,RemovalWorkflow.TOOL,RemovalBundle.SHA,new HashSet<>(Arrays.asList(R7,R8,R10,R15,R16,RemovalBundle.SHA)));
 }
 // Allows the same staging logic to be exercised against a temporary test directory.
 RemovalToolStager(PhoneSetupEngine.Shell shell,String path,String sha,Set<String> approved){
  if(!path.matches("/[A-Za-z0-9_./-]+")||path.contains(".."))throw new IllegalArgumentException("Invalid tool path");
  this.shell=shell;this.path=path;this.sha=sha;this.approved=approved;
 }
 private Stamp inspect(String p)throws Exception{
  // BusyBox ls -di output and inode values vary by filesystem. Only the
  // reviewed content hash identifies a reusable tool. Never follow symlinks.
  String out=shell.command("if [ -L "+p+" ]; then echo RP_TOOL_UNSAFE; elif [ -f "+p+" ]; then if h=$(sha256sum < "+p+"); then printf 'RP_TOOL_SHA=%s\\n' \"${h%% *}\"; else echo RP_TOOL_HASH_FAILED; fi; elif [ -e "+p+" ]; then echo RP_TOOL_UNSAFE; else echo RP_TOOL_ABSENT; fi").trim();
  if(out.equals("RP_TOOL_ABSENT"))return null;
  if(!out.matches("RP_TOOL_SHA=[0-9a-f]{64}"))throw new IOException("Cannot verify temporary utility identity: "+out);
  return new Stamp(out.substring("RP_TOOL_SHA=".length()));
 }
 private String guard(String p,Stamp s){
  if(s==null)return "[ ! -L "+p+" ] && [ ! -e "+p+" ]";
  return "[ ! -L "+p+" ] && [ -f "+p+" ] && { h=$(sha256sum < "+p+") && [ \"${h%% *}\" = \""+s.sha+"\" ]; }";
 }
 private String notRunning(){
  return String.format(Locale.US,"{ command -v readlink >/dev/null 2>&1 && { busy=0; for e in /proc/[0-9]*/exe; do [ \"$(readlink \"$e\" 2>/dev/null)\" = \"%s\" ] && busy=1; done; [ \"$busy\" = 0 ]; }; }",path);
 }
 private void removeIfOwned(String p,Stamp s)throws Exception{
  shell.command("if "+guard(p,s)+" && "+notRunning()+"; then rm -f "+p+"; fi");
 }
 void stage(Fetch fetch)throws Exception{
  Stamp old=inspect(path);
  if(old!=null){
   if(!approved.contains(old.sha))throw new IOException("An unrecognized temporary utility was retained");
   if(!shell.command("if "+notRunning()+"; then echo OK; else echo BUSY; fi").equals("OK"))
    throw new IOException("A removal utility is already running; wait for it to finish");
   owned.add(old);
   if(old.sha.equals(sha)){selfTest(path);return;}
  }
  String dir=path+"-stage-"+UUID.randomUUID(),temp=dir+"/tool";
  boolean created=false;
  try{
   if(!shell.command("mkdir -m 700 "+dir+" && echo OK").equals("OK"))throw new IOException("Cannot create temporary staging folder");
   created=true;
   fetch.download(temp);
   Stamp next=inspect(temp);
   if(next==null||!sha.equals(next.sha))throw new IOException("Removal utility checksum failed");
   if(!shell.command("chmod 700 "+temp+" && echo OK").equals("OK"))throw new IOException("Cannot prepare removal utility");
   selfTest(temp);
   // Track the verified hash before rename in case the shell response is lost.
   owned.add(next);
   String promoted=shell.command("if "+guard(temp,next)+" && "+guard(path,old)+" && "+notRunning()+"; then mv -f "+temp+" "+path+" && echo OK; else echo CHANGED; fi");
   if(!promoted.equals("OK")||!next.equals(inspect(path)))throw new IOException("Temporary utility changed during replacement; retained");
  }finally{
   if(created)try{shell.command("if [ ! -L "+dir+" ] && [ -d "+dir+" ]; then rm -f "+temp+"; rmdir "+dir+"; fi");}catch(Exception ignored){}
  }
 }
 private void selfTest(String p)throws Exception{
  String test=shell.command(p+" --self-test 2>&1");
  if(!test.matches("RP_SERVICE_RETURN_SELF_TEST_OK version="+Pattern.quote(RemovalWorkflow.VERSION)+" device_access=no catalog_paths=[0-9]+"))
   throw new IOException("Removal utility self-test failed");
 }
 public void close(){
  for(Stamp s:owned)try{removeIfOwned(path,s);}catch(Exception ignored){}
  owned.clear();
 }
}
