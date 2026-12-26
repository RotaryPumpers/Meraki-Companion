package com.rotarypumpers.meraki;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Circular progress without allocations during draw. Used by Care and recipe rows. */
final class CarePie extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF circle=new RectF();
 private final float progress;private final int color;
 CarePie(Context c,double fraction,boolean due,String label){super(c);progress=(float)Math.max(0,Math.min(1,fraction));color=due?CompanionPalette.COPPER:CompanionPalette.DARK_GREEN;setContentDescription(label);}
 @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){float inset=getResources().getDisplayMetrics().density;float r=Math.min(w,h)/2f-inset;circle.set(w/2f-r,h/2f-r,w/2f+r,h/2f+r);}
 @Override protected void onDraw(Canvas c){paint.setStyle(Paint.Style.FILL);paint.setColor(CompanionPalette.TRACK);c.drawOval(circle,paint);if(progress>0){paint.setColor(color);c.drawArc(circle,-90,360*progress,true,paint);}paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(getResources().getDisplayMetrics().density*1.3f);paint.setColor(color);c.drawOval(circle,paint);}
}
