package com.rotarypumpers.meraki;
import android.app.Application;import android.content.Intent;import android.content.res.Configuration;import android.graphics.*;import android.view.*;import android.widget.*;
import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
import java.io.*;import java.time.*;import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class Build158PicturesTest {
 private float d;private final boolean after=BuildConfig.VERSION_CODE>=158;
 private ViewGroup root(MainActivity a){return (ViewGroup)((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);}
 private void layout(ViewGroup r){r.setPadding(0,0,0,0);r.measure(View.MeasureSpec.makeMeasureSpec(Math.round(395*d),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.round(814*d),View.MeasureSpec.EXACTLY));r.layout(0,0,Math.round(395*d),Math.round(814*d));}
 private void save(ViewGroup r,String name)throws Exception{
  layout(r);File dir=new File(System.getProperty("companion.screenshot.dir"),"158-comparison");Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
  Bitmap bitmap=Bitmap.createBitmap(Math.round(395*d),Math.round(880*d),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(bitmap);c.drawColor(CompanionPalette.BACKGROUND);Paint p=new Paint(3);p.setColor(CompanionPalette.TEXT);p.setTextSize(16*d);c.drawText("11:40",22*d,27*d,p);p.setTextAlign(Paint.Align.RIGHT);c.drawText("60%",373*d,27*d,p);c.drawRoundRect(143*d,867*d,252*d,871*d,2*d,2*d,p);c.save();c.translate(0,40*d);r.draw(c);c.restore();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
 }
 private Rect bounds(ViewGroup root,View v){int x=0,y=0;while(v!=root){x+=v.getLeft();y+=v.getTop();ViewGroup parent=(ViewGroup)v.getParent();x-=parent.getScrollX();y-=parent.getScrollY();if(v.getTag()!=null&&v.getTag().equals("dummy"))break; if(parent==root)return new Rect(x,y,x+v.getWidth(),y+v.getHeight());v=parent;}return new Rect(x,y,x+v.getWidth(),y+v.getHeight());}
 private int absoluteY(ViewGroup root,View v){int y=0;while(v!=root){y+=v.getTop();View parent=(View)v.getParent();y-=parent.getScrollY();v=parent;}return y;}
 private int absoluteX(ViewGroup root,View v){int x=0;while(v!=root){x+=v.getLeft();View parent=(View)v.getParent();x-=parent.getScrollX();v=parent;}return x;}
 private void near(float expected,float got,String label){Assert.assertTrue(label+" expected "+expected+", got "+got,Math.abs(expected-got)<=6);}
 private void careFixture(MainActivity a)throws Exception{
  JSONObject portable=a.maintenance.portable();JSONArray events=portable.getJSONArray("events");Instant now=Instant.now();
  for(int i=0;i<events.length();i++){JSONObject item=events.getJSONObject(i);if(item.optString("kind").equals("water")){a.maintenance.changeManualDate(item.getString("id"),now.minusSeconds(30*86400L+60));item.put("utc",now.minusSeconds(30*86400L+60).toString());}}
  events.put(event("grinder_clean","fixture-grinder",now.minusSeconds(5*86400L+60)));events.put(event("steam_wand_soak","fixture-wand",now.minusSeconds(4*86400L+60)));
  for(int i=0;i<9;i++)events.put(event("steam_use","fixture-steam-"+i,now.minusSeconds(120+i*3600L)));
  a.maintenance.restorePortable(portable);a.showMaintenance();
 }
 private JSONObject event(String kind,String id,Instant t)throws Exception{return new JSONObject().put("kind",kind).put("id",id).put("utc",t.toString()).put("source","manual");}
 private void checkCare(ViewGroup r){
  ScrollView scroll=(ScrollView)r.getChildAt(0);View content=r.findViewWithTag("care-content");Assert.assertNotNull(content);Assert.assertTrue("Care content "+content.getHeight()/d+" viewport "+scroll.getHeight()/d,content.getHeight()<=scroll.getHeight()+1);Assert.assertFalse("Care cannot scroll",scroll.canScrollVertically(1));
  int y=0;for(String key:new String[]{"water","steam","grinder","descale"}){View row=r.findViewWithTag("care-row-"+key),pie=r.findViewWithTag("care-pie-"+key);Assert.assertNotNull(row);Assert.assertNotNull(pie);near(30,pie.getWidth()/d,"pie width");near(30,pie.getHeight()/d,"pie height");int top=absoluteY(r,row);Assert.assertTrue(top>=y);y=top+row.getHeight();TextView title=r.findViewWithTag("care-name-"+key),status=r.findViewWithTag("care-status-"+key);for(TextView t:new TextView[]{title,status}){Assert.assertEquals(1f,t.getTextScaleX(),0);Assert.assertNotNull(t.getLayout());Assert.assertTrue(t.getText().toString(),t.getLayout().getHeight()<=t.getHeight()+2);for(int i=0;i<t.getLayout().getLineCount();i++)Assert.assertEquals(0,t.getLayout().getEllipsisCount(i));}}
  Assert.assertEquals("Due today",((TextView)r.findViewWithTag("care-status-water")).getText().toString());Assert.assertEquals("Due in 3 days · 9 of 15 uses",((TextView)r.findViewWithTag("care-status-steam")).getText().toString());
  View card=r.findViewWithTag("care-jobs");near(14,absoluteX(r,card)/d,"Care jobs margin");near(367,card.getWidth()/d,"Care jobs width");
 }
 @Test public void careShotsRecipesAndOpenedRecipe()throws Exception{
  Application app=RuntimeEnvironment.getApplication();Configuration c=new Configuration(app.getResources().getConfiguration());c.fontScale=1.5f;app.getResources().updateConfiguration(c,app.getResources().getDisplayMetrics());d=app.getResources().getDisplayMetrics().density;
  ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("preview","care").putExtra("freeze",true)).setup().visible();MainActivity a=ctl.get();
  try{
   careFixture(a);ViewGroup r=root(a);layout(r);save(r,"care");if(after)checkCare(r);
   JSONObject selected=EdgeCases.recipe(0,"House espresso").put("group","Everyday").put("tags",new JSONArray().put("Dark roast").put("Daily")).put("dose_g",20).put("yield_g",40);
   JSONArray checklist=new JSONArray().put(new JSONObject().put("text","Weigh the dose").put("done",true)).put(new JSONObject().put("text","Check the grind").put("done",false));selected.put("checklist",checklist);
   JSONObject bag=new JSONObject().put("id",UUID.randomUUID().toString()).put("name","House espresso").put("opened_date",LocalDate.now().minusDays(1).toString()).put("start_weight_g",340);new BagStore(a.getFilesDir()).put(bag);selected.put("bag_id",bag.getString("id"));
   JSONArray list=new JSONArray().put(selected).put(EdgeCases.recipe(1,"Morning blend").put("group","Everyday").put("tags",new JSONArray().put("Milk"))).put(EdgeCases.recipe(2,"Decaf").put("group","Evening")).put(EdgeCases.recipe(3,"Old blend").put("group","Finished bags"));
   JSONArray shots=new JSONArray();Instant now=Instant.now();for(int i=0;i<14;i++){Instant when=now.minusSeconds((13-i<8?3600L*(13-i+1):86400L*(13-i+1)));JSONObject shot=ShotInsightsScreensTest.shot(selected,when.toString(),i<5?35:28,i==9);shot.put("settled_yield_g",40);shot.remove("grind_workflow");shot.put("entered_dose_g",20);shots.put(shot);}
   a.previewLibrary(shots,list,selected,"",1);r=root(a);layout(r);save(r,"shots");if(after){View fab=r.findViewWithTag("add-shot-fab"),nav=r.findViewWithTag("approved:tabs");Assert.assertNotNull(fab);near(56,fab.getWidth()/d,"FAB width");near(56,fab.getHeight()/d,"FAB height");near(16,395-(absoluteX(r,fab)+fab.getWidth())/d,"FAB right");near(16,(absoluteY(r,nav)-absoluteY(r,fab)-fab.getHeight())/d,"FAB above nav");}
   a.previewLibrary(shots,list,selected,"",2);r=root(a);save(r,"recipes");
   ScrollView recipeScroll=(ScrollView)r.getChildAt(0);recipeScroll.scrollTo(0,Math.round(350*d));save(r,"recipes-groups");
   if(after){View pie=r.findViewWithTag("recipe-pie");Assert.assertNotNull(pie);near(22,pie.getWidth()/d,"Recipe pie width");near(22,pie.getHeight()/d,"Recipe pie height");}
   a.previewLibrary(shots,list,selected,selected.getString("id"),2);r=root(a);layout(r);((ScrollView)r.getChildAt(0)).scrollTo(0,Math.round(170*d));save(r,"opened-recipe");
   if(after){Assert.assertNotNull(r.findViewWithTag("recipe-checklist"));Assert.assertNotNull(r.findViewWithTag("recipe-bag-weight"));}
  }finally{ctl.pause().stop().destroy();}
 }
}
