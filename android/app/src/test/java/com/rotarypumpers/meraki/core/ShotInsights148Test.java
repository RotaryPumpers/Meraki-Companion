package com.rotarypumpers.meraki.core;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ShotInsights148Test {
 static JSONObject recipe()throws Exception{return new JSONObject().put("id","r").put("name","Test").put("dose_g",18).put("yield_g",36).put("time_s",25).put("time_max_s",30).put("shot_time_window",true).put("grind",12);}
 static JSONObject shot(String date,double duration)throws Exception{
  JSONArray samples=new JSONArray();
  for(int i=0;i<=70;i++){int[] regs=new int[112];regs[41]=974-i%4;regs[42]=922+i%5;regs[90]=1234;
   samples.put(new JSONObject().put("uptime",100+i*.5).put("weight_g",Math.max(0,(i*.5-3)*36/(duration-3))).put("registers",new JSONArray(regs)));
  }
  return new JSONObject().put("start_utc",date).put("complete",true).put("finished",true).put("capture_quality","complete")
   .put("recipe",recipe()).put("duration_estimate_s",duration).put("settled_yield_g",36).put("dose_target_g",18)
   .put("yield_target_g",36).put("brew_target_c",90).put("grind_setting",12).put("grind_workflow",new JSONObject().put("settled_dose_g",18))
   .put("pre_infusion",new JSONObject().put("enabled",1).put("pressure_choice",0).put("duration_setting_s",0))
   .put("start_bounds",new JSONArray().put(100).put(100)).put("stop_bounds",new JSONArray().put(100+duration).put(100+duration)).put("samples",samples);
 }
 @Test public void referencePriorityFallbackOffAndNoSelf()throws Exception{
  JSONObject fav=shot("2026-12-17T12:00:00Z",27).put("favourite",true),other=shot("2026-12-18T12:00:00Z",28),current=shot("2026-12-19T12:00:00Z",22);
  JSONArray all=new JSONArray().put(fav).put(other).put(current);
  GhostShot.Reference g=GhostShot.forShot(current,all,true);assertSame(fav,g.shot);assertTrue(g.label.contains("favourite"));
  fav.put("favourite",false);g=GhostShot.forShot(current,all,true);assertSame(other,g.shot);assertTrue(g.label.contains("on-target"));
  assertNull(GhostShot.forShot(current,all,false));assertNull(GhostShot.forShot(current,new JSONArray().put(current),true));
  other.put("complete",false);fav.put("capture_quality","gapped");assertNull(GhostShot.forShot(current,all,true));
 }
 @Test public void hintDirectionsDoseRatioAndUncertainty()throws Exception{
  JSONObject fast=shot("2026-12-19T12:00:00Z",22);JSONArray empty=new JSONArray();
  assertTrue(DialHints.suggest(fast,empty).contains("Set grinder from 12 to 11.75"));
  fast.put("duration_estimate_s",33);assertTrue(DialHints.suggest(fast,empty).contains("Set grinder from 12 to 12.25"));
  fast.put("duration_estimate_s",28);assertTrue(DialHints.suggest(fast,empty).contains("within the 25–30 s target"));
  fast.getJSONObject("grind_workflow").put("settled_dose_g",19.1);assertTrue(DialHints.suggest(fast,empty).contains("off target"));
  fast.put("complete",false);assertEquals("",DialHints.suggest(fast,empty));
  fast.put("complete",true).put("capture_quality","gapped");assertEquals("",DialHints.suggest(fast,empty));
  fast.put("capture_quality","complete").put("grind_setting",1).put("duration_estimate_s",22);fast.getJSONObject("grind_workflow").put("settled_dose_g",18);
  assertFalse(DialHints.suggest(fast,empty).contains("Set grinder from 1 to 0"));
  fast.put("settled_yield_g",32);assertTrue(DialHints.suggest(fast,empty).contains("yield target"));
 }
 @Test public void temperaturesUseBrewWindowAndExportsDoNotMutateOriginal()throws Exception{
  JSONObject s=shot("2026-12-19T12:00:00Z",22);JSONObject ranges=ShotTemperatures.calculate(s);
  JSONObject b=ranges.getJSONObject("brew_boiler"),g=ranges.getJSONObject("group");
  assertEquals(97.4,b.getDouble("start"),.001);assertEquals(97.1,b.getDouble("min"),.001);assertEquals(97.4,b.getDouble("max"),.001);
  assertEquals(92.2,g.getDouble("min"),.001);assertEquals(92.6,g.getDouble("max"),.001);
  assertTrue(ShotTemperatures.backfill(new JSONArray().put(s)));assertFalse(ShotTemperatures.backfill(new JSONArray().put(s)));s.remove("temperatures_c");
  JSONObject exported=ShotPrivacy.exportShot(s);assertTrue(exported.has("temperatures_c"));assertFalse(s.has("temperatures_c"));
  assertEquals(0,exported.getJSONArray("samples").getJSONObject(0).getJSONArray("registers").getInt(90));
  assertEquals(1234,s.getJSONArray("samples").getJSONObject(0).getJSONArray("registers").getInt(90));
  s.remove("samples");assertNull(ShotTemperatures.calculate(s));
 }
 @Test public void selectionDoesNotCrossRecipesOrMutate()throws Exception{
  JSONObject s=shot("2026-12-19T12:00:00Z",28),other=shot("2026-12-18T12:00:00Z",28);
  other.getJSONObject("recipe").put("id","other");String before=s.toString();
  assertNull(GhostShot.forShot(s,new JSONArray().put(other),true));DialHints.suggest(s,new JSONArray().put(other));assertEquals(before,s.toString());
 }
}
