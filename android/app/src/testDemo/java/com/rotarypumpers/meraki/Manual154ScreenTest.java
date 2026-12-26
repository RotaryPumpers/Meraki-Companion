package com.rotarypumpers.meraki;
import android.content.Intent;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import com.rotarypumpers.meraki.core.*;
import java.time.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class Manual154ScreenTest {
 private View root(MainActivity a){return a.findViewById(android.R.id.content);}
 private boolean text(View v,String s){if(v instanceof TextView&&((TextView)v).getText().toString().contains(s))return true;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(text(g.getChildAt(i),s))return true;}return false;}
 private int count(View v,Class<?> type){int n=type.isInstance(v)?1:0;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)n+=count(g.getChildAt(i),type);}return n;}
 @Test public void localEditorAndRecordedDoseDoNotChangeSamples()throws Exception{
  ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class,new Intent(RuntimeEnvironment.getApplication(),MainActivity.class).putExtra("preview","ready").putExtra("freeze",true)).setup().visible();
  MainActivity a=c.get();JSONObject r=ShotInsightsScreensTest.recipe(),recorded=ShotInsightsScreensTest.shot(r,"2025-12-20T12:00:00Z",28,false);recorded.remove("grind_workflow");
  a.previewSeed(r,new JSONArray().put(recorded));
  a.show(true);Assert.assertNotNull(root(a).findViewWithTag("add-shot-fab"));
  JSONObject m=ManualShot.create(Instant.parse("2025-12-21T12:00:00Z"),r,18,36,28,12,90,18,36,"Sour","manual");
  ManualShotsScreen.save(a,null,m);a.showShotDetails(m);Assert.assertTrue(text(root(a),"Entered by hand"));Assert.assertTrue(text(root(a),"Edit shot"));Assert.assertFalse(text(root(a),"Use as ghost"));Assert.assertEquals(0,count(root(a),DialGraphView.class));Assert.assertTrue(DialInScreen.isCurrentHint(a,m));Assert.assertFalse(DialInScreen.isCurrentHint(a,recorded));
  a.show(true);Assert.assertTrue(text(root(a),"Entered by hand"));Assert.assertEquals(2,count(root(a),ShotStatusView.class));
  try{GhostChoice.select(a,m.getString("start_utc"),r.getString("id"));Assert.fail();}catch(java.io.IOException expected){}
  ManualShotsScreen.enteredDose(a,recorded.getString("start_utc"),17.6);JSONObject updated=a.currentShot(recorded.getString("start_utc"),recorded);Assert.assertEquals(17.6,ShotDose.entered(updated),.001);updated=new JSONObject(updated.toString());updated.remove("entered_dose_g");Assert.assertEquals(recorded.toString(),updated.toString());
  a.showShotDetails(a.currentShot(recorded.getString("start_utc"),recorded));Assert.assertTrue(text(root(a),"17.6 g (entered)"));Assert.assertTrue(text(root(a),"Edit entered dose"));
  ManualShotsScreen.enteredDose(a,recorded.getString("start_utc"),null);Assert.assertFalse(a.currentShot(recorded.getString("start_utc"),recorded).has("entered_dose_g"));
  a.deleteShot(m.getString("start_utc"));Assert.assertEquals(1,a.shots.length());Assert.assertEquals(0,a.usage.estimatedWaterMl(),0);
  c.pause().stop().destroy();
 }
}
