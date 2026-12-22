package com.rotarypumpers.meraki;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Fits the complete bag, trimming only plain dark/transparent outer margins at draw time. */
final class CropBagView extends View {
 private final RectF destination=new RectF();

 private final Bitmap bitmap;private final Rect crop;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 CropBagView(Context c,Bitmap image){super(c);bitmap=image;crop=bounds(image);setContentDescription("Coffee bag");}
 private static boolean border(int c){return Color.alpha(c)<16||(Color.red(c)<20&&Color.green(c)<20&&Color.blue(c)<20);}
 private static Rect bounds(Bitmap b){
  int w=b.getWidth(),h=b.getHeight(),l=0,t=0,r=w,bot=h;
  while(t<bot-1&&row(b,t,l,r))t++;while(bot>t+1&&row(b,bot-1,l,r))bot--;
  while(l<r-1&&col(b,l,t,bot))l++;while(r>l+1&&col(b,r-1,t,bot))r--;
  return new Rect(l,t,r,bot);
 }
 private static boolean row(Bitmap b,int y,int l,int r){for(int x=l;x<r;x++)if(!border(b.getPixel(x,y)))return false;return true;}
 private static boolean col(Bitmap b,int x,int t,int bot){for(int y=t;y<bot;y++)if(!border(b.getPixel(x,y)))return false;return true;}
 @Override protected void onDraw(Canvas c){float scale=Math.min(getWidth()/(float)crop.width(),getHeight()/(float)crop.height());
  float w=crop.width()*scale,h=crop.height()*scale,x=(getWidth()-w)/2,y=(getHeight()-h)/2;
  destination.set(x,y,x+w,y+h);c.drawBitmap(bitmap,crop,destination,paint);
 }
}
