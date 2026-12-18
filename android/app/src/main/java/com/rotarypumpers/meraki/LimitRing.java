package com.rotarypumpers.meraki;
import android.content.Context;import android.graphics.*;import android.view.View;
final class LimitRing extends View {
 private final Paint p=new Paint(1);private final int value,limit;
 LimitRing(Context c,int value,int limit){super(c);this.value=value;this.limit=limit;p.setTypeface(Typeface.create(c.getResources().getFont(R.font.space_grotesk),Typeface.BOLD));setContentDescription(value<0?"Backflush count unavailable":value+" of "+limit+" shots");}
 protected void onDraw(Canvas c){float size=Math.min(getWidth(),getHeight()),cx=getWidth()/2f,cy=getHeight()/2f,r=size*.39f;
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(size*.09f);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(CompanionPalette.TRACK);c.drawCircle(cx,cy,r,p);
  p.setColor(CompanionPalette.ACCENT);if(value>0&&limit>0)c.drawArc(cx-r,cy-r,cx+r,cy+r,-90,360*Math.min(1,value/(float)limit),false,p);
  p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setColor(CompanionPalette.TEXT);p.setTextSize(size*.25f);c.drawText(value<0?"—":Integer.toString(value),cx,cy,p);
  p.setTextSize(size*.12f);p.setColor(CompanionPalette.MUTED);c.drawText("of "+limit,cx,cy+size*.18f,p);
 }
}
