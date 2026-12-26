package com.rotarypumpers.meraki;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.time.Instant;

/** The only reminder shown outside Care. No navigation or machine commands. */
final class CareTabBadge extends FrameLayout {
    private final MainActivity activity;
    private final LinearLayout tab;
    private final View dot;
    private final Runnable refresh=new Runnable(){
        @Override public void run(){update();if(isAttachedToWindow())postDelayed(this,10000);}
    };
    CareTabBadge(MainActivity activity,LinearLayout tab,ImageView icon){
        super(activity);this.activity=activity;this.tab=tab;
        addView(icon,new LayoutParams(-1,-1));
        dot=new View(activity);dot.setTag("care-due-dot");
        GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(0xffc0392b);
        dot.setBackground(circle);
        addView(dot,new LayoutParams(activity.dp(8),activity.dp(8),Gravity.TOP|Gravity.RIGHT));
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        update();
    }
    void update(){
        int count=0;
        try{count=CareDue.count(activity.maintenance,activity.usage,Instant.now());}catch(Exception ignored){}
        showCount(count);
    }
    void showCount(int count){
        dot.setVisibility(count>0?View.VISIBLE:View.GONE);
        tab.setContentDescription(count==0?"Care":"Care, "+count+(count==1?" job due":" jobs due"));
        tab.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();removeCallbacks(refresh);post(refresh);}
    @Override protected void onDetachedFromWindow(){removeCallbacks(refresh);super.onDetachedFromWindow();}
}
