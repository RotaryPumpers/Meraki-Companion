package com.rotarypumpers.meraki;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;


import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** Native layout in the approved screen's coordinate system. The content viewport
 *  determines the available height. Record never uses a scrolling container. */
final class DesignBoard extends FrameLayout {
 final Activity a; final int scene, end; final RedesignUi ui;
 static final int BG=CompanionPalette.BACKGROUND, CARD=0xffffffff, TEXT=CompanionPalette.TEXT,
  MUTED=CompanionPalette.MUTED, GREEN=CompanionPalette.DARK_GREEN, PALE=CompanionPalette.PALE;
 private final java.util.ArrayList<Placement> places=new java.util.ArrayList<>();
 private record Placement(View view,int x,int y,int w,int h) {}
 private Placement flow;
 private int flowExtra,flowHeight,baseHeight;
 private boolean compactFlow;
 // Only the dial-in card opts into this layout. Other screens retain the approved geometry.
 void flowSection(View view,int x,int y,int w,int originalHeight){
  flow=new Placement(view,x,y,w,originalHeight);addView(view);
 }
 void compactSection(View view,int x,int y,int w,int originalHeight){
  compactFlow=true;flow=new Placement(view,x,y,w,originalHeight);if(view!=null)addView(view);
 }
 boolean hasFlow(){return flow!=null;}
 int flowExtra(){return flowExtra;}
 int flowAfter(){return flow==null?Integer.MAX_VALUE:flow.y+flow.h;}
 private int shift(Placement p){return flow!=null&&p.y>=flow.y+flow.h?flowExtra:0;}
 DesignBoard(Activity a,int scene,int end){super(a);this.a=a;this.scene=scene;this.end=end;ui=new RedesignUi(a);setClipChildren(true);}
 static float pixels(Activity a,float targetDp){
  float density=a.getResources().getDisplayMetrics().density;
  return targetDp*density*Math.min(1.5f,a.getResources().getConfiguration().fontScale)/1.5f;
 }
 static void font(Activity a,TextView t,float size,boolean bold,int color){
  t.setTypeface(bold?new RedesignUi(a).bold:new RedesignUi(a).regular);
  t.setTextSize(TypedValue.COMPLEX_UNIT_PX,pixels(a,size));t.setTextColor(color);
  t.setIncludeFontPadding(false);t.setPadding(0,0,0,0);
  t.setFontFeatureSettings("tnum");
 }
 static final class Fit extends TextView {
  private final android.graphics.Rect inkBounds=new android.graphics.Rect();

  Fit(Activity a,String text,float size,int color,boolean bold,int gravity){
   super(a);font(a,this,size,bold,color);setSingleLine(true);setHorizontallyScrolling(false);setMaxLines(1);setGravity(gravity);setText(text);
   setEllipsize(null);setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
  }
  // Draw a single native text layout at its natural width, then condense only
  // when necessary. This also keeps centered labels stable on narrow screens.
  private android.text.StaticLayout drawn;
  private String drawnKey="";
  private float sx=1,sy=1;
  // Text never condenses below this share of its width. It ends in an ellipsis instead.
  private float narrowest=.6f;private String after="";
  /** Names condense to this share of their width. Longer names end in an ellipsis, followed by the suffix. */
  Fit name(float narrowest,String after){this.narrowest=narrowest;this.after=after;setText(getText()+after);return this;}
  private CharSequence shown(android.text.TextPaint paint){
   CharSequence all=getText();float room=Math.max(1,getWidth()-getPaddingLeft()-getPaddingRight()-2);
   if(narrowest<=0||getWidth()<=0||android.text.Layout.getDesiredWidth(all,paint)*narrowest<=room)return all;
   String name=all.toString();name=name.substring(0,name.length()-after.length());
   float left=room/narrowest-android.text.Layout.getDesiredWidth(after,paint);
   return TextUtils.ellipsize(name,paint,Math.max(1,left),TextUtils.TruncateAt.END)+after;
  }
  private void prepare(){
   String key=getText().toString()+"|"+getTextSize()+"|"+getCurrentTextColor()+"|"+getWidth()+"|"+getHeight()+"|"+getTypeface();
   if(key.equals(drawnKey)&&drawn!=null)return;
   drawnKey=key;
   android.text.TextPaint paint=new android.text.TextPaint(getPaint());
   paint.setColor(getCurrentTextColor());paint.setTextScaleX(1);
   CharSequence shown=shown(paint);
   int natural=Math.max(1,(int)Math.ceil(android.text.Layout.getDesiredWidth(shown,paint))+2);
   drawn=android.text.StaticLayout.Builder.obtain(shown,0,shown.length(),paint,natural)
     .setIncludePad(false).setMaxLines(1).build();
   sx=Math.min(1f,Math.max(1,getWidth()-getPaddingLeft()-getPaddingRight())/(float)natural);
   sy=Math.min(1f,Math.max(1,getHeight()-getPaddingTop()-getPaddingBottom())/(float)Math.max(1,drawn.getHeight()));
   if(getTextSize()>=getResources().getDisplayMetrics().density*30){
    android.graphics.Rect ink=inkBounds;paint.getTextBounds(getText().toString(),0,getText().length(),ink);
    if(ink.height()>0){sy=Math.min(1f,Math.max(1,getHeight())/(float)ink.height());}
   }
  }
  boolean textFits(){if(getMaxLines()>1)return true;prepare();return drawn!=null&&drawn.getLineCount()==1&&sx>0&&sy>0;}
  @Override protected void onDraw(android.graphics.Canvas c){
   if(getMaxLines()>1){super.onDraw(c);return;}
   prepare();if(drawn==null)return;
   float width=drawn.getLineWidth(0)*sx,height=drawn.getHeight()*sy;
   int gravity=getGravity()&Gravity.HORIZONTAL_GRAVITY_MASK;
   float x=gravity==Gravity.CENTER_HORIZONTAL?(getWidth()-width)/2:gravity==Gravity.RIGHT?getWidth()-getPaddingRight()-width:getPaddingLeft();
   float y=(getHeight()-height)/2;
   if(getTextSize()>=getResources().getDisplayMetrics().density*30){
    android.graphics.Rect ink=inkBounds;drawn.getPaint().getTextBounds(getText().toString(),0,getText().length(),ink);
    if(ink.height()>0)y=(getHeight()-ink.height()*sy)/2-(drawn.getLineBaseline(0)+ink.top)*sy;
   }
   int save=c.save();c.translate(x,y);c.scale(sx,sy);drawn.draw(c);c.restoreToCount(save);
  }
 }
 void place(View v,int x,int y,int w,int h){places.add(new Placement(v,x,y,w,h));addView(v);}
 void item(int i,View v){ApprovedGeometry.Item g=ApprovedGeometry.SCREENS[scene][i];v.setTag("approved:"+scene+":"+i);place(v,g.x(),g.y(),g.w(),g.h());}
 void itemAt(int i,View v,int x,int y,int w,int h){v.setTag("approved:"+scene+":"+i);place(v,x,y,w,h);}
 ApprovedGeometry.Item g(int i){return ApprovedGeometry.SCREENS[scene][i];}
 View shape(int color,int border,float radius){View v=new View(a);v.setBackground(ui.shape(color,border,radius));return v;}
 void card(int i){item(i,shape(CARD,CompanionPalette.CARD_BORDER,20));}
 Fit text(String s,float size,int color,boolean bold,int gravity){return new Fit(a,s,size,color,bold,gravity);}
 void txt(String s,float size,int color,boolean bold,int gravity,int x,int y,int w,int h){place(text(s,size,color,bold,gravity),x,y,w,h);}
 void label(int i,String s,float size,int color,boolean bold,int gravity){item(i,text(s,size,color,bold,gravity));}
 View button(int i,String s,boolean outline,Runnable action){
  ApprovedGeometry.Item g=g(i);Fit t=text(s,g.size()>0?g.size():19,outline?TEXT:GREEN,true,Gravity.CENTER);
  t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x332a7049),ui.shape(outline?CARD:PALE,outline?CompanionPalette.SAGE:0,24),null));
  t.setOnClickListener(v->action.run());item(i,t);return t;
 }
 void pill(int i,String s,Runnable action){
  Fit t=text(s,g(i).size()>0?g(i).size():17,GREEN,true,Gravity.CENTER);
  t.setBackground(ui.shape(PALE,0,24));t.setOnClickListener(v->action.run());item(i,t);
 }
 void gear(int i,Runnable action){
  ImageButton b=new ImageButton(a);b.setImageResource(R.drawable.menu_gear);b.setColorFilter(CompanionPalette.ACCENT);
  b.setPadding(ui.dp(8),ui.dp(8),ui.dp(8),ui.dp(8));b.setBackgroundColor(Color.TRANSPARENT);
  b.setContentDescription("App tools and settings");b.setOnClickListener(v->action.run());item(i,b);
 }
 void tile(int i,String name,String value,int dot){
  FrameLayout box=new FrameLayout(a);box.setBackground(ui.shape(PALE,0,12));
  LinearLayout col=new LinearLayout(a);col.setOrientation(LinearLayout.VERTICAL);col.setGravity(Gravity.CENTER_VERTICAL);
  col.setPadding(ui.dp(9),0,ui.dp(7),0);box.addView(col,-1,-1);
  String cap=dot==0?name:"●  "+name;
  Fit label=text(cap,16.5f,dot==0?MUTED:dot,false,Gravity.CENTER_VERTICAL);
  Fit val=text(value,21,TEXT,true,Gravity.CENTER_VERTICAL);col.addView(label,-1,ui.dp(22));col.addView(val,-1,ui.dp(26));
  item(i,box);
 }
 void quick(int i,String name,String value,boolean enabled,Runnable action){
  QuickControlButton b=new QuickControlButton(a,name,ui.regular);b.design(16,19);b.display(value,false);
  b.setEnabled(enabled);b.setOnClickListener(v->action.run());item(i,b);
 }
 void ring(int i,View ring){item(i,ring);}
 void header(String title,int titleIndex,int pillIndex,int gearIndex,String connection,Runnable connect,Runnable settings){
  label(titleIndex,title,27,TEXT,true,Gravity.CENTER_VERTICAL);
  if(pillIndex>=0)pill(pillIndex,connection,connect);
  if(gearIndex>=0)gear(gearIndex,settings);
 }
 @Override protected void onMeasure(int ws,int hs){
  int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
  baseHeight=flow==null?h:ui.dp(end-40);
  float sx=w/395f,sy=baseHeight/(float)(end-40);
  flowExtra=0;
  if(flow!=null){
   int fw=Math.round((flow.x+flow.w)*sx)-Math.round(flow.x*sx);
   int slot=Math.round((flow.y+flow.h-40)*sy)-Math.round((flow.y-40)*sy);
   if(flow.view==null)flowHeight=0;
   else{
    flow.view.measure(MeasureSpec.makeMeasureSpec(fw,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
    flowHeight=compactFlow?flow.view.getMeasuredHeight():Math.max(slot,flow.view.getMeasuredHeight());
    flow.view.measure(MeasureSpec.makeMeasureSpec(fw,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(flowHeight,MeasureSpec.EXACTLY));
   }
   flowExtra=flowHeight-slot;
  }
  for(Placement p:places){
   int l=Math.round(p.x*sx),r=Math.round((p.x+p.w)*sx);
   int t=Math.round((p.y-40)*sy),b=Math.round((p.y+p.h-40)*sy);
   p.view.measure(MeasureSpec.makeMeasureSpec(Math.max(0,r-l),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.max(0,b-t),MeasureSpec.EXACTLY));
  }
  setMeasuredDimension(w,baseHeight+flowExtra);
 }
 @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
  float sx=(r-l)/395f,sy=baseHeight/(float)(end-40);
  for(Placement p:places){int x=Math.round(p.x*sx),y=Math.round((p.y-40)*sy)+shift(p);
   p.view.layout(x,y,Math.round((p.x+p.w)*sx),Math.round((p.y+p.h-40)*sy)+shift(p));}
  if(flow!=null&&flow.view!=null){int x=Math.round(flow.x*sx),y=Math.round((flow.y-40)*sy);flow.view.layout(x,y,Math.round((flow.x+flow.w)*sx),y+flowHeight);}
 }
}
