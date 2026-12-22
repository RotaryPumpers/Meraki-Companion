package com.rotarypumpers.meraki.core;
import org.json.*;
import java.time.Instant;

/** Local journal summary only. No samples, fabricated bounds or machine writes. */
public final class ManualShot {
 private ManualShot(){}
 private static double checked(double x,double lo,double hi,String name)throws JSONException{
  if(!Double.isFinite(x)||x<lo||x>hi)throw new JSONException("Invalid "+name);return x;
 }
 public static JSONObject create(Instant date,JSONObject recipe,double dose,double yield,double time,double grind,double temp,double doseTarget,double yieldTarget,String taste,String notes)throws JSONException{
  JSONObject o=new JSONObject().put("source","manual").put("start_utc",date.toString()).put("complete",true).put("finished",true).put("capture_quality","complete")
   .put("samples",new JSONArray()).put("entered_dose_g",dose).put("settled_yield_g",yield).put("duration_estimate_s",time)
   .put("taste",taste).put("notes",notes);
  if(recipe!=null)o.put("recipe",new JSONObject(recipe.toString()));
  if(Double.isFinite(grind))o.put("grind_setting",grind);
  if(Double.isFinite(temp))o.put("brew_target_c",temp);
  if(Double.isFinite(doseTarget))o.put("dose_target_g",doseTarget);
  if(Double.isFinite(yieldTarget))o.put("yield_target_g",yieldTarget);
  validate(o);return o;
 }
 public static void validate(JSONObject s)throws JSONException{
  Instant.parse(s.getString("start_utc"));
  if(!ShotDose.manual(s)||!s.optBoolean("complete")||!s.optBoolean("finished")||s.optBoolean("interrupted")||s.getJSONArray("samples").length()!=0||s.has("start_bounds")||s.has("stop_bounds")||s.has("grind_workflow")||s.optBoolean("dial_target"))throw new JSONException("Invalid manual shot");
  checked(s.getDouble("entered_dose_g"),0.1,500,"dose");checked(s.getDouble("settled_yield_g"),0.1,2000,"yield");checked(s.getDouble("duration_estimate_s"),0.1,3600,"shot time");
  if(s.has("grind_setting")){double g=checked(s.getDouble("grind_setting"),1,30,"grind setting");if(g!=Math.floor(g))throw new JSONException("Grind must be a whole number");}
  if(s.has("brew_target_c"))checked(s.getDouble("brew_target_c"),0,120,"brew temperature");
  if(s.has("dose_target_g"))checked(s.getDouble("dose_target_g"),0.1,500,"dose target");
  if(s.has("yield_target_g"))checked(s.getDouble("yield_target_g"),0.1,2000,"yield target");
  if(!java.util.Arrays.asList("","Sour","Balanced","Bitter").contains(s.optString("taste"))||s.optString("notes").length()>8000)throw new JSONException("Invalid taste or notes");
 }
}
