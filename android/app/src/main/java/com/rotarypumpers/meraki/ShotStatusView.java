package com.rotarypumpers.meraki;
import android.view.View;import android.content.Context;import android.graphics.*;
final class ShotStatusView extends View {
 private final boolean complete;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final Path mark=new Path();
 ShotStatusView(Context c,boolean complete){super(c);this.complete=complete;setContentDescription(complete?"Complete recording":"Recording needs review");}
 protected void onDraw(Canvas c){float r=Math.min(getWidth(),getHeight())*.42f,x=getWidth()/2f,y=getHeight()/2f;p.setColor(complete?CompanionPalette.DARK_GREEN:CompanionPalette.COPPER);p.setStrokeWidth(getResources().getDisplayMetrics().density*1.8f);p.setStyle(Paint.Style.STROKE);c.drawCircle(x,y,r,p);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);mark.rewind();if(complete){mark.moveTo(x-r*.46f,y);mark.lineTo(x-r*.12f,y+r*.34f);mark.lineTo(x+r*.49f,y-r*.34f);}else{mark.moveTo(x-r*.43f,y);mark.lineTo(x+r*.43f,y);}c.drawPath(mark,p);}
}
