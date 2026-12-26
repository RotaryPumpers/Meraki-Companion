package com.rotarypumpers.meraki;
import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.time.*;
import java.util.*;

/** Care layout uses native wrapping text and fixed-size progress pies; no text scaling or ellipsizing. */
final class CareJobsLayout {
 final Activity a; final int green=CompanionPalette.DARK_GREEN,ink=CompanionPalette.TEXT,muted=CompanionPalette.MUTED,copper=CompanionPalette.COPPER;
 CareJobsLayout(Activity a){this.a=a;}
 int dp(float n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
 TextView text(String label,float sp,int color,boolean bold){TextView t=new TextView(a);t.setText(label);t.setTextSize(sp);t.setTextColor(color);t.setTypeface(a.getResources().getFont(R.font.space_grotesk),bold?Typeface.BOLD:Typeface.NORMAL);t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);t.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);return t;}
 LinearLayout column(){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);return v;}
 LinearLayout row(){LinearLayout v=new LinearLayout(a);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
 GradientDrawable shape(int color,int border,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1.4f),border);return d;}
 LinearLayout card(LinearLayout parent,String tag){LinearLayout c=column();c.setTag(tag);c.setBackground(shape(CompanionPalette.CARD,copper,18));c.setPadding(dp(14),dp(5),dp(14),dp(5));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);parent.addView(c,lp);return c;}
 TextView pill(String title,boolean due,Runnable run){TextView t=text(title,11,due?0xffffffff:green,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(7),dp(3),dp(7),dp(3));t.setMinHeight(dp(32));t.setBackground(shape(due?green:CompanionPalette.TRACK,0,24));t.setOnClickListener(v->run.run());t.setFocusable(true);return t;}
 void divider(LinearLayout parent){View v=new View(a);v.setBackgroundColor(0xffdfe4e0);parent.addView(v,-1,dp(1));}
 static String status(CareDue.Job job,int days,boolean steam){if(job.due())return "Due today";String s=job.last()==null?"Not logged yet":"Due in "+Math.max(0,days-job.days())+" days";return steam?s+" · "+job.uses()+" of "+CareDue.STEAM_USES+" uses":s;}
 static double progress(CareDue.Job job,int days,boolean steam){return job.due()?1:Math.min(1,Math.max(job.last()==null?0:job.days()/(double)days,steam?job.uses()/(double)CareDue.STEAM_USES:0));}
 void job(LinearLayout card,String name,String status,double progress,boolean due,String button,String tag,Runnable action,Runnable extra){
  LinearLayout line=row();line.setTag("care-row-"+tag);line.setPadding(0,dp(3),0,dp(3));card.addView(line,-1,-2);
  CarePie pie=new CarePie(a,progress,due,name+" progress");pie.setTag("care-pie-"+tag);line.addView(pie,dp(30),dp(30));
  LinearLayout words=column();LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(10);p.rightMargin=dp(0);line.addView(words,p);
  TextView title=text(name,17,ink,true);title.setTag("care-name-"+tag);LinearLayout top=row();words.addView(top,-1,-2);top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView b=pill(button,due,action);b.setTag("care-action-"+tag);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-2);bp.leftMargin=dp(4);top.addView(b,bp);
  TextView info=text(status,14,due?copper:muted,false);info.setTag("care-status-"+tag);words.addView(info,-1,-2);
  if(extra!=null){words.setOnClickListener(v->extra.run());words.setFocusable(true);}

 }
}
