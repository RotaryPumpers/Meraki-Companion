package com.rotarypumpers.meraki;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import com.rotarypumpers.meraki.core.ShotTargets;

/** Native, read-only scene. Interpolation never exceeds the most recently received sample. */
final class ShotRingView extends View {
 enum Scene { EMPTY, READY, HEAT, GRIND, BREW, OVERVIEW }
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private Scene scene=Scene.EMPTY;
 private float fromOuter,fromInner,toOuter,toInner,shownOuter,shownInner,bandStart,bandEnd;
 private long changed;
 private boolean motion=true,flow;
 private String center="",unit="";
 float bandStart(){return bandStart;}
 float bandEnd(){return bandEnd;}
 ShotRingView(Context c){super(c);p.setTypeface(c.getResources().getFont(R.font.space_grotesk));setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
 /** Continue from the ring that this one replaces, so that a new layout does not refill it from empty. */
 void continueFrom(ShotRingView old){
  if(old==null)return;
  scene=old.scene;shownOuter=old.shownOuter;shownInner=old.shownInner;fromOuter=old.fromOuter;fromInner=old.fromInner;toOuter=old.toOuter;toInner=old.toInner;changed=old.changed;
 }
 float shownOuter(){return shownOuter;}
 void update(Scene s,double outer,double inner,double start,double end,boolean stream,String label,String units,boolean animate){
  float o=(float)ShotTargets.fraction(outer,1),i=(float)ShotTargets.fraction(inner,1);
  boolean different=s!=scene||o!=toOuter||i!=toInner;
  if(different){fromOuter=s==scene?shownOuter:0;fromInner=s==scene?shownInner:0;toOuter=o;toInner=i;changed=SystemClock.uptimeMillis();}
  scene=s;bandStart=(float)start;bandEnd=(float)end;flow=stream;center=label;unit=units;
  motion=animate&&ValueAnimator.areAnimatorsEnabled();
  String description=s==Scene.HEAT?"Heating progress, "+label+" seconds":s==Scene.GRIND?"Grind dose "+label+" "+units:s==Scene.BREW?"Brew weight and time progress":"Ready to record";
  if(!description.contentEquals(getContentDescription()==null?"":getContentDescription()))setContentDescription(description);
  invalidate();
 }
 private void fill(Canvas c,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);}
 private void arc(Canvas c,float radius,float width,float part,int color){
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(color);
  c.drawArc(150-radius,150-radius,150+radius,150+radius,-90,360*part,false,p);
 }
 private void shape(Canvas c,int color,float... xy){
  Path a=new Path();a.moveTo(xy[0],xy[1]);for(int n=2;n<xy.length;n+=2)a.lineTo(xy[n],xy[n+1]);a.close();fill(c,color);c.drawPath(a,p);
 }
 private void round(Canvas c,int color,float l,float t,float r,float b,float rad){fill(c,color);c.drawRoundRect(l,t,r,b,rad,rad,p);}
 private void path(Canvas c,int color,boolean stroke,float width,Path path){
  p.setColor(color);p.setStyle(stroke?Paint.Style.STROKE:Paint.Style.FILL);p.setStrokeWidth(width);p.setStrokeCap(Paint.Cap.ROUND);c.drawPath(path,p);
 }
 private void scene(Canvas c,float progress){
  c.save();c.translate(38,36);c.scale(.86f,.86f);
  int steel=CompanionPalette.STEEL,dark=CompanionPalette.STEEL_DARK,glass=CompanionPalette.GLASS;
  if(scene==Scene.READY||scene==Scene.GRIND){
   shape(c,steel,101,36,159,36,148,66,112,66);shape(c,dark,136,36,159,36,148,66,136,66);
   round(c,dark,118,66,142,76,2);
   Path cup=new Path();cup.moveTo(84,136);cup.lineTo(92,208);cup.quadTo(93,215,100,215);cup.lineTo(160,215);cup.quadTo(167,215,168,208);cup.lineTo(176,136);cup.close();
   path(c,glass,false,0,cup);
   if(scene==Scene.GRIND){
    c.save();c.clipPath(cup);float y=215-68*progress;
    Path grounds=new Path();grounds.moveTo(82,220);grounds.lineTo(82,y+7);grounds.quadTo(130,y-9,178,y+7);grounds.lineTo(178,220);grounds.close();path(c,0xff6b4226,false,0,grounds);c.restore();
    if(flow){fill(c,0xff8a5a36);long now=motion?SystemClock.uptimeMillis():0;
     float top=130;
     for(int k=0;k<30;k++){float f=(float)((now/526.3+k/30.0)%1);
      float x=130+((k*k*7+k*3)%23-11)*(.4f+f*.9f);
      c.drawCircle(x,80+(top-82)*f*f,2.2f,p);}
    }
   }
   path(c,steel,true,3.5f,cup);round(c,steel,77,130,183,138,4);
  }else if(scene==Scene.BREW){
   round(c,dark,36,53,94,65,6);round(c,dark,82,30,178,48,6);round(c,steel,90,48,170,75,6);
   round(c,dark,145,48,170,73,4);fill(c,0xff3a2113);c.drawOval(97,70.5f,163,79.5f,p);
   if(flow){Path cone=new Path();cone.moveTo(112,75);cone.quadTo(125,83,127,99);cone.lineTo(133,99);cone.quadTo(135,83,148,75);cone.close();path(c,0xff9a5622,false,0,cone);
    p.setColor(0xff9a5622);p.setStrokeWidth(4);p.setStyle(Paint.Style.STROKE);c.drawLine(130,96,130,142,p);}
   fill(c,0xffd8e1db);c.drawOval(70,208,190,220,p);
   Path handle=new Path();handle.moveTo(174,152);handle.quadTo(201,150,196,172);handle.quadTo(190,192,162,190);path(c,0xffa5b4aa,true,7,handle);
   Path cup=new Path();cup.moveTo(86,142);cup.quadTo(86,200,115,209);cup.lineTo(145,209);cup.quadTo(174,200,174,142);cup.close();path(c,0xfff6f5f1,false,0,cup);
   c.save();c.clipPath(cup);float y=209-45*progress;fill(c,0xff4a2713);c.drawRect(82,y,178,214,p);
   fill(c,0xffd0924c);c.drawRect(82,y,178,y+4*progress,p);c.restore();path(c,0xffa5b4aa,true,3.5f,cup);
  }
  c.restore();
 }
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);float size=Math.min(getWidth(),getHeight());if(size<=0)return;
  long now=SystemClock.uptimeMillis();float f=motion?Math.min(1,Math.max(0,(now-changed)/500f)):1;
  shownOuter=fromOuter+(toOuter-fromOuter)*f;shownInner=fromInner+(toInner-fromInner)*f;
  c.save();c.translate((getWidth()-size)/2,(getHeight()-size)/2);c.scale(size/300,size/300);
  arc(c,134,15,1,CompanionPalette.TRACK);
  boolean two=scene==Scene.HEAT||scene==Scene.BREW||scene==Scene.OVERVIEW;
  if(two){arc(c,114,7,1,CompanionPalette.TRACK);
   if(bandEnd>bandStart){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(13);p.setStrokeCap(Paint.Cap.BUTT);p.setColor(CompanionPalette.BAND);c.drawArc(36,36,264,264,-90+360*bandStart,360*(bandEnd-bandStart),false,p);}
   arc(c,114,7,shownInner,scene==Scene.HEAT?CompanionPalette.SLATE:CompanionPalette.ACCENT);}
  arc(c,134,15,shownOuter,CompanionPalette.COPPER);
  if(scene==Scene.HEAT){fill(c,CompanionPalette.TEXT);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(76);p.setTypeface(Typeface.create(getResources().getFont(R.font.space_grotesk),Typeface.BOLD));c.drawText(center,150,152,p);
   p.setTypeface(getResources().getFont(R.font.space_grotesk));p.setTextSize(19);p.setColor(CompanionPalette.MUTED);c.drawText(unit,150,184,p);}
  else if(scene==Scene.OVERVIEW){fill(c,CompanionPalette.DARK_GREEN);c.drawCircle(150,150,50,p);shape(c,0xffffffff,139,125,139,175,173,150);}
  else scene(c,shownOuter);
  c.restore();
  if(isShown()&&motion&&(f<1||flow&&scene==Scene.GRIND))postInvalidateOnAnimation();
 }
}
