package com.rotarypumpers.meraki;

import org.json.*;
import org.junit.*;
import java.util.*;
import static org.junit.Assert.*;

public class RemovalWorkflowTest {
 static final String MAC="00:11:22:33:44:55";
 static String boot(int n){return String.format(Locale.US,"00000000-0000-0000-0000-%012d",n);}
 static class Sim implements RemovalWorkflow.Store,RemovalWorkflow.Factory,RemovalWorkflow.Delay {
  JSONObject state;int boot=1;String phase="not_prepared",fail="",mac=MAC;boolean restart=true,backup,rebootAfterFinish;int stampFailures;
  List<String> calls=new ArrayList<>();
  public JSONObject load()throws Exception{return state==null?null:new JSONObject(state.toString());}
  public void save(JSONObject j)throws Exception{state=new JSONObject(j.toString());}
  public void clear(){state=null;}
  public void waitForBoot(){if(restart)boot++;}
  public RemovalWorkflow.Machine open(String host){return new RemovalWorkflow.Machine(){
   public String stamp()throws Exception{
    if(stampFailures>0){stampFailures--;throw new java.net.SocketTimeoutException("simulated stalled shell");}
    return mac+" "+boot(boot);
   }
   public JSONObject action(String a)throws Exception{
    calls.add(a);if(a.equals(fail))throw new java.io.IOException("simulated "+a);
    if(a.equals("plan"))return new JSONObject().put("type","service_return_plan").put("version",RemovalWorkflow.VERSION).put("phase",phase);
    if(a.equals("prepare"))phase="prepared";
    if(a.equals("finish")){assertTrue(boot>=2);phase="not_prepared";if(rebootAfterFinish)boot++;}
    if(a.equals("verify"))assertTrue(boot>=3);
    return new JSONObject().put("type","service_return_result").put("version",RemovalWorkflow.VERSION)
     .put("action",a).put("status","verified").put("factory_reset_performed",false)
     .put("restart_required",a.equals("prepare")||a.equals("finish"));
   }
   public String backup()throws Exception{calls.add("backup");if(fail.equals("backup"))throw new Exception("backup failed");backup=true;return "private:hash";}
   public void close(){}
  };}
  void run()throws Exception{new RemovalWorkflow(this,this,this,(p,m)->calls.add("ui:"+p)).run("192.168.1.70");}
 }
 @Test public void fullFlowRequiresBackupAndBothBoots()throws Exception{
  Sim s=new Sim();s.run();assertNull(s.state);assertTrue(s.backup);assertEquals(3,s.boot);
  assertTrue(s.calls.indexOf("backup")<s.calls.indexOf("prepare"));
  assertTrue(s.calls.indexOf("prepare")<s.calls.indexOf("ui:restart1"));
  assertTrue(s.calls.indexOf("ui:restart1")<s.calls.indexOf("finish"));
  assertTrue(s.calls.indexOf("finish")<s.calls.indexOf("ui:restart2"));
  assertTrue(s.calls.indexOf("ui:restart2")<s.calls.indexOf("verify"));
 }
 @Test public void failuresNeverReportSuccess()throws Exception{
  for(String step:new String[]{"clear-abandoned","backup","prepare","finish","verify"}){
   Sim s=new Sim();s.fail=step;
   try{s.run();fail(step);}catch(Exception expected){}
   assertFalse(s.calls.contains("ui:done"));
   if(step.equals("backup"))assertFalse(s.calls.contains("prepare"));
   if(step.equals("finish")||step.equals("verify"))assertNotNull(s.state);
  }
 }
 @Test public void restartTimeoutResumesWithoutRepeatingWrites()throws Exception{
  Sim s=new Sim();s.restart=false;
  try{s.run();fail();}catch(RemovalWorkflow.Failure expected){assertEquals("Restart",expected.step);}
  assertNotNull(s.state);assertFalse(s.calls.contains("finish"));
  s.boot=2;s.restart=true;s.run();assertNull(s.state);
  assertEquals(1,Collections.frequency(s.calls,"prepare"));assertEquals(1,Collections.frequency(s.calls,"finish"));
 }
 @Test public void resumesSavedFinishingWithoutRepeatingPreparation()throws Exception{
  Sim s=new Sim();s.boot=2;s.phase="prepared";s.fail="finish";
  s.state=new JSONObject().put("host","192.168.1.70").put("hardware",MAC).put("boot",boot(2))
   .put("phase","finishing").put("backup","private:hash");
  try{s.run();fail();}catch(java.io.IOException expected){}
  assertNotNull(s.state);assertEquals("finishing",s.state.getString("phase"));
  assertFalse(s.calls.contains("prepare"));assertFalse(s.calls.contains("backup"));
  s.fail="";s.run();assertNull(s.state);assertEquals(3,s.boot);
  assertEquals(2,Collections.frequency(s.calls,"finish"));
 }
 @Test public void restartAfterFinishIsReportedAlreadyDone()throws Exception{
  Sim s=new Sim();s.rebootAfterFinish=true;s.run();
  assertNull(s.state);assertEquals(3,s.boot);
  assertTrue(s.calls.contains("ui:restart2done"));assertFalse(s.calls.contains("ui:restart2"));
 }
 @Test public void bootBeforeFinishDoesNotCountAsSecondRestart()throws Exception{
  Sim s=new Sim();s.boot=3;s.phase="removing";
  s.state=new JSONObject().put("host","192.168.1.70").put("hardware",MAC).put("boot",boot(2))
   .put("phase","finishing").put("backup","private:hash");
  s.run();assertNull(s.state);assertEquals(4,s.boot);
  assertTrue(s.calls.contains("ui:restart2"));assertFalse(s.calls.contains("ui:restart2done"));
 }
 @Test public void legacyRestartRecordRequiresConservativeNewBoot()throws Exception{
  Sim s=new Sim();s.boot=3;s.phase="not_prepared";
  s.state=new JSONObject().put("host","192.168.1.70").put("hardware",MAC).put("boot",boot(2))
   .put("phase","restart2").put("backup","private:hash");
  s.run();assertNull(s.state);assertEquals(4,s.boot);
  assertTrue(s.calls.contains("ui:restart2"));assertFalse(s.calls.contains("ui:restart2done"));
 }
 @Test public void malformedFinishBootCannotSkipRestart()throws Exception{
  Sim s=new Sim();s.boot=3;
  s.state=new JSONObject().put("host","192.168.1.70").put("hardware",MAC).put("boot",boot(2))
   .put("finishBoot","invalid").put("phase","restart2").put("backup","private:hash");
  try{s.run();fail();}catch(RemovalWorkflow.Failure expected){assertEquals("Restart",expected.step);}
  assertFalse(s.calls.contains("verify"));assertNotNull(s.state);
 }
 @Test public void differentMachineCannotContinue()throws Exception{
  Sim s=new Sim();s.restart=false;try{s.run();fail();}catch(RemovalWorkflow.Failure expected){}
  s.mac="00:11:22:33:44:66";s.boot=2;
  try{s.run();fail();}catch(RemovalWorkflow.Failure expected){assertEquals("Machine identity",expected.step);}
  assertFalse(s.calls.contains("finish"));
 }

 @Test public void cleanChoiceIsPersistedAndCannotChangeDuringResume()throws Exception{
  Sim s=new Sim();s.restart=false;
  RemovalWorkflow flow=new RemovalWorkflow(s,s,s,(p,m)->s.calls.add("ui:"+p));
  try{flow.run("192.168.1.70",true);fail();}catch(RemovalWorkflow.Failure e){assertEquals("Restart",e.step);}
  assertTrue(s.state.getBoolean("clean"));
  try{flow.run("192.168.1.70",false);fail();}catch(RemovalWorkflow.Failure e){assertEquals("Removal mode",e.step);}
  s.boot=2;s.restart=true;flow.run("192.168.1.70",true);
  assertNull(s.state);assertEquals(1,Collections.frequency(s.calls,"prepare"));
 }
 @Test public void oldSavedRemovalDefaultsToKeepRecovery()throws Exception{
  Sim s=new Sim();s.boot=2;s.phase="prepared";
  s.state=new JSONObject().put("host","192.168.1.70").put("hardware",MAC).put("boot",boot(1))
   .put("phase","finishing").put("backup","private:hash");
  new RemovalWorkflow(s,s,s,(p,m)->{}).run("192.168.1.70",false);
  assertNull(s.state);
 }
 @Test public void secondRestartRecoversFromStalledShellWithoutReinstall()throws Exception{
  Sim s=new Sim();s.boot=3;s.stampFailures=2;
  s.state=new JSONObject().put("host","192.168.1.70").put("hardware",MAC)
   .put("boot",boot(2)).put("finishBoot",boot(2)).put("phase","restart2").put("backup","private:hash").put("clean",true);
  new RemovalWorkflow(s,s,s,(p,m)->s.calls.add("ui:"+p)).run("192.168.1.70",true);
  assertNull(s.state);assertTrue(s.calls.contains("ui:restart2observed"));
  assertEquals(1,Collections.frequency(s.calls,"verify"));assertFalse(s.calls.contains("finish"));
 }
 @Test public void secondRestartTimeoutKeepsStateAndNeverReportsSuccess()throws Exception{
  Sim s=new Sim();s.boot=2;s.restart=false;
  s.state=new JSONObject().put("host","192.168.1.70").put("hardware",MAC)
   .put("boot",boot(2)).put("finishBoot",boot(2)).put("phase","restart2").put("backup","private:hash");
  try{s.run();fail();}catch(RemovalWorkflow.Failure e){
   assertEquals("Restart",e.step);assertTrue(e.getMessage().contains("boot identity has not changed"));
  }
  assertNotNull(s.state);assertFalse(s.calls.contains("verify"));assertFalse(s.calls.contains("ui:done"));
 }
 @Test public void resumeVerifyingDoesNotRequireRecoveryOrAnotherRestart()throws Exception{
  Sim s=new Sim();s.boot=3;s.restart=false;
  s.state=new JSONObject().put("host","192.168.1.70").put("hardware",MAC)
   .put("boot",boot(3)).put("phase","verifying").put("backup","private:hash").put("clean",true);
  new RemovalWorkflow(s,s,s,(p,m)->s.calls.add("ui:"+p)).run("192.168.1.70",true);
  assertNull(s.state);assertTrue(s.calls.contains("ui:done"));assertFalse(s.calls.contains("ui:restart2"));
 }

}
