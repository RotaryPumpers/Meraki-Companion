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

/** Maintenance Foundation screen: local logs and owner-entered water only. */
final class MaintenancePage {
    private static final String[] WATER_IDS={"tap","filtered","ro_minerals","ro_plain","distilled_minerals","distilled_plain","softened_tap","bottled_spring","ro","distilled"};
    private static final String[] WATER_LABELS={"Tap","Filtered tap","RO + minerals","RO (nothing added)","Distilled + minerals","Distilled (nothing added)","Softened tap","Bottled spring","RO (mineral status not recorded)","Distilled (mineral status not recorded)"};
    private final Activity activity;
    private final MaintenanceStore store;
    private final UsageTotals usage;
    private final Runnable refresh;
    private int dp(float value){return (int)(value*activity.getResources().getDisplayMetrics().density+0.5f);}
    private TextView text(String value,int size,int color){TextView v=new TextView(activity);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(5),0,dp(5));return v;}
    private int sage(){return CompanionPalette.ACCENT;}

    MaintenancePage(Activity activity,MaintenanceStore store,UsageTotals usage,Runnable refresh){this.activity=activity;this.store=store;this.usage=usage;this.refresh=refresh;}

    void show(LinearLayout body){
        body.addView(text("Care logs and reminders stay on this phone. Companion will not start a cleaning program, operate a valve, or change the machine.",13,CompanionPalette.MUTED));
        try {
            JSONArray events=store.events();
            JSONObject ledger=new JSONObject().put("brews",new JSONObject());
            try{ledger.put("brews",usage.currentBrews());}catch(Exception ignored){}
            addTotals(body,events);
            addBackflush(body,events,ledger);
            addDescale(body,events);
            addWater(body,events);
            addHealth(body);
        } catch(Exception e){
            LinearLayout card=card(body);
            card.addView(text("Care records are unavailable",17,CompanionPalette.TEXT));
            card.addView(text("The original file was kept unchanged. Resolve the file error before adding records.",13,CompanionPalette.MUTED));
            card.addView(text(e.getMessage()==null?"":e.getMessage(),11,CompanionPalette.WARNING));
        }
    }

    private LinearLayout card(LinearLayout parent){
        LinearLayout box=new LinearLayout(activity);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(14),dp(10),dp(14),dp(12));
        GradientDrawable bg=new GradientDrawable();bg.setColor(CompanionPalette.CARD);bg.setCornerRadius(dp(16));bg.setStroke(dp(2),CompanionPalette.CARD_BORDER);box.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(9);parent.addView(box,lp);return box;
    }
    private Button button(String label,Runnable run,boolean primary){
        Button b=new Button(activity);b.setText(label);b.setTextSize(14);b.setAllCaps(false);b.setSingleLine(false);b.setGravity(Gravity.CENTER);b.setTextColor(primary?0xffffffff:sage());b.setMinHeight(dp(46));
        GradientDrawable shape=new GradientDrawable();shape.setColor(primary?CompanionPalette.ACCENT:CompanionPalette.SURFACE);shape.setCornerRadius(dp(10));shape.setStroke(dp(1),primary?CompanionPalette.SAGE:CompanionPalette.LINE);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x332e7a52),shape,null));b.setOnClickListener(v->run.run());return b;
    }
    private void buttons(LinearLayout parent,Button... buttons){
        LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);for(int i=0;i<buttons.length;i++){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i>0)lp.leftMargin=dp(7);row.addView(buttons[i],lp);}parent.addView(row);
    }
    private void heading(LinearLayout card,String title,String status){
        TextView t=text(title,18,CompanionPalette.TEXT);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(t);
        if(status!=null&&!status.isEmpty())card.addView(text(status,13,CompanionPalette.MUTED));
    }
    private void addTotals(LinearLayout body,JSONArray events)throws Exception{
        LinearLayout box=card(body);heading(box,"Your tracked totals","Usage totals are from Companion records, not factory lifetime counters.");
        try{UsageTotals.Summary totals=usage.summary();
            box.addView(text(totals.shotCount+" shots · "+totals.grindCount+" measured grinds",15,CompanionPalette.TEXT));
            for(String period:usage.previousMachines())box.addView(text(period,12,CompanionPalette.MUTED));
            box.addView(text(totals.groundWeight+" coffee ground",13,CompanionPalette.MUTED));
        }catch(Exception e){box.addView(text("Previously tracked shot/grind totals are unavailable.",13,CompanionPalette.MUTED));}
        int backflushes=0,cycles=0,descales=0;double liters=0;
        for(int i=0;i<events.length();i++){JSONObject e=events.getJSONObject(i);switch(e.optString("kind")){case "backflush":backflushes++;cycles+=e.optInt("cycles");break;case "descale":descales++;break;case "water":liters+=e.optDouble("amount_l");break;}}
        box.addView(text(backflushes+" backflushes ("+cycles+" cycles) · "+descales+" descales · "+formatLiters(liters)+" water logged",12,CompanionPalette.MUTED));
    }
    private void addBackflush(LinearLayout body,JSONArray events,JSONObject ledger)throws Exception{
        JSONObject last=latest(events,"backflush");String status;
        if(last==null)status="No backflush has been logged yet.";
        else {
            long days=Duration.between(Instant.parse(last.getString("utc")),Instant.now()).toDays();int shots;
            try{shots=countShotsAfter(ledger,Instant.parse(last.getString("utc")));}catch(Exception e){shots=-1;}
            JSONObject remind=storeProfileReminders();int dayLimit=remind.optInt("days",30),shotLimit=remind.optInt("shots",60);
            boolean due=days>=dayLimit||shots>=shotLimit;
            status="Last marked "+days+" days ago · "+(shots<0?"shot count unavailable":shots+" shots since.")+(due?" Backflush is due by the current reminder.":" Reminder: "+dayLimit+" days or "+shotLimit+" shots, whichever comes first.");
        }
        LinearLayout box=card(body);heading(box,"Backflush",status);
        box.addView(text("Run the machine's own Backflush program. This button only adds a phone log.",12,CompanionPalette.MUTED));
        buttons(box,button("Mark Done",()->markBackflush(),true),button("History",()->history("backflush"),false));
    }
    private JSONObject storeProfileReminders(){
        try {return store.backflushReminder();}
        catch(Exception e){return new JSONObject();}
    }
    private void addDescale(LinearLayout body,JSONArray events)throws Exception{
        JSONObject last=latest(events,"descale");String status;
        if(last==null)status="No descale has been logged yet. Descale due estimates are not enabled until water use is calibrated.";
        else {
            double liters=waterSince(events,Instant.parse(last.getString("utc")));
            long days=Duration.between(Instant.parse(last.getString("utc")),Instant.now()).toDays();
            status="Last marked "+days+" days ago · "+formatLiters(liters)+" logged water since.";
        }
        LinearLayout box=card(body);heading(box,"Descale",status);
        box.addView(text("Follow Meraki's instructions on the machine. Companion does not control Drain Mode or declare the boilers safe to drain. Automatic scale-load estimates wait for the water calibration step.",12,CompanionPalette.MUTED));
        buttons(box,button("Mark Done",()->markDescale(),true),button("History",()->history("descale"),false));
    }
    private void addWater(LinearLayout body,JSONArray events)throws Exception{
        JSONObject profile=store.profile();String water=waterLabel(profile.optString("water"));String product=profile.optString("product","");
        StringBuilder status=new StringBuilder(water);if(!product.isEmpty())status.append(" · ").append(product);
        Object ppm=profile.opt("hardness_ppm");Object dh=profile.opt("hardness_dh");
        if(ppm instanceof Number)status.append(" · ").append(ppm).append(" ppm");else if(dh instanceof Number)status.append(" · ").append(dh).append(" °dH");
        JSONObject mostRecent=latest(events,"water");if(mostRecent!=null)status.append("\nLast batch logged ").append(formatDate(mostRecent.getString("utc")));
        LinearLayout box=card(body);heading(box,"Water",status.toString());
        box.addView(text("Water logs record what you mix or open. They are not a meter of everything the machine used.",12,CompanionPalette.MUTED));
        buttons(box,button("Log water",()->logWater(profile),true),button("My water",()->editProfile(profile),false));
        box.addView(button("Water history",()->history("water"),false));
    }
    private android.widget.TextView boilerReading;
    private HeatGraph heatGraph;
    private TextView heatMessage;
    void boiler(com.rotarypumpers.meraki.core.Sample sample,HeatTrace trace){
        if(boilerReading!=null) boilerReading.setText(sample==null?"Brew boiler · awaiting live reading":
            String.format(Locale.US,"Brew boiler · %.1f °C\nGroup head · %.1f °C\nSteam boiler · %.1f °C",sample.registers[41]/10.0,sample.registers[42]/10.0,sample.registers[47]/10.0)+(sample.registers[34]==0?"":"\n"+MachineError.label(sample.registers[34])));
        if(heatGraph==null)return;
        boolean recorded=!trace.points.isEmpty();
        if(recorded && trace.completedUtc!=null){
            long seconds=Math.round(trace.elapsed());
            String time=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT)
                    .format(java.util.Date.from(Instant.parse(trace.completedUtc)));
            heatMessage.setText(String.format(Locale.getDefault(),"Last heat-up · %s · reached ready in %d min %d s",time,seconds/60,seconds%60));
        }else if(recorded){
            heatMessage.setText(trace.ready || trace.asleep?"Last heat-up · Ready was not observed":sample==null?"Heat-up · awaiting connection":"Heat-up · heating");
        }else{
            heatMessage.setText(trace.ready?"Already at temperature. The heat-up graph appears after the next power-on.":
                    sample==null?"Waiting for a live temperature reading.":"Waiting for heating.");
        }
        heatGraph.trace=trace;
        heatGraph.setVisibility(recorded?View.VISIBLE:View.GONE);
        heatGraph.invalidate();
    }
    private void addHealth(LinearLayout body){
        LinearLayout box=card(body);
        heading(box,"Machine health","");
        boilerReading=text("",14,CompanionPalette.MUTED);
        box.addView(boilerReading);
        heatMessage=text("",14,CompanionPalette.MUTED);
        box.addView(heatMessage);
        heatGraph=new HeatGraph(activity);
        box.addView(heatGraph,new LinearLayout.LayoutParams(-1,-2));
        box.addView(button("Group flush history",()->history("group_flush"),false));
        box.addView(button("Flow fault history",()->history("no_water_flow"),false));
        buttons(box,button("Hot-water history",()->history("hot_water"),false),button("Steam history",()->history("steam"),false));
    }
    private static JSONObject latest(JSONArray events,String kind)throws Exception{
        JSONObject latest=null;Instant at=null;
        for(int i=0;i<events.length();i++){JSONObject e=events.getJSONObject(i);if(!kind.equals(e.optString("kind")))continue;Instant t=Instant.parse(e.getString("utc"));if(at==null||t.isAfter(at)){latest=e;at=t;}}
        return latest;
    }
    private static int countShotsAfter(JSONObject ledger,Instant after)throws Exception{
        JSONObject brews=ledger.getJSONObject("brews");int count=0;java.util.Iterator<String> keys=brews.keys();while(keys.hasNext())if(Instant.parse(keys.next()).isAfter(after))count++;return count;
    }
    private static double waterSince(JSONArray events,Instant after)throws Exception{
        JSONObject descale=latest(events,"descale");Instant cutoff=descale==null?after:Instant.parse(descale.getString("utc"));double total=0;
        for(int i=0;i<events.length();i++){JSONObject e=events.getJSONObject(i);if("water".equals(e.optString("kind"))&&Instant.parse(e.getString("utc")).isAfter(cutoff))total+=e.optDouble("amount_l");}
        return total;
    }
    private static String formatLiters(double value){return String.format(Locale.US,"%.1f L",value);}
    private static String formatDate(String utc){try{return DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.parse(utc));}catch(Exception e){return utc;}}
    private static int waterIndex(String id){for(int i=0;i<WATER_IDS.length;i++)if(WATER_IDS[i].equals(id))return i;return 0;}
    private static String waterLabel(String id){return WATER_LABELS[waterIndex(id)];}
    private static String waterId(int index){return WATER_IDS[Math.max(0,Math.min(WATER_IDS.length-1,index))];}
    private void markBackflush(){
        LightDialogs.builder(activity).setTitle("Log a backflush").setItems(new String[]{"2 cycles · recommended","1 cycle completed"},(d,which)->save(()->store.markBackflush(which==0?2:1),"Backflush logged · "+(which==0?"2 cycles":"1 cycle"))).setNegativeButton("Cancel",null).show();
    }
    private void markDescale(){
        LightDialogs.builder(activity).setTitle("Log a descale").setMessage("This records that you completed a descale using Meraki's instructions. Companion will not start Drain Mode or control a valve.").setNegativeButton("Cancel",null).setPositiveButton("Mark Done",(d,w)->save(()->store.markDescale(),"Descale logged")).show();
    }
    private interface Change { void run() throws Exception; }
    private void save(Change change,String message){try{change.run();Toast.makeText(activity,message,Toast.LENGTH_SHORT).show();refresh.run();}catch(Exception e){Toast.makeText(activity,"Not saved: "+(e.getMessage()==null?"maintenance record error":e.getMessage()),Toast.LENGTH_LONG).show();}}

    private void editProfile(JSONObject current){
        LinearLayout form=form();Spinner type=spinner(current.optString("water"));form.addView(text("My water",13,CompanionPalette.MUTED));form.addView(type);
        EditText product=input("Additives (optional)",current.optString("product",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);product.setHint("Additives or product, e.g. Third Wave / Lotus");form.addView(product);
        EditText ppm=input("ppm (optional)",number(current.opt("hardness_ppm")),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);form.addView(ppm);
        EditText dh=input("°dH (optional)",number(current.opt("hardness_dh")),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);form.addView(dh);
        LightDialogs.builder(activity).setTitle("My water").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            try{store.updateProfile(waterId(type.getSelectedItemPosition()),product.getText().toString(),parseOptional(ppm.getText().toString()),parseOptional(dh.getText().toString()));Toast.makeText(activity,"Water profile saved",Toast.LENGTH_SHORT).show();refresh.run();}
            catch(Exception e){Toast.makeText(activity,"Water profile not saved: "+e.getMessage(),Toast.LENGTH_LONG).show();}
        }).show();
    }
    private void logWater(JSONObject profile){
        LinearLayout form=form();Spinner type=spinner(profile.optString("water"));form.addView(text("Water type",13,CompanionPalette.MUTED));form.addView(type);
        EditText product=input("Additives (optional)",profile.optString("product",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);product.setHint("Additives or product, e.g. Third Wave / Lotus");form.addView(product);
        form.addView(text("Amount",13,CompanionPalette.MUTED));
        EditText amount=input("Litres",String.format(Locale.US,"%.3f",3.785),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout amountRow=new LinearLayout(activity);amountRow.setGravity(Gravity.CENTER_VERTICAL);amountRow.addView(amount,new LinearLayout.LayoutParams(0,-2,1));
        TextView litersUnit=text("L",16,CompanionPalette.TEXT);litersUnit.setGravity(Gravity.CENTER);litersUnit.setPadding(dp(12),0,dp(4),0);amountRow.addView(litersUnit,new LinearLayout.LayoutParams(dp(32),-2));form.addView(amountRow);
        long[] when={System.currentTimeMillis()};Button date=button("When: Now",()->{},false);date.setOnClickListener(v->pickDateTime(when,()->date.setText("When: "+DateTimeFormatter.ofPattern("MMM d, h:mm a",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(when[0])))));form.addView(date);
        LinearLayout presets=new LinearLayout(activity);presets.setOrientation(LinearLayout.VERTICAL);
        String[] labels={"1 gal","½ gal","1 L","2 L","Other"};double[] values={3.785,1.893,1,2,Double.NaN};
        int[][] rows={{0,1,2},{3,4}};
        for(int[] indexes:rows){LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);for(int j=0;j<indexes.length;j++){
            final int index=indexes[j];Button choice=button(labels[index],()->{if(Double.isFinite(values[index]))amount.setText(String.format(Locale.US,"%.3f",values[index]));else{amount.setText("");amount.requestFocus();}},false);
            choice.setTextSize(11);choice.setSingleLine(true);choice.setMinHeight(dp(38));choice.setMinimumHeight(dp(38));choice.setPadding(dp(3),dp(1),dp(3),dp(1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(j>0)lp.leftMargin=dp(5);row.addView(choice,lp);
        }presets.addView(row);}
        form.addView(presets);
        LightDialogs.builder(activity).setTitle("Log water").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            try{double liters=Double.parseDouble(amount.getText().toString().trim());store.logWater(liters,waterId(type.getSelectedItemPosition()),product.getText().toString(),Instant.ofEpochMilli(when[0]));Toast.makeText(activity,"Water batch logged",Toast.LENGTH_SHORT).show();refresh.run();}
            catch(Exception e){Toast.makeText(activity,"Water not logged: "+(e.getMessage()==null?"enter a valid amount":e.getMessage()),Toast.LENGTH_LONG).show();}
        }).show();
    }
    private LinearLayout form(){LinearLayout f=new LinearLayout(activity);f.setOrientation(LinearLayout.VERTICAL);f.setPadding(dp(20),dp(8),dp(20),dp(8));return f;}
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

    private void history(String kind){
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
        String at=formatDate(e.optString("utc"));String kind=e.optString("kind");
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
