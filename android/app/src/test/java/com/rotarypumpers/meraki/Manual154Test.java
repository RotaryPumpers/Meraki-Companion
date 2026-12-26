package com.rotarypumpers.meraki;
import com.rotarypumpers.meraki.core.*;
import org.json.*;
import org.junit.Test;
import java.time.*;
import java.nio.file.*;
import static org.junit.Assert.*;

public class Manual154Test {
 static JSONObject recipe()throws Exception{return new JSONObject().put("id","12345678-1234-1234-1234-123456789012").put("name","Espresso").put("dose_g",18).put("yield_g",36).put("brew_c",90).put("grind",12).put("time_s",24).put("time_max_s",27).put("shot_time_window",true);}
 static JSONObject manual(String date,double yield,double seconds,String taste)throws Exception{return ManualShot.create(Instant.parse(date),recipe(),18,yield,seconds,12,90,18,36,taste,"notes");}
 @Test public void manualRoundtripCountsAndNoGhost()throws Exception{
  JSONObject o=manual("2026-12-21T12:00:00Z",36,12,"Balanced");
  assertTrue(ShotInsights.countedBrew(o));assertFalse(ShotInsights.shortEvent(o));assertEquals(0,o.getJSONArray("samples").length());assertFalse(GhostShot.drawable(o));assertNull(GhostShot.live(recipe().put("dial_target_shot",o.getString("start_utc")),null,new JSONArray().put(o),true));
  assertEquals(o.toString(),JsonStore.validateImported(o).toString());
  assertEquals(1,JournalBrowse.select(new JSONArray().put(o),"Entered by hand",0,false).length());
  assertEquals("18.0 g (entered) · Ratio 1:2.00",JournalBrowse.doseAndRatio(o));
  assertTrue(DialIn.assess(o,new JSONArray()).text.contains("Shot took 12.0 s"));assertTrue(Double.isNaN(ShotInsights.average(o)));
 }
 @Test public void missingDoseStillProvidesTimeYieldAndTasteHints()throws Exception{
  JSONObject s=manual("2026-12-21T12:01:00Z",36,32,"");
  s.put("source","recorded");s.remove("entered_dose_g");
  DialIn.Advice a=DialIn.assess(s,new JSONArray());assertTrue(a.text,a.text.contains("using the recipe's 18.0 g"));assertTrue(a.text,a.text.contains("Set grinder from 12 to 12.5"));assertFalse(a.actionable());
  s.put("duration_estimate_s",25).put("taste","Sour");a=DialIn.assess(s,new JSONArray());assertEquals(DialIn.Field.YIELD,a.field);assertEquals(38,a.after,0);
  s.put("entered_dose_g",17.6);assertEquals("17.6 g (entered) · Ratio 1:2.05",JournalBrowse.doseAndRatio(s));a=DialIn.assess(s,new JSONArray());assertEquals(DialIn.Field.DOSE,a.field);assertEquals(18.2,a.after,.001);
  s.remove("entered_dose_g");s.put("settled_yield_g",31);assertTrue(DialIn.assess(s,new JSONArray()).text.contains("Shot gave 31.0 g"));
 }
 @Test public void ledgerCorrectionsAndBackupKeepEstimatesSeparate()throws Exception{
  java.io.File dir=Files.createTempDirectory("manual154").toFile();UsageTotals u=new UsageTotals(dir);
  JSONObject old=manual("2026-12-21T12:00:00Z",36,26,"");
  u.editManual(null,old);u.shot(old);assertEquals("1",u.summary().shotCount);assertEquals(36,u.estimatedWaterMl(),.001);assertEquals("0",u.summary().grindCount);
  JSONObject updated=manual("2026-12-21T13:00:00Z",40,26,"");u.editManual(old.getString("start_utc"),updated);
  assertEquals("1",u.summary().shotCount);assertEquals(40,u.estimatedWaterMl(),.001);assertFalse(u.currentBrews().has(old.getString("start_utc")));
  UsageTotals restore=new UsageTotals(Files.createTempDirectory("manual154-restore").toFile());restore.merge(u.backup());assertEquals(40,restore.estimatedWaterMl(),.001);
  assertEquals(40,restore.monthly(YearMonth.of(2026,12),ZoneOffset.UTC).totals.estimatedWaterMl,.001);
  u.editManual(updated.getString("start_utc"),null);assertEquals("0",u.summary().shotCount);assertEquals(0,u.estimatedWaterMl(),0);
 }
 @Test public void rejectsFakeManualCurve()throws Exception{
  JSONObject m=manual("2026-12-21T12:00:00Z",36,26,"");m.getJSONArray("samples").put(new JSONObject().put("uptime",1));
  try{JsonStore.validateImported(m);fail("Must reject manual curve");}catch(JSONException expected){}
 }
}
