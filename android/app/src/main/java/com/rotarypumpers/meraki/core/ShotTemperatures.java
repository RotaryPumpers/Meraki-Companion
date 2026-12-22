package com.rotarypumpers.meraki.core;

import org.json.*;
import java.util.Locale;

/** Summaries of observed brew-window register values, in Celsius. */
public final class ShotTemperatures {
 private ShotTemperatures(){}
 private static final class Range {
  double start,end,min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
  void add(double v){if(!Double.isFinite(v)||v<0||v>180)return;if(!Double.isFinite(min)){start=v;}end=v;min=Math.min(min,v);max=Math.max(max,v);}
  JSONObject json()throws JSONException{return Double.isFinite(min)?new JSONObject().put("start",start).put("end",end).put("min",min).put("max",max):null;}
 }
 public static JSONObject calculate(JSONObject shot)throws JSONException{
  if(shot==null)return null;JSONArray rows=shot.optJSONArray("samples");if(rows==null)return null;
  double start=ShotInsights.bound(shot,"start_bounds"),stop=ShotInsights.bound(shot,"stop_bounds");
  if(!Double.isFinite(start))return null;
  Range brew=new Range(),group=new Range();
  for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row==null)continue;
   double t=row.optDouble("uptime",Double.NaN);if(!Double.isFinite(t)||t<start||Double.isFinite(stop)&&t>stop)continue;
   JSONArray r=row.optJSONArray("registers");if(r==null)continue;
   if(r.length()>41)brew.add(r.optDouble(41,Double.NaN)/10);
   if(r.length()>42)group.add(r.optDouble(42,Double.NaN)/10);
  }
  JSONObject out=new JSONObject();JSONObject b=brew.json(),g=group.json();
  if(b!=null)out.put("brew_boiler",b);if(g!=null)out.put("group",g);return out.length()==0?null:out;
 }
 /** Recalculate from samples for old journals and exports without altering their originals. */
 public static void attach(JSONObject shot)throws JSONException{
  JSONObject result=calculate(shot);if(result!=null)shot.put("temperatures_c",result);
 }
 public static boolean backfill(JSONArray shots)throws JSONException{
  boolean changed=false;if(shots==null)return false;
  for(int i=0;i<shots.length();i++){JSONObject s=shots.optJSONObject(i);
   if(s!=null&&!s.has("temperatures_c")){JSONObject ranges=calculate(s);if(ranges!=null){s.put("temperatures_c",ranges);changed=true;}}
  }return changed;
 }
 public static String describe(JSONObject ranges,String key){
  JSONObject r=ranges==null?null:ranges.optJSONObject(key);if(r==null)return "";
  return String.format(Locale.US,"%.1f → %.1f °C (%.1f–%.1f)",r.optDouble("start"),r.optDouble("end"),r.optDouble("min"),r.optDouble("max"));
 }
}
