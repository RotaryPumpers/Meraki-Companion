package com.rotarypumpers.meraki.core;
import org.json.*;import org.junit.Test;import static org.junit.Assert.*;
public class ShotDialTest {
 private JSONObject recipe()throws Exception{return new JSONObject().put("id","r").put("yield_g",36).put("time_s",25).put("time_max_s",30).put("shot_time_window",true);}
 private JSONObject shot(JSONObject r,double y,double t)throws Exception{return new JSONObject().put("recipe",r).put("complete",true).put("finished",true).put("settled_yield_g",y).put("duration_estimate_s",t);}
 @Test public void fractionsAndNextShotTargets(){assertEquals(1,ShotDial.fraction(40,30),0);assertEquals(.5,ShotDial.fraction(18,36),0);assertEquals(.45,ShotDial.fraction(18,40),1e-9);assertEquals(0,ShotDial.fraction(1,0),0);}
 @Test public void windowAndOvertime()throws Exception{JSONObject r=recipe();assertEquals(30,ShotDial.timeScale(r),0);assertEquals(1,ShotDial.fraction(42,ShotDial.timeScale(r)),0);r.put("shot_time_window",false);assertFalse(ShotDial.window(r));assertEquals(40,ShotDial.timeScale(r),0);}
 @Test public void sharedYieldRule()throws Exception{JSONObject r=recipe();assertTrue(ShotDial.yieldOnTarget(r,35));assertTrue(ShotDial.yieldOnTarget(r,37));assertFalse(ShotDial.yieldOnTarget(r,37.1));r.put("yield_max_g",38);assertFalse(ShotDial.yieldOnTarget(r,35.9));assertTrue(ShotDial.yieldOnTarget(r,38));}
 @Test public void allBannerCases()throws Exception{JSONObject r=recipe();
  assertEquals("Both rings on target",ShotDial.assess(shot(r,36,28),null).title);
  assertTrue(ShotDial.assess(shot(r,36,22),null).hint.contains("finer"));
  assertTrue(ShotDial.assess(shot(r,36,33),null).hint.contains("coarser"));
  assertTrue(ShotDial.assess(shot(r,32,28),null).title.contains("below"));
  JSONObject gap=shot(r,36,28).put("capture_quality","gapped");assertFalse(ShotDial.assess(gap,null).positive);assertTrue(ShotDial.assess(gap,null).hint.isEmpty());
  JSONObject uncertain=shot(r,36,25).put("duration_bounds_s",new JSONArray().put(24.5).put(25.5));assertTrue(ShotDial.assess(uncertain,null).title.contains("uncertain"));
  assertFalse(ShotDial.assess(shot(r,36,10),null).taste);
  r.put("shot_time_window",false);assertTrue(ShotDial.assess(shot(r,36,28),null).title.contains("Shot saved"));
 }
 @Test public void lastFourteenMatchingCompleteShots()throws Exception{JSONObject r=recipe();JSONArray all=new JSONArray();for(int i=0;i<20;i++)all.put(shot(r,36,26+i));all.put(shot(r,36,8));all.put(shot(r,36,28).put("complete",false));assertEquals(14,ShotDial.dialingIn(r,all).size());assertEquals(32,ShotDial.dialingIn(r,all).get(0).optDouble("duration_estimate_s"),0);r.put("shot_time_window",false);assertTrue(ShotDial.dialingIn(r,all).isEmpty());}
}
