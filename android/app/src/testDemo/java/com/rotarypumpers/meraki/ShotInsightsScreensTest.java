package com.rotarypumpers.meraki;
import android.app.Application;
import android.content.Intent;
import android.graphics.*;
import android.view.*;
import android.widget.ScrollView;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import java.io.*;
import java.time.Duration;
import java.lang.reflect.Field;

/** Render the production views with synthetic samples. No machine or network is used. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ShotInsightsScreensTest {
 static JSONObject recipe()throws Exception{return new JSONObject().put("id","12345678-1234-1234-1234-123456789012").put("name","Morning espresso").put("dose_g",18).put("yield_g",36).put("brew_c",90).put("grind",12).put("time_s",25).put("time_max_s",30).put("shot_time_window",true).put("preinfusion_mode","keep").put("record_background","home_color").put("home_color","standard");}
 static JSONObject shot(JSONObject recipe,String date,double duration,boolean fav)throws Exception{
  JSONArray samples=new JSONArray();
  for(int i=0;i<=80;i++){double t=i*.5,elapsed=Math.max(0,t-3),w=Math.min(36,36*Math.pow(elapsed/(duration-3),1.12));int[] regs=new int[112];regs[41]=974-Math.min(3,(int)(t/8));regs[42]=922+Math.min(4,(int)(t/9));
   samples.put(new JSONObject().put("uptime",100+t).put("weight_g",w).put("registers",new JSONArray(regs)).put("flow_raw",170).put("p1_w",110));}
  return new JSONObject().put("start_utc",date).put("complete",true).put("finished",true).put("capture_quality","complete").put("recipe",recipe)
   .put("settled_yield_g",36).put("duration_estimate_s",duration).put("duration_bounds_s",new JSONArray().put(duration).put(duration))
   .put("dose_target_g",18).put("yield_target_g",36).put("brew_target_c",90).put("grind_setting",12)
   .put("grind_workflow",new JSONObject().put("settled_dose_g",18)).put("pre_infusion",new JSONObject().put("enabled",0).put("pressure_choice",0).put("duration_setting_s",0))
   .put("favourite",fav).put("start_bounds",new JSONArray().put(100).put(100)).put("stop_bounds",new JSONArray().put(100+duration).put(100+duration)).put("samples",samples);
 }
 private ViewGroup root(MainActivity a){return (ViewGroup)((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);}
 private Bitmap render(MainActivity a){ViewGroup root=root(a);root.setPadding(0,0,0,0);int w=790,h=1628;
  root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);
  Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));return b;
 }
 private void save(MainActivity a,File dir,String name)throws Exception{Bitmap b=render(a);try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
 private ScrollView findScroll(View v){if(v instanceof ScrollView)return (ScrollView)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){ScrollView s=findScroll(g.getChildAt(i));if(s!=null)return s;}}return null;}
 @Test public void renderFeatureScreens()throws Exception{
  File dir=new File(System.getProperty("companion.screenshot.dir"),"148");Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
  Application app=RuntimeEnvironment.getApplication();
  ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("preview","ready").putExtra("freeze",true)).setup().visible();
  MainActivity a=controller.get();JSONObject recipe=recipe(),ref=shot(recipe,"2026-12-17T12:00:00Z",28,true),current=shot(recipe,"2026-12-18T12:00:00Z",22,false);
  a.previewSeed(recipe,new JSONArray().put(ref).put(current));
  Field f=MainActivity.class.getDeclaredField("previewReference");f.setAccessible(true);f.set(a,ref);
  a.previewFrame("brew",.65,current);a.previewPage("brew",current);save(a,dir,"01-live-ghost");
  a.previewFrame("saved",1,current);a.previewPage("saved",current);save(a,dir,"02-saved-dial-in");
  a.previewPage("details",current);save(a,dir,"03-details-ghost");
  ViewGroup r=root(a);ScrollView scroll=findScroll(r);Assert.assertNotNull(scroll);
  scroll.scrollTo(0,Math.round(500*2));save(a,dir,"04-details-temperatures");
  controller.pause().stop().destroy();
 }
}
