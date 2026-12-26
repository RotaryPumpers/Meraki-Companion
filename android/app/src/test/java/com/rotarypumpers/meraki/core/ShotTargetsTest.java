package com.rotarypumpers.meraki.core;
import org.json.*;import org.junit.Test;import static org.junit.Assert.*;
public class ShotTargetsTest {
 private JSONObject recipe()throws Exception{return new JSONObject().put("id","r").put("yield_g",36).put("time_s",25).put("time_max_s",30).put("shot_time_window",true);}
 private JSONObject shot(JSONObject r,double y,double t)throws Exception{return new JSONObject().put("recipe",r).put("complete",true).put("finished",true).put("settled_yield_g",y).put("duration_estimate_s",t);}
 @Test public void fractionsAndNextShotTargets(){assertEquals(1,ShotTargets.fraction(40,30),0);assertEquals(.5,ShotTargets.fraction(18,36),0);assertEquals(.45,ShotTargets.fraction(18,40),1e-9);assertEquals(0,ShotTargets.fraction(1,0),0);}
 @Test public void windowAndOvertime()throws Exception{JSONObject r=recipe();assertEquals(30,ShotTargets.timeScale(r),0);assertEquals(1,ShotTargets.fraction(42,ShotTargets.timeScale(r)),0);r.put("shot_time_window",false);assertFalse(ShotTargets.window(r));assertEquals(40,ShotTargets.timeScale(r),0);}
 @Test public void sharedYieldRule()throws Exception{JSONObject r=recipe();assertTrue(ShotTargets.yieldOnTarget(r,35));assertTrue(ShotTargets.yieldOnTarget(r,37));assertFalse(ShotTargets.yieldOnTarget(r,37.1));r.put("yield_max_g",38);assertFalse(ShotTargets.yieldOnTarget(r,35.9));assertTrue(ShotTargets.yieldOnTarget(r,38));}
 @Test public void lastFourteenMatchingCompleteShots()throws Exception{JSONObject r=recipe();JSONArray all=new JSONArray();for(int i=0;i<20;i++)all.put(shot(r,36,26+i));all.put(shot(r,36,8));all.put(shot(r,36,28).put("complete",false));assertEquals(14,ShotTargets.dialingIn(r,all).size());assertEquals(32,ShotTargets.dialingIn(r,all).get(0).optDouble("duration_estimate_s"),0);r.put("shot_time_window",false);assertTrue(ShotTargets.dialingIn(r,all).isEmpty());}
}
