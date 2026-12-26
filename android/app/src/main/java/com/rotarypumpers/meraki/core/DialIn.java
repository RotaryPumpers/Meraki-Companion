package com.rotarypumpers.meraki.core;

import org.json.*;
import java.util.*;

/** Read-only advice. A proposal never sends a command or edits a recipe. */
public final class DialIn {
 private DialIn(){}
 public enum Field {
  DOSE(0,"dose","dose_target_g","dose_g"), YIELD(1,"yield","yield_target_g","yield_g"),
  TEMP(2,"brew temperature","brew_target_c","brew_c");
  public final int index;public final String label,shotKey,recipeKey;
  Field(int i,String l,String s,String r){index=i;label=l;shotKey=s;recipeKey=r;}
  public int raw(double n){return (int)Math.round(n*(this==DOSE?10:1));}
  public String format(double n){return String.format(Locale.US,this==DOSE?"%.1f g":this==YIELD?"%.0f g":"%.0f °C",n);}
 }
 public static final class Advice {
  public final String text;public final Field field;public final double before,after;
  Advice(String text,Field f,double before,double after){this.text=text;field=f;this.before=before;this.after=after;}
  public boolean actionable(){return field!=null;}
  public String changeLabel(){if(field==null)return "";String name=field==Field.DOSE?"Dose":field==Field.YIELD?"Yield":"Temperature";
   String pattern=field==Field.DOSE?"%.1f → %.1f g":field==Field.YIELD?"%.0f → %.0f g":"%.0f → %.0f °C";
   return name+" "+String.format(Locale.US,pattern,before,after);}
  public String confirmation(){return field==null?"":String.format(Locale.US,"Change %s %s → %s?",field.label,field.format(before),field.format(after));}
 }
 private static Advice note(String s){return new Advice(s,null,0,0);}
 private static double n(JSONObject o,String k){return o==null?Double.NaN:o.optDouble(k,Double.NaN);}
 private static JSONObject recipe(JSONObject s){return s==null?null:s.optJSONObject("recipe");}
 private static boolean valid(JSONObject s){
  return s!=null&&s.optBoolean("complete")&&!s.optBoolean("interrupted")&&!JournalBrowse.review(s)&&!ShotInsights.shortEvent(s)
   &&!"gapped".equals(s.optString("capture_quality"))&&(s.optJSONArray("sampling_gaps")==null||s.optJSONArray("sampling_gaps").length()==0);
 }
 private static boolean same(JSONObject a,JSONObject b){
  JSONObject ar=recipe(a),br=recipe(b);return ar!=null&&br!=null&&!ar.optString("id").isEmpty()&&ar.optString("id").equals(br.optString("id"));
 }
 public static JSONObject previous(JSONObject s,JSONArray all){
  JSONObject best=null;String at=s.optString("start_utc");if(all==null)return null;
  for(int i=0;i<all.length();i++){JSONObject p=all.optJSONObject(i);if(!valid(p)||!same(s,p))continue;
   String t=p.optString("start_utc");if(t.compareTo(at)<0&&(best==null||t.compareTo(best.optString("start_utc"))>0))best=p;
  }return best;
 }
 public static List<String> changes(JSONObject s,JSONObject p){
  List<String> out=new ArrayList<>();if(p==null)return out;
  String[] keys={"grind_setting","dose_target_g","yield_target_g","brew_target_c"};
  String[] labels={"grind","dose","yield","brew temperature"};
  for(int i=0;i<keys.length;i++){double a=n(s,keys[i]),b=n(p,keys[i]);if(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)>0.00001)out.add(labels[i]);}
  return out;
 }
 public static boolean allowed(Field f,double value,JSONObject r,double dose){
  if(f==null||r==null||!Double.isFinite(value))return false;
  double base=n(r,f.recipeKey),d=f==Field.DOSE?value:dose,y=f==Field.YIELD?value:n(r,"yield_g");
  double limit=f==Field.DOSE?.4:f==Field.YIELD?4:2;
  if(!Double.isFinite(base)||Math.abs(value-base)>limit+1e-7||!Double.isFinite(d)||!Double.isFinite(y)||d<=0||y/d<1.5-1e-7||y/d>3+1e-7)return false;
  if(Math.abs(f.raw(value)-(value*(f==Field.DOSE?10:1)))>1e-7)return false;
  return f==Field.DOSE?value>=1&&value<=30.9:f==Field.YIELD?value>=10&&value<=99:value>=85&&value<=96;
 }
 public static Advice rebase(Advice a,double current,JSONObject recipe,double dose){
  if(a==null||!a.actionable())return a;
  double after=(a.field.raw(current)+a.field.raw(a.after)-a.field.raw(a.before))/(a.field==Field.DOSE?10.0:1.0);
  if(!allowed(a.field,after,recipe,dose))return note("The next change would exceed the recipe limits.");
  int directive=a.text.indexOf(" Set ");String observed=directive<0?a.text:a.text.substring(0,directive);
  return new Advice(observed+" The current setting is "+a.field.format(current)+". Set "+a.field.label+" to "+a.field.format(after)+" for the next shot.",a.field,current,after);
 }
 private static Advice offer(Field f,double before,double after,JSONObject r,double dose,String text){
  return allowed(f,after,r,dose)&&Math.abs(after-before)>1e-7?new Advice(text,f,before,after):null;
 }
 public static Advice assess(JSONObject s,JSONArray all){
  if(s!=null&&"Meraki+".equals(s.optString("source"))){
   // Imported data is advice only. Do not infer measurement quality or suggest a controller write.
   JSONObject raw=s.optJSONObject("merakiplus_record");
   if(raw!=null&&(!raw.optBoolean("complete")||!"brew_start_to_stop".equals(raw.optString("timing_basis"))||!raw.optBoolean("yield_settled")||ShotInsights.shortEvent(s))){
    double time=n(s,"duration_estimate_s"),yield=n(s,"settled_yield_g");
    String observed=(Double.isFinite(time)?String.format(Locale.US,"Shot took %.1f s. ",time):"")+(Double.isFinite(yield)?String.format(Locale.US,"Yield was %.1f g. ",yield):"");
    return note(observed+(!raw.optBoolean("complete")?"Capture incomplete; check the next shot.":!raw.optBoolean("yield_settled")?"Yield did not settle or stability is unknown; check the next shot.":ShotInsights.shortEvent(s)?"Short shot; check whether this was a complete espresso.":"Timing basis unknown; check the next shot."));
   }
   Advice imported=assessObserved(s,all);return note(imported.text);
  }
  return assessObserved(s,all);
 }
 private static Advice assessObserved(JSONObject s,JSONArray all){
  if(!valid(s))return note("");
  JSONObject r=recipe(s);if(r==null&&!ShotDose.manual(s))return note("");double measured=ShotDose.measured(s),entered=ShotDose.entered(s);
  String prefix="";
  if(!Double.isFinite(measured)){
   if(Double.isFinite(entered))prefix=String.format(Locale.US,ShotDose.manual(s)?"Dose %.1f g (entered). ":"Grind was not recorded; using %.1f g (entered). ",entered);
   else if(r!=null&&ShotDose.valid(n(r,"dose_g")))prefix=String.format(Locale.US,"Grind wasn't recorded, so the dose couldn't be checked (using the recipe's %.1f g). ",n(r,"dose_g"));
   else prefix="Grind wasn't recorded, so the dose couldn't be checked. ";
  }
  Advice a=assessNumbers(s,all);
  if(ShotDose.isEntered(s)&&a.field==Field.DOSE&&r!=null){
   double time=n(s,"duration_estimate_s"),yield=n(s,"settled_yield_g");String context="";
   if(Double.isFinite(time))context=ShotTargets.window(r)?String.format(Locale.US," Shot took %.1f s; target %.0f–%.0f s.",time,n(r,"time_s"),n(r,"time_max_s")):String.format(Locale.US," Shot took %.1f s.",time);
   if(Double.isFinite(yield))context+=String.format(Locale.US," Yield was %.1f g.",yield);
   a=new Advice(a.text+context,a.field,a.before,a.after);
  }
  return prefix.isEmpty()?a:new Advice(prefix+a.text,a.field,a.before,a.after);
 }
 private static Advice assessNumbers(JSONObject s,JSONArray all){
  if(!valid(s))return note("");
  JSONObject r=recipe(s);
  if(r==null)return ShotDose.manual(s)?note(String.format(Locale.US,"Shot gave %.1f g in %.1f s. Choose a recipe with targets for specific dial-in advice.",n(s,"settled_yield_g"),n(s,"duration_estimate_s"))):note("");
  List<String> changed=changes(s,previous(s,all));
  if(changed.size()>1){JSONObject prior=previous(s,all);List<String> values=new ArrayList<>();
   if(changed.contains("grind"))values.add("grind "+GrindSteps.format(prior.optDouble("grind_setting"))+" → "+GrindSteps.format(s.optDouble("grind_setting")));
   for(Field f:Field.values())if(changed.contains(f.label))values.add(f.label+" "+f.format(n(prior,f.shotKey))+" → "+f.format(n(s,f.shotKey)));
   return note("You changed "+join(changed)+" since the last shot ("+String.join(", ",values)+"), so it's hard to tell which one made the difference. Change only one setting at a time.");}
  double target=n(s,"dose_target_g"),actual=ShotDose.actual(s);
  if(!ShotDose.valid(target))target=n(r,"dose_g");
  boolean checked=ShotDose.valid(actual)&&ShotDose.valid(target);
  if(checked){
  if(Math.abs(actual-target)>1.000001)return note(String.format(Locale.US,(ShotDose.isEntered(s)?"Entered dose %.1f g, target %.1f g":"Grinder gave %.1f g, target %.1f g")+" (%.1f g off target). Check the dose first.",actual,target,Math.abs(actual-target)));
  // A small repeatable dose error may be corrected by one 0.2 g step.
  if(Math.abs(actual-target)>=.15){
   double next=Math.round((target+Math.copySign(Math.min(.2,Math.abs(actual-target)),target-actual))*10)/10.0;
   Advice a=s.has("dose_target_g")?offer(Field.DOSE,target,next,r,target,String.format(Locale.US,(ShotDose.isEntered(s)?"Entered dose %.1f g, target %.1f g":"Grinder gave %.1f g, target %.1f g")+". Set dose to %.1f g to help the next shot land on %.1f g.",actual,target,next,target)):null;
   if(a!=null)return a;
   return note(String.format(Locale.US,(ShotDose.isEntered(s)?"Entered dose %.1f g, target %.1f g":"Grinder gave %.1f g, target %.1f g")+". Check the measured dose before adjusting.",actual,target));
  }
    }
  if(!ShotTargets.window(r))return note("");
  double time=n(s,"duration_estimate_s"),yield=n(s,"settled_yield_g"),lo=n(r,"time_s"),hi=n(r,"time_max_s");
  String timing=ShotTimeWindow.result(s);
  if(!Double.isFinite(time)||!Double.isFinite(yield)||timing.contains("uncertain")||timing.contains("incomplete"))return note("Timing uncertain. Check the next shot.");
  double shotYield=n(s,"yield_target_g");if(!Double.isFinite(shotYield))shotYield=n(r,"yield_g");
  if(!Double.isFinite(shotYield)||Math.abs(yield-shotYield)>1.000001)return note(Double.isFinite(shotYield)?String.format(Locale.US,"Shot gave %.1f g, target %.1f g. Check the yield target before adjusting taste.",yield,shotYield):String.format(Locale.US,"Shot gave %.1f g. The yield target was not recorded; check it before adjusting taste.",yield));
  if(time<lo||time>hi)return note(DialHints.timingAdvice(s.optDouble("grind_setting"),time,lo,hi));
  String taste=s.optString("taste");if(!taste.equals("Sour")&&!taste.equals("Bitter"))return note(String.format(Locale.US,"Shot took %.1f s, within the %.0f–%.0f s target. Yield was %.1f g. Keep these settings.",time,lo,hi,yield));
  int dir=taste.equals("Sour")?1:-1;
  double y=n(s,"yield_target_g"),temp=n(s,"brew_target_c");if(!Double.isFinite(y)||!Double.isFinite(temp))return note("On target. Check the recipe settings.");
  JSONObject p=previous(s,all);
  boolean triedYield=valid(p)&&taste.equals(p.optString("taste"))&&Double.isFinite(n(p,"yield_target_g"))&&
    (y-n(p,"yield_target_g"))*dir>0;
  Advice a=null;
  if(!triedYield)a=offer(Field.YIELD,y,y+2*dir,r,target,String.format(Locale.US,"Shot tasted %s, gave %.1f g in %.1f s. Set yield from %.0f g to %.0f g for the next shot.",taste.toLowerCase(Locale.ROOT),yield,time,y,y+2*dir));
  if(a==null)a=offer(Field.TEMP,temp,temp+dir,r,target,String.format(Locale.US,"Shot tasted %s at a brew temperature setting of %.0f °C, with %.1f g in %.1f s. Set brew temperature to %.0f °C for the next shot.",taste.toLowerCase(Locale.ROOT),temp,yield,time,temp+dir));
  return a==null?note(String.format(Locale.US,"Shot tasted %s, gave %.1f g in %.1f s at %.0f °C. Suggested adjustments are at the recipe limits.",taste.toLowerCase(Locale.ROOT),yield,time,temp)):a;
 }
 private static String join(List<String> a){if(a.size()==2)return a.get(0)+" and "+a.get(1);return String.join(", ",a.subList(0,a.size()-1))+" and "+a.get(a.size()-1);}
}
