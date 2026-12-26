package com.rotarypumpers.meraki;
import android.app.Application;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.time.*;
import java.util.*;

/** Real journals and recipe lists differ from the nine pictures. These screens must follow the data. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class EdgeCaseScreensTest {
 private MainActivity a;private float d;
 @Before public void open()throws Exception{
  Application app=RuntimeEnvironment.getApplication();Configuration c=new Configuration(app.getResources().getConfiguration());c.fontScale=1.5f;
  app.getResources().updateConfiguration(c,app.getResources().getDisplayMetrics());d=app.getResources().getDisplayMetrics().density;
  a=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("preview","ready").putExtra("freeze",true)).setup().visible().get();
 }
 private <T extends View> List<T> all(View v,Class<T> type){
  List<T> out=new ArrayList<>();if(type.isInstance(v))out.add(type.cast(v));
  if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)out.addAll(all(((ViewGroup)v).getChildAt(i),type));return out;
 }
 private List<String> texts(View v){List<String> out=new ArrayList<>();for(TextView t:all(v,TextView.class))out.add(t.getText().toString());return out;}
 private int count(View v,String text){return Collections.frequency(texts(v),text);}
 private Bitmap draw(View v,int heightDp){
  int w=Math.round(395*d),h=Math.round(heightDp*d);v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
  Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(CompanionPalette.BACKGROUND);v.draw(c);return b;
 }
 private void save(Bitmap b,String name)throws Exception{
  File dir=new File(System.getProperty("companion.screenshot.dir"),"145");Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
  try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();
 }
 private View page(JSONArray shots,JSONArray library,JSONObject selected,String viewing,int page)throws Exception{
  a.previewLibrary(shots,library,selected,viewing,page);ViewGroup root=(ViewGroup)((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);root.setPadding(0,0,0,0);draw(root,814).recycle();return root;
 }
 private JSONArray library(JSONObject... items){JSONArray out=new JSONArray();for(JSONObject r:items)out.put(r);return out;}

 @Test public void twelveShotsOverFourDays()throws Exception{
  JSONObject r=EdgeCases.recipe(0,EdgeCases.NAME);View root=page(EdgeCases.twelveShots(r),library(r),r,"",1);
  Assert.assertEquals("every shot has the same card",12,all(root,ShotStatusView.class).size());
  Assert.assertEquals(1,count(root,"Today"));Assert.assertEquals(1,count(root,"Yesterday"));
  Assert.assertEquals("full names",12,count(root,EdgeCases.NAME)+count(root,EdgeCases.NAME+"  ★"));
  Assert.assertEquals(1,all(root,DialingInView.class).size());
  save(draw(root,814),"09-dialing-in");
  List<ShotStatusView> rows=all(root,ShotStatusView.class);
  for(int i=1;i<rows.size();i++){float gap=(rows.get(i).getTop()-rows.get(i-1).getTop())/d;Assert.assertTrue("row "+i+" gap "+gap,Math.abs(gap-(i==1||i==5||i==8?99:69))<=2);}
  ScrollView scroll=all(root,ScrollView.class).get(0);scroll.scrollTo(0,Math.round(420*d));Assert.assertTrue(scroll.getScrollY()>0);
  Bitmap b=Bitmap.createBitmap(Math.round(395*d),Math.round(814*d),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(CompanionPalette.BACKGROUND);root.draw(c);save(b,"10-shots-scrolled");
  View fab=root.findViewWithTag("add-shot-fab");
  Assert.assertTrue("journal clips content before the floating button",scroll.getClipToPadding());
  int viewportBottom=scroll.getHeight()-scroll.getPaddingBottom();
  Assert.assertTrue("visible list ends above the floating button",viewportBottom<=fab.getTop()-Math.round(8*d));
  scroll.scrollTo(0,scroll.getChildAt(0).getHeight());
  Assert.assertFalse("last scroll position",scroll.canScrollVertically(1));
  List<View> cards=new ArrayList<>();for(View v:all(root,View.class))if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith("Open shot: "))cards.add(v);
  Assert.assertEquals(12,cards.size());View last=cards.get(cards.size()-1);
  int lastTop=last.getTop(),lastBottom=last.getBottom();View parent=(View)last.getParent();while(parent!=scroll){lastTop+=parent.getTop();lastBottom+=parent.getTop();parent=(View)parent.getParent();}
  lastTop-=scroll.getScrollY();lastBottom-=scroll.getScrollY();
  Assert.assertTrue("last shot entirely visible above floating button: top="+lastTop+" bottom="+lastBottom+" viewport="+viewportBottom+" scroll="+scroll.getScrollY()+" child="+scroll.getChildAt(0).getHeight(),lastTop>=0&&lastBottom<=viewportBottom+1);
  Bitmap bottom=Bitmap.createBitmap(Math.round(395*d),Math.round(814*d),Bitmap.Config.ARGB_8888);Canvas bc=new Canvas(bottom);bc.drawColor(CompanionPalette.BACKGROUND);root.draw(bc);save(bottom,"159-shots-bottom");
 }
 @Test public void noDialingInCardLeavesNoGap()throws Exception{
  JSONObject r=EdgeCases.recipe(0,EdgeCases.NAME).put("shot_time_window",false);View root=page(EdgeCases.twelveShots(r),library(r),r,"",1);
  Assert.assertEquals(0,all(root,DialingInView.class).size());
  View first=root.findViewWithTag("approved:6:8");DesignBoard b=(DesignBoard)first.getParent();Assert.assertTrue("heading follows filters without another gap",Math.abs(first.getTop()/d+40-146)<=2);
 }
 @Test public void emptyJournalAndEmptyRecipes()throws Exception{
  View root=page(new JSONArray(),new JSONArray(),null,"",1);Assert.assertEquals(0,all(root,ShotStatusView.class).size());Assert.assertEquals(1,count(root,"Your saved shots will appear here."));
  root=page(new JSONArray(),new JSONArray(),null,"",2);Assert.assertEquals(0,count(root,"Other recipes"));Assert.assertEquals(0,count(root,"Your next shot"));
 }
 @Test public void sevenRecipesWithAndWithoutPhotos()throws Exception{
  String key;try(InputStream in=a.getAssets().open("preview-coffee.jpg")){key=new RecipeMediaStore(a.getFilesDir()).put(in.readAllBytes());}
  JSONObject[] r=new JSONObject[7];for(int i=0;i<7;i++){r[i]=EdgeCases.recipe(i,i==4?"Guatemala Huehuetenango natural process lot 14":"Recipe "+i);if(i%2==0)r[i].put("record_background","photo").put("record_photo",key);}
  View root=page(new JSONArray(),library(r),r[0],"",2);
  Assert.assertEquals(1,count(root,"Your next shot"));Assert.assertEquals(1,count(root,"Apply to machine"));
  Assert.assertEquals("photos",4,all(root,CropBagView.class).size());Assert.assertEquals("menus: one for the library and one for each recipe",8,count(root,"⋯"));
  for(int i=1;i<7;i++){
   ViewGroup row=root.findViewWithTag("recipe-row-"+r[i].getString("id"));Assert.assertNotNull(row);
   View pie=row.findViewWithTag("recipe-pie"),thumb=row.findViewWithTag("recipe-thumbnail");Assert.assertNotNull(pie);Assert.assertNotNull(thumb);
   Assert.assertTrue("thumbnail next to pie",thumb.getLeft()>=pie.getRight());
   Assert.assertEquals(Math.round(34*d),thumb.getWidth());Assert.assertEquals(Math.round(44*d),thumb.getHeight());
   if(i%2==0)Assert.assertTrue(thumb instanceof CropBagView);
   else{Assert.assertTrue(thumb.getBackground() instanceof android.graphics.drawable.GradientDrawable);Assert.assertEquals(ApprovedPages.swatch(r[i]),((android.graphics.drawable.GradientDrawable)thumb.getBackground()).getColor().getDefaultColor());}
  }
  ScrollView scroll=all(root,ScrollView.class).get(0);scroll.scrollTo(0,Math.round(420*d));Assert.assertTrue(scroll.getScrollY()>0);
  Bitmap b=Bitmap.createBitmap(Math.round(395*d),Math.round(814*d),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(CompanionPalette.BACKGROUND);root.draw(c);save(b,"11-recipes-seven");
  root=page(new JSONArray(),library(r),r[0],r[3].getString("id"),2);
  Assert.assertEquals("only the selected recipe is the next shot",0,count(root,"Your next shot"));Assert.assertEquals(1,count(root,"Recipe preview"));Assert.assertEquals(1,count(root,"Use recipe"));
 }
 @Test public void longGrindStaysOnTheGraph()throws Exception{
  DialGraphView g=new DialGraphView(a);double[][] cases={{6,10},{10,10},{16.5,20},{22,25}};
  for(double[] q:cases){g.live(DialGraphView.Mode.GRIND,EdgeCases.grind(q[0],18),Double.NaN,EdgeCases.recipe(0,EdgeCases.NAME),null);Bitmap b=draw(g,127);Assert.assertEquals(q[0]+" s",q[1],g.shownTime(),0);if(q[0]==16.5)save(b,"12-grind-16-seconds");else b.recycle();}
 }
 @Test public void detailsFollowTheRecipeWindow()throws Exception{
  JSONObject r=EdgeCases.recipe(0,EdgeCases.NAME).put("time_s",36).put("time_max_s",48);View root=details(r,5.2);
  ShotRingView ring=all(root,ShotRingView.class).get(0);Assert.assertEquals(.75,ring.bandStart(),.001);Assert.assertEquals(1,ring.bandEnd(),.001);
  Assert.assertEquals("water and cup flow use one scale",6,all(root,DialGraphView.class).get(0).shownFlow(),0);
  r.put("shot_time_window",false);ring=all(details(r,1.7),ShotRingView.class).get(0);Assert.assertEquals(0,ring.bandEnd(),0);
 }
 private View details(JSONObject recipe,double water)throws Exception{
  JSONObject s=EdgeCases.shot(recipe,LocalDateTime.now(),41.5,36.4,water);
  View v=new ApprovedPages(a,new ApprovedPages.Actions(){public void run(String n,JSONObject i){}public View cover(JSONObject i){return new View(a);}public View thumbnail(JSONObject i){return null;}public String bag(JSONObject i){return "";}}).details(s,null);
  draw(v,760).recycle();return v;
 }
 private static final String RETRY="Machine connection unavailable. Wake its screen if asleep and keep your phone on the same home Wi-Fi. Retry 1/11 in 6 seconds. Tap Cancel to stop retrying.";
 private RecordDashboard board(LinearLayout root){
  root.setOrientation(LinearLayout.VERTICAL);
  return new RecordDashboard(a,root,new RecordDashboard.Actions(){public void action(String n,int i,JSONObject s){}public View cover(JSONObject r){return new View(a);}});
 }
 @Test public void connectionMessageIsReadable()throws Exception{
  String[] messages={RETRY,
   "Secure connection verification failed. Check the paired machine fingerprint in Tools. No unencrypted connection was attempted.",
   "Recording link stalled while waiting for this phone. The interrupted recording was retained. Retry 11/11 in 30 seconds. Tap Cancel to stop retrying.",
   "Connecting · waiting for data"};
  for(boolean paired:new boolean[]{true,false})for(int i=0;i<messages.length;i++){
   LinearLayout root=new LinearLayout(a);RecordDashboard.Data data=new RecordDashboard.Data();data.message=messages[i];data.paired=paired;data.connecting=true;data.recipe=EdgeCases.recipe(0,EdgeCases.NAME);
   board(root).render(data);Bitmap b=draw(root,750);
   StringBuilder shown=new StringBuilder();for(TextView t:all(root,TextView.class))if(t.getTop()>=Math.round(400*d)&&t.getBottom()<=Math.round(560*d)){
    if(t.getMaxLines()>1){android.text.Layout l=t.getLayout();Assert.assertNotNull(l);Assert.assertTrue(messages[i]+" "+l.getHeight()+"/"+t.getHeight(),l.getHeight()<=t.getHeight()+2);Assert.assertTrue("small text",t.getTextSize()>=DesignBoard.pixels(a,12)-1);}
    shown.append(t.getText()).append(' ');}
   Assert.assertTrue(shown.toString(),shown.toString().replace("Not connected ","").contains(messages[i]));
   if(i==0&&paired)save(b,"13-no-connection");else b.recycle();
  }
 }
 @Test public void newLayoutDoesNotEmptyTheRing()throws Exception{
  LinearLayout root=new LinearLayout(a);RecordDashboard board=board(root);JSONObject recipe=EdgeCases.recipe(0,EdgeCases.NAME);
  RecordDashboard.Data data=new RecordDashboard.Data();data.mode="grind";data.connected=data.locked=true;data.motion=false;data.weight=17.2;data.target=18;data.time=14.2;data.recipe=recipe;data.live=EdgeCases.grind(14.2,17.2);
  board.render(data);draw(root,814).recycle();
  RecordDashboard.Data held=new RecordDashboard.Data();held.mode="held";held.connected=held.settled=held.motion=true;held.weight=17.5;held.target=18;held.time=14.5;held.recipe=recipe;held.live=data.live;
  board.render(held);Bitmap b=draw(root,750);
  Assert.assertTrue("ring refilled from "+all(root,ShotRingView.class).get(0).shownOuter(),all(root,ShotRingView.class).get(0).shownOuter()>.9);
  Assert.assertEquals(15,all(root,DialGraphView.class).get(0).shownTime(),0);Assert.assertEquals(1,count(root,"settled dose"));save(b,"14-ground");
 }
 @Test public void warningOpensMachineStatus()throws Exception{
  List<String> actions=new ArrayList<>();LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);
  RecordDashboard board=new RecordDashboard(a,root,new RecordDashboard.Actions(){public void action(String n,int i,JSONObject s){actions.add(n);}public View cover(JSONObject r){return new View(a);}});
  RecordDashboard.Data data=new RecordDashboard.Data();data.mode="ready";data.connected=true;data.warning="Check recipe result";data.recipe=EdgeCases.recipe(0,EdgeCases.NAME);board.render(data);
  for(View v:all(root,View.class))if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith("Check recipe result"))v.performClick();
  Assert.assertEquals(Collections.singletonList("warning"),actions);
 }
}
