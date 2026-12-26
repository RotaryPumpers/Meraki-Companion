package com.rotarypumpers.meraki;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** One-time retirement of attributable Build <=160 hint-only requests; no machine access. */
final class LegacyHintRecovery {
 private LegacyHintRecovery(){}
 static void run(SharedPreferences prefs){
  if(prefs.getBoolean("hint_apply_retired_161",false))return;
  SharedPreferences.Editor edit=prefs.edit().putBoolean("hint_apply_retired_161",true);
  try{
   // Old successful hint Apply recorded its after-value and machine/recipe identity.
   // Interrupted requests before that callback share the regular quick journal without
   // an origin field, so never discard those on a guess; live reconciliation handles them.
   JSONObject history=new JSONObject(prefs.getString("dial_history","{}"));
   String pin=history.optString("pin");JSONArray changes=history.optJSONArray("changes");
   if(!pin.isEmpty()&&changes!=null&&changes.length()>0&&pin.equals(prefs.getString("recipe_pin",""))
      &&!prefs.contains("temperature_request_id")&&!prefs.contains("yield_request_id")&&!prefs.contains("dose_request_id")&&!prefs.contains("home_request_id")){
    JSONObject base=new JSONObject(prefs.getString("quick_base_"+pin,"{}"));
    String id=base.optString("id");
    int[] target={(int)Math.round(base.getDouble("dose_g")*10),base.getInt("yield_g"),base.getInt("brew_c")};
    boolean attributable=!id.isEmpty();
    for(int i=0;i<changes.length();i++){
     JSONObject entry=changes.getJSONObject(i);int field=entry.getInt("field");
     if(field<0||field>=3||!id.equals(entry.optString("recipe"))||target[field]!=entry.getInt("before")){attributable=false;break;}
     target[field]=entry.getInt("after");
    }
    attributable &= target[0]==prefs.getInt("recipe_dose",-1)&&target[1]==prefs.getInt("recipe_yield",-1)&&target[2]==prefs.getInt("recipe_temperature",-1);
    boolean ownPI=!prefs.contains("pi_request_id")||(prefs.getBoolean("recipe_pending",false)&&
        "set_preinfusion".equals(prefs.getString("recipe_step",""))&&pin.equals(prefs.getString("pi_pin",""))&&
        prefs.getString("recipe_request_id","").equals(prefs.getString("pi_request_id","")));
    if(attributable&&ownPI){
     edit.remove("quick_base_"+pin).remove("recipe_pending").remove("recipe_request_id").remove("recipe_step").remove("recipe_pi_mode");
     if(prefs.contains("pi_request_id"))edit.remove("pi_request_id").remove("pi_epoch").remove("pi_host").remove("pi_pin").remove("pi_target").remove("pi_expected");
     edit.putString("recipe_control_note","Previous hint result cleared");
    }
   }
  }catch(Exception ignored){/* Unattributable journals are retained for live checking. */}
  edit.commit();
 }
}
