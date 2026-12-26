package com.rotarypumpers.meraki;

import android.app.AlertDialog;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import java.util.concurrent.TimeUnit;
import java.time.Instant;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class Build168UiTest {
 private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 private static AlertDialog latest(){return ShadowAlertDialog.getLatestAlertDialog();}
 private static void choose(int button){latest().getButton(button).performClick();idle();}
 private static void item(int i){ListView list=latest().getListView();list.performItemClick(list.getAdapter().getView(i,null,list),i,list.getAdapter().getItemId(i));idle();}
 private static <T extends View> T type(View v,Class<T> wanted){
  if(wanted.isInstance(v))return wanted.cast(v);
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){T r=type(g.getChildAt(i),wanted);if(r!=null)return r;}}return null;
 }
 private static TextView find(View v,String text){
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return (TextView)v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView r=find(g.getChildAt(i),text);if(r!=null)return r;}}return null;
 }
 @Test public void everyManualButtonConfirmsCancelsAndOffersUndo()throws Exception{
  try(var c=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   MainActivity a=c.get();LinearLayout root=new LinearLayout(a);new MaintenancePage(a,a.maintenance,a.usage,()->{},()->{}).showApproved(root,()->{});
   View[] actions={root.findViewWithTag("care-action-grinder"),root.findViewWithTag("care-action-steam"),root.findViewWithTag("care-action-water"),find(root,"Log backflush"),root.findViewWithTag("care-action-descale")};
   String[] names={"grinder cleaning","steam wand soak","new water batch","backflush","descale"};
   for(int i=0;i<actions.length;i++){
    assertNotNull(actions[i]);actions[i].performClick();assertNotNull(find(latest().getWindow().getDecorView(),"Log "+names[i]+" now?"));
    assertEquals(0,a.maintenance.events().length());choose(-2);assertEquals(0,a.maintenance.events().length());
    actions[i].performClick();assertEquals("Mark Done",latest().getButton(-1).getText().toString());if(i==3){assertEquals(2,latest().getListView().getAdapter().getCount());item(1);}choose(-1);
    assertEquals(1,a.maintenance.events().length());if(i==3)assertEquals(1,a.maintenance.events().getJSONObject(0).getInt("cycles"));View undo=a.findViewById(android.R.id.content).findViewWithTag("care-undo-action");assertNotNull(undo);undo.performClick();idle();assertEquals(0,a.maintenance.events().length());
   }
   actions[0].performClick();choose(-1);Shadows.shadowOf(Looper.getMainLooper()).idleFor(5,TimeUnit.SECONDS);
   assertNull(a.findViewById(android.R.id.content).findViewWithTag("care-undo-action"));assertEquals(1,a.maintenance.events().length());
  }
 }
 @Test public void visibleHistoryMenuMovesAndDeletesOnlyManualEntries()throws Exception{
  try(var c=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   MainActivity a=c.get();String id=a.maintenance.addGrinderClean();a.maintenance.logSession("steam",3,0,Instant.now().minusSeconds(10));
   MaintenancePage page=new MaintenancePage(a,a.maintenance,a.usage,()->{},()->{});MaintenanceActions actions=new MaintenanceActions(page,a,a.maintenance,()->{});
   actions.history(null);ListView list=latest().getListView();boolean found=false;
   assertNotNull(find(latest().getWindow().getDecorView(),"Tap ⋯ to fix an entry you logged by mistake."));
   for(int i=0;i<list.getAdapter().getCount();i++){
    View row=list.getAdapter().getView(i,null,list);boolean manual=list.getAdapter().getItem(i).toString().startsWith("Clean the grinder");
    View edit=row.findViewWithTag("care-edit-"+id);if(manual){assertNotNull(edit);found=true;edit.performClick();break;}else assertNull(find(row,"⋯"));
   }
   assertTrue(found);assertNotNull(find(latest().getListView().getAdapter().getView(1,null,latest().getListView()),"Change date/time"));
   item(0);item(1);assertEquals("steam_wand_soak",a.maintenance.events().getJSONObject(0).getString("kind"));
   latest().dismiss();actions.history("steam_wand_soak");list=latest().getListView();list.getAdapter().getView(0,null,list).findViewWithTag("care-edit-"+id).performClick();item(1);
   java.util.Calendar day=java.util.Calendar.getInstance();day.add(java.util.Calendar.DAY_OF_YEAR,-2);
   DatePicker date=type(latest().getWindow().getDecorView(),DatePicker.class);assertNotNull(date);date.updateDate(day.get(java.util.Calendar.YEAR),day.get(java.util.Calendar.MONTH),day.get(java.util.Calendar.DAY_OF_MONTH));choose(-1);
   TimePicker time=type(latest().getWindow().getDecorView(),TimePicker.class);assertNotNull(time);time.setHour(9);time.setMinute(17);choose(-1);
   day.set(java.util.Calendar.HOUR_OF_DAY,9);day.set(java.util.Calendar.MINUTE,17);day.set(java.util.Calendar.SECOND,0);day.set(java.util.Calendar.MILLISECOND,0);
   assertEquals(day.toInstant(),Instant.parse(a.maintenance.events().getJSONObject(0).getString("utc")));
   latest().dismiss();actions.history("steam");list=latest().getListView();assertNull(find(list.getAdapter().getView(0,null,list),"⋯"));latest().dismiss();
   actions.history("steam_wand_soak");list=latest().getListView();list.getAdapter().getView(0,null,list).findViewWithTag("care-edit-"+id).performClick();item(2);choose(-2);assertEquals(2,a.maintenance.events().length());
   actions.history("steam_wand_soak");list=latest().getListView();list.getAdapter().getView(0,null,list).findViewWithTag("care-edit-"+id).performClick();item(2);choose(-1);
   assertEquals(1,a.maintenance.events().length());assertEquals("steam",a.maintenance.events().getJSONObject(0).getString("kind"));
  }
 }
}
