package com.rotarypumpers.meraki;
import org.junit.Test;import static org.junit.Assert.*;import org.json.*;import java.time.*;import java.nio.file.*;import java.util.*;import com.rotarypumpers.meraki.core.BagTracking;
public class RecipeOrganizationTest {
 static JSONObject recipe()throws Exception{return new JSONObject().put("id",UUID.randomUUID().toString()).put("name","Test recipe").put("dose_g",20).put("yield_g",40).put("brew_c",93).put("grind",12).put("time_s",25).put("time_max_s",30).put("shot_time_window",true);}
 @Test public void recentPieUsesOnlyLastFiveAndCorrectRecipe()throws Exception{
  JSONObject r=recipe();JSONArray all=new JSONArray();for(int i=0;i<7;i++)all.put(new JSONObject().put("recipe",r).put("start_utc",Instant.EPOCH.plusSeconds(i).toString()).put("complete",true).put("duration_estimate_s",i%2==0?28:34));
  all.put(new JSONObject().put("recipe",recipe()).put("start_utc",Instant.EPOCH.plusSeconds(9).toString()).put("complete",true).put("duration_estimate_s",28));
  RecipeOrganization.Window w=RecipeOrganization.window(r,all,5);assertEquals(5,w.total());assertEquals(3,w.hits());assertEquals(.6,w.fraction(),0);assertEquals(0,RecipeOrganization.window(recipe(),all,5).total());
 }
 @Test public void groupsAndTagsRoundTrip()throws Exception{
  JSONObject a=recipe().put("group","Zeta"),b=recipe().put("group","Alpha"),c=recipe(),d=recipe().put("group","Finished bags");
  assertEquals(Arrays.asList("Alpha","Everyday","Zeta","Finished bags"),new ArrayList<>(RecipeOrganization.groups(Arrays.asList(a,b,c,d)).keySet()));
  a.put("tags",new JSONArray().put("Dark roast").put("Espresso").put("Espresso"));JSONObject saved=RecipeStore.validate(a);assertEquals(2,saved.getJSONArray("tags").length());assertEquals("Zeta",saved.getString("group"));
 }
 @Test public void bagWeightCountsDosesSinceOpenedAndClamps()throws Exception{
  JSONObject b=BagTracking.validate(new JSONObject().put("id",UUID.randomUUID().toString()).put("name","Test bag").put("opened_date","2026-12-01").put("start_weight_g",340));JSONArray shots=new JSONArray();
  for(int i=0;i<8;i++)shots.put(new JSONObject().put("bag",b).put("start_utc",Instant.parse("2026-12-02T00:00:00Z").plusSeconds(i).toString()).put("entered_dose_g",20));
  shots.put(new JSONObject().put("bag",b).put("start_utc","2026-11-30T00:00:00Z").put("entered_dose_g",200));assertEquals("340 g bag · 180 g left",RecipeOrganization.bagWeight(b,shots,ZoneOffset.UTC));
  shots.put(new JSONObject().put("bag",b).put("start_utc","2026-12-03T00:00:00Z").put("entered_dose_g",500));assertEquals("340 g bag · 0 g left",RecipeOrganization.bagWeight(b,shots,ZoneOffset.UTC));b.remove("start_weight_g");assertEquals("",RecipeOrganization.bagWeight(b,shots,ZoneOffset.UTC));
 }
 @Test public void checklistSavesAndOldBackupImports()throws Exception{
  Path dir=Files.createTempDirectory("recipe158");try{RecipeStore store=new RecipeStore(dir.toFile());JSONObject r=recipe();store.importText(RecipeStore.encode(new JSONArray().put(r)));JSONObject old=store.load().getJSONObject(0);assertFalse(old.has("checklist"));assertFalse(old.has("group"));assertFalse(old.has("tags"));
   String id=r.getString("id");RecipeOrganization.updateChecklist(store,id,-1,"Weigh the dose",false);RecipeOrganization.updateChecklist(store,id,0,"",false);assertTrue(store.load().getJSONObject(0).getJSONArray("checklist").getJSONObject(0).getBoolean("done"));
   JSONObject added=store.load().getJSONObject(0).put("group","Everyday").put("tags",new JSONArray().put("Coffee"));store.save(new JSONArray().put(added));
   JSONObject bag=new JSONObject().put("id",UUID.randomUUID().toString()).put("name","Test").put("start_weight_g",340);new BagStore(dir.toFile()).put(bag);String exported=store.exportText();JSONObject backup=new JSONObject(exported);assertEquals(340,backup.getJSONArray("bags").getJSONObject(0).getDouble("start_weight_g"),0);assertTrue(RecipeStore.decode(exported).getJSONObject(0).has("checklist"));
   RecipeOrganization.updateChecklist(store,id,0,"",true);assertEquals(0,RecipeOrganization.checklist(store.load().getJSONObject(0)).length());
   assertFalse(BagTracking.validate(new JSONObject().put("id",UUID.randomUUID().toString()).put("name","Old bag")).has("start_weight_g"));
  }finally{try(var walk=Files.walk(dir)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
 }
}
