package com.rotarypumpers.meraki;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Natural-height hint card. Standard Android SP scaling and no ellipsis or line cap. */
final class DialHintCard extends LinearLayout {
 private TextView change,applyButton;
 private String fullLabel;
 DialHintCard(Activity a,String title,String text,String applyLabel,Runnable apply,Runnable undo,boolean positive){
  super(a);setOrientation(VERTICAL);RedesignUi ui=new RedesignUi(a);
  setPadding(ui.dp(14),ui.dp(10),ui.dp(14),ui.dp(10));setBackground(ui.shape(positive?0xffe1eee6:0xfff6e5d8,0,16));
  setTag("dial-hint-card");addView(label(a,title,16,true,positive?DesignBoard.GREEN:CompanionPalette.WARNING),-1,-2);
  if(!text.isEmpty()){TextView hint=label(a,text,16,false,DesignBoard.TEXT);hint.setTag("dial-hint-text");addView(hint,-1,-2);}
  if(apply!=null){
   fullLabel=applyLabel;
   change=label(a,applyLabel.replaceFirst("^Apply · ",""),16,true,DesignBoard.GREEN);change.setTag("dial-hint-change");change.setVisibility(GONE);addView(change,-1,-2);
   applyButton=action(a,applyLabel,apply,"dial-hint-apply");addView(applyButton,-1,-2);
  }
  if(undo!=null)addView(action(a,"Undo",undo,"dial-hint-undo"),-1,-2);
 }
 @Override protected void onMeasure(int widthSpec,int heightSpec){
  if(applyButton!=null){
   int room=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight()-applyButton.getPaddingLeft()-applyButton.getPaddingRight();
   boolean split=applyButton.getPaint().measureText(fullLabel)>room;
   String label=split?"Apply":fullLabel;
   if(!label.contentEquals(applyButton.getText()))applyButton.setText(label);
   int visible=split?VISIBLE:GONE;if(change.getVisibility()!=visible)change.setVisibility(visible);
  }
  super.onMeasure(widthSpec,heightSpec);
 }
 private static TextView label(Activity a,String text,int sp,boolean bold,int color){
  TextView v=new TextView(a);v.setText(text);v.setTextSize(sp);v.setTypeface(a.getResources().getFont(R.font.space_grotesk),bold?Typeface.BOLD:Typeface.NORMAL);v.setTextColor(color);
  v.setSingleLine(false);v.setHorizontallyScrolling(false);v.setEllipsize(null);return v;
 }
 private static TextView action(Activity a,String text,Runnable callback,String tag){
  RedesignUi ui=new RedesignUi(a);TextView v=label(a,text,16,true,DesignBoard.GREEN);v.setGravity(Gravity.CENTER);
  v.setPadding(ui.dp(10),ui.dp(8),ui.dp(10),ui.dp(8));v.setMinHeight(ui.dp(48));
  v.setBackground(ui.shape(DesignBoard.PALE,0,24));v.setTag(tag);v.setOnClickListener(w->callback.run());return v;
 }
}
