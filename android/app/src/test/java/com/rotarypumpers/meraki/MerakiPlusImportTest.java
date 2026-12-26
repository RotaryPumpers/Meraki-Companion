package com.rotarypumpers.meraki;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;
import com.rotarypumpers.meraki.core.*;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import java.util.concurrent.*;

public class MerakiPlusImportTest {
 static JSONObject fixture(String name)throws Exception{try(InputStream in=MerakiPlusImportTest.class.getResourceAsStream("/merakiplus/shot-"+name+".json")){assertNotNull(in);return new JSONObject(new String(in.readAllBytes(),StandardCharsets.UTF_8));}}
 @Test public void threePinnedRecordsImportAndRestore()throws Exception{
  for(String name:new String[]{"normal","fast","cup-removed"}){
   JSONObject raw=fixture(name);PinnedShotSchema.validate(raw);JSONObject shot=MerakiPlusImport.convert(raw);assertEquals("Meraki+",shot.getString("source"));assertEquals(raw.toString(),shot.getJSONObject("merakiplus_record").toString());
   assertFalse(shot.toString().contains("\"registers\""));assertEquals(raw.getDouble("settled_yield_g"),shot.getDouble("settled_yield_g"),0);
   assertEquals(raw.getDouble("brew_set_c")+5,shot.getDouble("brew_target_c"),0);
   JSONArray samples=shot.getJSONArray("samples");assertEquals(raw.has("curve")?raw.getJSONObject("curve").getJSONArray("t").length():0,samples.length());
   assertEquals(raw.has("curve"),GhostShot.drawable(shot));assertEquals(samples.toString(),JsonStore.validateImported(shot).getJSONArray("samples").toString());
  }
  JSONObject normal=MerakiPlusImport.convert(fixture("normal"));assertEquals(20,ShotDose.measured(normal),0);assertFalse(DialIn.assess(normal,new JSONArray().put(normal)).text.isEmpty());
  assertEquals(40.1,normal.getJSONArray("samples").getJSONObject(normal.getJSONArray("samples").length()-1).getDouble("weight_g"),.01);
 }
 @Test public void duplicateIdentityAndSummaryUpgrade()throws Exception{
  JSONObject raw=fixture("normal"),summary=new JSONObject(raw.toString());summary.remove("curve");
  JSONObject full=MerakiPlusImport.convert(raw),brief=MerakiPlusImport.convert(summary);
  MerakiPlusImport.Merge result=new MerakiPlusImport.Merge(new JSONArray(),new JSONArray().put(brief).put(full).put(brief).put(full));
  assertEquals(1,result.shots.length());assertEquals(1,result.added.size());assertEquals(1,result.upgraded);assertEquals(2,result.skipped);assertTrue(GhostShot.drawable(result.shots.getJSONObject(0)));
  JSONObject other=fixture("fast");other.put("start_utc",raw.getString("start_utc"));result=new MerakiPlusImport.Merge(result.shots,new JSONArray().put(MerakiPlusImport.convert(other)));
  assertEquals(2,result.shots.length());assertNotEquals(result.shots.getJSONObject(0).getString("start_utc"),result.shots.getJSONObject(1).getString("start_utc"));
 }
 @Test public void jsonlAndBrokenCurves()throws Exception{
  JSONObject one=fixture("normal"),two=fixture("fast");
  assertEquals(1,MerakiPlusImport.parse(one.toString(2)).length());assertEquals(2,MerakiPlusImport.parse(one+"\n"+two+"\n").length());
  one.getJSONObject("curve").put("weight",new JSONArray().put(1));
  try{MerakiPlusImport.convert(one);fail("broken curve accepted");}catch(JSONException e){assertTrue(e.getMessage().contains("arrays have different lengths"));}
 }
 @Test public void journalRoundTripPreservesExtraFieldsAndReadOnlyHints()throws Exception{
  JSONObject raw=fixture("normal");raw.put("extra_future_field",new JSONObject().put("test",true));
  JSONObject shot=MerakiPlusImport.convert(raw);
  assertFalse(DialIn.assess(shot,new JSONArray().put(shot)).actionable());
  assertTrue(shot.getJSONObject("merakiplus_record").getJSONObject("extra_future_field").getBoolean("test"));
  java.nio.file.Path temp=java.nio.file.Files.createTempDirectory("merakiplus-journal-");
  try{JsonStore storage=new JsonStore(temp.toFile());storage.save(new JSONArray().put(shot));JSONObject saved=storage.load().getJSONObject(0);
   assertEquals("Meraki+",saved.getString("source"));assertTrue(GhostShot.drawable(saved));assertEquals(raw.toString(),saved.getJSONObject("merakiplus_record").toString());assertFalse(DialIn.assess(saved,new JSONArray().put(saved)).actionable());
  }finally{java.nio.file.Files.deleteIfExists(temp.resolve("journal-v2.json.gz"));java.nio.file.Files.deleteIfExists(temp);}
 }
}
