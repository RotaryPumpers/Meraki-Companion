package com.rotarypumpers.meraki;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public class RecipeCardLabelsTest {
 @Test public void rangesAndKeepAreFormatted()throws Exception{
  JSONObject r=new JSONObject().put("dose_g",18.5).put("yield_g",36).put("yield_max_g",37)
   .put("time_s",25).put("time_max_s",30).put("shot_time_window",true)
   .put("grind",12).put("brew_c",92).put("preinfusion_mode","keep");
  assertEquals("18.5 → 36–37 g",RecipeCardLabels.doseYield(r));
  assertArrayEquals(new String[]{"18.5 g","36–37 g","25–30 s","12","92 °C","Keep"},RecipeCardLabels.tiles(r));
  r.put("preinfusion_mode","off");assertEquals("Off",RecipeCardLabels.tiles(r)[5]);
  r.put("preinfusion_mode","on");assertEquals("On",RecipeCardLabels.tiles(r)[5]);
 }
 @Test public void missingRangeDoesNotInventOne()throws Exception{
  JSONObject r=new JSONObject().put("dose_g",18).put("yield_g",36);
  assertEquals("18 → 36 g",RecipeCardLabels.doseYield(r));
  assertEquals("—",RecipeCardLabels.tiles(r)[2]);assertEquals("Keep",RecipeCardLabels.tiles(r)[5]);
 }
}
