package com.rotarypumpers.meraki;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class Build167UiTest {
 private static TextView find(View v,String text){
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return (TextView)v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView r=find(g.getChildAt(i),text);if(r!=null)return r;}}
  return null;
 }
 private static void history(View click,String... labels){
  assertNotNull(click);assertTrue(click.performClick());AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);
  ListView list=dialog.getListView();assertNotNull(list);assertEquals(labels.length,list.getAdapter().getCount());
  for(String label:labels){boolean found=false;for(int i=0;i<list.getAdapter().getCount();i++)found|=list.getAdapter().getItem(i).toString().startsWith(label);assertTrue(label,found);}
  dialog.dismiss();
 }
 @Test public void eachCareAndMachineButtonRoutesToOwnHistory()throws Exception{
  try(var c=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   MainActivity a=c.get();a.maintenance.markBackflush(2);a.maintenance.logWater(3.785,"distilled_minerals","Test minerals");a.maintenance.markGrinderClean();a.maintenance.markSteamWandSoak();a.maintenance.markDescale();
   JSONObject portable=a.maintenance.portable();JSONArray entries=portable.getJSONArray("events");int n=10;
   for(String kind:new String[]{"steam","hot_water","group_flush","no_water_flow","tank_removed"})entries.put(Build167FixesTest.event(kind,"auto",n++));
   a.maintenance.restorePortable(portable);
   LinearLayout root=new LinearLayout(a);new MaintenancePage(a,a.maintenance,a.usage,()->{},()->{}).showApproved(root,()->{});
   assertEquals("New water batch",((TextView)root.findViewWithTag("care-name-water")).getText().toString());
   for(String key:new String[]{"water","grinder","steam","descale"}){
    View name=root.findViewWithTag("care-name-"+key);View words=(View)name.getParent().getParent();
    history(words,key.equals("water")?"New water batch":key.equals("grinder")?"Clean the grinder":key.equals("steam")?"Steam wand soak":"Descale");
   }
   history(find(root.findViewWithTag("care-backflush"),"History"),"Backflush");
   View machine=root.findViewWithTag("care-history");
   history(find(machine,"Steam"),"Steam");history(find(machine,"Hot water"),"Hot water");history(find(machine,"Flushes"),"Group flush");history(find(machine,"Faults"),"Tank removed","No water flow");
  }
 }
 @Test public void checklistExplainsEmptyAndPopulatedStates()throws Exception{
  try(var c=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   MainActivity a=c.get();JSONObject recipe=RecipeOrganizationTest.recipe();LinearLayout root=new LinearLayout(a);
   new RecipeOrganizationUi(a).checklist(root,recipe);assertNotNull(find(root,"Your own prep steps for this recipe — tick them off while you dial in."));assertNotNull(find(root,"Add steps like WDT, level tamp or purge grinder."));assertNotNull(find(root,"+"));
   root.removeAllViews();recipe.put("checklist",new JSONArray().put(new JSONObject().put("text","WDT").put("done",false)));
   new RecipeOrganizationUi(a).checklist(root,recipe);assertNotNull(find(root,"Your own prep steps for this recipe — tick them off while you dial in."));assertNull(find(root,"Add steps like WDT, level tamp or purge grinder."));assertNotNull(find(root,"WDT"));
  }
 }
}
