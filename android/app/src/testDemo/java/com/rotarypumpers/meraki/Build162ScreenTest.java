package com.rotarypumpers.meraki;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import android.app.*;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowAlertDialog;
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
public class Build162ScreenTest {
 private ActivityController<MainActivity> open(){return Robolectric.buildActivity(MainActivity.class,new Intent(RuntimeEnvironment.getApplication(),MainActivity.class).putExtra("preview","ready").putExtra("freeze",true)).setup().visible();}
 private <T extends View> T find(View root,Class<T> type,String text){
  if(type.isInstance(root)&&(text==null||root instanceof TextView&&text.contentEquals(((TextView)root).getText())))return type.cast(root);
  if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){T result=find(g.getChildAt(i),type,text);if(result!=null)return result;}}
  return null;
 }
 private void hint(MainActivity a,boolean on){View v=a.findViewById(android.R.id.content).findViewWithTag("dial-hint-card");Assert.assertEquals(on,v!=null);}
 @Test public void switchHidesSavedRecordAndOtherHintsAndPersists()throws Exception{
  try(ActivityController<MainActivity> ctl=open()){
   MainActivity a=ctl.get();Assert.assertTrue(DialHintSettings.enabled(a));
   JSONObject r=ShotInsightsScreensTest.recipe(),shot=ShotInsightsScreensTest.shot(r,"2026-12-22T12:00:00Z",28,false);
   a.previewSeed(r,new JSONArray().put(shot));a.previewFrame("saved",1,shot);a.previewPage("saved",shot);hint(a,true);
   a.toolsMenu();Dialog sheet=ShadowDialog.getLatestDialog();
   Switch toggle=find(sheet.getWindow().getDecorView(),Switch.class,"Show dial-in hints");Assert.assertNotNull(toggle);Assert.assertTrue(toggle.isChecked());
   Assert.assertNotNull(find(sheet.getWindow().getDecorView(),TextView.class,"Suggestions after each shot for grind, dose and time."));
   toggle.setChecked(false);sheet.dismiss();hint(a,false);Assert.assertEquals("",a.dashboardSavedHint);
   Assert.assertFalse(ShotDetailPage.data(shot,a.shots,true,r).has("dialHint"));
   a.previewPage("recipes",shot);hint(a,false);a.previewPage("details",shot);hint(a,false);
   JSONObject backup=a.fullBackup();JournalBackup.validate(backup);Assert.assertFalse(backup.getJSONObject("settings").getBoolean(DialHintSettings.KEY));
   DialHintSettings.set(a,true);a.restoreOptions(backup);Assert.assertFalse(DialHintSettings.enabled(a));
  }
  try(ActivityController<MainActivity> ctl=open()){
   MainActivity a=ctl.get();Assert.assertFalse(DialHintSettings.enabled(a));
   JSONObject r=ShotInsightsScreensTest.recipe(),shot=ShotInsightsScreensTest.shot(r,"2026-12-22T12:01:00Z",28,false);
   a.previewSeed(r,new JSONArray().put(shot));DialHintSettings.set(a,true);a.previewFrame("saved",1,shot);a.previewPage("saved",shot);hint(a,true);
   a.previewPage("recipes",shot);hint(a,true);a.previewPage("details",shot);hint(a,true);
  }
 }
 @Test public void recordGrindEntryPersistsAndKeepsRawTelemetry()throws Exception{
  try(ActivityController<MainActivity> ctl=open()){
   MainActivity a=ctl.get();
   JSONObject r=ShotInsightsScreensTest.recipe(),shot=ShotInsightsScreensTest.shot(r,"2026-12-22T12:02:00Z",28,false);
   a.previewSeed(r,new JSONArray().put(shot));a.previewFrame("ready",1,shot);a.previewPage("ready",shot);
   JSONObject before=new JSONObject(a.selectedRecipe.toString());
   int[] idleRegisters=a.recordSample.registers.clone();idleRegisters[52]=0;a.recordSample=new com.rotarypumpers.meraki.core.Sample(a.recordSample.uptime,idleRegisters,a.recordSample.preferences,a.recordSample.utc);a.recordSampleAt=android.os.SystemClock.elapsedRealtime();
   RecordGrindEntry.show(a);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();Assert.assertNotNull(dialog);
   EditText input=find(dialog.getWindow().getDecorView(),EditText.class,null);Assert.assertNotNull(input);input.setText("13.25");dialog.getButton(-1).performClick();
   Assert.assertEquals(13.25,a.selectedRecipe.getDouble("grind"),0);
   Assert.assertEquals(13.25,a.recipes.load().getJSONObject(0).getDouble("grind"),0);
   Assert.assertEquals(13,a.recordSample.registers[37]);
   JSONObject summary=new JSONObject().put("grind_setting",13).put("samples",new JSONArray().put(new JSONObject().put("grind_setting",13)));
   JSONObject snapshot=RecordGrindEntry.attach(a,summary,before);
   Assert.assertEquals(13.25,summary.getDouble("grind_setting"),0);
   Assert.assertEquals(13.25,snapshot.getDouble("grind"),0);
   Assert.assertEquals(13,summary.getJSONArray("samples").getJSONObject(0).getInt("grind_setting"));
  }
 }
}
