package com.rotarypumpers.meraki.core;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ShotStatusTest {
 private JSONObject shot(double duration)throws Exception{return new JSONObject().put("complete",true).put("finished",true).put("duration_estimate_s",duration).put("settled_yield_g",36);}
 @Test public void factualCaptureStatusAndTasteEligibility()throws Exception{
  JSONObject s=shot(28);assertEquals("Shot saved",ShotStatus.savedTitle(s));assertEquals("",ShotStatus.capture(s));assertEquals("Complete",ShotStatus.journalLabel(s));assertTrue(ShotStatus.canRate(s));
  s.put("duration_estimate_s",10);assertEquals("Short event saved",ShotStatus.savedTitle(s));assertFalse(ShotStatus.canRate(s));
  s=shot(28).put("capture_quality","gapped");assertEquals("Data gap",ShotStatus.capture(s));assertFalse(ShotStatus.canRate(s));assertFalse(ShotStatus.complete(s));
  s=shot(28).put("sampling_gaps",new JSONArray().put(new JSONObject()));assertEquals("Data gap",ShotStatus.capture(s));
  s=shot(28).put("complete",false);assertEquals("Incomplete",ShotStatus.capture(s));assertFalse(ShotStatus.canRate(s));
  s.put("interrupted",true);assertEquals("Interrupted",ShotStatus.capture(s));assertFalse(ShotStatus.canRate(s));
 }
 @Test public void yieldResultIsFactual()throws Exception{
  JSONObject r=new JSONObject().put("yield_g",36);
  assertEquals("Yield on target",ShotStatus.yieldResult(r,36));
  assertEquals("Yield 4.0 g below target",ShotStatus.yieldResult(r,32));
  assertEquals("Yield 4.0 g above target",ShotStatus.yieldResult(r,40));
  assertEquals("Yield unavailable",ShotStatus.yieldResult(r,Double.NaN));
 }
}
