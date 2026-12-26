package com.rotarypumpers.meraki;

import java.io.IOException;
import org.json.*;
import com.rotarypumpers.meraki.core.GhostShot;

/** Independent local reference selection. No control, journal or favourite writes. */
final class GhostChoice {
 private GhostChoice(){}
 private static boolean ShotDoseManual(JSONObject shot){return com.rotarypumpers.meraki.core.ShotDose.manual(shot);}
 static JSONObject currentRecipe(MainActivity a,JSONObject shot){
  JSONObject attached=shot==null?null:shot.optJSONObject("recipe");if(attached==null)return null;
  try{JSONArray list=a.recipes.load();for(int i=0;i<list.length();i++){JSONObject r=list.getJSONObject(i);if(attached.optString("id").equals(r.optString("id")))return r;}}catch(Exception ignored){}
  return attached;
 }
 static void select(MainActivity a,String shotId,String recipeId)throws Exception{
  JSONObject shot=a.currentShot(shotId,new JSONObject());
  if(ShotDoseManual(shot))throw new IOException("Hand-entered shots have no ghost curve");
  if(shotId.isEmpty()||!shotId.equals(shot.optString("start_utc")))throw new IOException("Shot is no longer saved");
  JSONArray list=a.recipes.load(),next=new JSONArray();JSONObject changed=null;
  for(int i=0;i<list.length();i++){JSONObject item=list.getJSONObject(i);
   if(recipeId.equals(item.optString("id"))){item.put("dial_target_shot",shotId);item=RecipeStore.validate(item);changed=item;}next.put(item);}
  if(changed==null)throw new IOException("Recipe no longer exists");
  a.recipes.save(next);
  if(a.selectedRecipe!=null&&recipeId.equals(a.selectedRecipe.optString("id")))a.selectedRecipe=changed;
  a.dashboardRefKey="";a.recordReferenceKey="";a.dashboardSavedFor=null;
 }
 static void choose(MainActivity a,JSONObject shot){
  if(ShotDoseManual(shot))return;
  if(MerakiPlusImport.isPlus(shot)&&!GhostShot.drawable(shot)){a.toast("This Meraki+ shot has no curve to use as a ghost");return;}
  try{
   JSONArray list=a.recipes.load();if(list.length()==0){a.toast("Create a recipe before choosing its ghost");return;}
   String id=shot.optString("start_utc");JSONObject attached=shot.optJSONObject("recipe");
   for(int i=0;i<list.length();i++){JSONObject r=list.getJSONObject(i);if(attached!=null&&attached.optString("id").equals(r.optString("id"))){confirm(a,shot,r);return;}}
   String[] names=new String[list.length()];for(int i=0;i<names.length;i++)names[i]=list.getJSONObject(i).optString("name");
   LightDialogs.builder(a).setTitle("Choose a recipe for this ghost").setItems(names,(d,w)->confirm(a,shot,list.optJSONObject(w))).setNegativeButton("Cancel",null).show();
  }catch(Exception e){a.toast("Could not choose ghost: "+e.getMessage());}
 }
 private static void confirm(MainActivity a,JSONObject shot,JSONObject recipe){
  if(recipe==null)return;
  LightDialogs.builder(a).setTitle("Use as ghost").setMessage("Use this shot as the reference for "+recipe.optString("name")+"? Machine settings, recipe targets and the shot stay unchanged."+
    (GhostShot.drawable(shot)?"":" This shot has no recorded curve to draw."))
    .setNegativeButton("Cancel",null).setPositiveButton("Use as ghost",(d,w)->{
     try{select(a,shot.optString("start_utc"),recipe.optString("id"));a.toast("Reference shot saved");a.refreshDialScreen();}
     catch(Exception e){a.toast("Reference shot not saved: "+e.getMessage());}
    }).show();
 }
}
