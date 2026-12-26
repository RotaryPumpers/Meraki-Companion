package com.rotarypumpers.meraki;

import org.junit.Test;
import static org.junit.Assert.*;
import org.json.*;
import java.time.Instant;
import java.nio.file.Files;
import java.util.*;

public class Build167FixesTest {
 @Test public void waterEventAndPortableLabel()throws Exception{
  java.io.File dir=Files.createTempDirectory("care167").toFile();
  MaintenanceStore store=new MaintenanceStore(dir);
  store.logWater(3.785,"distilled_minerals","Test minerals",Instant.now().minusSeconds(60));
  JSONObject e=store.events().getJSONObject(0);
  assertEquals("water",e.getString("kind"));assertEquals("manual",e.getString("source"));
  assertTrue(MaintenanceActions.eventLabel(e).startsWith("New water batch · 3.79 L"));
  assertFalse(MaintenanceActions.eventLabel(e).contains("Tank refill"));
  JSONObject copy=store.portable();assertEquals("New water batch",copy.getJSONArray("events").getJSONObject(0).getString("label"));assertFalse(e.has("label"));
  MaintenanceStore restored=new MaintenanceStore(Files.createTempDirectory("care167restore").toFile());restored.restorePortable(copy);assertEquals("water",restored.events().getJSONObject(0).getString("kind"));
  JSONObject old=new JSONObject().put("kind","tank_refill").put("source","manual").put("utc",Instant.EPOCH.toString());
  assertTrue(MaintenanceActions.eventLabel(old).startsWith("New water batch"));
 }
 static JSONObject event(String kind,String source,int n)throws Exception{
  return new JSONObject().put("id","test-"+n).put("kind",kind).put("source",source).put("utc",Instant.EPOCH.plusSeconds(n).toString()).put("cycles",2).put("amount_l",3.785).put("water","distilled_minerals").put("duration_s",2).put("ml",3);
 }
 @Test public void everyCareAndMachineHistoryIsIsolated()throws Exception{
  String[] manual={"backflush","water","grinder_clean","steam_wand_soak","descale"};
  String[] auto={"steam","hot_water","group_flush","no_water_flow","tank_removed","steam_use","tank_refill"};
  JSONArray all=new JSONArray();int n=0;for(String k:manual)all.put(event(k,"manual",n++));for(String k:auto)all.put(event(k,"auto",n++));
  for(String kind:manual){List<JSONObject> list=MaintenanceActions.historyEvents(all,kind);assertEquals(kind,1,list.size());assertEquals(kind,list.get(0).getString("kind"));assertFalse(MaintenanceActions.eventLabel(list.get(0)).contains("Tank refill"));}
  for(String kind:new String[]{"steam","hot_water","group_flush"}){List<JSONObject> list=MaintenanceActions.historyEvents(all,kind);assertEquals(kind,1,list.size());assertEquals(kind,list.get(0).getString("kind"));}
  List<JSONObject> faults=MaintenanceActions.historyEvents(all,"no_water_flow");assertEquals(2,faults.size());assertEquals("tank_removed",faults.get(0).getString("kind"));assertEquals("no_water_flow",faults.get(1).getString("kind"));
  assertTrue(MaintenanceActions.eventLabel(all.getJSONObject(2)).startsWith("Clean the grinder"));
  assertTrue(MaintenanceActions.eventLabel(all.getJSONObject(3)).startsWith("Steam wand soak"));
 }
 static JSONObject shot(int zeroSeconds)throws Exception{
  JSONArray rows=new JSONArray();
  for(int i=0;i<=20;i++){boolean brew=true;rows.put(new JSONObject().put("uptime",i).put("brew_active",brew?1:0).put("flow_raw",i<zeroSeconds?0:200).put("weight_g",i*1.0));}
  return new JSONObject().put("samples",rows).put("start_bounds",new JSONArray().put(0).put(0)).put("stop_bounds",new JSONArray().put(20).put(20)).put("sampling_gap_limit_s",1.1);
 }
 @Test public void briefZeroFlowShowsMeasuredMl()throws Exception{
  JSONObject detail=new JSONObject();InletFlow.describe(shot(2),detail);assertEquals("36 ml",detail.getString("waterIn"));assertEquals("",detail.getString("waterInNote"));
 }
 @Test public void thresholdIsStrictlyMoreThanQuarter()throws Exception{
  JSONObject detail=new JSONObject();InletFlow.describe(shot(5),detail);assertEquals("30 ml",detail.getString("waterIn"));assertEquals("",detail.getString("waterInNote"));
  InletFlow.describe(shot(6),detail);assertEquals("—",detail.getString("waterIn"));assertEquals("couldn't measure",detail.getString("waterInNote"));
 }
 @Test public void missingMeterOrIncompleteCoverageHidesWater()throws Exception{
  JSONObject detail=new JSONObject();
  InletFlow.describe(shot(20),detail);assertEquals("",detail.getString("waterIn"));
  JSONObject gap=shot(0);gap.getJSONArray("samples").remove(8);InletFlow.describe(gap,detail);assertEquals("",detail.getString("waterIn"));
  InletFlow.describe(shot(0).put("pre_tare_samples_omitted",2),detail);assertEquals("",detail.getString("waterIn"));
  InletFlow.describe(new JSONObject(),detail);assertEquals("",detail.getString("waterIn"));
 }
 @Test public void recipeTargetWordingRetainsPieFraction(){
  RecipeOrganization.Window w=new RecipeOrganization.Window(2,5);assertEquals(.4,w.fraction(),0);assertEquals("2 of your last 5 shots hit this recipe's time target",w.label());assertFalse(w.label().contains("in the window"));
 }
}
