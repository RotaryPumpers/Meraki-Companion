package com.rotarypumpers.meraki;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Shared native components following the approved light reference. */
final class RedesignUi {
 final Activity a;final Typeface regular,bold;
 RedesignUi(Activity a){this.a=a;regular=a.getResources().getFont(R.font.space_grotesk);bold=android.os.Build.VERSION.SDK_INT>=28?Typeface.create(regular,700,false):Typeface.create(regular,Typeface.BOLD);}
 int dp(float v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
 TextView label(String s,float size,int color,boolean strong){
  TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(strong?bold:regular);
  t.setFontFeatureSettings("tnum");return t;
 }
 GradientDrawable shape(int color,int border,float radius){
  GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));
  if(border!=0)g.setStroke(Math.max(1,dp(1.5f)),border);return g;
 }
 LinearLayout column(){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);return v;}
 LinearLayout row(){LinearLayout v=new LinearLayout(a);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
 LinearLayout card(LinearLayout parent){
  LinearLayout v=column();v.setPadding(dp(14),dp(12),dp(14),dp(12));v.setBackground(shape(CompanionPalette.CARD,CompanionPalette.CARD_BORDER,22));add(parent,v,10);return v;
 }
 void add(LinearLayout p,View child,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);p.addView(child,lp);}
 void weight(LinearLayout p,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(gap);p.addView(v,lp);}
 Button button(String title,boolean primary,Runnable action){
  Button b=new Button(a);b.setAllCaps(false);b.setTypeface(bold);b.setText(title);b.setTextSize(15);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);
  b.setStateListAnimator(null);b.setElevation(0);b.setTextColor(primary?0xffffffff:CompanionPalette.DARK_GREEN);b.setPadding(dp(12),dp(6),dp(12),dp(6));
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x332a7049),shape(primary?CompanionPalette.DARK_GREEN:CompanionPalette.SURFACE,0,24),null));
  b.setOnClickListener(v->action.run());return b;
 }
 Button outlined(String title,boolean selected,Runnable action){
  Button b=button(title,false,action);b.setSelected(selected);b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x332a7049),shape(selected?CompanionPalette.SURFACE:CompanionPalette.CARD,CompanionPalette.SAGE,24),null));return b;
 }
 boolean narrow(){return false;}
 LinearLayout tile(String name, String value){
  LinearLayout v=column();v.setMinimumHeight(dp(68*a.getResources().getConfiguration().fontScale));v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(dp(10),dp(7),dp(10),dp(7));v.setBackground(shape(CompanionPalette.SURFACE,0,14));
  v.addView(label(name,13,CompanionPalette.MUTED,false));v.addView(label(value,19,CompanionPalette.TEXT,true));return v;
 }
}
