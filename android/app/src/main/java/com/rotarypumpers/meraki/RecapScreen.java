package com.rotarypumpers.meraki;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import java.time.*;
import java.io.File;

final class RecapScreen {
 private static final int GREEN=0xff113c30,CREAM=0xfff5f0e5;
 static boolean eligible(MainActivity a){ZoneId zone=ZoneId.systemDefault();return RecapSeason.tools(RecapStats.eligibility(a.shots,LocalDate.now(zone),zone));}
 static void addInvitation(MainActivity a,LinearLayout parent){ZoneId zone=ZoneId.systemDefault();addInvitation(a,parent,LocalDate.now(zone),zone);}
 static void addInvitation(MainActivity a,LinearLayout parent,LocalDate today,ZoneId zone){
  if(!RecapSeason.journal(RecapStats.eligibility(a.shots,today,zone),today,a.getPreferences(0).getString(RecapSeason.PREF,"")))return;
  LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(a.dp(16),a.dp(12),a.dp(5),a.dp(12));row.setTag("recap-invitation");GradientDrawable bg=new GradientDrawable();bg.setColor(GREEN);bg.setCornerRadius(a.dp(20));row.setBackground(bg);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(a.dp(14),a.dp(8),a.dp(14),a.dp(8));parent.addView(row,lp);
  TextView title=new TextView(a);title.setText("Your Year to Date");title.setTextSize(20);title.setTypeface(a.face,Typeface.BOLD);title.setTextColor(CREAM);title.setPadding(0,a.dp(6),0,a.dp(6));row.addView(title,new LinearLayout.LayoutParams(0,-2,1));title.setOnClickListener(v->open(a));title.setFocusable(true);
  TextView close=new TextView(a);close.setText("×");close.setTextColor(CREAM);close.setTextSize(26);close.setGravity(Gravity.CENTER);close.setContentDescription("Dismiss Your Year to Date");close.setTag("recap-dismiss");close.setFocusable(true);row.addView(close,new LinearLayout.LayoutParams(a.dp(48),a.dp(48)));close.setOnClickListener(v->{a.getPreferences(0).edit().putString(RecapSeason.PREF,RecapSeason.season(today).toString()).apply();parent.removeView(row);});
 }
 static void open(MainActivity a){
  if(!eligible(a))return;Dialog dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar);dialog.setCancelable(true);TextView loading=new TextView(a);loading.setText("Your Year to Date");loading.setTextColor(CREAM);loading.setTextSize(24);loading.setBackgroundColor(GREEN);loading.setGravity(Gravity.CENTER);dialog.setContentView(loading);dialog.show();Window w=dialog.getWindow();if(w!=null){w.setLayout(-1,-1);w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);w.setNavigationBarColor(GREEN);}
  JSONArray shots=a.shots;ZoneId zone=ZoneId.systemDefault();LocalDate today=LocalDate.now(zone);
  new Thread(()->{try{JSONArray bags=null,recipes=null,care=null;try{bags=new BagStore(a.getFilesDir()).load();}catch(Exception ignored){}try{recipes=a.recipes.load();}catch(Exception ignored){}try{care=a.maintenance.events();}catch(Exception ignored){}
   RecapStats stats=RecapStats.compute(shots,bags,recipes,care,today,zone);a.runOnUiThread(()->{if(!dialog.isShowing()||a.isFinishing())return;FrameLayout host=new FrameLayout(a);host.setBackgroundColor(GREEN);host.setOnApplyWindowInsetsListener((v,insets)->{host.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});java.util.concurrent.atomic.AtomicBoolean sharing=new java.util.concurrent.atomic.AtomicBoolean();host.addView(new RecapStoryView(a,stats,RecapStoryView.animations(a),dialog::dismiss,()->share(a,stats,sharing)),new FrameLayout.LayoutParams(-1,-1));dialog.setContentView(host);host.requestApplyInsets();});
  }catch(Exception e){a.runOnUiThread(()->{if(dialog.isShowing()){dialog.dismiss();a.toast("Your Year to Date could not be opened.");}});}},"recap-read").start();
 }
 private static void share(MainActivity a,RecapStats stats,java.util.concurrent.atomic.AtomicBoolean sharing){if(!sharing.compareAndSet(false,true))return;new Thread(()->{try{File png=RecapShare.create(a,stats);a.runOnUiThread(()->{sharing.set(false);if(!a.isFinishing())a.startActivity(Intent.createChooser(RecapShare.intent(a,png),"Share my year"));});}catch(Exception e){a.runOnUiThread(()->{sharing.set(false);a.toast("Your Year to Date image could not be created.");});}},"recap-png").start();}
 private RecapScreen(){}
}
