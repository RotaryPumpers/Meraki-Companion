package com.rotarypumpers.meraki;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.rotarypumpers.meraki.core.*;
import org.json.*;
import java.util.*;

/** Canvas plots for observed samples. Gaps remain gaps. */
final class DialGraphView extends View {
 private final Path seriesPath=new Path(),fillPath=new Path();
 private final DrawDash lineDash=new DrawDash(5,4),seriesDash=new DrawDash(5,5);
 private static final int[] HEAT_TICKS={20,70,120};
 private final PlotPoints heatPoints=new PlotPoints(),inletPoints=new PlotPoints();

 enum Mode { HEAT, GRIND, BREW }
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private JSONArray rows=new JSONArray();private JSONObject recipe,reference,shot;
 private HeatTrace heat;private Mode mode=Mode.BREW;private double origin;private boolean compact,detail;
 void detail(){detail=true;}
 void compactSaved(){compact=true;}
 private float density;
 DialGraphView(Context c){super(c);density=c.getResources().getDisplayMetrics().density;p.setTypeface(c.getResources().getFont(R.font.space_grotesk));}
 private float d(float n){return n*density;}
 private double shownTime,shownFlow;
 /** Axis limits of the last drawing, for tests. */
 double shownTime(){return shownTime;}
 double shownFlow(){return shownFlow;}
 void live(Mode m,JSONArray data,double start,JSONObject r,JSONObject ref){mode=m;rows=data==null?new JSONArray():data;origin=start;recipe=r;reference=ref;shot=null;heat=null;setContentDescription(m==Mode.GRIND?"Live dose in grams":"Cup weight and cup flow, with recipe target and favourite when available");invalidate();}
 void saved(JSONObject s,JSONObject ref){shot=s;mode=Mode.BREW;rows=s.optJSONArray("samples");if(rows==null)rows=new JSONArray();recipe=s.optJSONObject("recipe");reference=ref;origin=ShotInsights.bound(s,"start_bounds");setContentDescription("Saved cup weight and flow");invalidate();}
 void heat(HeatTrace h){mode=Mode.HEAT;heat=h;setContentDescription("Brew, group and steam temperature history");invalidate();}
 private float x(double n,double max,float l,float r){return l+(r-l)*(float)(n/Math.max(1,max));}
 private float y(double n,double max,float t,float b){return b-(b-t)*(float)(n/Math.max(1,max));}
 private void line(Canvas c,float a,float b,float x,float y,int color,float width,boolean dash){
  p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(d(width));p.setPathEffect(dash?lineDash.at(density):null);c.drawLine(a,b,x,y,p);p.setPathEffect(null);
 }
 private void text(Canvas c,String s,float x,float y,boolean right){p.setStyle(Paint.Style.FILL);p.setColor(CompanionPalette.MUTED);p.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,12,getResources().getDisplayMetrics()));p.setTextAlign(right?Paint.Align.RIGHT:Paint.Align.LEFT);c.drawText(s,x,y,p);p.setTextAlign(Paint.Align.LEFT);}
 private void series(Canvas c,List<double[]> points,int col,double xmax,double ymax,float l,float r,float t,float b,boolean dashed,boolean area){
  Path path=seriesPath;path.rewind();boolean started=false;float first=0,last=0;
  for(double[] q:points){if(q.length<2||!Double.isFinite(q[0])||!Double.isFinite(q[1])){started=false;continue;}
   float xx=x(q[0],xmax,l,r),yy=y(q[1],ymax,t,b);
   if(!started){path.moveTo(xx,yy);if(first==0)first=xx;started=true;}else path.lineTo(xx,yy);last=xx;
  }
  if(area&&first!=0){Path f=fillPath;f.set(path);f.lineTo(last,b);f.lineTo(first,b);f.close();p.setStyle(Paint.Style.FILL);p.setColor((col&0xffffff)|0x26000000);c.drawPath(f,p);}
  p.setStyle(Paint.Style.STROKE);p.setColor(col);p.setStrokeWidth(d(2.5f));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
  p.setPathEffect(dashed?seriesDash.at(density):null);c.drawPath(path,p);p.setPathEffect(null);
 }
 private List<double[]> values(JSONArray a,int kind,double start,double gap){
  List<double[]> out=new ArrayList<>();double previous=Double.NaN;double[] rates=kind==1?CupFlow.rates(a,gap):null;
  for(int i=0;i<a.length();i++){JSONObject row=a.optJSONObject(i);if(row==null)continue;double t=row.optDouble("uptime"),v=kind==1?rates[i]:row.optDouble("weight_g");
   if(!Double.isFinite(t)||t<start)continue;if(Double.isFinite(previous)&&t-previous>gap)out.add(new double[]{Double.NaN,Double.NaN});
   out.add(new double[]{t-start,v});previous=t;
  }return out;
 }
 private void grid(Canvas c,float l,float r,float t,float b,double max,String suffix){
  for(int i=0;i<=2;i++){float yy=b-(b-t)*i/2;line(c,l,yy,r,yy,CompanionPalette.LINE,1,false);text(c,Math.round(max*i/2)+suffix,l-d(5),yy+d(4),true);}
 }
 @Override protected void onDraw(Canvas c){
  float l=d(mode==Mode.HEAT?38:32),r=getWidth()-d(5),top=d(13),bottom=getHeight()-d(mode==Mode.HEAT?5:25);if(r<=l||bottom<=top)return;
  if(mode==Mode.HEAT){
   for(int value:HEAT_TICKS){float yy=bottom-(bottom-top)*(value-20)/100f;line(c,l,yy,r,yy,CompanionPalette.LINE,1,false);text(c,value+"°",l-d(5),yy+d(4),true);}if(heat==null||heat.points.isEmpty())return;
   double end=Math.max(1,heat.elapsed());int[] colors={CompanionPalette.COPPER,CompanionPalette.ACCENT,CompanionPalette.SLATE};
   for(int k=0;k<3;k++){heatPoints.clear();List<double[]> pts=heatPoints.points;for(double[] q:heat.points){if(q[4]!=0)heatPoints.add(Double.NaN,0);heatPoints.add(q[0],q[k+1]);}for(double[] q:pts)if(Double.isFinite(q[1]))q[1]-=20;
    series(c,pts,colors[k],end,100,l,r,top,bottom,k==2,false);}
   return;
  }
  double start=Double.isFinite(origin)?origin:rows.length()>0&&rows.optJSONObject(0)!=null?rows.optJSONObject(0).optDouble("uptime"):0;
  List<double[]> weight=values(rows,0,start,.75),flow=values(rows,1,start,.75);
  double maxT=mode==Mode.GRIND?10:ShotTargets.timeScale(recipe),maxW=mode==Mode.GRIND?20:Math.max(40,recipe==null?40:recipe.optDouble("yield_g",36));
  double savedStop=shot==null?Double.NaN:ShotInsights.bound(shot,"stop_bounds")-start;
  if(Double.isFinite(savedStop)){weight.removeIf(q->Double.isFinite(q[0])&&q[0]>savedStop);flow.removeIf(q->Double.isFinite(q[0])&&q[0]>savedStop);}
  for(double[] q:weight)if(Double.isFinite(q[0]))maxT=Math.max(maxT,q[0]);
  for(double[] q:weight)if(Double.isFinite(q[1]))maxW=Math.max(maxW,q[1]);
  if(mode==Mode.BREW&&reference!=null){
   maxT=Math.max(maxT,reference.optDouble("duration_estimate_s",0));
   JSONArray rr=reference.optJSONArray("samples");double rs=ShotInsights.bound(reference,"start_bounds"),re=ShotInsights.bound(reference,"stop_bounds");
   if(rr!=null&&Double.isFinite(rs)&&Double.isFinite(re))for(double[] q:values(rr,0,rs,ShotInsights.gapLimit(reference)))
    if(Double.isFinite(q[0])&&q[0]<=re-rs&&Double.isFinite(q[1]))maxW=Math.max(maxW,q[1]);
  }
  maxW=Math.ceil(maxW/20)*20;maxT=mode==Mode.GRIND?GraphScale.grindTime(maxT):GraphScale.brewTime(maxT);shownTime=maxT;
  // Saved traces may include final drips. The brew graph ends at the recorded stop.
  double stop=shot==null?Double.POSITIVE_INFINITY:ShotInsights.bound(shot,"stop_bounds");
  double end=Double.isFinite(stop)&&Double.isFinite(start)?Math.max(0,stop-start):Double.POSITIVE_INFINITY;
  float traceRight=Float.isFinite((float)end)?x(Math.min(end,maxT),maxT,l,r):r;
  float mid=mode==Mode.GRIND||compact?bottom:top+(bottom-top)*.61f;
  if(ShotTargets.window(recipe)&&mode==Mode.BREW){float x1=x(recipe.optDouble("time_s"),maxT,l,r),x2=x(recipe.optDouble("time_max_s"),maxT,l,r);p.setStyle(Paint.Style.FILL);p.setColor(0x77b4d6c2);c.drawRect(x1,top,x2,mid,p);}
  grid(c,l,r,top,mid,maxW,"");
  double target=recipe==null?Double.NaN:recipe.optDouble(mode==Mode.GRIND?"dose_g":"yield_g");
  if(!detail&&Double.isFinite(target))line(c,l,y(target,maxW,top,mid),r,y(target,maxW,top,mid),CompanionPalette.ACCENT,1.5f,true);
  if(mode!=Mode.GRIND&&reference!=null&&reference.optJSONArray("samples")!=null){
   double refStart=ShotInsights.bound(reference,"start_bounds");if(Double.isFinite(refStart)){int refClip=c.save();c.clipRect(l,top,r,mid);List<double[]> rw=values(reference.optJSONArray("samples"),0,refStart,ShotInsights.gapLimit(reference));
    double refStop=ShotInsights.bound(reference,"stop_bounds");if(Double.isFinite(refStop))rw.removeIf(q->Double.isFinite(q[0])&&q[0]>refStop-refStart);
    series(c,rw,0xffa0ada5,maxT,maxW,l,r,top,mid,true,false);c.restoreToCount(refClip);}
  }
  int traceClip=c.save();c.clipRect(l,top,traceRight,mid);
  series(c,weight,CompanionPalette.COPPER,maxT,maxW,l,r,top,mid,false,true);c.restoreToCount(traceClip);
  if(!detail){for(int j=weight.size()-1;j>=0;j--){double[] q=weight.get(j);if(Double.isFinite(q[0])&&Double.isFinite(q[1])){
   p.setStyle(Paint.Style.FILL);p.setColor(CompanionPalette.COPPER);c.drawCircle(x(q[0],maxT,l,r),y(q[1],maxW,top,mid),d(3.5f),p);break;}}}
  if(mode==Mode.BREW&&!compact){
   float ft=mid+d(24),fb=bottom;if(fb>ft){
    inletPoints.clear();List<double[]> inlet=inletPoints.points;double prev=Double.NaN;
    if(detail)for(int j=0;j<rows.length();j++){JSONObject q=rows.optJSONObject(j);if(q==null)continue;double u=q.optDouble("uptime");if(!Double.isFinite(u)||u<start||u-start>end)continue;
     if(Double.isFinite(prev)&&u-prev>.75)inletPoints.add(Double.NaN,Double.NaN);
     inletPoints.add(u-start,InletFlow.rate(q));prev=u;}
    // Cup flow and water share one axis. The label is the value at the top of it.
    double highest=0;for(double[] q:flow)if(Double.isFinite(q[1]))highest=Math.max(highest,q[1]);
    for(double[] q:inlet)if(Double.isFinite(q[1]))highest=Math.max(highest,q[1]);
    if(reference!=null&&reference.optJSONArray("samples")!=null){
     for(double[] q:values(reference.optJSONArray("samples"),1,ShotInsights.bound(reference,"start_bounds"),ShotInsights.gapLimit(reference)))
      if(Double.isFinite(q[1]))highest=Math.max(highest,q[1]);
    }
    double maxF=GraphScale.flow(highest);shownFlow=maxF;
    line(c,l,fb,r,fb,CompanionPalette.LINE,1,false);text(c,"Cup flow, g/s",l,ft-d(4),false);int flowClip=c.save();c.clipRect(l,ft,traceRight,fb);if(reference!=null&&reference.optJSONArray("samples")!=null){
     double rs=ShotInsights.bound(reference,"start_bounds"),re=ShotInsights.bound(reference,"stop_bounds");
     if(Double.isFinite(rs)&&Double.isFinite(re)){
      List<double[]> rf=values(reference.optJSONArray("samples"),1,rs,ShotInsights.gapLimit(reference));
      rf.removeIf(q->Double.isFinite(q[0])&&q[0]>re-rs);
      series(c,rf,0xffa0ada5,maxT,maxF,l,r,ft,fb,true,false);
     }
    }
    series(c,flow,CompanionPalette.ACCENT,maxT,maxF,l,r,ft,fb,false,true);c.restoreToCount(flowClip);
    if(detail){text(c,"Dashed: water",r,ft-d(4),true);}
    text(c,Math.round(maxF)+"",l-d(5),ft+d(5),true);
    if(detail){flowClip=c.save();c.clipRect(l,ft,traceRight,fb);series(c,inlet,CompanionPalette.SLATE,maxT,maxF,l,r,ft,fb,true,false);c.restoreToCount(flowClip);}
   }
  }
  p.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,12,getResources().getDisplayMetrics()));
  float wide=p.measureText(Math.round(maxT)+" s");int step=GraphScale.step(maxT,r-l,wide+d(4),mode==Mode.GRIND?5:10);
  float free=0;
  for(int t=0;t<=maxT;t+=step){float xx=x(t,maxT,l,r),width=p.measureText(t+" s"),from=Math.min(xx,r-width);line(c,xx,bottom,xx,bottom+d(3),CompanionPalette.LINE,1,false);
   // The last label ends at the edge. It is left out when it would touch the one before it.
   if(from<free)continue;
   text(c,t+" s",from,bottom+d(18),false);free=from+width+d(4);
  }
 }
}
