package com.rotarypumpers.meraki;
import android.app.Activity;
import android.view.*;
import android.widget.*;
import com.rotarypumpers.meraki.core.*;
import org.json.*;
import java.util.*;

/** Native overview for a saved shot; the existing detail actions remain available below. */
final class ShotOverview {
 interface Actions {void run(String action);}
 private final Activity a;private final RedesignUi ui;private final Actions actions;
 ShotOverview(Activity a,Actions actions){this.a=a;this.ui=new RedesignUi(a);this.actions=actions;}
 private String value(double n,int places,String unit){return Double.isFinite(n)?String.format(Locale.US,"%."+places+"f%s",n,unit):"—";}
 void show(LinearLayout root,JSONObject s,JSONObject ref){
  JSONObject recipe=s.optJSONObject("recipe"),grind=s.optJSONObject("grind_workflow");
  double yield=s.optDouble("settled_yield_g",Double.NaN),time=s.optDouble("duration_estimate_s",Double.NaN);
  double dose=grind==null?Double.NaN:grind.optDouble("settled_dose_g",Double.NaN);
  boolean measured=Double.isFinite(dose)&&dose>0;if(!measured)dose=s.optDouble("dose_target_g",Double.NaN);
  LinearLayout card=ui.card(root),row=ui.narrow()?ui.column():ui.row();card.addView(row);
  ShotRingView ring=new ShotRingView(a);
  int size=ui.narrow()?100:140;
  row.addView(ring,ui.dp(size),ui.dp(size));
  ring.update(ShotRingView.Scene.OVERVIEW,ShotDial.fraction(yield,recipe==null?Double.NaN:recipe.optDouble("yield_g")),ShotDial.fraction(time,ShotDial.timeScale(recipe)),ShotDial.window(recipe)?recipe.optDouble("time_s")/ShotDial.timeScale(recipe):0,ShotDial.window(recipe)?1:0,false,"","",false);
  ring.setContentDescription("Play saved shot");ring.setOnClickListener(v->actions.run("replay"));
  LinearLayout words=ui.column();if(ui.narrow())row.addView(words);else ui.weight(row,words,10);
  Button star=ui.button(s.optBoolean("favourite")?"★":"☆",false,()->actions.run("favourite"));
  star.setTag("shot_favourite");star.setContentDescription("Toggle favourite");row.addView(star,ui.dp(48),-2);
  words.addView(ui.label(JournalBrowse.localTime(s.optString("start_utc")),14,CompanionPalette.MUTED,false));
  words.addView(ui.label(value(yield,1," g"),29,CompanionPalette.TEXT,true));
  words.addView(ui.label(value(time,1," s"),27,CompanionPalette.TEXT,true));
  words.addView(ui.label("▶  Replay the pour",14,CompanionPalette.ACCENT,true));
  row.setOnClickListener(v->actions.run("replay"));row.setContentDescription("Replay shot");
  ShotDial.Verdict verdict=ShotDial.assess(s,ref);
  LinearLayout banner=ui.column();banner.setPadding(ui.dp(14),ui.dp(12),ui.dp(14),ui.dp(12));
  banner.setBackground(ui.shape(verdict.positive?CompanionPalette.SURFACE:0xfff6e5d8,0,18));ui.add(root,banner,10);
  banner.addView(ui.label(verdict.title,18,verdict.positive?CompanionPalette.ACCENT:CompanionPalette.WARNING,true));
  if(!verdict.hint.isEmpty()&&!verdict.hint.equals(verdict.title))banner.addView(ui.label(verdict.hint,15,CompanionPalette.TEXT,false));
  if(!verdict.favourite.isEmpty())banner.addView(ui.label(verdict.favourite,14,CompanionPalette.MUTED,false));
  LinearLayout graphCard=ui.card(root);graphCard.addView(ui.label("Cup weight, grams",16,CompanionPalette.TEXT,true));
  DialGraphView graph=new DialGraphView(a);graph.saved(s,ref);graphCard.addView(graph,-1,ui.dp(235));
  String ratio=Double.isFinite(dose)&&dose>0&&Double.isFinite(yield)?String.format(Locale.US,"1:%.2f",yield/dose):"—";
  double drip=CupFlow.firstDetectedDrip(s),boiler=s.optDouble("boiler_start_c",Double.NaN);
  JSONObject inlet=new JSONObject();try{InletFlow.describe(s,inlet);}catch(Exception ignored){}
  String[] names={measured?"Dose, weighed":"Target dose","Ratio","Grind","First drip","Boiler","Water in"};
  String water=inlet.optString("waterIn","");
  if(water.equalsIgnoreCase("unavailable")||water.isEmpty())water="—";
  else if(water.startsWith("partial"))water="Partial";
  String[] vals={value(dose,1," g"),ratio,s.has("grind_setting")?s.optString("grind_setting"):"—",value(drip,1," s"),value(boiler,1," °C"),water};
  int cols=ui.narrow()?1:3;LinearLayout line=null;
  for(int i=0;i<names.length;i++){if(i%cols==0){line=ui.row();ui.add(root,line,5);}ui.weight(line,ui.tile(names[i],vals[i]),i%cols==0?0:6);}
  LinearLayout actionsRow=ui.row();ui.add(root,actionsRow,8);
  ui.weight(actionsRow,ui.button("Compare",false,()->actions.run("compare")),0);
  ui.weight(actionsRow,ui.button("Share",false,()->actions.run("share")),6);
  root.addView(ui.button("Shot options",false,()->actions.run("more")));
 }
}
