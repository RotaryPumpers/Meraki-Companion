package com.rotarypumpers.meraki;
import org.json.*;
import java.util.*;
import java.io.IOException;
import java.time.*;
import com.rotarypumpers.meraki.core.*;

/** Phone-only recipe organization and consumption calculations. */
final class RecipeOrganization {
 static String group(JSONObject r){String s=r.optString("group","").trim();return s.isEmpty()?"Everyday":s;}
 static JSONArray tags(JSONObject r){JSONArray a=r.optJSONArray("tags");return a==null?new JSONArray():a;}
 static JSONArray checklist(JSONObject r){JSONArray a=r.optJSONArray("checklist");return a==null?new JSONArray():a;}
 static void validate(JSONObject from,JSONObject to)throws Exception{
  if(from.has("group")){Object raw=from.get("group");if(!(raw instanceof String))throw new IOException("Invalid recipe group");String g=((String)raw).trim();if(g.length()>80)throw new IOException("Group is too long");if(!g.isEmpty())to.put("group",g);}
  if(from.has("tags")){JSONArray a=from.getJSONArray("tags"),out=new JSONArray();if(a.length()>30)throw new IOException("Maximum 30 tags");Set<String> seen=new HashSet<>();for(int i=0;i<a.length();i++){Object raw=a.get(i);if(!(raw instanceof String))throw new IOException("Invalid tag");String t=((String)raw).trim();if(t.length()>50)throw new IOException("Tag is too long");if(!t.isEmpty()&&seen.add(t))out.put(t);}if(out.length()>0)to.put("tags",out);}
  if(from.has("checklist")){JSONArray a=from.getJSONArray("checklist"),out=new JSONArray();if(a.length()>50)throw new IOException("Maximum 50 checklist items");for(int i=0;i<a.length();i++){JSONObject item=a.getJSONObject(i);Object raw=item.get("text"),done=item.get("done");if(!(raw instanceof String)||!(done instanceof Boolean))throw new IOException("Invalid checklist item");String t=((String)raw).trim();if(t.isEmpty()||t.length()>200)throw new IOException("Checklist text must be 1–200 characters");out.put(new JSONObject().put("text",t).put("done",done));}if(out.length()>0)to.put("checklist",out);}
 }
 static Map<String,List<JSONObject>> groups(List<JSONObject> rows){
  Map<String,List<JSONObject>> sorted=new TreeMap<>((x,y)->{boolean a=x.equalsIgnoreCase("Finished bags"),b=y.equalsIgnoreCase("Finished bags");if(a!=b)return a?1:-1;return String.CASE_INSENSITIVE_ORDER.compare(x,y);});
  for(JSONObject r:rows)sorted.computeIfAbsent(group(r),k->new ArrayList<>()).add(r);return sorted;
 }
 record Window(int hits,int total){double fraction(){return total==0?0:hits/(double)total;}String label(){return total==0?"No shots for this recipe's time target yet":hits+" of your last "+total+" shots hit this recipe's time target";}}
 static Window window(JSONObject recipe,JSONArray all,int max){
  if(!ShotTargets.window(recipe))return new Window(0,0);
  List<JSONObject> candidates=new ArrayList<>();String id=recipe.optString("id");
  for(int i=0;i<all.length();i++){JSONObject s=all.optJSONObject(i),r=s==null?null:s.optJSONObject("recipe");if(r!=null&&id.equals(r.optString("id")))candidates.add(s);}
  candidates.sort((x,y)->y.optString("start_utc").compareTo(x.optString("start_utc")));int hits=0,total=Math.min(max,candidates.size());
  for(int i=0;i<total;i++){JSONObject s=candidates.get(i);double t=s.optDouble("duration_estimate_s");if(s.optBoolean("complete")&&Double.isFinite(t)&&t>=recipe.optDouble("time_s")&&t<=recipe.optDouble("time_max_s")&&!JournalBrowse.review(s))hits++;}
  return new Window(hits,total);
 }
 static String bagWeight(JSONObject bag,JSONArray shots,ZoneId zone){
  if(bag==null||!bag.has("start_weight_g"))return "";
  double start=bag.optDouble("start_weight_g");if(!Double.isFinite(start)||start<=0)return "";
  LocalDate opened;try{opened=LocalDate.parse(bag.optString("opened_date"));}catch(Exception e){return String.format(Locale.US,"%.0f g bag · set opened date",start);}
  double consumed=0;boolean estimated=false;Set<String> counted=new HashSet<>();
  for(int i=0;i<shots.length();i++){JSONObject s=shots.optJSONObject(i);if(s==null)continue;JSONObject snapshot=s.optJSONObject("bag"),recipe=s.optJSONObject("recipe");String bagId=snapshot!=null?snapshot.optString("id"):recipe==null?"":recipe.optString("bag_id");if(!bag.optString("id").equals(bagId))continue;
   String stamp=s.optString("start_utc");try{if(Instant.parse(stamp).atZone(zone).toLocalDate().isBefore(opened))continue;}catch(Exception e){continue;}
   if(!counted.add(stamp))continue;double dose=ShotDose.actual(s);if(!ShotDose.valid(dose)){dose=s.optDouble("dose_target_g");if(ShotDose.valid(dose))estimated=true;}
   if(ShotDose.valid(dose))consumed+=dose;
  }
  return String.format(Locale.US,"%.0f g bag · %s%.0f g left",start,estimated?"≈":"",Math.max(0,start-consumed));
 }
 /** Updates the latest saved recipe without replacing its other fields. */
 static JSONObject updateChecklist(RecipeStore store,String id,int index,String text,boolean delete)throws Exception{
  synchronized(store){JSONArray all=store.load();JSONObject result=null;
   for(int i=0;i<all.length();i++){JSONObject r=all.getJSONObject(i);if(!id.equals(r.optString("id")))continue;JSONArray items=new JSONArray(checklist(r).toString());if(index<0){items.put(new JSONObject().put("text",text).put("done",false));}else{if(index>=items.length())throw new IOException("Checklist changed; reopen recipe");if(delete)items.remove(index);else {JSONObject item=items.getJSONObject(index);item.put("done",!item.getBoolean("done"));}}r.put("checklist",items);result=RecipeStore.validate(r);all.put(i,result);break;}
   if(result==null)throw new IOException("Recipe no longer exists");store.save(all);return result;
  }
 }
 private RecipeOrganization(){}
}
