package com.rotarypumpers.meraki.core;
import org.json.*;
import java.util.*;

/** Advice only. Lower Meraki grind numbers are finer; no control calls are made here. */
public final class DialHints {
 private DialHints(){}
 public static String suggest(JSONObject s,JSONArray all){
  if(s==null||!s.optBoolean("complete")||s.optBoolean("interrupted")||JournalBrowse.review(s)||ShotInsights.shortEvent(s))return "";
  JSONObject r=s.optJSONObject("recipe"),g=s.optJSONObject("grind_workflow");
  double target=s.optDouble("dose_target_g",r==null?Double.NaN:r.optDouble("dose_g",Double.NaN));
  double dose=g==null?Double.NaN:g.optDouble("settled_dose_g",Double.NaN);
  if(!Double.isFinite(dose)||!Double.isFinite(target)||target<=0)return "Dose not measured. Check the dose before adjusting grind.";
  if(Math.abs(dose-target)>1.000001)return String.format(Locale.US,"Dose %.1f g off target. Check the dose first.",Math.abs(dose-target));
  double y=s.optDouble("settled_yield_g",Double.NaN),t=s.optDouble("duration_estimate_s",Double.NaN);
  if(r==null||!Double.isFinite(y)||!Double.isFinite(t)||!ShotDial.window(r))return "";
  String timing=ShotTimeWindow.result(s);if(timing.contains("uncertain")||timing.contains("incomplete"))return "Timing uncertain. Check the next shot.";
  double lo=r.optDouble("time_s"),hi=r.optDouble("time_max_s");
  if(!ShotDial.yieldOnTarget(r,y))return String.format(Locale.US,"Yield %.1f g. Check the yield target before adjusting grind.",y);
  double ratio=y/dose,goalLo=r.optDouble("yield_g",Double.NaN)/target;
  double goalHi=r.optDouble("yield_max_g",Double.NaN)/target;
  if(!Double.isFinite(goalHi)||goalHi<goalLo)goalHi=goalLo;
  if(Double.isFinite(goalLo)&&(ratio<goalLo-.12||ratio>goalHi+.12))
   return String.format(Locale.US,"Ratio 1:%.2f. Check dose and yield first.",ratio);
  if(t>=lo&&t<=hi)return "On target. Keep this setting.";
  int grind=s.optInt("grind_setting",-1);boolean fast=t<lo;
  int next=grind+(fast?-1:1);
  if(grind<1||grind>30||next<1||next>30)return String.format(Locale.US,"Ran %s (%.1f s). Check grind and taste.",fast?"fast":"slow",t);
  // Recent same-recipe shots at this setting can temper a single unusual result.
  int count=0,opposite=0;String id=r.optString("id");
  if(all!=null&&!id.isEmpty())for(int i=all.length()-1;i>=0&&count<3;i--){
   JSONObject p=all.optJSONObject(i),pr=p==null?null:p.optJSONObject("recipe");
   if(p==null||p.optString("start_utc").equals(s.optString("start_utc"))||pr==null||!id.equals(pr.optString("id"))||p.optInt("grind_setting",-2)!=grind||JournalBrowse.review(p)||p.optBoolean("interrupted")||ShotInsights.shortEvent(p)||p.optString("start_utc").compareTo(s.optString("start_utc"))>=0)continue;
   double py=p.optDouble("settled_yield_g",Double.NaN),pt=p.optDouble("duration_estimate_s",Double.NaN);
   if(!ShotDial.yieldOnTarget(r,py)||!Double.isFinite(pt))continue;
   count++;if(fast?pt>hi:pt<lo)opposite++;
  }
  if(opposite>=2)return String.format(Locale.US,"Ran %s (%.1f s), but recent shots varied. Check the next shot.",fast?"fast":"slow",t);
  return String.format(Locale.US,"Ran %s (%.1f s). Try %s, %d.",fast?"fast":"slow",t,fast?"finer":"coarser",next);
 }
}
