package com.rotarypumpers.meraki;
import android.content.Context;import android.graphics.*;import android.view.View;
import com.rotarypumpers.meraki.core.*;import org.json.*;import java.util.*;
final class DialingInView extends View {
 private final Path drawPath=new Path();

 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final List<JSONObject> rows;private final double lo,hi;
 DialingInView(Context c,JSONObject recipe,JSONArray shots){super(c);rows=ShotTargets.dialingIn(recipe,shots);rows.sort(java.util.Comparator.comparing(r->r.optString("start_utc")));lo=recipe.optDouble("time_s");hi=recipe.optDouble("time_max_s");
  int inside=0;for(JSONObject r:rows){double t=r.optDouble("duration_estimate_s");if(t>=lo&&t<=hi)inside++;}
  setContentDescription("Last "+rows.size()+" complete shots. "+inside+" inside the recipe time window.");}
 protected void onDraw(Canvas c){if(rows.isEmpty())return;float d=getResources().getDisplayMetrics().density,l=30*d,r=getWidth()-10*d,top=8*d,b=getHeight()-29*d;
  double min=lo,max=hi;for(JSONObject row:rows){double t=row.optDouble("duration_estimate_s");min=Math.min(min,t);max=Math.max(max,t);}min-=2;max+=2;
  // Map values into the chart using the same scale for dots and the window.
  float yl=(float)(b-(b-top)*(lo-min)/(max-min)),yh=(float)(b-(b-top)*(hi-min)/(max-min));
  p.setStyle(Paint.Style.FILL);p.setColor(0xffd0e3d8);c.drawRoundRect(l,yh,r,yl,5*d,5*d,p);
  p.setTextSize(12*d);p.setColor(CompanionPalette.MUTED);p.setTextAlign(Paint.Align.RIGHT);c.drawText(Math.round(lo)+"",l-4*d,yl,p);c.drawText(Math.round(hi)+"",l-4*d,yh,p);
  Path path=drawPath;path.rewind();for(int i=0;i<rows.size();i++){double t=rows.get(i).optDouble("duration_estimate_s");float x=l+(r-l)*i/Math.max(1,rows.size()-1),yy=(float)(b-(b-top)*(t-min)/(max-min));if(i==0)path.moveTo(x,yy);else path.lineTo(x,yy);}
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f*d);p.setColor(0xffa5b4aa);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
  for(int i=0;i<rows.size();i++){double t=rows.get(i).optDouble("duration_estimate_s");float x=l+(r-l)*i/Math.max(1,rows.size()-1),yy=(float)(b-(b-top)*(t-min)/(max-min));p.setColor(t>=lo&&t<=hi?CompanionPalette.ACCENT:CompanionPalette.COPPER);c.drawCircle(x,yy,(i==rows.size()-1?6:4)*d,p);}
  p.setColor(CompanionPalette.ACCENT);p.setTypeface(Typeface.create(getResources().getFont(R.font.space_grotesk),Typeface.BOLD));p.setTextAlign(Paint.Align.LEFT);p.setTextSize(14*d);
  c.drawText("Green band: "+Math.round(lo)+"–"+Math.round(hi)+" s",l,getHeight()-5*d,p);
 }
 private static double minFinal(double x){return x;}
}
