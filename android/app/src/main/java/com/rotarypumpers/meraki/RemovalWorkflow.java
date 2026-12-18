package com.rotarypumpers.meraki;

import org.json.*;
import java.io.*;
import java.util.Locale;
import java.util.regex.*;

/** Resumable, boot-identity gated removal. All machine changes go through service-return. */
final class RemovalWorkflow {
 static final String TOOL="/tmp/rp-service-return-armv7";
 static final String VERSION="0.4.6-service-return-beta52-r7";
 interface Events {void step(String phase,String message);}
 interface Store {
  JSONObject load()throws Exception;
  void save(JSONObject state)throws Exception;
  void clear()throws Exception;
 }
 interface Machine extends AutoCloseable {
  String stamp()throws Exception;
  JSONObject action(String action)throws Exception;
  String backup()throws Exception;
  void close();
 }
 interface Factory {Machine open(String host)throws Exception;}
 interface Delay {void waitForBoot()throws Exception;}
 static final class Failure extends IOException {
  final String step;
  Failure(String step,String detail){super(detail);this.step=step;}
  String details(){return "Step: "+step+"\nRead: "+getMessage();}
 }
 private final Store store;private final Factory factory;private final Delay delay;private final Events events;
 RemovalWorkflow(Store s,Factory f,Delay d,Events e){store=s;factory=f;delay=d;events=e;}
 private static final Pattern STAMP=Pattern.compile("([0-9a-f]{2}(?::[0-9a-f]{2}){5})\\s+([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})");
 private static Matcher stamp(String s)throws Failure{
  Matcher m=STAMP.matcher(s==null?"":s.trim());if(!m.matches())throw new Failure("Machine identity","Hardware or boot identity unavailable");return m;
 }
 private static void checked(JSONObject j,String action)throws Exception{
  if(!"service_return_result".equals(j.optString("type"))||!VERSION.equals(j.optString("version"))||
    !action.equals(j.optString("action"))||!"verified".equals(j.optString("status"))||
    j.optBoolean("factory_reset_performed",true)||j.optBoolean("restart_required",false)!=(action.equals("prepare")||action.equals("finish")))
   throw new Failure(action,"Machine did not verify this step");
 }
 void run(String host)throws Exception{run(host,false);}
 void run(String host,boolean clean)throws Exception{
  JSONObject state=store.load();
  if(state!=null&&state.optBoolean("clean",false)!=clean)
   throw new Failure("Removal mode","Saved removal mode differs; resume the original choice");
  if(state==null){
   events.step("backup","Checking machine and clearing any abandoned removal receipt");
   try(Machine m=factory.open(host)){
    Matcher id=stamp(m.stamp());
    checked(m.action("clear-abandoned"),"clear-abandoned");
    JSONObject plan=m.action("plan");
    if(!"service_return_plan".equals(plan.optString("type"))||!VERSION.equals(plan.optString("version"))||
      !"not_prepared".equals(plan.optString("phase")))throw new Failure("Preflight","Existing removal requires its saved phone record");
    events.step("backup","Saving and verifying the private recovery backup");
    String receipt=m.backup();
    state=new JSONObject().put("host",host).put("hardware",id.group(1)).put("boot",id.group(2))
      .put("phase","preparing").put("backup",receipt).put("clean",clean);
    store.save(state);
    events.step("prepare","Selecting original Meraki startup");
    checked(m.action("prepare"),"prepare");
    state.put("phase","restart1");store.save(state);
   }
  }
  if(!host.equals(state.getString("host")))throw new Failure("Machine identity","Saved removal belongs to a different address");
  for(;;){
   String phase=state.getString("phase");
   if(phase.equals("preparing")){
    try(Machine m=factory.open(host)){
     Matcher id=stamp(m.stamp());same(state,id);
     JSONObject plan=m.action("plan");String p=plan.optString("phase");
     if(p.equals("not_prepared")||p.equals("intent"))checked(m.action("prepare"),"prepare");
     else if(!p.equals("prepared"))throw new Failure("Prepare","Unrecognized removal phase");
     state.put("phase","restart1");store.save(state);
    }
   }else if(phase.equals("restart1")||phase.equals("restart2")){
    boolean first=phase.equals("restart1");
    String baseline=state.getString("boot");
    if(!first){
     // Older saved records lack proof of the boot on which finish completed.
     // Establish a conservative baseline rather than accepting an earlier boot.
     if(!state.has("finishBoot")){
      try(Machine m=factory.open(host)){
       Matcher id=stamp(m.stamp());same(state,id);
       state.put("finishBoot",id.group(2));store.save(state);
      }
     }
     baseline=state.getString("finishBoot");
     if(!baseline.matches("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
      throw new Failure("Restart","Saved cleanup boot identity is invalid");
    }else events.step(phase,"Turn the Meraki off and on. Waiting for its new boot.");
    String boot=waitForNewBoot(host,state,baseline,!first);
    if(first){
     state.put("boot",boot).put("phase","finishing");store.save(state);
    }else{
     state.put("boot",boot).put("phase","verifying");store.save(state);
    }
   }else if(phase.equals("finishing")){
    events.step("finish","Removing verified inactive Companion files");
    try(Machine m=factory.open(host)){
     Matcher id=stamp(m.stamp());same(state,id);
     JSONObject plan=m.action("plan");
     if(!"not_prepared".equals(plan.optString("phase")))checked(m.action("finish"),"finish");
     // This stamp came from the same shell session that completed finish.
     // A lost response resumes conservatively using the current boot.
     state.put("finishBoot",id.group(2)).put("phase","restart2");store.save(state);
    }
   }else if(phase.equals("verifying")){
    events.step("verify","Verifying stock startup and no active Companion files or processes");
    try(Machine m=factory.open(host)){
     same(state,stamp(m.stamp()));checked(m.action("verify"),"verify");
    }
    store.clear();events.step("done","Removed. Your Meraki is back to stock ✓");return;
   }else throw new Failure("Resume","Unrecognized saved removal phase");
  }
 }
 private static void same(JSONObject state,Matcher id)throws Exception{
  if(!state.getString("hardware").equals(id.group(1)))throw new Failure("Machine identity","A different machine answered");
 }
 private String waitForNewBoot(String host,JSONObject state,String baseline,boolean second)throws Exception{
  // Each connection and stamp has its own short timeout. Also cap the whole
  // wait so an unresponsive shell cannot leave the screen spinning forever.
  long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.MINUTES.toNanos(5);
  String last="No response from the machine";
  for(int n=0;n<60&&System.nanoTime()<deadline;n++){
   String response=null;
   try(Machine m=factory.open(host)){
    response=m.stamp();
   }catch(java.net.SocketTimeoutException e){
    last="The machine shell timed out";
   }catch(InterruptedException e){
    Thread.currentThread().interrupt();throw e;
   }catch(Exception e){
    last="The machine shell could not be reached";
   }
   if(response!=null){
    Matcher id=null;
    try{id=stamp(response);}catch(Failure e){last="The machine did not return a valid boot identity";}
    if(id!=null){
     same(state,id);
     if(!baseline.equals(id.group(2))){
      if(second)events.step(n==0?"restart2done":"restart2observed",
       n==0?"Restart already done. Verifying stock.":"Restart detected. Verifying stock.");
      return id.group(2);
     }
     last="The machine answered, but its boot identity has not changed";
    }
   }
   if(n==0||n%6==0){
    events.step(second?"restart2":"restart1",
     (second?"Turn the Meraki off and on once more. ":"Turn the Meraki off and on. ")+
     "Waiting for the new boot. "+last+".");
   }
   delay.waitForBoot();
  }
  throw new Failure("Restart",last+". Restart could not be confirmed within the wait period. Reopen Remove Companion to resume; no files were changed by this check.");
 }
}
