package com.rotarypumpers.meraki.core;

import org.json.*;
import java.util.*;

/** Shared, read-only presentation rules for a recipe snapshot and a saved shot. */
public final class ShotDial {
 private ShotDial(){}
 public static double fraction(double value,double target){
  return Double.isFinite(value)&&Double.isFinite(target)&&target>0?Math.max(0,Math.min(1,value/target)):0;
 }
 public static double timeScale(JSONObject recipe){
  if(!ShotTimeWindow.enabled(recipe))return 40;
  double max=recipe.optDouble("time_max_s",Double.NaN);
  return Double.isFinite(max)&&max>0?max:40;
 }
 public static boolean window(JSONObject r){
  if(!ShotTimeWindow.enabled(r))return false;
  double lo=r.optDouble("time_s",Double.NaN),hi=r.optDouble("time_max_s",Double.NaN);
  return Double.isFinite(lo)&&Double.isFinite(hi)&&lo>0&&hi>lo;
 }
 public static boolean yieldOnTarget(JSONObject r,double y){
  if(r==null||!Double.isFinite(y))return false;
  double lo=r.optDouble("yield_g",Double.NaN),hi=r.optDouble("yield_max_g",Double.NaN);
  if(!Double.isFinite(lo)||lo<=0)return false;
  return Double.isFinite(hi)&&hi>=lo?y>=lo-1e-8&&y<=hi+1e-8:Math.abs(y-lo)<=1+1e-8;
 }
 public static String yieldResult(JSONObject r,double y){
  if(r==null||!Double.isFinite(y)||!Double.isFinite(r.optDouble("yield_g",Double.NaN)))return "Yield unavailable";
  if(yieldOnTarget(r,y))return "Yield on target";
  double lo=r.optDouble("yield_g"),hi=r.optDouble("yield_max_g",Double.NaN);
  double delta=Double.isFinite(hi)&&hi>=lo?(y<lo?lo-y:y-hi):Math.abs(y-lo);
  return String.format(Locale.US,"Yield %.1f g %s target",delta,y<lo?"below":"above");
 }
 public static final class Verdict {
  public final String title,hint,favourite;public final boolean positive,taste;
  Verdict(String title,String hint,String favourite,boolean positive,boolean taste){
   this.title=title;this.hint=hint;this.favourite=favourite;this.positive=positive;this.taste=taste;
  }
 }
 public static Verdict assess(JSONObject shot,JSONObject favourite){
  if(shot==null)return new Verdict("Shot saved","","",false,false);
  if(ShotInsights.shortEvent(shot))return new Verdict("Short event saved","","",false,false);
  if(shot.optBoolean("interrupted")||!shot.optBoolean("complete")||
    "gapped".equals(shot.optString("capture_quality"))||shot.optJSONArray("sampling_gaps")!=null&&shot.optJSONArray("sampling_gaps").length()>0)
   return new Verdict("Incomplete or uncertain shot","","",false,false);
  JSONObject r=shot.optJSONObject("recipe");double y=shot.optDouble("settled_yield_g",Double.NaN),t=shot.optDouble("duration_estimate_s",Double.NaN);
  if(!Double.isFinite(y)||!Double.isFinite(t))return new Verdict("Shot saved · values unavailable","","",false,true);
  if(!yieldOnTarget(r,y))return new Verdict(yieldResult(r,y),"","",false,true);
  if(!window(r))return new Verdict("Shot saved · yield on target","","",true,true);
  String timing=ShotTimeWindow.result(shot);
  if(timing.contains("uncertain")||timing.contains("incomplete"))return new Verdict("Yield on target · timing uncertain","","",false,true);
  double lo=r.optDouble("time_s"),hi=r.optDouble("time_max_s");
  if(t>=lo&&t<=hi)return new Verdict("Both rings on target","Keep this grind. Saved to your shots.","",true,true);
  String hint=t<lo?String.format(Locale.US,"%.1f s fast. Try one step finer.",lo-t):String.format(Locale.US,"%.1f s slow. Try one step coarser.",t-hi);
  double ft=favourite==null?Double.NaN:favourite.optDouble("duration_estimate_s",Double.NaN);
  return new Verdict(hint,hint,Double.isFinite(ft)?String.format(Locale.US,"Your favourite at this dose ran %.1f s.",ft):"",false,true);
 }
 public static List<JSONObject> dialingIn(JSONObject recipe,JSONArray all){
  List<JSONObject> out=new ArrayList<>();if(!window(recipe)||all==null)return out;
  String id=recipe.optString("id");if(id.isEmpty())return out;
  for(int i=all.length()-1;i>=0&&out.size()<14;i--){
   JSONObject s=all.optJSONObject(i),r=s==null?null:s.optJSONObject("recipe");
   if(r!=null&&id.equals(r.optString("id"))&&s.optBoolean("complete")&&Double.isFinite(s.optDouble("duration_estimate_s",Double.NaN))&&!ShotInsights.shortEvent(s))out.add(s);
  }
  Collections.reverse(out);return out;
 }
}
