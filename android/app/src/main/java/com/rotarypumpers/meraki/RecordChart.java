package com.rotarypumpers.meraki;
import android.content.*;import android.graphics.*;import org.json.*;import com.rotarypumpers.meraki.core.*;import java.util.*;
/** Record-only weight and scale-derived flow; no nominal pressure trace. */
final class RecordChart extends ShotChart{
 private final JSONArray emptyRows=new JSONArray();
 private final Path inletPath=new Path(),seriesPath=new Path();
 private final DrawDash targetDash=new DrawDash(4,4),referenceDash=new DrawDash(5,5);

 private JSONArray rows=new JSONArray();private JSONObject recipe,reference,finished;private double start=Double.NaN;private boolean liveVisible;private boolean ghostEnabled;private final Paint paint=new Paint(3);
 RecordChart(Context c){super(c);paint.setTypeface(c.getResources().getFont(R.font.space_grotesk));setContentDescription("Recorded cup weight and calculated cup flow and inlet water flow; dashed saved favourite and shaded target time window");}
 void context(JSONObject recipe,JSONObject reference){this.recipe=recipe;this.reference=reference;ghostEnabled=GhostSettings.enabled(getContext());invalidate();}void start(double t){start=t;finished=null;}void visibleLive(boolean show){liveVisible=show;invalidate();}
 @Override void data(JSONArray data){rows=data==null?new JSONArray():data;finished=null;invalidate();}
 @Override void shot(JSONObject s){finished=s;rows=s.optJSONArray("samples");if(rows==null)rows=new JSONArray();start=ShotInsights.bound(s,"start_bounds");invalidate();}
 private float labelPixels(){
  return android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,10,getResources().getDisplayMetrics());
 }
 int minimumPlotHeight(){
  paint.setTextSize(labelPixels());
  return (int)Math.ceil(Math.max(160*getResources().getDisplayMetrics().density,96*getResources().getDisplayMetrics().density+6*paint.getFontSpacing()));
 }
 protected void onDraw(Canvas c){superBackground(c);paint.setTextSize(labelPixels());
  float d=getResources().getDisplayMetrics().density, row=paint.getFontSpacing()+3*d;
  float l=paint.measureText("000")+5*d,r=getWidth()-6*d,top=row+d;
  float flowBottom=getHeight()-2*row,plots=flowBottom-top-2*row;
  float base=top+plots*.58f,flowTop=base+2*row;if(r<=l||base<=top)return;double origin=Double.isFinite(start)?start:rows.length()>0?rows.optJSONObject(0).optDouble("uptime"):0;double stop=finished==null?Double.POSITIVE_INFINITY:ShotInsights.bound(finished,"stop_bounds"),maxTime=40,maxWeight=recipe==null?40:Math.max(40,recipe.optDouble("yield_g",36)*1.15),maxFlow=3;JSONArray actual=liveVisible?rows:emptyRows,ref=reference==null?emptyRows:reference.optJSONArray("samples");if(ref==null)ref=emptyRows;double refStart=reference==null?0:ShotInsights.bound(reference,"start_bounds"),refStop=reference==null?0:ShotInsights.bound(reference,"stop_bounds");if(actual.length()>0)maxTime=Math.max(maxTime,Math.min(stop,actual.optJSONObject(actual.length()-1).optDouble("uptime"))-origin);if(reference!=null)maxTime=Math.max(maxTime,reference.optDouble("duration_estimate_s",0));boolean window=ShotTimeWindow.enabled(recipe);double from=window?recipe.optDouble("time_s"):0,to=window?recipe.optDouble("time_max_s"):0;if(window)maxTime=Math.max(maxTime,to+3);
  Path inlet=inletPath;inlet.rewind();
  boolean connected = false;
  double lastTime = Double.NaN;
  double gap = finished == null ? .75 : ShotInsights.gapLimit(finished);
  for (int i = 0; i < actual.length(); i++) {
      double rate = InletFlow.rate(actual.optJSONObject(i));
      if (Double.isFinite(rate)) maxFlow = Math.max(maxFlow, Math.ceil(rate));
  }
  for (int i = 0; i < actual.length(); i++) {
      JSONObject sampleRow = actual.optJSONObject(i);
      double rate = InletFlow.filledRate(actual, i, gap, origin, stop);
      double t = sampleRow == null ? Double.NaN : sampleRow.optDouble("uptime");
      if (!Double.isFinite(rate) || !Double.isFinite(t) || t < origin || t > stop) {
          connected = false;
          continue;
      }
      float px = x(t-origin,maxTime,l,r);
      float py = (float)(flowBottom-(flowBottom-flowTop)*rate/maxFlow);
      if (connected && t-lastTime <= gap) inlet.lineTo(px,py);
      else inlet.moveTo(px,py);
      connected = true;
      lastTime = t;
  }
  paint.setStyle(Paint.Style.FILL);if(window){paint.setColor(0x1a3b8a60);c.drawRect(x(from,maxTime,l,r),top,x(to,maxTime,l,r),base,paint);c.drawRect(x(from,maxTime,l,r),flowTop,x(to,maxTime,l,r),flowBottom,paint);}paint.setTextSize(labelPixels());paint.setColor(0xff5b6860);c.drawText("Weight · g",l,row-3*d,paint);c.drawText("Cup · g/s",l,flowTop-3*d,paint);paint.setColor(0xff2875aa);c.drawText("Water · ml/s",l+paint.measureText("Cup · g/s")+8*d,flowTop-3*d,paint);
  for(int tick=0;tick<=2;tick++){float y=base-(base-top)*tick/2;paint.setColor(0xffe2e8e3);c.drawLine(l,y,r,y,paint);paint.setColor(0xff5b6860);c.drawText(String.format(Locale.US,"%.0f",maxWeight*tick/2),0,y,paint);}paint.setColor(0xffe2e8e3);c.drawLine(l,flowBottom,r,flowBottom,paint);
  if(recipe!=null){double target=recipe.optDouble("yield_g");paint.setColor(0xff90b7a2);paint.setPathEffect(targetDash.at(d));float y=(float)(base-(base-top)*target/maxWeight);c.drawLine(l,y,r,y,paint);paint.setPathEffect(null);}
  int clip=c.save();c.clipRect(l,top,r,base);line(c,ref,refStart,refStop,maxTime,maxWeight,l,r,top,base,0xff5b6860,true,false,reference==null?.75:ShotInsights.gapLimit(reference));line(c,actual,origin,stop,maxTime,maxWeight,l,r,top,base,0xff2e7a52,false,false,finished==null?.75:ShotInsights.gapLimit(finished));c.restoreToCount(clip);clip=c.save();c.clipRect(l,flowTop,r,flowBottom);line(c,ref,refStart,refStop,maxTime,maxFlow,l,r,flowTop,flowBottom,0xff738179,true,true,reference==null?.75:ShotInsights.gapLimit(reference));line(c,actual,origin,stop,maxTime,maxFlow,l,r,flowTop,flowBottom,0xff6f9f80,false,true,finished==null?.75:ShotInsights.gapLimit(finished));paint.setColor(0xff2875aa);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*d);c.drawPath(inlet,paint);paint.setStyle(Paint.Style.FILL);c.restoreToCount(clip);
  paint.setColor(0xff5b6860);paint.setTextSize(labelPixels());c.drawText("0 s",l,base+row-2*d,paint);String end=String.format(Locale.US,"%.0f s",maxTime);c.drawText(end,r-paint.measureText(end),base+row-2*d,paint);if(window){String target=String.format(Locale.US,"%.0f–%.0f s window",from,to);if(paint.measureText(target)+2*paint.measureText(end)+12*d<r-l)c.drawText(target,l+(r-l)/2-paint.measureText(target)/2,base+row-2*d,paint);}paint.setColor(0xff2e7a52);c.drawText("This shot",l,getHeight()-3*d,paint);paint.setColor(0xff5b6860);String key=reference==null?(ghostEnabled?GhostSettings.NO_GHOST:"No matching favourite"):"Dashed: saved favourite";if(GhostSettings.NO_GHOST.equals(key)&&paint.measureText(key)>r)paint.setTextSize(labelPixels()*r/paint.measureText(key));float keyY=r-paint.measureText(key)>l+paint.measureText("This shot")+4*d?getHeight()-3*d:getHeight()-row-3*d;c.drawText(key,Math.max(0,r-paint.measureText(key)),keyY,paint);
 }
 private void superBackground(Canvas c){c.drawColor(Color.TRANSPARENT);}private float x(double t,double end,float l,float r){return (float)(l+(r-l)*t/end);}
 private void line(Canvas c,JSONArray data,double origin,double stop,double time,double max,float l,float r,float top,float bottom,int color,boolean dashed,boolean flow,double gap){if(data.length()<2||!Double.isFinite(origin))return;double[] rates=flow?CupFlow.rates(data,gap):null;Path path=seriesPath;path.rewind();boolean begun=false;double previous=Double.NaN;for(int i=0;i<data.length();i++){JSONObject row=data.optJSONObject(i);if(row==null){begun=false;continue;}double t=row.optDouble("uptime"),v=flow?rates[i]:row.optDouble("weight_g");if(t<origin)continue;if(t>stop)break;if(!Double.isFinite(t)||!Double.isFinite(v)){begun=false;continue;}float px=x(t-origin,time,l,r),py=(float)(bottom-(bottom-top)*Math.max(0,v)/max);if(!begun||t-previous>gap)path.moveTo(px,py);else path.lineTo(px,py);begun=true;previous=t;}paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*getResources().getDisplayMetrics().density);paint.setPathEffect(dashed?referenceDash.at(1):null);c.drawPath(path,paint);paint.setPathEffect(null);paint.setStyle(Paint.Style.FILL);}
}
