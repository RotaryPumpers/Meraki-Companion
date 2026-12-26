package com.rotarypumpers.meraki;

import android.content.Intent;
import android.view.*;
import android.widget.*;
import com.rotarypumpers.meraki.core.*;
import java.time.Instant;
import java.util.regex.Pattern;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class Build163ScreenTest {
 private static final Pattern ADVICE=Pattern.compile("\\b(coarser|finer|slow|fast|try|hints?)\\b",Pattern.CASE_INSENSITIVE);
 private static final double[] TIMES={27.5,29,31,34,23.5,22,20,17};
 private static final String[] NEXT={"","13.25","13.5","14","","12.75","12.5","12"};
 private ActivityController<MainActivity> open(){return Robolectric.buildActivity(MainActivity.class,new Intent(RuntimeEnvironment.getApplication(),MainActivity.class).putExtra("preview","ready").putExtra("freeze",true)).setup().visible();}
 private View root(MainActivity a){return a.findViewById(android.R.id.content);}
 private void layout(View v){v.measure(View.MeasureSpec.makeMeasureSpec(790,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1628,View.MeasureSpec.EXACTLY));v.layout(0,0,790,1628);}
 private void noAdvice(View v){
  if(v.getVisibility()!=View.VISIBLE)return;
  if(v instanceof TextView){String t=((TextView)v).getText().toString();Assert.assertFalse(t,ADVICE.matcher(t).find());}
  if(v.getContentDescription()!=null){String t=v.getContentDescription().toString();Assert.assertFalse(t,ADVICE.matcher(t).find());}
  Assert.assertNotEquals("dial-hint-card",v.getTag());
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)noAdvice(g.getChildAt(i));}
 }
 private int cards(View v){int count="dial-hint-card".equals(v.getTag())?1:0;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)count+=cards(g.getChildAt(i));}return count;}
 private DesignBoard board(View v){if(v instanceof DesignBoard)return (DesignBoard)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){DesignBoard result=board(g.getChildAt(i));if(result!=null)return result;}}return null;}
 private JSONArray seed(MainActivity a)throws Exception{
  JSONObject recipe=ShotInsightsScreensTest.recipe().put("time_s",24).put("time_max_s",27).put("grind",13);
  JSONArray shots=new JSONArray();
  for(int i=0;i<TIMES.length;i++)shots.put(ShotInsightsScreensTest.shot(recipe,Instant.parse("2026-12-23T12:00:00Z").plusSeconds(i*3600).toString(),TIMES[i],false).put("grind_setting",13));
  a.previewSeed(recipe,shots);return shots;
 }
 @Test public void hintsOffNoAdviceAndNoReservedBanner()throws Exception{
  try(ActivityController<MainActivity> ctl=open()){
   MainActivity a=ctl.get();JSONArray shots=seed(a);DialHintSettings.set(a,false);
   JSONObject shot=shots.getJSONObject(0);
   a.previewFrame("ready",1,shot);a.previewPage("ready",shot);noAdvice(root(a));
   for(int i=0;i<shots.length();i++){shot=shots.getJSONObject(i);a.previewFrame("saved",1,shot);a.previewPage("saved",shot);layout(root(a));noAdvice(root(a));Assert.assertTrue(board(root(a)).flowExtra()<0);}
   a.previewPage("shots",shot);noAdvice(root(a)); // Includes the Dialing in graph and all journal rows.
   a.previewPage("details",shot);layout(root(a));noAdvice(root(a));Assert.assertTrue(board(root(a)).flowExtra()<0);
   a.previewPage("recipes",shot);noAdvice(root(a));
   a.previewPage("replay",shot);noAdvice(root(a));
   LinearLayout legacy=new LinearLayout(a);new ShotOverview(a,n->{}).show(legacy,shot,null);noAdvice(legacy);
   LinearLayout journal=new LinearLayout(a);ShotsScreen.renderJournal(a,journal);noAdvice(journal);
   JSONObject manual=ManualShot.create(Instant.parse("2026-12-24T12:00:00Z"),a.selectedRecipe,18,36,34,13,90,18,36,"","");
   a.showShotDetails(manual);noAdvice(root(a));
   Assert.assertFalse(ShotDetailPage.data(shot,shots,true).has("dialHint"));
   try(java.io.InputStream in=a.getAssets().open("shot-detail.html")){
    Assert.assertFalse(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).contains("dialHintRow"));
   }
  }
 }
 @Test public void hintsOnOneCardWithSteplessTimingBothDirections()throws Exception{
  try(ActivityController<MainActivity> ctl=open()){
   MainActivity a=ctl.get();JSONArray shots=seed(a);DialHintSettings.set(a,true);
   for(int i=0;i<TIMES.length;i++){
    JSONObject shot=shots.getJSONObject(i);a.previewFrame("saved",1,shot);a.previewPage("saved",shot);
    Assert.assertEquals(1,cards(root(a)));TextView hint=root(a).findViewWithTag("dial-hint-text");
    String expected=String.format(java.util.Locale.US,"Shot took %.1f s; target 24–27 s. ",TIMES[i])+(NEXT[i].isEmpty()?"Close enough — no change needed.":"Set grinder from 13 to "+NEXT[i]+".");
    Assert.assertEquals(expected,hint.getText().toString());
    Assert.assertEquals(expected,DialHints.suggest(shot,shots));
   }
   JSONObject latest=shots.getJSONObject(shots.length()-1);a.previewPage("details",latest);Assert.assertEquals(1,cards(root(a)));
   a.previewPage("recipes",latest);Assert.assertEquals(1,cards(root(a)));
   a.previewPage("shots",latest);Assert.assertEquals(0,cards(root(a)));
  }
 }
}
