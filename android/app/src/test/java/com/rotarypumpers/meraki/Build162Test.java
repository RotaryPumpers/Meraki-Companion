package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.*;
import org.junit.Test;
import org.json.*;
import java.io.File;
import java.nio.file.Files;
import java.time.Instant;
import static org.junit.Assert.*;

public class Build162Test {
 @Test public void grindStepsBothDirections()throws Exception{
  double[] times={27.5,28,29,30,31,33,34,23.5,23,22,21,20,18,17};
  String[] targets={"","","13.25","13.25","13.5","13.5","14","","","12.75","12.75","12.5","12.5","12"};
  for(int i=0;i<times.length;i++){
   JSONObject s=ManualShot.create(Instant.parse("2026-12-22T12:00:00Z"),Manual154Test.recipe(),18,36,times[i],13,90,18,36,"","");
   String before=s.toString();DialIn.Advice a=DialIn.assess(s,new JSONArray());
   assertEquals(before,s.toString());assertFalse(a.actionable());
   if(targets[i].isEmpty())assertTrue(a.text,a.text.contains("Close enough — no change needed."));
   else assertTrue(a.text,a.text.endsWith("Set grinder from 13 to "+targets[i]+"."));
  }
  assertEquals(0,GrindSteps.step(27.5,24,27),0);
  assertEquals("13.25",GrindSteps.format(13.25));assertEquals("13.5",GrindSteps.format(13.50));assertEquals("13",GrindSteps.format(13));
  assertEquals(13.25,GrindSteps.preferDecimal(13.25,13),0);assertEquals(14,GrindSteps.preferDecimal(13,14),0);
 }
 @Test public void decimalRecipeAndManualShotBackup()throws Exception{
  File dir=Files.createTempDirectory("decimal162").toFile(),restore=Files.createTempDirectory("decimal162-restore").toFile();
  JSONObject recipe=Manual154Test.recipe().put("grind",13.25);
  new RecipeStore(dir).save(new JSONArray().put(recipe));
  JSONObject shot=ManualShot.create(Instant.parse("2026-12-22T12:00:00Z"),recipe,18,36,29,13.5,90,18,36,"","");
  JSONObject backup=JournalBackup.export(dir,new JSONArray().put(shot),new UsageTotals(dir),new MaintenanceStore(dir),new JSONObject().put(DialHintSettings.KEY,false),null);
  JournalBackup.validate(backup);
  JournalBackup.restoreLibrary(restore,new MaintenanceStore(restore),backup);
  assertEquals(13.25,new RecipeStore(restore).load().getJSONObject(0).getDouble("grind"),0);
  assertEquals(13.5,JsonStore.validateImported(backup.getJSONArray("shots").getJSONObject(0)).getDouble("grind_setting"),0);
  assertEquals("13.25",RecipeCardLabels.tiles(recipe)[3]);
  assertFalse(backup.getJSONObject("settings").getBoolean(DialHintSettings.KEY));
 }
}
