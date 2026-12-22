package com.rotarypumpers.meraki;

import android.content.Intent;
import android.content.res.Configuration;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import com.rotarypumpers.meraki.core.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class Build153Test {
 private View root(MainActivity a){
  View v=((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
  v.measure(View.MeasureSpec.makeMeasureSpec(790,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1628,View.MeasureSpec.EXACTLY));v.layout(0,0,790,1628);return v;
 }
 private void full(TextView t){
  Assert.assertNotNull(t);Assert.assertNotNull(t.getLayout());Assert.assertTrue(t.getLayout().getHeight()<=t.getHeight()-t.getCompoundPaddingTop()-t.getCompoundPaddingBottom()+2);
  for(int i=0;i<t.getLayout().getLineCount();i++)Assert.assertEquals(0,t.getLayout().getEllipsisCount(i));
 }
 private void hint(View v,String expected,boolean apply){
  TextView t=v.findViewWithTag("dial-hint-text");full(t);Assert.assertEquals(expected,t.getText().toString());
  TextView button=v.findViewWithTag("dial-hint-apply");
  if(!apply){Assert.assertNull(button);return;}
  full(button);if("Apply".contentEquals(button.getText())){TextView change=v.findViewWithTag("dial-hint-change");Assert.assertEquals(View.VISIBLE,change.getVisibility());full(change);Assert.assertEquals("Dose 18.0 → 17.8 g",change.getText().toString());}
  else Assert.assertEquals("Apply · Dose 18.0 → 17.8 g",button.getText().toString());
 }
 @Test public void hintsAtLargestFontAndOlderGhost()throws Exception{
  Configuration cfg=new Configuration(RuntimeEnvironment.getApplication().getResources().getConfiguration());cfg.fontScale=2f;
  RuntimeEnvironment.getApplication().getResources().updateConfiguration(cfg,RuntimeEnvironment.getApplication().getResources().getDisplayMetrics());
  ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class,new Intent(RuntimeEnvironment.getApplication(),MainActivity.class).putExtra("preview","ready").putExtra("freeze",true)).setup().visible();
  MainActivity a=c.get();a.getResources().updateConfiguration(cfg,a.getResources().getDisplayMetrics());
  JSONObject r=ShotInsightsScreensTest.recipe(),old=ShotInsightsScreensTest.shot(r,"2026-12-17T12:00:00Z",28,false),latest=ShotInsightsScreensTest.shot(r,"2026-12-18T12:00:00Z",28,false);
  old.getJSONObject("grind_workflow").put("settled_dose_g",18.4);latest.getJSONObject("grind_workflow").put("settled_dose_g",18.4);
  JSONArray shots=new JSONArray().put(old).put(latest);a.previewSeed(r,shots);
  String expected=DialIn.assess(latest,shots).text;
  Assert.assertTrue(DialInScreen.canOfferApply(a,latest));Assert.assertFalse(DialInScreen.canOfferApply(a,old));
  a.previewFrame("saved",1,latest);a.previewPage("saved",latest);hint(root(a),expected,true);
  a.previewPage("recipes",latest);hint(root(a),expected,true);
  a.previewPage("details",old);hint(root(a),DialIn.assess(old,shots).text,false);
  String journal=a.shots.toString();JSONObject before=new JSONObject(a.selectedRecipe.toString());
  GhostChoice.select(a,old.getString("start_utc"),r.getString("id"));
  JSONObject after=new JSONObject(a.selectedRecipe.toString());Assert.assertEquals(old.getString("start_utc"),after.getString("dial_target_shot"));
  after.remove("dial_target_shot");before.remove("dial_target_shot");Assert.assertEquals(before.toString(),after.toString());Assert.assertEquals(journal,a.shots.toString());
  Assert.assertSame(old,GhostShot.live(a.selectedRecipe,null,a.shots,true).shot);
  Assert.assertSame(old,GhostShot.forShot(latest,a.shots,true,a.selectedRecipe).shot);
  Assert.assertNull(GhostShot.forShot(old,a.shots,true,a.selectedRecipe));
  Assert.assertEquals("About Companion · 0.4.72-beta.6.4 · Build 153",AppNotes.title("0.4.72-beta.6.4-cleanup-lab",153));
  c.pause().stop().destroy();
 }
}
