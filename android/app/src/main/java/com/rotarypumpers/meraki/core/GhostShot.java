package com.rotarypumpers.meraki.core;

import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Select an observed reference without changing any recipe or machine settings. */
public final class GhostShot {
 private GhostShot(){}
 public static final class Reference {
  public final JSONObject shot;public final String label;
  public Reference(JSONObject s,boolean favourite){this(s,favourite,favourite?"favourite":"on-target shot");}
  private Reference(JSONObject s,boolean favourite,String kind){shot=s;String date="date unavailable";
   try{date=Instant.parse(s.optString("start_utc")).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d",Locale.getDefault()));}catch(Exception ignored){}
   label="Ghost: "+kind+" from "+date;
  }
 }
 static boolean usable(JSONObject s){return s!=null&&s.optBoolean("complete")&&!s.optBoolean("interrupted")&&!JournalBrowse.review(s)&&Double.isFinite(ShotInsights.average(s));}
 static boolean onTarget(JSONObject s){
  if(!usable(s))return false;JSONObject r=s.optJSONObject("recipe");
  if(!ShotTargets.yieldOnTarget(r,s.optDouble("settled_yield_g",Double.NaN))||!ShotTargets.window(r))return false;
  return "In window".equals(ShotTimeWindow.result(s));
 }
 private static boolean sameId(JSONObject s,JSONObject recipe){
  JSONObject r=s.optJSONObject("recipe");return r!=null&&recipe!=null&&!recipe.optString("id").isEmpty()&&recipe.optString("id").equals(r.optString("id"));
 }
 /** A manually selected trace may be incomplete or off-target; never fabricate samples. */
 public static boolean drawable(JSONObject shot){
  if(shot==null||ShotDose.manual(shot)||!Double.isFinite(ShotInsights.bound(shot,"start_bounds")))return false;
  JSONArray rows=shot.optJSONArray("samples");if(rows==null)return false;
  int count=0;for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row!=null&&Double.isFinite(row.optDouble("uptime",Double.NaN))&&Double.isFinite(row.optDouble("weight_g",Double.NaN))&&++count>=2)return true;}return false;
 }
 private static Reference explicit(JSONObject shot){return drawable(shot)?new Reference(shot,true,"reference shot"):null;}
 public static Reference live(JSONObject recipe,Sample actual,JSONArray all,boolean enabled){
  if(!enabled||recipe==null||all==null)return null;
  String target=recipe.optString("dial_target_shot");
  if(!target.isEmpty())for(int i=0;i<all.length();i++){JSONObject s=all.optJSONObject(i);if(s!=null&&target.equals(s.optString("start_utc")))return explicit(s);}
  for(int i=0;i<all.length();i++){JSONObject s=all.optJSONObject(i);if(s!=null&&!ShotDose.manual(s)&&sameId(s,recipe)&&s.optBoolean("dial_target"))return explicit(s);}
  JSONObject favourite=RecordPresentation.reference(recipe,actual,all);
  if(usable(favourite))return new Reference(favourite,true);
  return fallback(recipe,null,all);
 }
 public static Reference forShot(JSONObject shot,JSONArray all,boolean enabled,JSONObject currentRecipe){
  if(!enabled||shot==null||ShotDose.manual(shot)||all==null)return null;
  String target=currentRecipe==null?"":currentRecipe.optString("dial_target_shot");
  if(!target.isEmpty()){
   if(target.equals(shot.optString("start_utc")))return null;
   for(int i=0;i<all.length();i++){JSONObject candidate=all.optJSONObject(i);if(candidate!=null&&target.equals(candidate.optString("start_utc")))return explicit(candidate);}
  }
  return forShot(shot,all,enabled);
 }
 public static Reference forShot(JSONObject shot,JSONArray all,boolean enabled){
  if(!enabled||shot==null||ShotDose.manual(shot)||all==null)return null;
  JSONObject r=shot.optJSONObject("recipe");String target=r==null?"":r.optString("dial_target_shot");
  for(int i=0;i<all.length();i++){
   JSONObject candidate=all.optJSONObject(i);
   if(candidate!=null&&!ShotDose.manual(candidate)&&candidate.optBoolean("dial_target")&&sameId(candidate,r)&&!shot.optString("start_utc").equals(candidate.optString("start_utc")))return explicit(candidate);
  }
  if(!target.isEmpty()&&!target.equals(shot.optString("start_utc")))for(int i=0;i<all.length();i++){
   JSONObject candidate=all.optJSONObject(i);if(candidate!=null&&sameId(candidate,r)&&target.equals(candidate.optString("start_utc")))return explicit(candidate);
  }
  List<JSONObject> refs=ShotInsights.references(shot,all);JSONObject best=null;
  for(JSONObject s:refs)if(usable(s)&&(best==null||s.optString("start_utc").compareTo(best.optString("start_utc"))>0))best=s;
  if(best!=null)return new Reference(best,true);
  return fallback(shot.optJSONObject("recipe"),shot.optString("start_utc"),all);
 }
 private static Reference fallback(JSONObject recipe,String exclude,JSONArray all){
  JSONObject best=null;for(int i=0;i<all.length();i++){JSONObject s=all.optJSONObject(i);
   if(s==null||!sameId(s,recipe)||exclude!=null&&exclude.equals(s.optString("start_utc"))||!onTarget(s))continue;
   if(best==null||s.optString("start_utc").compareTo(best.optString("start_utc"))>0)best=s;
  }return best==null?null:new Reference(best,false);
 }
}
