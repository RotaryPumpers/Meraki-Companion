package com.rotarypumpers.meraki;
import org.json.*;
import java.time.*;

/** Synthetic journals and recipes that differ from the nine approved pictures. */
final class EdgeCases {
 static final String NAME="Mayorga Winter Blend";
 static JSONObject recipe(int n,String name)throws Exception{
  return new JSONObject().put("id","12345678-1234-1234-1234-1234567890"+(10+n)).put("name",name).put("dose_g",18).put("yield_g",36).put("brew_c",90).put("grind",13)
   .put("time_s",25).put("time_max_s",30).put("shot_time_window",true).put("preinfusion_mode","on");
 }
 static JSONObject shot(JSONObject recipe,LocalDateTime at,double seconds,double grams,double water)throws Exception{
  JSONArray rows=new JSONArray();
  for(int k=0;k*.5<=seconds+4;k++){double t=k*.5;rows.put(new JSONObject().put("uptime",100+t).put("weight_g",t<4?0:Math.min(grams,grams*(t-4)/(seconds-4)))
   .put("brew_active",t<=seconds?1:0).put("flow_raw",t<=seconds?water*100:0).put("p1_w",110));}
  JSONObject s=new JSONObject().put("start_utc",at.atZone(ZoneId.systemDefault()).toInstant().toString()).put("demo",true).put("complete",true).put("finished",true).put("capture_quality","complete")
   .put("settled_yield_g",grams).put("duration_estimate_s",seconds).put("duration_bounds_s",new JSONArray().put(seconds).put(seconds))
   .put("start_bounds",new JSONArray().put(100).put(100)).put("stop_bounds",new JSONArray().put(100+seconds).put(100+seconds))
   .put("dose_target_g",18).put("yield_target_g",36).put("brew_target_c",90).put("grind_setting",12).put("boiler_start_c",97.8).put("samples",rows);
  if(recipe!=null)s.put("recipe",new JSONObject(recipe.toString()));
  return s;
 }
 /** One shot today, four yesterday, three two days ago and four five days ago. */
 static JSONArray twelveShots(JSONObject recipe)throws Exception{
  JSONArray out=new JSONArray();int[] counts={1,4,3,4},days={0,1,2,5};int n=0;
  for(int d=0;d<4;d++)for(int i=0;i<counts[d];i++,n++)
   out.put(shot(recipe,LocalDate.now().minusDays(days[d]).atTime(d==0?0:15-i*2,d==0?1:10+i),24+n*.7,36+n%3*.4,2).put("favourite",n==2));
  return out;
 }
 static JSONArray grind(double seconds,double grams)throws Exception{
  JSONArray rows=new JSONArray();for(int i=0;i*.5<=seconds;i++)rows.put(new JSONObject().put("uptime",100+i*.5).put("weight_g",grams*i*.5/seconds));return rows;
 }
 private EdgeCases(){}
}
