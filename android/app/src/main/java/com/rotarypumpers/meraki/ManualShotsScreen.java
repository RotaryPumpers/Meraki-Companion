package com.rotarypumpers.meraki;
import android.app.*;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.io.IOException;
import com.rotarypumpers.meraki.core.*;

/** Editing local shot summaries only. All journal writes use the activity's existing lock. */
final class ManualShotsScreen {
 private ManualShotsScreen(){}
 static JSONObject find(MainActivity a,String id)throws IOException{
  for(int i=0;i<a.shots.length();i++){JSONObject s=a.shots.optJSONObject(i);if(s!=null&&id.equals(s.optString("start_utc")))return s;}
  throw new IOException("Shot no longer exists");
 }
 static void save(MainActivity a,String oldId,JSONObject shot)throws Exception{
  ManualShot.validate(shot);
  synchronized(a){
   JSONObject old=oldId==null?null:find(a,oldId);
   if(old!=null&&!ShotDose.manual(old))throw new IOException("Recorded shots cannot be edited");
   String id=shot.getString("start_utc");
   List<JSONObject> list=new ArrayList<>();
   for(int i=0;i<a.shots.length();i++){JSONObject row=a.shots.getJSONObject(i);String key=row.getString("start_utc");if(key.equals(oldId))continue;if(Instant.parse(key).equals(Instant.parse(id)))throw new IOException("A shot already has this date and time");list.add(row);}
   if(old!=null&&old.optBoolean("favourite"))shot.put("favourite",true);
   list.add(shot);list.sort(Comparator.comparing(x->Instant.parse(x.optString("start_utc"))));
   JSONArray before=a.shots,after=new JSONArray(list);a.store.save(after);
   try{a.usage.editManual(oldId,shot);}catch(Exception e){a.store.save(before);throw e;}
   a.shots=after;a.dashboardSavedFor=null;a.dashboardRefKey="";a.recordReferenceKey="";
  }
 }
 static void enteredDose(MainActivity a,String id,Double value)throws Exception{
  synchronized(a){
   JSONObject old=find(a,id);if(ShotDose.manual(old)||Double.isFinite(ShotDose.measured(old)))throw new IOException("This shot already has a recorded dose or is a manual entry");
   if(value!=null&&!ShotDose.valid(value))throw new IOException("Enter a positive dose in grams");
   JSONArray next=new JSONArray(a.shots.toString());
   for(int i=0;i<next.length();i++){JSONObject s=next.getJSONObject(i);if(id.equals(s.optString("start_utc"))){if(value==null)s.remove("entered_dose_g");else s.put("entered_dose_g",value);}}
   a.store.save(next);a.shots=next;a.dashboardSavedFor=null;
   if(a.dashboardSaved!=null&&id.equals(a.dashboardSaved.optString("start_utc")))a.dashboardSaved=find(a,id);
  }
 }
 private static LinearLayout panel(MainActivity a){LinearLayout p=new LinearLayout(a);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(a.dp(18),a.dp(8),a.dp(18),a.dp(12));return p;}
 private static EditText number(MainActivity a,LinearLayout p,String label,double n){
  p.addView(a.text(label,14,MainActivity.FG));EditText e=new EditText(a);e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
  if(Double.isFinite(n))e.setText(java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString());p.addView(e);return e;
 }
 private static double value(EditText e,boolean required){String t=e.getText().toString().trim();if(t.isEmpty()&&!required)return Double.NaN;double v=Double.parseDouble(t);if(!Double.isFinite(v))throw new IllegalArgumentException("Enter a finite number");return v;}
 static void edit(MainActivity a,JSONObject original){
  try{
   boolean existing=original!=null;if(existing&&!ShotDose.manual(original))return;
   String oldId=existing?original.getString("start_utc"):null;LinearLayout p=panel(a);ScrollView scroll=new ScrollView(a);scroll.addView(p);
   ZonedDateTime when=existing?Instant.parse(oldId).atZone(ZoneId.systemDefault()):ZonedDateTime.now();
   final ZonedDateTime[] chosen={when};
   Button date=a.button("",()->{}),time=a.button("",()->{});
   Runnable update=()->{date.setText(chosen[0].format(DateTimeFormatter.ofPattern("MMM d, yyyy")));time.setText(chosen[0].format(DateTimeFormatter.ofPattern("h:mm:ss a")));};
   update.run();date.setOnClickListener(v->new DatePickerDialog(a,(picker,y,m,d)->{chosen[0]=chosen[0].with(java.time.LocalDate.of(y,m+1,d));update.run();},chosen[0].getYear(),chosen[0].getMonthValue()-1,chosen[0].getDayOfMonth()).show());
   time.setOnClickListener(v->new TimePickerDialog(a,(picker,h,m)->{chosen[0]=chosen[0].withHour(h).withMinute(m).withSecond(0).withNano(0);update.run();},chosen[0].getHour(),chosen[0].getMinute(),false).show());
   p.addView(a.text("Date and time",14,MainActivity.FG));p.addView(date);p.addView(time);
   JSONArray lib=a.recipes.load();List<JSONObject> recipes=new ArrayList<>();List<String> names=new ArrayList<>();recipes.add(null);names.add("No recipe");
   JSONObject attached=existing?original.optJSONObject("recipe"):a.selectedRecipe;int selected=0;
   for(int i=0;i<lib.length();i++){JSONObject r=lib.getJSONObject(i);recipes.add(r);names.add(r.optString("name"));if(attached!=null&&r.optString("id").equals(attached.optString("id")))selected=recipes.size()-1;}
   if(existing&&attached!=null){if(selected>0){recipes.set(selected,attached);}else{recipes.add(attached);names.add(attached.optString("name")+" (saved snapshot)");selected=recipes.size()-1;}}
   Spinner recipe=new Spinner(a);recipe.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,names));recipe.setSelection(selected);p.addView(a.text("Recipe (optional)",14,MainActivity.FG));p.addView(recipe);
   Sample sample=!existing&&a.recordFresh()?a.recordSample:null;
   double dt=existing?original.optDouble("dose_target_g",Double.NaN):sample!=null?sample.registers[4]/10.0:attached==null?Double.NaN:attached.optDouble("dose_g");
   double yt=existing?original.optDouble("yield_target_g",Double.NaN):sample!=null?sample.registers[23]/10.0:attached==null?Double.NaN:attached.optDouble("yield_g");
   if(sample!=null)p.addView(a.text("Prefilled from current machine readings. Check the actual amounts before saving.",13,MainActivity.MUTED));
   EditText dose=number(a,p,"Dose (g)",existing?ShotDose.entered(original):dt),yield=number(a,p,"Yield (g)",existing?original.optDouble("settled_yield_g"):yt),duration=number(a,p,"Shot time (s)",existing?original.optDouble("duration_estimate_s"):Double.NaN);
   EditText grind=number(a,p,"Grind setting (optional)",existing?original.optDouble("grind_setting"):sample!=null?GrindSteps.preferDecimal(attached==null?RecordGrindEntry.unassigned(a):attached.optDouble("grind"),sample.registers[37]):attached==null?RecordGrindEntry.unassigned(a):attached.optDouble("grind"));
   EditText temp=number(a,p,"Brew temperature (°C, optional)",existing?original.optDouble("brew_target_c"):sample!=null?sample.registers[11]/10.0+5:attached==null?Double.NaN:attached.optDouble("brew_c"));
   EditText doseTarget=number(a,p,"Dose setting at the time (g, optional)",dt),yieldTarget=number(a,p,"Yield setting at the time (g, optional)",yt);
   String[] tastes={"Not rated","Sour","Balanced","Bitter"};Spinner taste=new Spinner(a);taste.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,tastes));
   if(existing)taste.setSelection(Math.max(0,Arrays.asList(tastes).indexOf(original.optString("taste"))));p.addView(a.text("Taste",14,MainActivity.FG));p.addView(taste);
   EditText notes=new EditText(a);notes.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);notes.setMinLines(3);notes.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8000)});if(existing)notes.setText(original.optString("notes"));p.addView(a.text("Notes",14,MainActivity.FG));p.addView(notes);
   AlertDialog dialog=LightDialogs.builder(a).setTitle(existing?"Edit shot":"Add shot").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
   dialog.show();dialog.getButton(-1).setOnClickListener(v->{
    try{
     JSONObject r=recipes.get(recipe.getSelectedItemPosition());double dd=value(doseTarget,false),yy=value(yieldTarget,false);
     if(!Double.isFinite(dd)&&r!=null)dd=r.optDouble("dose_g");
     if(!Double.isFinite(yy)&&r!=null)yy=r.optDouble("yield_g");
     JSONObject shot=ManualShot.create(chosen[0].toInstant(),r,value(dose,true),value(yield,true),value(duration,true),value(grind,false),value(temp,false),dd,yy,taste.getSelectedItemPosition()==0?"":tastes[taste.getSelectedItemPosition()],notes.getText().toString());
     dialog.getButton(-1).setEnabled(false);a.annotations.execute(()->{try{save(a,oldId,shot);a.runOnUiThread(()->{dialog.dismiss();a.showShotDetails(shot);});}catch(Exception e){a.runOnUiThread(()->{dialog.getButton(-1).setEnabled(true);a.toast("Could not save shot: "+e.getMessage());});}});
    }catch(Exception e){a.toast("Check shot values: "+e.getMessage());}
   });
  }catch(Exception e){a.toast("Could not open shot editor: "+e.getMessage());}
 }
 static void doseDialog(MainActivity a,JSONObject s){
  if(ShotDose.manual(s)||Double.isFinite(ShotDose.measured(s)))return;LinearLayout p=panel(a);p.addView(a.text("Enter the dose shown on the machine. This is not a recorded grind.",15,MainActivity.MUTED));EditText e=number(a,p,"Dose (g)",ShotDose.entered(s));
  AlertDialog dialog=LightDialogs.builder(a).setTitle("Enter dose").setView(p).setNegativeButton("Cancel",null).setNeutralButton("Clear",(d,w)->persistDose(a,s,null)).setPositiveButton("Save",null).create();dialog.show();
  dialog.getButton(-1).setOnClickListener(v->{try{double n=value(e,true);if(!ShotDose.valid(n))throw new IllegalArgumentException();dialog.dismiss();persistDose(a,s,n);}catch(Exception ex){a.toast("Enter a valid dose in grams");}});
 }
 private static void persistDose(MainActivity a,JSONObject s,Double dose){a.annotations.execute(()->{try{enteredDose(a,s.optString("start_utc"),dose);a.runOnUiThread(()->a.showShotDetails(a.currentShot(s.optString("start_utc"),s)));}catch(Exception ex){a.toast("Dose could not be saved: "+ex.getMessage());}});}
 static void details(MainActivity a,JSONObject s){
  a.closeDetailPage();a.currentPage=3;a.detailShotId=s.optString("start_utc");
  LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(MainActivity.BG);root.setOnApplyWindowInsetsListener((v,insets)->{root.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());return insets;});
  ScrollView scroll=new ScrollView(a);LinearLayout p=panel(a);scroll.addView(p);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  p.addView(ActivityUi.pageHeader(a,JournalBrowse.name(s),true));p.addView(a.text("Entered by hand",18,MainActivity.FG));p.addView(a.text(JournalBrowse.localTime(s.optString("start_utc")),14,MainActivity.MUTED));
  p.addView(a.text(JournalBrowse.doseAndRatio(s),18,MainActivity.FG));p.addView(a.text(String.format(Locale.US,"Yield %.1f g · Shot time %.1f s",s.optDouble("settled_yield_g"),s.optDouble("duration_estimate_s")),18,MainActivity.FG));
  p.addView(a.text("Grind "+com.rotarypumpers.meraki.core.GrindSteps.format(s.optDouble("grind_setting"))+" · Brew temperature "+s.optString("brew_target_c","—")+" °C",16,MainActivity.FG));
  p.addView(a.text(String.format(Locale.US,"Water: %.1f ml (estimated from yield only)",s.optDouble("settled_yield_g")),15,MainActivity.MUTED));
  if(!s.optString("taste").isEmpty())p.addView(a.text(s.optString("taste"),16,MainActivity.FG));if(!s.optString("notes").isEmpty())p.addView(a.text(s.optString("notes"),16,MainActivity.FG));
  DialIn.Advice advice=a.dialAdvice(s);boolean offer=DialInScreen.isCurrentHint(a,s);
  if(DialHintSettings.enabled(a)&&!advice.text.isEmpty())p.addView(new DialHintCard(a,offer?"Dial-in hint":"Dial-in history",advice.text,false));
  p.addView(a.button("Edit shot",()->edit(a,s)));p.addView(a.button("Delete shot",()->a.confirmDelete(s.optString("start_utc"))));
  LinearLayout undo=new LinearLayout(a);undo.setOrientation(LinearLayout.VERTICAL);a.renderDialPanel(undo,s);p.addView(undo);
  a.addTabBar(root,1);a.setContentView(root);
 }
}
