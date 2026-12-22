package com.rotarypumpers.meraki;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small decorative cup with gently rising steam. */
final class SetupCupView extends View {
 private final RectF handleBounds=new RectF(30,24,42,33);

 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Path path=new Path();
 private ValueAnimator animator;
 private float phase;
 SetupCupView(Context context){super(context);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
 @Override protected void onAttachedToWindow(){
  super.onAttachedToWindow();
  if(ValueAnimator.areAnimatorsEnabled()){
   animator=ValueAnimator.ofFloat(0f,1f);animator.setDuration(1800);
   animator.setRepeatCount(ValueAnimator.INFINITE);
   animator.addUpdateListener(a->{phase=(float)a.getAnimatedValue();invalidate();});animator.start();
  }
 }
 @Override protected void onDetachedFromWindow(){
  if(animator!=null){animator.cancel();animator=null;}super.onDetachedFromWindow();
 }
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);
  float scale=Math.min(getWidth(),getHeight())/48f;
  c.save();c.translate((getWidth()-48*scale)/2,(getHeight()-48*scale)/2);c.scale(scale,scale);
  paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.1f);
  paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
  paint.setColor(CompanionPalette.ACCENT);
  path.reset();path.moveTo(8,23);path.lineTo(10,32);path.quadTo(12,38,21,38);
  path.quadTo(30,38,32,32);path.lineTo(34,23);path.close();c.drawPath(path,paint);
  c.drawArc(handleBounds,-90,180,false,paint);
  c.drawLine(7,42,37,42,paint);
  paint.setColor(CompanionPalette.CARD_BORDER);
  for(int i=0;i<3;i++){
   float wave=(float)Math.sin((phase+i*.12f)*Math.PI*2)*1.8f;
   float x=15+i*7;
   path.reset();path.moveTo(x,19);path.cubicTo(x-4+wave,15,x+4+wave,12,x,7);
   c.drawPath(path,paint);
  }
  c.restore();
 }
}
