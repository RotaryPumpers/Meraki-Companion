package com.rotarypumpers.meraki;

import org.json.*;
import java.time.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import com.rotarypumpers.meraki.core.BagTracking;

/** Translation of merakiplus.shot/1, pinned to integration design 2c75fdb. */
final class MerakiPlusImport {
 static boolean isPlus(JSONObject s){return s!=null&&"Meraki+".equals(s.optString("source"));}
 static boolean wire(JSONObject s){return isPlus(s)&&"merakiplus.shot/1".equals(s.optString("schema"))&&!s.has("merakiplus_record");}
 static JSONObject original(JSONObject s){JSONObject raw=s.optJSONObject("merakiplus_record");return raw==null?s:raw;}
 static String identity(JSONObject shot){
  JSONObject s=original(shot);String id=s.optString("client_shot_id",s.optString("shot_id",""));
  if(!id.isEmpty())return "id:"+id;
  return "legacy:"+s.optString("seq")+":"+s.optString("start_utc")+":"+s.optString("uptime_s");
 }
 static JSONArray parse(String raw)throws JSONException{
  JSONArray rows=new JSONArray();
  try{Object one=new JSONTokener(raw).nextValue();if(one instanceof JSONObject&&raw.trim().endsWith("}")){
   // JSONObject alone can silently ignore trailing JSONL lines.
   JSONTokener tok=new JSONTokener(raw);JSONObject obj=(JSONObject)tok.nextValue();
   if(tok.nextClean()=='\0')return rows.put(obj);
  }}catch(JSONException ignored){}
  for(String line:raw.split("\\R"))if(!line.trim().isEmpty()){JSONTokener tok=new JSONTokener(line);Object o=tok.nextValue();if(!(o instanceof JSONObject)||tok.nextClean()!='\0')throw new JSONException("Invalid Meraki+ JSONL record");rows.put(o);}
  if(rows.length()==0||rows.length()>1000)throw new JSONException("Expected 1–1000 Meraki+ shots");
  return rows;
 }
 private static void require(boolean ok,String msg)throws JSONException{if(!ok)throw new JSONException(msg);}
 private static double number(JSONObject o,String k)throws JSONException{Object v=o.get(k);require(v instanceof Number&&Double.isFinite(((Number)v).doubleValue()),"Invalid "+k);return ((Number)v).doubleValue();}
 private static void copyNumber(JSONObject from,String k,JSONObject to,String target)throws JSONException{if(from.has(k))to.put(target,number(from,k));}
 private static void noRegisters(Object obj)throws JSONException{
  if(obj instanceof JSONObject){JSONObject o=(JSONObject)obj;require(!o.has("registers"),"Meraki+ records must not contain raw registers");for(Iterator<String> it=o.keys();it.hasNext();)noRegisters(o.get(it.next()));}
  else if(obj instanceof JSONArray){JSONArray a=(JSONArray)obj;for(int i=0;i<a.length();i++)noRegisters(a.get(i));}
 }
 static JSONObject convert(JSONObject raw)throws Exception{
  require(wire(raw),"Not a Meraki+ shot v1 record");noRegisters(raw);
  double seq=number(raw,"seq");require(seq>=1&&seq==Math.floor(seq),"Invalid shot sequence");
  require(Arrays.asList("espresso","short").contains(raw.optString("kind")),"Invalid shot kind");
  if(raw.has("client_shot_id"))try{UUID.fromString(raw.getString("client_shot_id"));}catch(IllegalArgumentException e){throw new JSONException("Invalid shot ID");}
  Instant reported=raw.has("start_utc")?Instant.parse(raw.getString("start_utc")):null;
  Instant date=reported!=null&&raw.optBoolean("clock_ok")?reported:Instant.now();
  JSONObject s=new JSONObject().put("source","Meraki+").put("merakiplus_record",new JSONObject(raw.toString())).put("start_utc",date.toString()).put("finished",true).put("complete",raw.optBoolean("complete")).put("capture_quality",raw.optBoolean("complete")?"complete":"incomplete");
  for(String k:new String[]{"duration_estimate_s","settled_yield_g","yield_at_stop_g","dose_target_g","yield_target_g","grind_setting","preinfusion_s","first_drip_s"})copyNumber(raw,k,s,k);
  for(String k:new String[]{"completion_reason","completion_reason_source","yield_settled","yield_settle_reason","timing_basis","clock_ok","pre_infusion","client_shot_id","seq","kind"})if(raw.has(k))s.put(k,raw.get(k));
  if(raw.has("brew_set_c"))s.put("brew_target_c",number(raw,"brew_set_c")+5);
  JSONObject temps=raw.optJSONObject("temps");if(temps!=null)copyNumber(temps,"brew_boiler_start_c",s,"boiler_start_c");
  JSONObject g=raw.optJSONObject("grind_workflow");if(g!=null){g=new JSONObject(g.toString());g.remove("settled_dose_g");s.put("grind_workflow",g);if(g.has("grind_setting")&&g.has("grind_setting_source"))copyNumber(g,"grind_setting",s,"grind_setting");}
  if(raw.has("dose_g")){
   double dose=number(raw,"dose_g");require(dose>=0,"Invalid dose");
   if("measured".equals(raw.optString("dose_source"))){if(g==null){g=new JSONObject();s.put("grind_workflow",g);}g.put("settled_dose_g",dose);}
   else if("user_confirmed".equals(raw.optString("dose_source")))s.put("entered_dose_g",dose);
  }
  double duration=s.optDouble("duration_estimate_s",Double.NaN);if(Double.isFinite(duration)){require(duration>=0,"Invalid shot duration");s.put("start_bounds",new JSONArray().put(0).put(0)).put("stop_bounds",new JSONArray().put(duration).put(duration));}
  JSONArray samples=new JSONArray();JSONObject curve=raw.optJSONObject("curve");
  if(raw.has("curve")&&curve==null)throw new JSONException("Broken curve data");
  if(curve!=null){
   JSONArray t=curve.optJSONArray("t"),w=curve.optJSONArray("weight"),flow=curve.optJSONArray("flow_raw"),pump=curve.optJSONArray("pump_raw");
   require(t!=null&&w!=null&&t.length()>0&&t.length()<=100000&&w.length()==t.length()&&(!curve.has("flow_raw")||flow!=null&&flow.length()==t.length())&&(!curve.has("pump_raw")||pump!=null&&pump.length()==t.length()),"Broken curve data: arrays have different lengths");
   require(Arrays.asList("full","downsampled").contains(curve.optString("fidelity")),"Broken curve data: invalid fidelity");
   double time=0,weight=0,maxGap=.75;
   for(int i=0;i<t.length();i++){
    double dt=integer(t,i,true),dw=integer(w,i,false);require(i==0||dt>0,"Broken curve data: time must increase");time+=dt/1000;weight+=dw;
    JSONObject row=new JSONObject().put("uptime",time).put("weight_g",weight/10).put("brew_active",time<=duration?1:0);
    if(flow!=null)row.put("flow_raw",integer(flow,i,true));if(pump!=null)row.put("p1_w",integer(pump,i,true)/10);
    samples.put(row);maxGap=Math.max(maxGap,dt/1000+.001);
   }
   s.put("sampling_gap_limit_s",maxGap).put("start_bounds",new JSONArray().put(0).put(0));
   if(curve.has("stop_ms")){double stop=number(curve,"stop_ms")/1000;require(stop>=0&&stop<=time+.001,"Broken curve data: invalid stop time");s.put("start_bounds",new JSONArray().put(0).put(0)).put("stop_bounds",new JSONArray().put(stop).put(stop));}
  }
  s.put("samples",samples);
  JSONObject goals=raw.optJSONObject("goals"),preset=raw.optJSONObject("preset"),recipe=raw.optJSONObject("recipe_at_start"),bean=raw.optJSONObject("bean");
  String name=preset==null?"Meraki+":preset.optString("name","Meraki+");
  String association=recipe==null?"":recipe.optString("recipe_id");if(association.isEmpty()&&preset!=null)association=preset.optString("id");
  JSONObject r=new JSONObject().put("id","merakiplus:"+(!association.isEmpty()?association:identity(s))).put("name",name);
  for(String[] k:new String[][]{{"dose_target_g","dose_g"},{"yield_target_g","yield_g"},{"brew_target_c","brew_c"},{"grind_setting","grind_setting"}})copyNumber(s,k[0],r,k[1]);
  if(goals!=null){copyNumber(goals,"dose_g",r,"dose_g");copyNumber(goals,"yield_g",r,"yield_g");if(goals.has("time_min_s")||goals.has("time_max_s")){double lo=number(goals,"time_min_s"),hi=number(goals,"time_max_s");require(lo>0&&hi>=lo,"Invalid shot time goals");r.put("time_s",lo).put("time_max_s",hi).put("shot_time_window",hi>lo);}}
  s.put("recipe",r);
  if(bean!=null&&bean.has("name"))try{
   String id=UUID.nameUUIDFromBytes(("Meraki+:"+bean.optString("batch_id",bean.optString("coffee_id",bean.optString("name")))).getBytes(StandardCharsets.UTF_8)).toString();
   JSONObject bag=new JSONObject().put("id",id).put("name",bean.getString("name"));if(bean.has("roaster"))bag.put("brand",bean.getString("roaster"));
   for(String k:new String[]{"roast_date","opened_date"})if(bean.has(k))bag.put(k,bean.get(k));
   s.put("bag",BagTracking.snapshot(bag,date,ZoneOffset.UTC));if(!raw.optBoolean("clock_ok"))s.getJSONObject("bag").remove("age_days");
  }catch(Exception ignored){} // optional metadata retained verbatim regardless
  return s;
 }
 private static double integer(JSONArray a,int i,boolean positive)throws JSONException{Object v=a.get(i);require(v instanceof Number,"Broken curve data: invalid sample");double n=((Number)v).doubleValue();require(Double.isFinite(n)&&n==Math.floor(n)&&(!positive||n>=0),"Broken curve data: invalid sample");return n;}
 static JSONObject restored(JSONObject s)throws JSONException{
  try{JSONObject converted=convert(original(s));if(wire(s))return converted;
   // Keep annotations and the journal's stable local timestamp; validate original curve again.
   noRegisters(s);Instant.parse(s.getString("start_utc"));converted.put("start_utc",s.getString("start_utc"));
   for(Iterator<String> it=s.keys();it.hasNext();){String k=it.next();if(!converted.has(k)||"recipe".equals(k)||"entered_dose_g".equals(k))converted.put(k,s.get(k));}
   return converted;
  }catch(Exception e){throw new JSONException(e.getMessage()==null?"Invalid Meraki+ record":e.getMessage());}
 }
 static final class Merge {
  final JSONArray shots;final List<JSONObject> added=new ArrayList<>();int upgraded,skipped;
  Merge(JSONArray current,JSONArray incoming)throws Exception{
   List<JSONObject> list=new ArrayList<>();Map<String,Integer> ids=new HashMap<>();Set<String> times=new HashSet<>();
   for(int i=0;i<current.length();i++){JSONObject s=current.getJSONObject(i);if(isPlus(s))ids.put(identity(s),list.size());times.add(s.getString("start_utc"));list.add(s);}
   for(int i=0;i<incoming.length();i++){
    JSONObject s=new JSONObject(incoming.getJSONObject(i).toString());String id=identity(s);Integer at=ids.get(id);
    if(at!=null){JSONObject old=list.get(at);if(old.getJSONArray("samples").length()==0&&s.getJSONArray("samples").length()>0){
      for(String key:new String[]{"start_utc","recipe","notes","taste","favourite","dial_target","entered_dose_g","brand_assignment"})if(old.has(key))s.put(key,old.get(key));list.set(at,s);upgraded++;
     }else skipped++;continue;}
    Instant time=Instant.parse(s.getString("start_utc"));while(!times.add(time.toString()))time=time.plusNanos(1);
    s.put("start_utc",time.toString());ids.put(id,list.size());list.add(s);added.add(s);
   }
   list.sort(Comparator.comparing(x->Instant.parse(x.optString("start_utc"))));shots=new JSONArray(list);
  }
 }
 static MerakiPlusImport.Merge save(MainActivity a,JSONArray records)throws Exception{
  JSONArray mapped=new JSONArray();for(int i=0;i<records.length();i++)mapped.put(convert(records.getJSONObject(i)));
  synchronized(a){Merge m=new Merge(a.shots,mapped);if(!m.added.isEmpty()||m.upgraded>0){a.usage.importedShots(m.added);a.store.save(m.shots);a.shots=m.shots;}return m;}
 }
}
