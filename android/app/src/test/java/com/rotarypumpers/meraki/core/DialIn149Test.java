package com.rotarypumpers.meraki.core;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DialIn149Test {
 static JSONObject shot(String date,double time,String taste)throws Exception{
  return ShotInsights148Test.shot(date,time).put("taste",taste)
   .put("recipe",ShotInsights148Test.recipe().put("brew_c",90));
 }
 @Test public void tasteOffersOneChangeAndNeverMutates()throws Exception{
  JSONObject s=shot("2026-12-20T12:00:00Z",28,"Sour");String original=s.toString();
  DialIn.Advice a=DialIn.assess(s,new JSONArray());
  assertEquals(DialIn.Field.YIELD,a.field);assertEquals(38,a.after,0);assertEquals(original,s.toString());
  s.put("taste","Bitter");a=DialIn.assess(s,new JSONArray());assertEquals(DialIn.Field.YIELD,a.field);assertEquals(34,a.after,0);
  s.put("taste","Balanced");assertFalse(DialIn.assess(s,new JSONArray()).actionable());
 }
 @Test public void temperatureFollowsYieldAndOnlyWhenTimeOnTarget()throws Exception{
  JSONObject p=shot("2026-12-19T12:00:00Z",28,"Sour");
  JSONObject s=shot("2026-12-20T12:00:00Z",28,"Sour").put("yield_target_g",38).put("settled_yield_g",38);
  DialIn.Advice a=DialIn.assess(s,new JSONArray().put(p).put(s));
  assertEquals(DialIn.Field.TEMP,a.field);assertEquals(91,a.after,0);
  s.put("duration_estimate_s",22);a=DialIn.assess(s,new JSONArray().put(p).put(s));
  assertFalse(a.actionable());assertTrue(a.text.contains("grinder"));
  s.put("duration_estimate_s",28).put("complete",false);
  assertEquals("",DialIn.assess(s,new JSONArray()).text);
 }
 @Test public void changedFieldsSuppressAdviceAndOffDoseStops()throws Exception{
  JSONObject p=shot("2026-12-19T12:00:00Z",28,"");
  JSONObject s=shot("2026-12-20T12:00:00Z",28,"Sour").put("grind_setting",11).put("dose_target_g",18.2);
  DialIn.Advice a=DialIn.assess(s,new JSONArray().put(p).put(s));
  assertFalse(a.actionable());assertTrue(a.text.contains("grind and dose"));
  s.put("grind_setting",12);s.getJSONObject("grind_workflow").put("settled_dose_g",20);
  a=DialIn.assess(s,new JSONArray().put(p).put(s));assertFalse(a.actionable());assertTrue(a.text.contains("off target"));
 }
 @Test public void limitsAndMachinePrecision()throws Exception{
  JSONObject r=ShotInsights148Test.recipe().put("brew_c",90);
  assertTrue(DialIn.allowed(DialIn.Field.DOSE,18.4,r,18));
  assertFalse(DialIn.allowed(DialIn.Field.DOSE,18.5,r,18));
  assertTrue(DialIn.allowed(DialIn.Field.YIELD,40,r,18));
  assertFalse(DialIn.allowed(DialIn.Field.YIELD,41,r,18));
  assertFalse(DialIn.allowed(DialIn.Field.YIELD,26,r,18));
  assertTrue(DialIn.allowed(DialIn.Field.TEMP,92,r,18));
  assertFalse(DialIn.allowed(DialIn.Field.TEMP,93,r,18));
  assertFalse(DialIn.allowed(DialIn.Field.YIELD,37.5,r,18));
 }
 @Test public void secondChangeRebasesAndStopsAtLimit()throws Exception{
  JSONObject s=shot("2026-12-20T12:00:00Z",28,"Sour"),r=s.getJSONObject("recipe");
  DialIn.Advice first=DialIn.assess(s,new JSONArray());
  DialIn.Advice second=DialIn.rebase(first,38,r,18);
  assertEquals(38,second.before,0);assertEquals(40,second.after,0);
  assertFalse(DialIn.rebase(first,40,r,18).actionable());
 }
 @Test public void doseProposalAndExplicitReference()throws Exception{
  JSONObject s=shot("2026-12-20T12:00:00Z",28,"");
  s.getJSONObject("grind_workflow").put("settled_dose_g",18.2);
  DialIn.Advice a=DialIn.assess(s,new JSONArray());assertEquals(DialIn.Field.DOSE,a.field);assertEquals(17.8,a.after,0.001);
  JSONObject target=shot("2026-12-18T12:00:00Z",28,"Balanced").put("favourite",true);
  JSONObject newer=shot("2026-12-19T12:00:00Z",28,"").put("favourite",true);
  s.getJSONObject("recipe").put("dial_target_shot",target.getString("start_utc"));
  assertSame(target,GhostShot.forShot(s,new JSONArray().put(target).put(newer).put(s),true).shot);
 }
 @Test public void actualNumbersAndUnchangedStepSize()throws Exception{
  JSONObject s=shot("2026-12-20T12:00:00Z",28,"");
  s.getJSONObject("grind_workflow").put("settled_dose_g",18.4);
  DialIn.Advice a=DialIn.assess(s,new JSONArray());
  assertEquals(17.8,a.after,.001);assertEquals("Apply · Dose 18.0 → 17.8 g",a.applyLabel());
  assertTrue(a.text.contains("18.4 g, target 18.0 g"));assertTrue(a.text.contains("17.8 g"));
  s.getJSONObject("grind_workflow").put("settled_dose_g",18);s.put("taste","Sour");
  a=DialIn.assess(s,new JSONArray());assertEquals("Apply · Yield 36 → 38 g",a.applyLabel());assertTrue(a.text.contains("36.0 g"));assertTrue(a.text.contains("38 g"));
  JSONObject prior=shot("2026-12-19T12:00:00Z",28,"Sour");
  s.put("yield_target_g",38).put("settled_yield_g",38);
  a=DialIn.assess(s,new JSONArray().put(prior).put(s));assertEquals("Apply · Temperature 90 → 91 °C",a.applyLabel());assertTrue(a.text.contains("90 °C"));assertTrue(a.text.contains("91 °C"));
 }
}
