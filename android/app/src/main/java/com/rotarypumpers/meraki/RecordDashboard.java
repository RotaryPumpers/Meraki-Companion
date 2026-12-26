package com.rotarypumpers.meraki;

import android.app.Activity;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import com.rotarypumpers.meraki.core.*;
import org.json.*;
import java.util.*;

/** Record screen presentation. All values and actions come from the existing recorder. */
final class RecordDashboard {
 interface Actions {
  void action(String name,int index,JSONObject item);
  View cover(JSONObject recipe);
 }
 static final class Data {
  String ghostLabel="",hint="";
  boolean dialHistorical;
  String mode="offline",connection="Connect",message="",lastHeat="",quickText="",warning="",bagAge="";
  boolean delayed,connected,connecting,locked,canAdjust,apply,quickEnabled,motion,paired,stream,steamReminder,settled;
  double enteredGrind=Double.NaN;
  double weight=Double.NaN,time=Double.NaN,target=Double.NaN,flow=Double.NaN,water=Double.NaN,boiler=Double.NaN;
  long sampleAt;
  Sample sample;JSONObject recipe,reference,last,saved;
  JSONArray live;HeatTrace heat;String[] quickValues={"—","—","—","—"};
 }
 private final Activity a;private final LinearLayout root;private final Actions actions;
 private DesignBoard b;private Data d;private String key="";
 private ShotRingView ring;private DialGraphView graph;private TextView[] values=new TextView[5];
 private TextView number1,number2,caption1,caption2,heatMessage;
 private void act(String n,int i,JSONObject r){actions.action(n,i,r);}
 RecordDashboard(Activity a,LinearLayout root,Actions actions){this.a=a;this.root=root;this.actions=actions;}
 private String num(double n,int digits,String unit){return Double.isFinite(n)?String.format(Locale.US,"%."+digits+"f%s",n,unit):"—";}
 private String title(){return switch(d.mode){case "offline"->"Record";case "heat"->"Warming up";case "grind"->"Grinding";case "held"->"Ground";case "brew"->"Brewing";case "tare"->"Waiting for tare";case "drips"->"Final drips";case "saved"->ShotStatus.savedTitle(d.saved);default->"Ready";};}
 private CharSequence big(double n,String unit){
  String v=num(n,1,"");android.text.SpannableString s=new android.text.SpannableString(v+unit);
  s.setSpan(new android.text.style.RelativeSizeSpan(.45f),v.length(),s.length(),0);
  s.setSpan(new android.text.style.ForegroundColorSpan(DesignBoard.MUTED),v.length(),s.length(),0);return s;
 }
 private void number(int i,boolean first,String value,String caption,int color){
  ApprovedGeometry.Item g=b.g(i);
  TextView n=b.text(value,44,DesignBoard.TEXT,true,Gravity.CENTER);b.item(i,n);
  TextView cap=b.text(caption,19,color,true,Gravity.CENTER);b.place(cap,g.x(),g.y()+g.h()+1,g.w(),26);if(first)caption1=cap;else caption2=cap;
  if(first)number1=n;else number2=n;
 }
 private void graph(int i,DialGraphView.Mode mode,String caption,String legend){
  ApprovedGeometry.Item g=b.g(i);
  int ci=switch(b.scene){case 2->9;case 3->6;case 4->6;case 5->7;default->-1;};
  if(ci>=0){ApprovedGeometry.Item card=b.g(ci);
   b.txt(caption,18,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,card.x()+14,card.y()+4,card.w()-28,Math.max(23,g.y()-card.y()-5));
  }
  graph=new DialGraphView(a);if(b.scene==5)graph.compactSaved();
  if(!legend.isEmpty()&&mode==DialGraphView.Mode.BREW){
   LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
   box.addView(graph,new LinearLayout.LayoutParams(-1,0,1));
   box.addView(b.text(legend,GhostSettings.NO_GHOST.equals(legend)?12:15,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL),new LinearLayout.LayoutParams(-1,b.ui.dp(20)));
   b.ring(i,box);
  }else b.ring(i,graph);
 }
 private void tile(int i,String label,String value,int color){
  FrameLayout box=new FrameLayout(a);box.setBackground(b.ui.shape(DesignBoard.PALE,0,12));
  LinearLayout col=new LinearLayout(a);col.setOrientation(LinearLayout.VERTICAL);col.setGravity(Gravity.CENTER_VERTICAL);
  col.setPadding(b.ui.dp(9),0,b.ui.dp(6),0);box.addView(col,-1,-1);
  TextView caption=b.text(color==0?label:"●  "+label,16.5f,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL);
  if(color!=0){android.text.SpannableString span=new android.text.SpannableString("●  "+label);span.setSpan(new android.text.style.ForegroundColorSpan(color),0,1,0);caption.setText(span);}
  col.addView(caption,-1,b.ui.dp(22));
  TextView v=b.text(value,21,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL);col.addView(v,-1,b.ui.dp(26));b.item(i,box);values[b.scene==4?i-6:i-6]=v;
 }
 private void recipe(){
  if(d.recipe==null){
   b.card(9);ApprovedGeometry.Item g=b.g(9);b.txt("Choose a recipe",23,DesignBoard.GREEN,true,Gravity.CENTER,g.x()+12,g.y()+10,g.w()-24,32);
   View hit=new View(a);hit.setOnClickListener(v->act("recipes",0,null));b.place(hit,g.x()+12,g.y()+10,g.w()-24,32);
   TextView grind=b.text("Grind "+(Double.isFinite(d.enteredGrind)?GrindSteps.format(d.enteredGrind):"—")+" · Enter",16,DesignBoard.GREEN,true,Gravity.CENTER);grind.setOnClickListener(v->act("grind-entry",0,null));b.place(grind,g.x()+12,g.y()+45,g.w()-24,36);return;
  }
  JSONObject r=d.recipe;b.card(9);
  b.txt(r.optString("name"),23,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,610,339,30);
  View photo=actions.cover(r);b.item(10,photo);
  String targets=RecipeCardLabels.doseYield(r)+" · "+RecipeCardLabels.tiles(r)[4]+" · grind "+RecipeCardLabels.tiles(r)[3];
  TextView grindTarget=b.text(targets,16.5f,DesignBoard.TEXT,false,Gravity.CENTER_VERTICAL);android.text.SpannableString editableTargets=new android.text.SpannableString(targets);editableTargets.setSpan(new android.text.style.UnderlineSpan(),targets.lastIndexOf("grind "),targets.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);grindTarget.setText(editableTargets);grindTarget.setContentDescription(targets+" · Edit grind setting");grindTarget.setOnClickListener(v->act("grind-entry",0,r));b.place(grindTarget,80,646,286,25);
  String bag="";String age=d.bagAge;
  b.txt(age.isEmpty()?bag:age,16.5f,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,80,671,208,24);
  TextView change=b.text("Change",19,DesignBoard.GREEN,true,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
  change.setOnClickListener(v->act("recipes",0,null));b.place(change,285,671,82,24);
  TextView next=b.text(d.apply?"Machine targets differ · Apply":d.quickText.isEmpty()?"Next shot only":d.quickText,16.5f,d.apply?DesignBoard.GREEN:DesignBoard.MUTED,d.apply,Gravity.CENTER_VERTICAL);
  if(d.apply)next.setOnClickListener(v->act("apply",0,r));b.place(next,28,701,243,25);
  TextView reset=b.text("Reset",19,d.quickText.isEmpty()?0xffa9b9af:DesignBoard.GREEN,true,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
  reset.setEnabled(!d.quickText.isEmpty());reset.setOnClickListener(v->act("reset",0,null));b.place(reset,288,701,79,25);
  String[] labels={"Dose","Yield","Temp","Pre-inf."};
  for(int n=0;n<4;n++){final int k=n;String v=d.quickValues[n].replace(".0 g"," g");b.quick(11+n,labels[n],v,d.quickEnabled,()->act("quick",k,null));}
 }
 private void rebuild(){
  ShotRingView before=ring;root.removeAllViews();ring=null;graph=null;number1=number2=caption1=caption2=heatMessage=null;values=new TextView[5];
  int scene=switch(d.mode){case "heat"->2;case "grind","held"->3;case "brew","tare","drips"->4;case "saved"->5;default->1;};
  b=new DesignBoard(a,scene,scene==3||scene==4?854:790);
  if(scene==5){
   ScrollView scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);scroll.addView(b,new android.widget.FrameLayout.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
  }else root.addView(b,new LinearLayout.LayoutParams(-1,-1));
  b.header(title(),0,1,scene==1||scene==2||scene==5?2:-1,
   d.connected?"●  Connected":d.connecting?"Cancel":"Connect",()->act(d.connected||d.connecting?"disconnect":"connect",0,null),()->act("settings",0,null));
  int hero=scene<=2||scene==5?3:2,ri=scene<=2||scene==5?4:3;b.card(hero);
  ring=new ShotRingView(a);ring.continueFrom(before);
  if(d.delayed||!d.warning.isEmpty()){
   ApprovedGeometry.Item g=b.g(ri);ring.setTag("approved:"+scene+":"+ri);
   b.place(ring,g.x(),g.y()+28,g.w(),Math.max(1,g.h()-28));
   b.txt(d.warning.isEmpty()?"Delayed data · values held":d.warning,16,CompanionPalette.WARNING,true,Gravity.CENTER,g.x(),g.y(),g.w(),26);
   if(!d.warning.isEmpty()){View hit=new View(a);hit.setContentDescription(d.warning+". Open machine status");hit.setOnClickListener(v->act("warning",0,null));b.place(hit,g.x(),g.y()-8,g.w(),46);}
  }else b.ring(ri,ring);
  if(scene==1&&d.mode.equals("offline")&&!d.paired){
   TextView scan=b.text("Scan pairing code",16,DesignBoard.GREEN,true,Gravity.CENTER);
   scan.setBackground(b.ui.shape(DesignBoard.PALE,0,24));scan.setOnClickListener(v->act("scan",0,null));b.place(scan,104,453,187,36);
  }
  if(scene==1||scene==2){
   boolean offline=scene==1&&d.mode.equals("offline");
   if(offline&&d.message.length()>30)notice(d.message,d.paired?458:495);
   else b.label(5,scene==2?d.lastHeat:offline?d.message:"Grind when you’re ready",22,DesignBoard.TEXT,true,Gravity.CENTER);
   heatMessage=(TextView)b.findViewWithTag("approved:"+scene+":5");
   if(scene==2||d.connected){
    int[] colors={CompanionPalette.COPPER,CompanionPalette.ACCENT,CompanionPalette.SLATE};
    for(int i=0;i<3;i++)tile(6+i,new String[]{"Brew","Group","Steam"}[i],"—",colors[i]);
   }
   if(scene==2){b.card(9);graph(10,DialGraphView.Mode.HEAT,"Boiler temperatures","");}
   else recipe();
  }else if(scene==3||scene==4){
   number(4,true,"","",CompanionPalette.WARNING);number(5,false,"","",CompanionPalette.ACCENT);
   b.card(6);graph(7,scene==3?DialGraphView.Mode.GRIND:DialGraphView.Mode.BREW,scene==3?"Dose, grams":"Cup weight, g",scene==3?"Dashed: target":d.ghostLabel);
   if(scene==4)for(int i=0;i<3;i++)tile(8+i,new String[]{"Cup flow","Water in","Boiler"}[i],"—",0);
  }else{
   number(5,true,"","",CompanionPalette.WARNING);number(6,false,"","",CompanionPalette.ACCENT);
   if(DialHintSettings.enabled(a)&&!d.hint.isEmpty()){
    b.flowSection(new DialHintCard(a,d.dialHistorical?"Dial-in history":"Dial-in hint",d.hint,false),14,385,367,65);
   }else{
    String status=ShotStatus.notice(d.saved);
    // Short-event status is already the page title.
    if(status.equals("Short event saved"))status="";
    b.compactSection(status.isEmpty()?null:b.text(status,18,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL),14,385,367,65);
   }
   b.card(7);graph(8,DialGraphView.Mode.BREW,"Your shot",d.ghostLabel);
   if(ShotStatus.canRate(d.saved)){
    b.label(9,"How did it taste?",18,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL);
    for(int i=0;i<3;i++){String taste=new String[]{"Sour","Balanced","Bitter"}[i];b.button(10+i,taste,true,()->{JSONObject s=withTaste(d.saved,taste);act("taste",0,s);});}
    b.button(13,d.saved!=null&&d.saved.optBoolean("favourite")?"★ Favourite":"☆ Favourite",false,()->act("favourite",0,d.saved));
    View details=b.button(14,"Shot details",false,()->act("details",0,d.saved));details.setBackground(b.ui.shape(DesignBoard.GREEN,0,24));((TextView)details).setTextColor(Color.WHITE);
   }else {View details=b.button(14,"Shot details",false,()->act("details",0,d.saved));details.setBackground(b.ui.shape(DesignBoard.GREEN,0,24));((TextView)details).setTextColor(Color.WHITE);}
  }
 }
 /** A connection message: the first sentence as a heading, the rest on as many lines as it needs. */
 private void notice(String message,int y){
  int dot=message.indexOf(". ");String head=dot<0?message:message.substring(0,dot+1),rest=dot<0?"":message.substring(dot+2);
  if(head.length()>44){head="Not connected";rest=message;}
  b.itemAt(5,b.text(head,20,DesignBoard.TEXT,true,Gravity.CENTER),28,y,339,28);
  TextView body=b.text(rest,16.5f,DesignBoard.MUTED,false,Gravity.CENTER_HORIZONTAL|Gravity.TOP);
  body.setSingleLine(false);body.setMaxLines(8);
  int size=Math.round(DesignBoard.pixels(a,16.5f)),least=Math.round(DesignBoard.pixels(a,12));
  body.setAutoSizeTextTypeUniformWithConfiguration(least,size,1,android.util.TypedValue.COMPLEX_UNIT_PX);
  b.place(body,28,y+30,339,590-y-30);
 }
 private JSONObject withTaste(JSONObject s,String taste){try{return new JSONObject(s.toString()).put("new_taste",taste);}catch(Exception e){return s;}}
 void render(Data data){
  d=data;String k=DialHintSettings.enabled(a)+"|"+ShotStatus.notice(d.saved)+"|"+d.enteredGrind+"|"+d.ghostLabel+"|"+d.hint+"|"+d.dialHistorical+"|"+d.mode+"|"+d.connected+"|"+d.connecting+"|"+d.paired+"|"+d.delayed+"|"+d.connection+"|"+d.message+"|"+d.apply+"|"+d.warning+"|"+d.quickEnabled+"|"+d.quickText+"|"+(d.recipe==null?"":d.recipe.optString("id")+"/"+d.recipe.optString("grind"))+"|"+Arrays.toString(d.quickValues)+"|"+(d.saved==null?"":d.saved.optString("start_utc")+d.saved.optString("taste")+d.saved.optBoolean("favourite"));
  if(!key.equals(k)){key=k;rebuild();}
  if(ring==null)return;
  boolean grind=d.mode.equals("grind")||d.mode.equals("held"),heat=d.mode.equals("heat"),brew=Set.of("brew","drips","tare","saved").contains(d.mode);
  double o=ShotTargets.fraction(d.weight,d.target),i=ShotTargets.fraction(d.time,ShotTargets.timeScale(d.recipe));
  double lo=ShotTargets.window(d.recipe)?d.recipe.optDouble("time_s")/ShotTargets.timeScale(d.recipe):0,hi=ShotTargets.window(d.recipe)?1:0;
  ShotRingView.Scene scene=heat?ShotRingView.Scene.HEAT:grind?ShotRingView.Scene.GRIND:brew?ShotRingView.Scene.BREW:d.mode.equals("offline")?ShotRingView.Scene.EMPTY:ShotRingView.Scene.READY;
  if(heat&&d.sample!=null){o=d.sample.registers[62]/100.;i=d.sample.registers[63]/100.;lo=hi=0;}
  ring.update(scene,o,i,lo,hi,d.stream,heat?num(d.time,0,""):"",heat?"seconds":"",d.motion);
  if(number1!=null){number1.setText(big(d.weight," g"));number2.setText(big(d.time," s"));
   if(caption1!=null){caption1.setText("of "+num(d.target,0," g"));caption2.setText(grind?(d.mode.equals("held")?d.settled?"settled dose":"ground":"grinding"):ShotTargets.window(d.recipe)?"aim "+RecipeCardLabels.tiles(d.recipe)[2]:"");}}
  if(heat&&heatMessage!=null)heatMessage.setText(d.lastHeat);
  if(d.sample!=null&&b.scene<=2){int[] regs={41,42,47};for(int n=0;n<3;n++)if(values[n]!=null)values[n].setText(num(d.sample.registers[regs[n]]/10.,1,"°"));}
  if(b.scene==4){double[] stats={d.flow,d.water,d.boiler};String[] units={" g/s"," ml/s","°"};for(int n=0;n<3;n++)if(values[2+n]!=null)values[2+n].setText(num(stats[n],1,units[n]));}
  if(graph!=null){if(heat)graph.heat(d.heat);else if(d.mode.equals("saved")&&d.saved!=null)graph.saved(d.saved,d.reference);else graph.live(grind?DialGraphView.Mode.GRIND:DialGraphView.Mode.BREW,d.live,Double.NaN,d.recipe,d.reference);}
 }
}
