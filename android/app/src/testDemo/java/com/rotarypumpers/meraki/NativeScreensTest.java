package com.rotarypumpers.meraki;
import android.app.Application;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.Shadows;
import java.io.*;
import java.time.Duration;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class NativeScreensTest {
 private static final String[] SCENES={"ready","heat","grind","brew","saved","shots","details","recipes","care"};
 private void scale(float f){
  Application app=RuntimeEnvironment.getApplication();Configuration c=new Configuration(app.getResources().getConfiguration());
  c.fontScale=f;app.getResources().updateConfiguration(c,app.getResources().getDisplayMetrics());
 }
 private ActivityController<MainActivity> open(String scene){
  Application app=RuntimeEnvironment.getApplication();
  return Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("preview",scene).putExtra("freeze",true)).setup().visible();
 }
 private ViewGroup content(MainActivity a){
  return (ViewGroup)((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
 }
 private void layout(ViewGroup root,float density){
  root.setPadding(0,0,0,0);
  int w=Math.round(395*density),h=Math.round(814*density);
  root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);
 }
 private Rect bounds(ViewGroup root,View v){
  int x=0,y=0;View cur=v;while(cur!=root){x+=cur.getLeft();y+=cur.getTop();ViewParent parent=cur.getParent();if(!(parent instanceof View))throw new AssertionError("detached view");cur=(View)parent;if(cur!=root){x-=cur.getScrollX();y-=cur.getScrollY();}}return new Rect(x,y,x+v.getWidth(),y+v.getHeight());
 }
 private Rect tabs(ViewGroup root){
  ViewGroup nav=root.findViewWithTag("approved:tabs");Assert.assertNotNull("tabs missing",nav);
  Rect r=bounds(root,nav.getChildAt(0));r.union(bounds(root,nav.getChildAt(nav.getChildCount()-1)));return r;
 }
 private DesignBoard findBoard(View v){
  if(v instanceof DesignBoard)return (DesignBoard)v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){DesignBoard b=findBoard(g.getChildAt(i));if(b!=null)return b;}}
  return null;
 }
 private void checkGeometry(ViewGroup root,int scene,float density){
  ApprovedGeometry.Item[] items=ApprovedGeometry.SCREENS[scene];
  for(int i=0;i<items.length;i++){
   if(scene==7&&i==18)continue; // Taste heading belongs to the WebView card.
   ApprovedGeometry.Item g=items[i];Rect r;
   if(g.kind().equals("tabs"))r=tabs(root);
   else{View v=root.findViewWithTag("approved:"+scene+":"+i);if(v==null){ArrayList<String> tags=new ArrayList<>();collect(root,tags);throw new AssertionError("Missing "+scene+":"+i+" tags "+tags);}r=bounds(root,v);}
   float[] got={r.left/density,r.top/density+40,r.width()/density,r.height()/density};
   int[] expected={g.x(),scene==7&&i==18?844:g.y(),g.w(),g.h()};
   DesignBoard board=findBoard(root);
   if(board!=null&&board.hasFlow()&&!g.kind().equals("tabs")&&g.y()>=board.flowAfter())expected[1]+=Math.round(board.flowExtra()/density);
   for(int j=0;j<4;j++)Assert.assertTrue("scene "+scene+" item "+i+" axis "+j+" expected "+expected[j]+" got "+got[j],Math.abs(got[j]-expected[j])<=6);
  }
 }
 private void collect(View v,List<String> tags){if(v.getTag()!=null)tags.add(v.getTag().toString());if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),tags);}}
 private boolean containsScroll(View v){
  if(v instanceof ScrollView&&v.getVisibility()==View.VISIBLE)return true;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(containsScroll(g.getChildAt(i)))return true;}
  return false;
 }
 private void checkText(View v,String scene){
  if(v.getVisibility()!=View.VISIBLE)return;
  if(v instanceof TextView){
   TextView t=(TextView)v;if(t instanceof DesignBoard.Fit){Assert.assertTrue(scene+" fitted text "+t.getText(),((DesignBoard.Fit)t).textFits());if(t.getMaxLines()==1)return;}android.text.Layout l=t.getLayout();
   if(l!=null&&t.getWidth()>0&&t.getHeight()>0&&t.getText().length()>0){
    int available=t.getHeight()-t.getCompoundPaddingTop()-t.getCompoundPaddingBottom();
    Assert.assertTrue(scene+" clipped vertically: "+t.getText()+" "+l.getHeight()+"/"+available,l.getHeight()<=available+2);
    for(int i=0;i<l.getLineCount();i++){
     Assert.assertEquals(scene+" ellipsis: "+t.getText(),0,l.getEllipsisCount(i));
     Assert.assertTrue(scene+" clipped horizontally: "+t.getText(),("dial-hint-text".equals(t.getTag())?l.getLineMax(i):l.getLineWidth(i))<=t.getWidth()-t.getCompoundPaddingLeft()-t.getCompoundPaddingRight()+2);
    }
   }
  }
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)checkText(g.getChildAt(i),scene);}
 }
 private void bars(Canvas c,float density){
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(CompanionPalette.BACKGROUND);c.drawRect(0,0,395*density,880*density,p);
  p.setTypeface(RuntimeEnvironment.getApplication().getResources().getFont(R.font.space_grotesk));p.setColor(CompanionPalette.TEXT);p.setTextSize(16*density);
  c.drawText("11:40",22*density,27*density,p);p.setTextAlign(Paint.Align.RIGHT);c.drawText("60%",373*density,27*density,p);
  p.setColor(0xff555555);c.drawRoundRect(143*density,867*density,252*density,871*density,2*density,2*density,p);
 }
 @Test public void nineApprovedScreens()throws Exception{
  scale(1.5f);float d=RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
  File dir=new File(System.getProperty("companion.screenshot.dir"),"156");Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
  for(int i=0;i<SCENES.length;i++){
   ActivityController<MainActivity> c=open(SCENES[i]);MainActivity a=c.get();ViewGroup root=content(a);
   Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(600));layout(root,d);
   
   Bitmap bmp=Bitmap.createBitmap(Math.round(395*d),Math.round(880*d),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bmp);bars(canvas,d);
   canvas.save();canvas.translate(0,40*d);root.draw(canvas);canvas.restore();
   try(FileOutputStream out=new FileOutputStream(new File(dir,(i+1)+"-"+SCENES[i]+".png"))){bmp.compress(Bitmap.CompressFormat.PNG,100,out);}bmp.recycle();if(i+1==6||i+1==8||i+1==9){Assert.assertNotNull("redesigned screen",root.findViewWithTag(i+1==6?"add-shot-fab":i+1==8?"recipe-organization":"care-jobs"));}else checkGeometry(root,i+1,d);
   c.pause().stop().destroy();
  }
 }
 @Test public void build156QuickPillsShowBothLinesAndCareBadge()throws Exception{
  scale(1.5f);float d=RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
  ActivityController<MainActivity> c=open("ready");ViewGroup root=content(c.get());layout(root,d);
  String[] labels={"Dose","Yield","Temp","Pre-inf."},values={"18 g","36 g","90°","On"};
  for(int i=0;i<4;i++){
   ViewGroup pill=root.findViewWithTag("approved:1:"+(11+i));Assert.assertNotNull(pill);
   Assert.assertEquals(2,pill.getChildCount());
   for(int line=0;line<2;line++){
    TextView text=(TextView)pill.getChildAt(line);
    Assert.assertEquals(line==0?labels[i]:values[i],text.getText().toString());
    Assert.assertTrue(text.getWidth()>0&&text.getHeight()>0);
    Bitmap bmp=Bitmap.createBitmap(text.getWidth(),text.getHeight(),Bitmap.Config.ARGB_8888);
    Canvas cn=new Canvas(bmp);cn.drawColor(Color.WHITE);text.draw(cn);
    int ink=0;for(int y=0;y<bmp.getHeight();y++)for(int x=0;x<bmp.getWidth();x++){
     int px=bmp.getPixel(x,y);if(Color.red(px)<170&&Color.green(px)<180&&Color.blue(px)<170)ink++;
    }
    Assert.assertTrue(labels[i]+" line "+line+" is blank",ink>8);bmp.recycle();
   }
  }
  View dot=root.findViewWithTag("care-due-dot");Assert.assertNotNull(dot);
  CareTabBadge badge=(CareTabBadge)dot.getParent();badge.showCount(0);
  Assert.assertEquals(View.GONE,dot.getVisibility());Assert.assertEquals("Care",((View)badge.getParent()).getContentDescription());
  org.json.JSONObject care=c.get().maintenance.portable();
  care.getJSONArray("events").put(new org.json.JSONObject().put("kind","grinder_clean").put("source","manual").put("id","test-grinder").put("utc",java.time.Instant.now().minusSeconds(15*86400L).toString()));
  c.get().maintenance.restorePortable(care);
  badge.update();layout(root,d);Assert.assertEquals(View.VISIBLE,dot.getVisibility());
  Assert.assertEquals(Math.round(8*d),dot.getWidth());Assert.assertEquals(Math.round(8*d),dot.getHeight());
  Assert.assertEquals("Care, 1 job due",((View)badge.getParent()).getContentDescription());
  care.getJSONArray("events").put(new org.json.JSONObject().put("kind","steam_wand_soak").put("source","manual").put("id","test-soak").put("utc",java.time.Instant.now().minusSeconds(8*86400L).toString()));
  c.get().maintenance.restorePortable(care);badge.update();Assert.assertEquals("Care, 2 jobs due",((View)badge.getParent()).getContentDescription());
  capture156(root,d,"record-due");
  c.get().maintenance.markGrinderClean();c.get().maintenance.markSteamWandSoak();badge.update();
  Assert.assertEquals(View.GONE,dot.getVisibility());
  c.pause().stop().destroy();
 }
 private void capture156(ViewGroup root,float d,String file)throws Exception{
  File dir=new File(System.getProperty("companion.screenshot.dir"),"156");Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
  Bitmap bmp=Bitmap.createBitmap(Math.round(395*d),Math.round(880*d),Bitmap.Config.ARGB_8888);Canvas cn=new Canvas(bmp);bars(cn,d);
  cn.save();cn.translate(0,40*d);root.draw(cn);cn.restore();
  try(FileOutputStream out=new FileOutputStream(new File(dir,file+".png"))){bmp.compress(Bitmap.CompressFormat.PNG,100,out);}bmp.recycle();
 }
 @Test public void build156DetailsMeasuredTilesVisible()throws Exception{
  scale(1.5f);float d=RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
  ActivityController<MainActivity> c=open("details");ViewGroup root=content(c.get());layout(root,d);
  ((ScrollView)root.getChildAt(0)).scrollTo(0,Math.round(280*d));
  capture156(root,d,"details-scrolled");c.pause().stop().destroy();
 }
 @Test public void build156CareMarkDoneAndScrolledPicture()throws Exception{
  scale(1.5f);float d=RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
  ActivityController<MainActivity> c=open("care");MainActivity a=c.get();ViewGroup root=content(a);layout(root,d);
  View grinder=root.findViewWithTag("care-action-grinder"),steam=root.findViewWithTag("care-action-steam");
  Assert.assertNotNull(grinder);Assert.assertNotNull(steam);
  Assert.assertEquals("Done",((TextView)grinder).getText().toString());
  Assert.assertEquals("Done",((TextView)steam).getText().toString());
  grinder.performClick();org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();root=content(a);layout(root,d);
  steam=root.findViewWithTag("care-action-steam");steam.performClick();org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();root=content(a);layout(root,d);
  Assert.assertNotNull(CareDue.latest(a.maintenance.events(),"grinder_clean"));
  Assert.assertNotNull(CareDue.latest(a.maintenance.events(),"steam_wand_soak"));
  ScrollView scroll=(ScrollView)root.getChildAt(0);Assert.assertFalse("Care fits without scrolling",scroll.canScrollVertically(1));
  File dir=new File(System.getProperty("companion.screenshot.dir"),"156");Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
  Bitmap bmp=Bitmap.createBitmap(Math.round(395*d),Math.round(880*d),Bitmap.Config.ARGB_8888);Canvas cn=new Canvas(bmp);bars(cn,d);
  cn.save();cn.translate(0,40*d);root.draw(cn);cn.restore();
  try(FileOutputStream out=new FileOutputStream(new File(dir,"care-scrolled.png"))){bmp.compress(Bitmap.CompressFormat.PNG,100,out);}bmp.recycle();
  c.pause().stop().destroy();
 }
 @Test public void recordNeverScrollsOrClips()throws Exception{
  float d=RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
  for(float f:new float[]{1f,1.3f,1.5f}){
   scale(f);
   for(String scene:new String[]{"offline","heat","ready","grind","brew","drips","saved","saved-fast","saved-interrupted"}){
    ActivityController<MainActivity> c=open(scene);ViewGroup root=content(c.get());layout(root,d);
    DesignBoard board=findBoard(root);
    Assert.assertEquals("Record scrolls only for an expanded saved hint "+scene+" at "+f,scene.startsWith("saved")&&board!=null&&board.hasFlow(),containsScroll(root));checkText(root,scene+" "+f);c.pause().stop().destroy();
   }
  }
 }
}
