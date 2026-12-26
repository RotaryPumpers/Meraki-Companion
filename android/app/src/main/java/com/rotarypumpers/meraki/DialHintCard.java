package com.rotarypumpers.meraki;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Natural-height hint card. Standard Android SP scaling and no ellipsis or line cap. */
final class DialHintCard extends LinearLayout {
 DialHintCard(Activity a,String title,String text,boolean positive){
  super(a);setOrientation(VERTICAL);RedesignUi ui=new RedesignUi(a);
  setPadding(ui.dp(14),ui.dp(10),ui.dp(14),ui.dp(10));setBackground(ui.shape(positive?0xffe1eee6:0xfff6e5d8,0,16));
  setTag("dial-hint-card");addView(label(a,title,16,true,positive?DesignBoard.GREEN:CompanionPalette.WARNING),-1,-2);
  if(!text.isEmpty()){TextView hint=label(a,text,16,false,DesignBoard.TEXT);hint.setTag("dial-hint-text");addView(hint,-1,-2);}
 }
 private static TextView label(Activity a,String text,int sp,boolean bold,int color){
  TextView v=new TextView(a);v.setText(text);v.setTextSize(sp);v.setTypeface(a.getResources().getFont(R.font.space_grotesk),bold?Typeface.BOLD:Typeface.NORMAL);v.setTextColor(color);
  v.setSingleLine(false);v.setHorizontallyScrolling(false);v.setEllipsize(null);return v;
 }
}
