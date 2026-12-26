package com.rotarypumpers.meraki.core;

import org.json.JSONObject;
import java.util.Locale;

/** Factual recording status only: no grind, taste or setting recommendations. */
public final class ShotStatus {
 private ShotStatus(){}
 public static String savedTitle(JSONObject shot){
  return shot!=null&&ShotInsights.shortEvent(shot)?"Short event saved":"Shot saved";
 }
 public static boolean complete(JSONObject shot){
  return shot!=null&&!shot.optBoolean("interrupted")&&!JournalBrowse.review(shot);
 }
 public static String capture(JSONObject shot){
  if(shot==null)return "";
  if(shot.optBoolean("interrupted"))return "Interrupted";
  if(!complete(shot))return JournalBrowse.quality(shot);
  if(ShotInsights.shortEvent(shot))return "Short event saved";
  return "";
 }
 public static boolean canRate(JSONObject shot){return complete(shot)&&!ShotInsights.shortEvent(shot);}
 public static String notice(JSONObject shot){
  String status=capture(shot);
  if(!status.isEmpty()||shot==null)return status;
  String timing=ShotTimeWindow.result(shot);
  return timing.contains("uncertain")?"Timing uncertain":"";
 }
 public static String journalLabel(JSONObject shot){
  String status=notice(shot);return status.isEmpty()?"Complete":status;
 }
 public static String yieldResult(JSONObject recipe,double yield){
  if(recipe==null||!Double.isFinite(yield)||!Double.isFinite(recipe.optDouble("yield_g",Double.NaN)))return "Yield unavailable";
  if(ShotTargets.yieldOnTarget(recipe,yield))return "Yield on target";
  double lo=recipe.optDouble("yield_g"),hi=recipe.optDouble("yield_max_g",Double.NaN);
  double delta=Double.isFinite(hi)&&hi>=lo?(yield<lo?lo-yield:yield-hi):Math.abs(yield-lo);
  return String.format(Locale.US,"Yield %.1f g %s target",delta,yield<lo?"below":"above");
 }
}
