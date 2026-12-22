package com.rotarypumpers.meraki;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowDialog;
import java.io.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Ghost152Test {
 private static final String EXPECTED="The ghost is a faint curve of one of your good shots, drawn behind the shot you're pulling so you can see if you're running faster or slower.\n"
   +"To set it: pull a shot you like with a recipe, mark it Balanced, then tap Save to recipe. That shot becomes the recipe's reference shot.\n"
   +"If there's no reference shot yet, Companion uses a favourite or an earlier on-target shot for that recipe.";
 private static final String EMPTY="No ghost yet · save a reference shot for this recipe";
 private <T extends TextView> T find(View v,String label,Class<T> type){
  if(type.isInstance(v)&&label.contentEquals(type.cast(v).getText()))return type.cast(v);
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){T t=find(g.getChildAt(i),label,type);if(t!=null)return t;}}
  return null;
 }
 private void idle(){Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();}
 private void assertExplanation(AlertDialog popup){
  assertNotNull(popup); assertTrue(popup.isShowing());
  assertNotNull(find(popup.getWindow().getDecorView(),"Ghost shot",TextView.class));
  assertEquals(EXPECTED,((TextView)popup.findViewById(android.R.id.message)).getText().toString());
  assertEquals("Got it",popup.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
 }
 private void save(View root,String name,int height)throws Exception{
  String output=System.getProperty("companion.screenshot.dir");if(output==null)return;
  File dir=new File(output,"ghost152");assertTrue(dir.isDirectory()||dir.mkdirs());
  root.measure(View.MeasureSpec.makeMeasureSpec(790,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));root.layout(0,0,790,height);
  Bitmap bitmap=Bitmap.createBitmap(790,height,Bitmap.Config.ARGB_8888);root.draw(new Canvas(bitmap));
  try(OutputStream out=new FileOutputStream(new File(dir,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
 }
 @Test public void settingsSwitchShowsExplanationOnlyOnFirstEnableAndHelpAlwaysAvailable()throws Exception {
  try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   MainActivity a=c.get();SharedPreferences prefs=a.getSharedPreferences("shot_insights",0);
   GhostSettings.set(a,false);a.toolsMenu();idle();Dialog sheet=ShadowDialog.getLatestDialog();
   Switch toggle=find(sheet.getWindow().getDecorView(),"Ghost shot",Switch.class);assertNotNull(toggle);assertFalse(toggle.isChecked());
   assertFalse(prefs.contains("ghost_explanation_shown"));
   toggle.setChecked(true);idle();AlertDialog first=ShadowAlertDialog.getLatestAlertDialog();assertExplanation(first);
   save(first.getWindow().getDecorView(),"01-first-enable-popup",1000);
   first.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle();assertTrue(prefs.getBoolean("ghost_explanation_shown",false));
   toggle.setChecked(false);toggle.setChecked(true);idle();assertFalse(first.isShowing());assertSame(first,ShadowAlertDialog.getLatestAlertDialog());
   sheet.dismiss();a.recordHelp();idle();AlertDialog help=ShadowAlertDialog.getLatestAlertDialog();ListView list=help.getListView();
   assertEquals("Ghost shot",list.getAdapter().getItem(7).toString());
   list.performItemClick(list.getAdapter().getView(7,null,list),7,7);idle();AlertDialog explained=ShadowAlertDialog.getLatestAlertDialog();assertExplanation(explained);explained.dismiss();
  }
 }
 @Test public void missingGhostLabelOnlyWhenEnabledAndNoReference()throws Exception {
  JSONObject r=ShotInsightsScreensTest.recipe(),current=ShotInsightsScreensTest.shot(r,"2026-12-18T12:00:00Z",28,false),ref=ShotInsightsScreensTest.shot(r,"2026-12-17T12:00:00Z",28,true);
  assertEquals(EMPTY,ShotDetailPage.data(current,new JSONArray().put(current),true).getString("ghostLabel"));
  assertEquals("",ShotDetailPage.data(current,new JSONArray().put(current),false).getString("ghostLabel"));
  JSONObject data=ShotDetailPage.data(current,new JSONArray().put(ref).put(current),true);
  assertTrue(data.getString("ghostLabel").startsWith("Ghost:"));assertTrue(data.getJSONArray("ghostWeights").length()>0);
 }
 @Test public void emptyLiveGhostGraphHasOneLineThenDisappearsWhenDisabled()throws Exception {
  try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class,new Intent(RuntimeEnvironment.getApplication(),MainActivity.class).putExtra("preview","ready").putExtra("freeze",true)).setup().visible()){
   MainActivity a=c.get();JSONObject r=ShotInsightsScreensTest.recipe(),shot=ShotInsightsScreensTest.shot(r,"2026-12-18T12:00:00Z",28,false);
   a.previewSeed(r,new JSONArray());a.previewReference=null;GhostSettings.set(a,true);
   a.previewFrame("brew",.65,shot);a.previewPage("brew",shot);
   View root=((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
   assertNotNull(find(root,EMPTY,TextView.class));save(root,"02-live-no-ghost",1628);
   GhostSettings.set(a,false);a.dashboardRefKey="";a.recordReferenceKey="";a.previewPage("brew",shot);
   root=((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);assertNull(find(root,EMPTY,TextView.class));save(root,"03-live-ghost-off",1628);
  }
 }
}
