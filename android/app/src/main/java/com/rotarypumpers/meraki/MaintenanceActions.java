package com.rotarypumpers.meraki;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class MaintenanceActions {
    private static final String[] WATER_IDS={"tap","filtered","ro_minerals","ro_plain","distilled_minerals","distilled_plain","softened_tap","bottled_spring","ro","distilled"};
    private static final String[] WATER_LABELS={"Tap","Filtered tap","RO + minerals","RO (nothing added)","Distilled + minerals","Distilled (nothing added)","Softened tap","Bottled spring","RO (mineral status not recorded)","Distilled (mineral status not recorded)"};
    private final MaintenancePage page;private final Activity activity;private final MaintenanceStore store;private final Runnable refresh;
    MaintenanceActions(MaintenancePage page,Activity activity,MaintenanceStore store,Runnable refresh){this.page=page;this.activity=activity;this.store=store;this.refresh=refresh;}
    private static int waterIndex(String id){for(int i=0;i<WATER_IDS.length;i++)if(WATER_IDS[i].equals(id))return i;return 0;}
    static String waterLabel(String id){return WATER_LABELS[waterIndex(id)];}
    private static String waterId(int index){return WATER_IDS[Math.max(0,Math.min(WATER_IDS.length-1,index))];}
    void markBackflush(){
        LightDialogs.builder(activity).setTitle("Log a backflush").setMessage("Run the machine’s own Backflush program first. This only adds a phone log.")
         .setNegativeButton("Cancel",null).setPositiveButton("Choose cycles",(d,w)->
          LightDialogs.builder(activity).setTitle("Backflush cycles").setItems(new String[]{"2 cycles · recommended","1 cycle completed"},(x,which)->save(()->store.markBackflush(which==0?2:1),"Backflush logged · "+(which==0?"2 cycles":"1 cycle"))).setNegativeButton("Cancel",null).show()).show();
    }
    void markDescale(){
        LightDialogs.builder(activity).setTitle("Log a descale").setMessage("This records that you completed a descale using Meraki's instructions. Companion will not start Drain Mode or control a valve.").setNegativeButton("Cancel",null).setPositiveButton("Mark Done",(d,w)->save(()->store.markDescale(),"Descale logged")).show();
    }
    private interface Change { void run() throws Exception; }
    private void save(Change change,String message){try{change.run();Toast.makeText(activity,message,Toast.LENGTH_SHORT).show();refresh.run();}catch(Exception e){Toast.makeText(activity,"Not saved: "+(e.getMessage()==null?"maintenance record error":e.getMessage()),Toast.LENGTH_LONG).show();}}

    void editProfile(JSONObject current){
        LinearLayout form=form();Spinner type=spinner(current.optString("water"));form.addView(page.text("My water",13,CompanionPalette.MUTED));form.addView(type);
        EditText product=input("Additives (optional)",current.optString("product",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);product.setHint("Additives or product, e.g. Third Wave / Lotus");form.addView(product);
        EditText ppm=input("ppm (optional)",number(current.opt("hardness_ppm")),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);form.addView(ppm);
        EditText dh=input("°dH (optional)",number(current.opt("hardness_dh")),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);form.addView(dh);
        LightDialogs.builder(activity).setTitle("My water").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            try{store.updateProfile(waterId(type.getSelectedItemPosition()),product.getText().toString(),parseOptional(ppm.getText().toString()),parseOptional(dh.getText().toString()));Toast.makeText(activity,"Water profile saved",Toast.LENGTH_SHORT).show();refresh.run();}
            catch(Exception e){Toast.makeText(activity,"Water profile not saved: "+e.getMessage(),Toast.LENGTH_LONG).show();}
        }).show();
    }
    void logWater(JSONObject profile){
        LinearLayout form=form();Spinner type=spinner(profile.optString("water"));form.addView(page.text("Water type",13,CompanionPalette.MUTED));form.addView(type);
        EditText product=input("Additives (optional)",profile.optString("product",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);product.setHint("Additives or product, e.g. Third Wave / Lotus");form.addView(product);
        form.addView(page.text("Amount",13,CompanionPalette.MUTED));
        EditText amount=input("Litres",String.format(Locale.US,"%.3f",3.785),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout amountRow=new LinearLayout(activity);amountRow.setGravity(Gravity.CENTER_VERTICAL);amountRow.addView(amount,new LinearLayout.LayoutParams(0,-2,1));
        TextView litersUnit=page.text("L",16,CompanionPalette.TEXT);litersUnit.setGravity(Gravity.CENTER);litersUnit.setPadding(page.dp(12),0,page.dp(4),0);amountRow.addView(litersUnit,new LinearLayout.LayoutParams(page.dp(32),-2));form.addView(amountRow);
        long[] when={System.currentTimeMillis()};Button date=page.button("When: Now",()->{},false);date.setOnClickListener(v->pickDateTime(when,()->date.setText("When: "+DateTimeFormatter.ofPattern("MMM d, h:mm a",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(when[0])))));form.addView(date);
        LinearLayout presets=new LinearLayout(activity);presets.setOrientation(LinearLayout.VERTICAL);
        String[] labels={"1 gal","½ gal","1 L","2 L","Other"};double[] values={3.785,1.893,1,2,Double.NaN};
        int[][] rows={{0,1,2},{3,4}};
        for(int[] indexes:rows){LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);for(int j=0;j<indexes.length;j++){
            final int index=indexes[j];Button choice=page.button(labels[index],()->{if(Double.isFinite(values[index]))amount.setText(String.format(Locale.US,"%.3f",values[index]));else{amount.setText("");amount.requestFocus();}},false);
            choice.setTextSize(11);choice.setSingleLine(true);choice.setMinHeight(page.dp(38));choice.setMinimumHeight(page.dp(38));choice.setPadding(page.dp(3),page.dp(1),page.dp(3),page.dp(1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(j>0)lp.leftMargin=page.dp(5);row.addView(choice,lp);
        }presets.addView(row);}
        form.addView(presets);
        LightDialogs.builder(activity).setTitle("Log water").setMessage("Log water actually added. Water logs record what you mix or open, not everything the machine used. Follow the machine’s water guidance.").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            try{double liters=Double.parseDouble(amount.getText().toString().trim());store.logWater(liters,waterId(type.getSelectedItemPosition()),product.getText().toString(),Instant.ofEpochMilli(when[0]));Toast.makeText(activity,"Water batch logged",Toast.LENGTH_SHORT).show();refresh.run();}
            catch(Exception e){Toast.makeText(activity,"Water not logged: "+(e.getMessage()==null?"enter a valid amount":e.getMessage()),Toast.LENGTH_LONG).show();}
        }).show();
    }
    private LinearLayout form(){LinearLayout f=new LinearLayout(activity);f.setOrientation(LinearLayout.VERTICAL);f.setPadding(page.dp(20),page.dp(8),page.dp(20),page.dp(8));return f;}
    private void pickDateTime(long[] value,Runnable changed){
        java.util.Calendar initial=java.util.Calendar.getInstance();initial.setTimeInMillis(value[0]);
        android.widget.DatePicker date=new android.widget.DatePicker(LightDialogs.context(activity));
        date.updateDate(initial.get(java.util.Calendar.YEAR),initial.get(java.util.Calendar.MONTH),initial.get(java.util.Calendar.DAY_OF_MONTH));
        LightDialogs.builder(activity).setTitle("Date").setView(date).setNegativeButton("Cancel",null).setPositiveButton("Next",(dialog,which)->{
            android.widget.TimePicker time=new android.widget.TimePicker(LightDialogs.context(activity));
            time.setIs24HourView(false);time.setHour(initial.get(java.util.Calendar.HOUR_OF_DAY));time.setMinute(initial.get(java.util.Calendar.MINUTE));
            LightDialogs.builder(activity).setTitle("Time").setView(time).setNegativeButton("Cancel",null).setPositiveButton("Save",(done,button)->{
                java.util.Calendar chosen=java.util.Calendar.getInstance();
                chosen.set(date.getYear(),date.getMonth(),date.getDayOfMonth(),time.getHour(),time.getMinute(),0);
                chosen.set(java.util.Calendar.MILLISECOND,0);value[0]=chosen.getTimeInMillis();changed.run();
            }).show();
        }).show();
    }
    private Spinner spinner(String selected){Spinner s=new Spinner(activity);ArrayAdapter<String> a=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,WATER_LABELS);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(waterIndex(selected));return s;}
    private EditText input(String hint,String value,int type){EditText e=new EditText(activity);e.setSingleLine(true);e.setTextColor(CompanionPalette.TEXT);e.setHintTextColor(CompanionPalette.MUTED);e.setHint(hint);e.setInputType(type);if(value!=null&&!value.isEmpty())e.setText(value);return e;}
    private static String number(Object value){return value instanceof Number?String.valueOf(value):"";}
    private static Double parseOptional(String value){if(value==null||value.trim().isEmpty())return null;return Double.parseDouble(value.trim());}

    void history(String kind){
        try{
            JSONArray events=store.events();List<JSONObject> selected=new ArrayList<>();
            for(int i=0;i<events.length();i++){JSONObject e=events.getJSONObject(i);if(kind==null||kind.equals(e.optString("kind"))||("no_water_flow".equals(kind)&&"tank_removed".equals(e.optString("kind"))))selected.add(e);}
            selected.sort((a,b)->b.optString("utc").compareTo(a.optString("utc")));
            if(selected.isEmpty()){LightDialogs.builder(activity).setTitle("Maintenance history").setMessage("No records yet.").setPositiveButton("Close",null).show();return;}
            String[] labels=new String[selected.size()];for(int i=0;i<selected.size();i++)labels[i]=eventLabel(selected.get(i));
            LightDialogs.builder(activity).setTitle("Maintenance history").setItems(labels,(d,n)->eventOptions(selected.get(n))).setPositiveButton("Close",null).show();
        }catch(Exception e){Toast.makeText(activity,"History unavailable: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private static String eventLabel(JSONObject e){
        String at=MaintenancePage.formatDate(e.optString("utc"));String kind=e.optString("kind");
        if(kind.equals("backflush"))return "Backflush · "+e.optInt("cycles")+" cycles\n"+at;
        if(kind.equals("tank_removed"))return "Tank removed · "+("shot".equals(e.optString("activity"))?"shot stopped":"hot water stopped by the machine")+String.format(Locale.US," · %.1f s · %.1f g · ",e.optDouble("duration_s"),e.optDouble("amount_g"))+at;
        if(kind.equals("no_water_flow"))return "No water flow · "+at;
        if(kind.equals("group_flush"))return "Group flush · "+Math.round(e.optDouble("duration_s"))+" s · "+Math.round(e.optDouble("ml"))+" ml · "+at;
        if(kind.equals("steam")||kind.equals("hot_water"))return (kind.equals("steam")?"Steam":e.optBoolean("interrupted")?"Hot water · interrupted":"Hot water")+" · "+Math.round(e.optDouble("duration_s"))+" s"+(kind.equals("steam")?"":" · "+Math.round(e.optDouble("ml"))+" ml")+" · "+at;
        if(kind.equals("descale"))return "Descale · manually logged\n"+at;
        if(kind.equals("water"))return "Water · "+String.format(Locale.US,"%.2f L",e.optDouble("amount_l"))+" · "+waterLabel(e.optString("water"))+(e.optString("product").isEmpty()?"":" · "+e.optString("product"))+"\n"+at;
        return "Tank refill · "+at;
    }
    private void eventOptions(JSONObject event){
        if(!"manual".equals(event.optString("source"))){LightDialogs.builder(activity).setTitle(eventLabel(event)).setPositiveButton("Close",null).show();return;}
        LightDialogs.builder(activity).setTitle(eventLabel(event)).setItems(new String[]{"Close","Delete this manual entry"},(d,w)->{if(w==1)LightDialogs.builder(activity).setTitle("Delete manual entry?").setMessage("This removes only the entry you manually added. Machine history and shot records are unaffected.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(x,y)->save(()->store.removeManual(event.getString("id")),"Manual entry deleted")).show();}).show();
    }
}
