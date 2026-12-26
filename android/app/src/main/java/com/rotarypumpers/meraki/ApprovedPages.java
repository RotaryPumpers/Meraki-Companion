package com.rotarypumpers.meraki;
import android.app.Activity;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import com.rotarypumpers.meraki.core.*;
import org.json.*;
import java.util.*;

/** Native content for the approved journal, recipe and care screens. */
final class ApprovedPages {
 interface Actions {void run(String action,JSONObject item);View cover(JSONObject item);View thumbnail(JSONObject item);String bag(JSONObject item);}
 private final Activity a;private final Actions actions;
 ApprovedPages(Activity a,Actions actions){this.a=a;this.actions=actions;}
 private void act(String n,JSONObject r){actions.run(n,r);}
 private static String value(double n,int digits,String unit){return Double.isFinite(n)?String.format(Locale.US,"%."+digits+"f%s",n,unit):"—";}
 private static String time(JSONObject s){String t=JournalBrowse.localTime(s.optString("start_utc"));int i=t.lastIndexOf(" · ");return i<0?t:t.substring(i+3);}
 private static String detailTime(JSONObject s){
  try{java.time.LocalDate day=java.time.Instant.parse(s.optString("start_utc")).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
   String label=day.equals(java.time.LocalDate.now())?"Today":day.equals(java.time.LocalDate.now().minusDays(1))?"Yesterday":day.toString();return label+", "+time(s);
  }catch(Exception e){return time(s);}
 }
 private void click(View v,String action,JSONObject item){v.setOnClickListener(w->act(action,item));}
 private void header(DesignBoard b,String title,int titleIndex,int gear){
  b.label(titleIndex,title,27,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL);
  if(gear>=0)b.gear(gear,()->act("settings",null));
 }
 private void icon(DesignBoard b,int index,int resource,String desc,String action){
  ImageButton v=new ImageButton(a);v.setImageResource(resource);v.setColorFilter(CompanionPalette.ACCENT);
  v.setBackgroundColor(Color.TRANSPARENT);v.setPadding(b.ui.dp(8),b.ui.dp(8),b.ui.dp(8),b.ui.dp(8));v.setContentDescription(desc);click(v,action,null);b.item(index,v);
 }
 private void tile(DesignBoard b,int i,String name,String val){tile(b,i,name,val,"");}
 private void tile(DesignBoard b,int i,String name,String val,String note){
  FrameLayout box=new FrameLayout(a);box.setBackground(b.ui.shape(DesignBoard.PALE,0,12));
  LinearLayout col=new LinearLayout(a);col.setOrientation(LinearLayout.VERTICAL);col.setGravity(Gravity.CENTER_VERTICAL);
  col.setPadding(b.ui.dp(9),0,b.ui.dp(5),0);box.addView(col,-1,-1);
  col.addView(b.text(name,note.isEmpty()?16.5f:14,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL),-1,b.ui.dp(note.isEmpty()?22:18));
  col.addView(b.text(val,note.isEmpty()?21:18,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL),-1,b.ui.dp(note.isEmpty()?26:19));
  if(!note.isEmpty())col.addView(b.text(note,11,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL),-1,b.ui.dp(15));b.item(i,box);
 }
 DesignBoard shots(JSONArray shots,JSONObject recipe,int filter,boolean oldest,String query,int limit){
  JSONArray visible=JournalBrowse.select(shots,query,filter,oldest);
  List<JSONObject> dial=ShotTargets.dialingIn(recipe,shots);boolean dialing=dial.size()>=3;
  // Without the Dialing in card, the list begins where the card would be.
  JournalRows list=new JournalRows(visible,limit,ApprovedGeometry.SCREENS[6][dialing?8:6].y());
  DesignBoard b=new DesignBoard(a,6,Math.max(790,list.end+8));header(b,"Your shots",0,2);icon(b,1,R.drawable.search_icon,"Search, sort and share shots","shot-search");
  for(int i=0;i<3;i++){final int f=i;View button=b.button(3+i,new String[]{"All shots","Favourites","Complete"}[i],i!=filter,()->act("filter-"+f,null));if(i==filter)button.setBackground(b.ui.shape(DesignBoard.GREEN,0,24));if(button instanceof TextView&&i==filter)((TextView)button).setTextColor(Color.WHITE);}
  if(dialing){
   b.card(6);
   int hits=0;for(JSONObject sample:dial){double t=sample.optDouble("duration_estimate_s");if(t>=recipe.optDouble("time_s")&&t<=recipe.optDouble("time_max_s"))hits++;}
   b.txt(new RecipeOrganization.Window(hits,dial.size()).label(),13,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,150,339,35);
   b.ring(7,new DialingInView(a,recipe,shots));
  }
  int[] cardTags={9,10,12,13,14},headingTags={8,11};int headings=0;
  for(int j=0;j<list.rows.size();j++){
   JournalRows.Row row=list.rows.get(j);JSONObject s=row.shot;int y=row.y;
   if(row.heading!=null){
    TextView heading=b.text(row.heading,18,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL);
    if(headings<headingTags.length)b.itemAt(headingTags[headings],heading,14,row.headingY,367,23);else b.place(heading,14,row.headingY,367,23);
    headings++;
   }
   View bg=b.shape(android.graphics.Color.TRANSPARENT,0,0);bg.setContentDescription("Open shot: "+JournalBrowse.name(s));click(bg,"details",s);
   if(j<cardTags.length)b.itemAt(cardTags[j],bg,14,y,367,JournalRows.CARD);else b.place(bg,14,y,367,JournalRows.CARD);
   View line=b.shape(CompanionPalette.LINE,0,0);b.place(line,14,y+JournalRows.CARD,367,1);
   b.place(new ShotStatusView(a,ShotStatus.complete(s)),26,y+16,30,30);
   b.place(b.text(JournalBrowse.name(s),19,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL).name(.7f,s.optBoolean("favourite")?"  ★":""),69,y+5,205,26);
   String result=ShotDose.manual(s)?"Entered by hand":ShotStatus.journalLabel(s);
   String prefix=ShotDose.manual(s)?"":time(s)+" · ";if(ShotDose.manual(s))result="Entered by hand · "+time(s);else if(MerakiPlusImport.isPlus(s))result="Meraki+ · "+result;TextView subtitle=b.text(prefix+result,16,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL);
   android.text.SpannableString styled=new android.text.SpannableString(prefix+result);
   styled.setSpan(new android.text.style.ForegroundColorSpan(ShotStatus.complete(s)?DesignBoard.MUTED:CompanionPalette.WARNING),prefix.length(),styled.length(),0);
   subtitle.setText(styled);b.place(subtitle,69,y+31,213,24);
   b.txt(value(s.optDouble("settled_yield_g",Double.NaN),1," g"),19,DesignBoard.TEXT,true,Gravity.RIGHT|Gravity.CENTER_VERTICAL,284,y+4,85,27);
   b.txt(value(s.optDouble("duration_estimate_s",Double.NaN),1," s"),16,DesignBoard.MUTED,false,Gravity.RIGHT|Gravity.CENTER_VERTICAL,284,y+32,85,24);
  }
  if(visible.length()==0)b.txt(shots.length()==0?"Your saved shots will appear here.":"No matching shots",18,DesignBoard.MUTED,false,Gravity.CENTER,14,list.end+12,367,48);
  return b;
 }
 private TextView metric(DesignBoard b,double n,String unit){
  String v=value(n,1,"");TextView t=b.text(v+unit,34,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL);
  android.text.SpannableString span=new android.text.SpannableString(v+unit);
  span.setSpan(new android.text.style.RelativeSizeSpan(.45f),v.length(),span.length(),0);
  span.setSpan(new android.text.style.ForegroundColorSpan(DesignBoard.MUTED),v.length(),span.length(),0);t.setText(span);return t;
 }
 DesignBoard details(JSONObject s,JSONObject ref){return details(s,ref,ref==null?"":new GhostShot.Reference(ref,ref.optBoolean("favourite")).label,new JSONArray());}
 DesignBoard details(JSONObject s,JSONObject ref,String ghostLabel,JSONArray all){return details(s,ref,ghostLabel,all,DialIn.assess(s,all));}
 DesignBoard details(JSONObject s,JSONObject ref,String ghostLabel,JSONArray all,DialIn.Advice advice){return details(s,ref,ghostLabel,all,advice,false);}
 DesignBoard details(JSONObject s,JSONObject ref,String ghostLabel,JSONArray all,DialIn.Advice advice,boolean currentHint){
  DesignBoard b=new DesignBoard(a,7,840);
  b.item(0,b.text(JournalBrowse.name(s),23,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL).name(.7f,""));b.gear(1,()->act("settings",null));
  ImageButton back=new ImageButton(a);back.setImageResource(R.drawable.chevron_back);back.setColorFilter(DesignBoard.GREEN);back.setBackgroundColor(Color.TRANSPARENT);back.setPadding(b.ui.dp(5),b.ui.dp(5),b.ui.dp(5),b.ui.dp(5));back.setContentDescription("Back to shots");click(back,"shots",null);b.place(back,14,43,30,40);
  b.card(2);b.txt(detailTime(s),17,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,154,106,204,25);
  JSONObject r=s.optJSONObject("recipe");boolean window=ShotTargets.window(r);double timeScale=ShotTargets.timeScale(r);
  double target=s.optDouble("yield_target_g",r==null?Double.NaN:r.optDouble("yield_g",Double.NaN));
  ShotRingView ring=new ShotRingView(a);ring.update(ShotRingView.Scene.OVERVIEW,ShotTargets.fraction(s.optDouble("settled_yield_g"),target),ShotTargets.fraction(s.optDouble("duration_estimate_s"),timeScale),window?r.optDouble("time_s")/timeScale:0,window?1:0,true,"","",false);
  b.ring(3,ring);click(ring,"replay",s);ring.setContentDescription("Replay shot");
  b.item(4,metric(b,s.optDouble("settled_yield_g",Double.NaN)," g"));
  b.item(5,metric(b,s.optDouble("duration_estimate_s",Double.NaN)," s"));
  b.button(6,s.optBoolean("favourite")?"★":"☆",false,()->act("favourite",s));
  if(DialHintSettings.enabled(a)&&!advice.text.isEmpty()){
   b.flowSection(new DialHintCard(a,currentHint?"Dial-in hint":"Dial-in history",advice.text,false),14,232,367,62);
  }else{
   String status=ShotStatus.notice(s);
   b.compactSection(status.isEmpty()?null:b.text(status,18,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL),14,232,367,62);
  }
  b.card(7);b.txt("Cup weight, g",18,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,307,160,30);
  
  DialGraphView graph=new DialGraphView(a);graph.saved(s,ref);graph.detail();
  if(ref!=null||GhostSettings.NO_GHOST.equals(ghostLabel)){
   LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
   box.addView(graph,new LinearLayout.LayoutParams(-1,0,1));
   box.addView(b.text(ghostLabel,GhostSettings.NO_GHOST.equals(ghostLabel)?12:15,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL),new LinearLayout.LayoutParams(-1,b.ui.dp(22)));
   b.ring(8,box);
  }else b.ring(8,graph);
  double dose=ShotDose.forRatio(s);
  JSONObject inlet=new JSONObject();try{InletFlow.describe(s,inlet);}catch(Exception ignored){}
  double yield=s.optDouble("settled_yield_g",Double.NaN);String water=inlet.optString("waterIn","");

  String[] names={"Dose","Ratio","Grind","First drip","Boiler","Water in"};
  String[] vals={ShotDose.label(s),dose>0&&Double.isFinite(yield)?String.format(Locale.US,"1:%.2f",yield/dose):"—",com.rotarypumpers.meraki.core.GrindSteps.format(s.optDouble("grind_setting")),value(CupFlow.firstDetectedDrip(s),1," s"),value(s.optDouble("boiler_start_c",Double.NaN),1,"°"),water};
  for(int i=0;i<5;i++)tile(b,9+i,names[i],vals[i]);
  if(!water.isEmpty())tile(b,14,names[5],water,inlet.optString("waterInNote"));
  for(int i=0;i<3;i++){String n=new String[]{"Compare","Share","More"}[i];b.button(15+i,n,false,()->act(n.toLowerCase(Locale.ROOT),s));}
  JSONObject temps=null;try{temps=ShotTemperatures.calculate(s);}catch(Exception ignored){}
  b.place(b.shape(DesignBoard.CARD,CompanionPalette.CARD_BORDER,20),14,735,367,105);
  b.txt("Shot temperatures",18,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,739,339,25);
  String boiler=ShotTemperatures.describe(temps,"brew_boiler"),group=ShotTemperatures.describe(temps,"group");
  b.txt("Brew boiler  "+(boiler.isEmpty()?"—":boiler),16,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,28,767,339,29);
  b.txt("Group head  "+(group.isEmpty()?"—":group),16,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,28,797,339,29);
  return b;
 }
 static int swatch(JSONObject r){
  return switch(r.optString("home_color","standard")){
   case "steel_blue" -> 0xff28596b;case "dark_purple" -> 0xff4c4368;
   case "standard" -> 0xff79391e;default -> RecipeBackground.homeColor(r);
  };
 }
 DesignBoard recipes(List<JSONObject> list,JSONObject featured,JSONObject selected){return recipes(list,featured,selected,null,null,false);}
 DesignBoard recipes(List<JSONObject> list,JSONObject featured,JSONObject selected,JSONObject shot,DialIn.Advice advice,boolean currentHint){
  List<JSONObject> others=new ArrayList<>();for(JSONObject r:list)if(featured==null||!featured.optString("id").equals(r.optString("id")))others.add(r);
  // The first three rows use the approved positions. Further rows continue at the same distance.
  ApprovedGeometry.Item last=ApprovedGeometry.SCREENS[8][17];int pitch=last.h()+8;
  DesignBoard b=new DesignBoard(a,8,featured==null?285:427);header(b,"Recipes",0,3);
  b.pill(1,"+ New",()->act("new",null));b.pill(2,"⋯",()->act("library",null));
  if(featured!=null){
   boolean next=selected!=null&&selected.optString("id").equals(featured.optString("id"));
   b.card(4);View cover=actions.cover(featured);b.item(5,cover);
   TextView badge=b.text(next?"Your next shot":"Recipe preview",16,next?Color.WHITE:DesignBoard.GREEN,true,Gravity.CENTER);
   badge.setBackground(b.ui.shape(next?DesignBoard.GREEN:DesignBoard.PALE,0,16));b.place(badge,116,111,133,28);
   TextView title=b.text(featured.optString("name"),23,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL);
   title.setSingleLine(false);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);b.place(title,116,142,205,57);title.setContentDescription("Open recipe: "+featured.optString("name"));click(title,"feature",featured);
   options(b,featured,334,104);
   b.txt(actions.bag(featured),16.5f,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,116,199,251,27);
   String[] names={"Dose","Yield","Time","Grind","Temp","Pre-inf."},v=RecipeCardLabels.tiles(featured);
   for(int i=0;i<6;i++)tile(b,6+i,names[i],v[i]);
   b.button(12,next?"Apply to machine":"Use recipe",false,()->act("apply",featured));b.button(13,"Edit",false,()->act("edit",featured));
   View apply=b.findViewWithTag("approved:8:12");apply.setBackground(b.ui.shape(DesignBoard.GREEN,0,24));((TextView)apply).setTextColor(Color.WHITE);
  }else b.txt("No recipes to show. Tap + New to add one.",18,DesignBoard.MUTED,false,Gravity.CENTER,14,230,367,48);
  if(DialHintSettings.enabled(a)&&shot!=null&&advice!=null&&!advice.text.isEmpty()){
   b.flowSection(new DialHintCard(a,currentHint?"Dial-in hint":"Dial-in history",advice.text,false),14,427,367,0);
  }
  return b;
 }
 private void options(DesignBoard b,JSONObject r,int x,int y){
  TextView more=b.text("⋯",22,DesignBoard.MUTED,true,Gravity.CENTER);more.setContentDescription("Options for "+r.optString("name"));click(more,"recipe-options",r);b.place(more,x,y,43,46);
 }
}
