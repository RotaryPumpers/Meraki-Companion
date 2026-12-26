package com.rotarypumpers.meraki;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A transient, nonblocking action that can remove only the entry just logged. */
final class CareUndoNotice {
    private CareUndoNotice(){}
    static void show(Activity activity,String message,Runnable undo){
        FrameLayout content=activity.findViewById(android.R.id.content);
        View previous=content.findViewWithTag("care-undo");
        if(previous!=null)content.removeView(previous);
        float density=activity.getResources().getDisplayMetrics().density;
        LinearLayout bar=new LinearLayout(activity);
        bar.setTag("care-undo");bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(CompanionPalette.TEXT);bar.setPadding((int)(16*density),0,(int)(8*density),0);
        TextView text=new TextView(activity);text.setText(message+" —");text.setTextColor(android.graphics.Color.WHITE);text.setTextSize(15);
        bar.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        Button button=new Button(activity);button.setText("Undo");button.setTag("care-undo-action");button.setMinHeight((int)(48*density));
        bar.addView(button,new LinearLayout.LayoutParams(-2,-2));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        lp.setMargins((int)(12*density),0,(int)(12*density),(int)(76*density));
        content.addView(bar,lp);
        long expires=SystemClock.uptimeMillis()+5000;
        button.setOnClickListener(v->{if(bar.getParent()==content){content.removeView(bar);if(SystemClock.uptimeMillis()<expires)undo.run();}});
        new Handler(Looper.getMainLooper()).postDelayed(()->{if(bar.getParent()==content)content.removeView(bar);},5000);
    }
}
