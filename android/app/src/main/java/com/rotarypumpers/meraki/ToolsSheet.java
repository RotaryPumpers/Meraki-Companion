package com.rotarypumpers.meraki;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.widget.*;
import java.util.function.Consumer;

/** Compact tool sheets with natural-height rows and a shared back destination. */
final class ToolsSheet {
    private final Activity owner;
    private final Dialog dialog;
    private final LinearLayout content;
    private final boolean secondary;
    private final Typeface face;

    ToolsSheet(Activity owner,String title,Runnable parent,boolean secondary) {
        this.owner=owner;
        this.secondary=secondary;
        face=owner.getResources().getFont(R.font.space_grotesk);
        dialog=new Dialog(owner);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        content=new LinearLayout(owner);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20),dp(16),dp(20),dp(16));
        GradientDrawable card = surface(Color.WHITE,16);
        card.setStroke(dp(2), CompanionPalette.CARD_BORDER);
        content.setBackground(card);
        if(parent!=null){
            footer("‹ Back",CompanionPalette.ACCENT,parent);
            dialog.setOnCancelListener(d->parent.run());
        }
        LinearLayout header=new LinearLayout(owner);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView badge=text("MC",11,CompanionPalette.ACCENT);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(surface(CompanionPalette.PALE,16));
        badge.setMinimumWidth(dp(28));badge.setMinHeight(dp(28));
        header.addView(badge,new LinearLayout.LayoutParams(-2,-2));
        TextView heading=text(title,21,CompanionPalette.TEXT);
        if(android.os.Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
        heading.setPadding(dp(9),0,0,0);
        header.addView(heading);
        content.addView(header);
        ScrollView viewport=new ScrollView(owner);
        viewport.setVerticalScrollBarEnabled(false);
        viewport.addView(content);
        dialog.setContentView(viewport);
    }

    void row(String title,String detail,boolean more,Runnable action){
        LinearLayout row=new LinearLayout(owner);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14),dp(8),dp(12),dp(8));
        row.setMinimumHeight(dp(44));
        boolean mutedRow=secondary || (more && title.equals("Advanced"));
        row.setBackground(surface(mutedRow?0xfff3f5f3:CompanionPalette.PALE,8));
        LinearLayout words=new LinearLayout(owner);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(title,16,mutedRow?CompanionPalette.MUTED:CompanionPalette.ACCENT));
        if(!detail.isEmpty())words.addView(text(detail,12,CompanionPalette.MUTED));
        row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        if(more)row.addView(text("›",20,CompanionPalette.ACCENT));
        link(row,action);
        addRow(row);
    }

    void toggle(String title,String detail,boolean checked,Consumer<Boolean> change,Runnable options){
        Switch toggle=new Switch(owner);
        toggle.setTypeface(face);
        LinearLayout row=new LinearLayout(owner);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14),dp(8),dp(12),dp(8));
        row.setBackground(surface(0xfff3f5f3,8));
        LinearLayout words=new LinearLayout(owner);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(title,16,CompanionPalette.MUTED));
        words.addView(text(detail,12,CompanionPalette.MUTED));
        link(words,options);
        row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        toggle.setContentDescription(title);
        toggle.setTextSize(14);
        toggle.setTextColor(CompanionPalette.MUTED);


        toggle.setChecked(checked);
        toggle.setOnCheckedChangeListener((b,on)->change.accept(on));
        row.addView(toggle);
        addRow(row);
    }

    void actions(String first,Runnable firstAction,String second,Runnable secondAction){
        LinearLayout buttons=new LinearLayout(owner);
        actionButton(buttons,first,firstAction,0);
        actionButton(buttons,second,secondAction,6);
        addRow(buttons);
    }

    private void actionButton(LinearLayout buttons,String label,Runnable action,int gap){
        Button button=new Button(owner);
        button.setTypeface(face);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextColor(action==null?CompanionPalette.MUTED:CompanionPalette.ACCENT);
        button.setBackground(surface(CompanionPalette.PALE,8));
        button.setEnabled(action!=null);
        if(action!=null)link(button,action);
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);
        size.leftMargin=dp(gap);
        buttons.addView(button,size);
    }

    void preferenceSwitch(String title,boolean checked,Consumer<Boolean> change){
        Switch control=new Switch(owner);
        control.setTypeface(face);
        control.setTextSize(16);
        control.setPadding(dp(14),dp(10),dp(12),dp(10));
        control.setTextColor(CompanionPalette.TEXT);
        control.setBackground(surface(CompanionPalette.SURFACE,8));
        control.setText(title);
        control.setChecked(checked);
        control.setOnCheckedChangeListener((v,on)->change.accept(on));
        addRow(control);
    }

    void footer(String label,int color,Runnable action){
        TextView v=text(label,13,color);
        v.setPadding(dp(3),dp(8),dp(3),dp(8));
        if(action!=null)link(v,action);
        content.addView(v);
    }

    TextView statusLine(String label){
        TextView v=text(label,15,CompanionPalette.TEXT);
        v.setPadding(dp(3),dp(8),dp(3),dp(8));content.addView(v);return v;
    }
    void onDismiss(Runnable action){dialog.setOnDismissListener(d->action.run());}
    private void link(android.view.View v,Runnable action){
        v.setFocusable(true);
        v.setOnClickListener(clicked->{dialog.dismiss();action.run();});
    }
    private void addRow(android.view.View v){
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2);
        size.topMargin=dp(6);
        content.addView(v,size);
    }
    private TextView text(String value,int sp,int color){
        TextView v=new TextView(owner);
        v.setText(value);v.setTextSize(sp);v.setTypeface(face);v.setTextColor(color);
        return v;
    }
    private GradientDrawable surface(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));return bg;
    }
    private int dp(int n){return Math.round(n*owner.getResources().getDisplayMetrics().density);}
    void show(){
        dialog.show();
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        int width=owner.getWindow().getDecorView().getWidth();
        w.setLayout(Math.min(dp(400),width-dp(36)),-2);
    }
}
