package com.rotarypumpers.meraki;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Recipe photograph fallback using its saved Home color and a cup symbol. */
final class RecipeCoverView extends View {
 private final Path cupPath=new Path(),handlePath=new Path(),steamPath=new Path();

 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final int color;
 RecipeCoverView(Context context,int color){
  super(context);this.color=color;setContentDescription("Recipe cover, cup symbol");
 }
 @Override protected void onDraw(Canvas canvas){
  canvas.drawColor(color);
  float scale=Math.min(getWidth(),getHeight())/100f;
  if(scale<=0)return;
  canvas.save();canvas.translate(getWidth()/2f,getHeight()/2f);canvas.scale(scale,scale);
  paint.setColor(0xffffffff);paint.setAlpha(235);paint.setStyle(Paint.Style.STROKE);
  paint.setStrokeWidth(3);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
  Path cup=cupPath;cup.rewind();cup.moveTo(-24,-12);cup.lineTo(18,-12);cup.lineTo(15,9);
  cup.quadTo(13,20,-3,20);cup.quadTo(-19,20,-21,9);cup.close();canvas.drawPath(cup,paint);
  Path handle=handlePath;handle.rewind();handle.moveTo(18,-8);handle.cubicTo(38,-12,35,9,16,9);canvas.drawPath(handle,paint);
  canvas.drawLine(-29,26,25,26,paint);
  for(int i=0;i<3;i++){float x=-15+i*12;Path steam=steamPath;steam.rewind();steam.moveTo(x,-19);steam.cubicTo(x-6,-25,x+6,-28,x,-35);canvas.drawPath(steam,paint);}
  canvas.restore();
 }
}
