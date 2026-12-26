package com.rotarypumpers.meraki.core;

import org.json.*;
import java.util.*;

/** Read-only graph scaling, recipe target checks, and shot-history selection. */
public final class ShotTargets {
 private ShotTargets(){}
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
