package com.rotarypumpers.meraki;
import android.os.*;import org.json.*;
/** Isolated demo application ID. Replays a synthetic saved recording without network access. */
public final class DemoPresentation {
 private static JSONArray demoRegisters(boolean brewing,int flow){
  JSONArray values=new JSONArray();for(int i=0;i<112;i++)values.put(0);
  try{values.put(22,brewing?1:0).put(33,brewing?0x1000:0).put(41,978).put(42,895).put(47,1261).put(52,brewing?flow:0);}
  catch(JSONException e){throw new IllegalStateException(e);}return values;
 }
 public static void start(MainActivity a)throws Exception{
  JSONObject recipe=new JSONObject().put("id","12345678-1234-1234-1234-123456789012").put("name","Mayorga Winter Blend").put("display_bag","37 days since roast").put("dose_g",18).put("yield_g",36).put("brew_c",90).put("grind",13).put("time_s",25).put("time_max_s",30).put("shot_time_window",true).put("preinfusion_mode","on");
  try(java.io.InputStream photo=a.getAssets().open("preview-coffee.jpg")){
   String key=new RecipeMediaStore(a.getFilesDir()).put(photo.readAllBytes());
   recipe.put("record_background","photo").put("record_photo",key);
  }
  String scene=a.getIntent().getStringExtra("preview");if(scene==null)scene="ready";
  JSONArray entries=new JSONArray();JSONObject shot=null;
  java.time.ZoneId zone=java.time.ZoneId.systemDefault();
  java.time.LocalDate today=java.time.LocalDate.now(zone);
  for(int j=0;j<14;j++){
   double[] durations={28.5,21.9,24.6,27.2,28.1,29.2,30.4,27.8,26.4,31.2,29.1,26.6,24.1,25.8};
   double[] yields={36.4,36.6,36.2,37.8,36.5};
   double duration=durations[j],yield=yields[j%5];JSONArray samples=new JSONArray();
   for(int k=0;k<=(j==1?400:80);k++){double t=k*(j==1?.1:.5),onset=j==1?3.45:3.0,elapsed=Math.max(0,Math.min(duration-onset,t-onset));
    double ramp=2.5,span=duration-onset,area=elapsed<ramp?elapsed*elapsed/(2*ramp):elapsed-ramp/2;
    double w=yield*area/(span-ramp/2);
    if(j==0){
     double u=Math.min(t,duration),amount;
     if(u<=3.0)amount=0;
     else if(u<=8){double z=u-3.0;amount=z*z/5.0;}
     else if(u<=11){double z=u-8;amount=4.8+2*z-.1*z*z;}
     else if(u<=19.5)amount=9.9+1.4*(u-11);
     else amount=21.8+(yield-21.8)*(u-19.5)/(duration-19.5);
     w=Math.min(yield,amount);
    }
    samples.put(new JSONObject().put("uptime",100+t).put("weight_g",w).put("brew_active",t<=duration+1e-6?1:0).put("flow_raw",t>duration+1e-6?0:j==1?310:170).put("p1_w",110).put("registers",demoRegisters(t<=duration+1e-6,j==1?310:240)));}
   java.time.LocalDate date=today.minusDays(j<2?0:j<5?1:2+(j-5)/3);
   int hour=j<2?7:j==2?15:7,minute=new int[]{36,24,10,41,33}[j%5];
   String utc=date.atTime(hour,minute,30-j).atZone(zone).toInstant().toString();
   JSONObject r=new JSONObject(recipe.toString());
   if(j==3)r.put("yield_max_g",38);
   shot=new JSONObject().put("start_utc",utc).put("demo",true).put("complete",true).put("finished",true).put("capture_quality","complete").put("source","Synthetic redesign preview").put("recipe",r).put("settled_yield_g",yield).put("duration_estimate_s",duration).put("duration_bounds_s",new JSONArray().put(duration).put(duration)).put("start_bounds",new JSONArray().put(100).put(100)).put("stop_bounds",new JSONArray().put(100+duration).put(100+duration)).put("dose_target_g",18).put("yield_target_g",36).put("brew_target_c",90).put("grind_setting",12).put("boiler_start_c",97.8).put("favourite",j==3).put("samples",samples);
   entries.put(shot);
  }
  a.previewSeed(recipe,entries);
  if(scene.equals("details"))entries.getJSONObject(1).put("favourite",true);
  shot=entries.getJSONObject(scene.equals("details")?1:0);
  if(scene.startsWith("saved")){
   shot=new JSONObject(shot.toString());shot.put("duration_estimate_s",28.5).put("duration_bounds_s",new JSONArray().put(28.5).put(28.5));
   if(scene.equals("saved-fast"))shot.put("duration_estimate_s",21.9).put("duration_bounds_s",new JSONArray().put(21.9).put(21.9));
   if(scene.equals("saved-slow"))shot.put("duration_estimate_s",32.4).put("duration_bounds_s",new JSONArray().put(32.4).put(32.4));
   if(scene.equals("saved-interrupted"))shot.put("interrupted",true).put("complete",false);
   if(scene.equals("saved-yield"))shot.put("settled_yield_g",32.8);
   if(scene.equals("saved-gap"))shot.put("capture_quality","gapped");
   if(scene.equals("saved-short"))shot.put("duration_estimate_s",8);
   if(scene.equals("saved-no-window"))shot.getJSONObject("recipe").put("shot_time_window",false);
  }
  final JSONObject frame=shot;final String selectedScene=scene;
  a.previewFrame(scene,scene.equals("brew")?22.0/36:scene.equals("grind")?11.6/18:.72,shot);a.previewPage(scene,shot);
  if(!a.getIntent().getBooleanExtra("play",false)&&!a.getIntent().getBooleanExtra("freeze",false)){
   Handler h=new Handler(Looper.getMainLooper());h.postDelayed(new Runnable(){public void run(){
    if(a.isFinishing()||a.isDestroyed())return;
    try{a.previewFrame(selectedScene,selectedScene.equals("brew")?.60:.72,frame);}catch(Exception e){throw new IllegalStateException(e);}
    h.postDelayed(this,500);
   }},500);
  }
  if(a.getIntent().getBooleanExtra("play",false)){
   final JSONObject saved=shot;Handler h=new Handler(Looper.getMainLooper());long start=SystemClock.uptimeMillis();
   h.post(new Runnable(){public void run(){try{
    double t=(SystemClock.uptimeMillis()-start)/1000.;String phase=t<5?"heat":t<10?"grind":t<12?"ready":t<23?"brew":t<25?"drips":t<30?"saved":t<36?"grind":t<48?"brew":t<50?"drips":"saved";
    double f=phase.equals("heat")?Math.min(1,t/5):phase.equals("grind")?(t<20?(t-5)/5:(t-30)/6):phase.equals("brew")?(t<30?(t-12)/11:(t-36)/12):phase.equals("drips")?1:.72;
    a.previewFrame(phase,Math.max(0,Math.min(1,f)),saved);if(t<53)h.postDelayed(this,500);
   }catch(Exception e){throw new IllegalStateException(e);}}});
  }
 }
}
