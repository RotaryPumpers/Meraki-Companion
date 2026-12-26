package com.rotarypumpers.meraki;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.provider.Settings;

/** Local story player. Touch/hold never changes or sends any machine values. */
final class RecapStoryView extends View {
 static final long CARD_MS=9000,ANIM_MS=1600;
 private final RecapStats stats;private final RecapArt art;private final boolean motion;private final Runnable exit,share;
 private int index;private long started=SystemClock.uptimeMillis(),pausedAt=-1,downAt;private float downX,downY;private boolean touching;
 RecapStoryView(Context ctx,RecapStats stats,boolean motion,Runnable exit,Runnable share){super(ctx);this.stats=stats;this.motion=motion;this.exit=exit;this.share=share;art=new RecapArt(ctx,stats);setFocusable(true);setClickable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);describe();}
 static boolean animations(Context c){return ValueAnimator.areAnimatorsEnabled()&&Settings.Global.getFloat(c.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1)>0;}
 RecapStats.Card currentCard(){return stats.cards.get(index);}
 float animationFraction(){return motion?Math.min(1,elapsed()/(float)ANIM_MS):1;}
 private long elapsed(){return Math.max(0,(pausedAt>=0?pausedAt:SystemClock.uptimeMillis())-started);}
 private boolean last(){return index==stats.cards.size()-1;}
 private void describe(){String name=currentCard().name().replace('_',' ').toLowerCase(java.util.Locale.US);setContentDescription(name+", "+(index+1)+" of "+stats.cards.size()+(last()?", Share my year":"")+". Swipe for next or previous.");}
 private void move(int target){index=Math.max(0,Math.min(stats.cards.size()-1,target));started=SystemClock.uptimeMillis();if(pausedAt>=0)pausedAt=started;describe();invalidate();}
 void next(){if(!last())move(index+1);}
 void previous(){if(index>0)move(index-1);}
 private void pause(){if(pausedAt<0)pausedAt=SystemClock.uptimeMillis();}
 private void resume(){if(pausedAt>=0){started+=SystemClock.uptimeMillis()-pausedAt;pausedAt=-1;invalidate();}}
 @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);if(motion&&!last()&&elapsed()>=CARD_MS&&!touching&&pausedAt<0)next();float progress=motion&&!last()?Math.min(1,elapsed()/(float)CARD_MS):1;art.draw(canvas,getWidth(),getHeight(),currentCard(),animationFraction(),progress,true,motion?(elapsed()%2100)/2100f:0);if(motion&&pausedAt<0&&(!last()||animationFraction()<1))postInvalidateOnAnimation();}
 @Override protected void onDetachedFromWindow(){art.release();super.onDetachedFromWindow();}
 @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus&&!touching)resume();else pause();}
 @Override public boolean onTouchEvent(android.view.MotionEvent e){switch(e.getActionMasked()){
  case MotionEvent.ACTION_DOWN:downAt=SystemClock.uptimeMillis();downX=e.getX();downY=e.getY();touching=true;pause();return true;
  case MotionEvent.ACTION_MOVE:return true;
  case MotionEvent.ACTION_CANCEL:touching=false;resume();return true;
  case MotionEvent.ACTION_UP:touching=false;resume();float dx=e.getX()-downX;float scale=Math.min(getWidth()/1080f,getHeight()/1750f);if(scale<=0)return true;float x=(e.getX()-(getWidth()-1080*scale)/2)/scale,y=e.getY()/scale,h=getHeight()/scale;
   if(Math.abs(dx)>getWidth()*.12f){if(dx<0)next();else previous();return true;}
   if(SystemClock.uptimeMillis()-downAt>350)return true;
   if(x>930&&y<120){exit.run();return true;}if(last()&&y>h-260&&y<h-85){share.run();return true;}if(e.getX()<getWidth()/2f)previous();else next();performClick();return true;
  default:return super.onTouchEvent(e);
 }}
 @Override public boolean performClick(){super.performClick();return true;}
 @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS);if(last())info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,"Share my year"));}
 @Override public boolean performAccessibilityAction(int action,android.os.Bundle args){if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD){next();return true;}if(action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD){previous();return true;}if(action==AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS.getId()){exit.run();return true;}if(action==AccessibilityNodeInfo.ACTION_CLICK){if(last())share.run();else next();return true;}return super.performAccessibilityAction(action,args);}
}
