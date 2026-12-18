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
    private final Runnable refresh,totalsAction;
    private int dp(float value){return (int)(value*activity.getResources().getDisplayMetrics().density+0.5f);}
    private TextView text(String value,int size,int color){TextView v=new TextView(activity);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setTypeface(activity.getResources().getFont(R.font.space_grotesk));v.setFontFeatureSettings("tnum");v.setPadding(0,dp(5),0,dp(5));return v;}
    private int sage(){return CompanionPalette.ACCENT;}

    MaintenancePage(Activity activity,MaintenanceStore store,UsageTotals usage,Runnable refresh,Runnable totalsAction){this.activity=activity;this.store=store;this.usage=usage;this.refresh=refresh;this.totalsAction=totalsAction;}

    void showApproved(LinearLayout body,Runnable settings) {
        DesignBoard b=new DesignBoard(activity,9,790);
        b.label(0,"Care",27,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL);
        b.gear(1,settings);
        try {
            JSONArray events=store.events();JSONObject profile=store.profile();
            UsageTotals.Summary totals=usage.summary();int back=0;double liters=0;
            for(int i=0;i<events.length();i++){JSONObject e=events.getJSONObject(i);if("backflush".equals(e.optString("kind")))back++;if("water".equals(e.optString("kind")))liters+=e.optDouble("amount_l");}
            View strip=b.shape(DesignBoard.GREEN,0,18);b.place(strip,14,93,367,64);strip.setOnClickListener(v->totalsAction.run());strip.setContentDescription("Usage totals and monthly history");
            String[] nums={totals.shotCount,totals.groundWeight.replaceAll("0+ kg$"," kg").replace(". kg"," kg"),Integer.toString(back),formatLiters(liters)};
            String[] labels={"shots","ground","backflushes","water"};
            for(int i=0;i<4;i++){int x=22+i*89;b.txt(nums[i],22,0xffffffff,true,Gravity.CENTER,x,98,84,28);b.txt(labels[i],16,0xffe9f2ec,false,Gravity.CENTER,x,127,84,23);}
            b.card(2);b.txt("Warm-up",21,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,171,145,32);
            heatMessage=b.text("Ready was not observed",18,DesignBoard.GREEN,true,Gravity.RIGHT|Gravity.CENTER_VERTICAL);b.place(heatMessage,177,171,190,32);
            warmGraph=new DialGraphView(activity);b.ring(3,warmGraph);
            JSONObject last=latest(events,"backflush");int limit=storeProfileReminders().optInt("shots",60),count=-1;
            String status="Not logged yet.";
            if(last!=null){long days=Duration.between(Instant.parse(last.getString("utc")),Instant.now()).toDays();
                JSONObject ledger=new JSONObject().put("brews",usage.currentBrews());
                try{count=countShotsAfter(ledger,Instant.parse(last.getString("utc")));}catch(Exception ignored){}
                long left=storeProfileReminders().optInt("days",30)-days;
                status=days+" days ago. "+(left<=0||count>=limit?"Backflush is due.":count<0?"Due in "+left+" days.":"Due in "+(limit-count)+" shots or "+left+" days.");
            }
            b.card(4);b.ring(5,new LimitRing(activity,count,limit));
            b.txt("Backflush",21,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,128,345,239,29);
            TextView statusText=b.text(status,16,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL);
            statusText.setMaxLines(2);statusText.setSingleLine(false);b.place(statusText,128,377,239,61);
            View log=b.button(6,"Log backflush",false,this::markBackflush);log.setBackground(b.ui.shape(DesignBoard.GREEN,0,24));((TextView)log).setTextColor(0xffffffff);b.button(7,"History",false,()->history("backflush"));
            JSONObject descale=latest(events,"descale");b.card(8);b.txt("Descale",19,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,513,152,26);
            b.txt(descale==null?"Not logged yet.":java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.parse(descale.optString("utc"))),16,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,28,539,152,30);
            b.button(9,"Mark done",false,this::markDescale);
            View desc=b.findViewWithTag("approved:9:8");desc.setOnClickListener(v->history("descale"));
            b.card(10);b.txt("Water",19,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,215,513,152,26);
            JSONObject water=latest(events,"water");String info=water==null?waterLabel(profile.optString("water")):formatLiters(water.optDouble("amount_l"))+", "+java.time.format.DateTimeFormatter.ofPattern("MMM d",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.parse(water.optString("utc")));
            b.txt(info,16,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,215,539,152,30);
            b.button(11,"Log water",false,()->logWater(profile));b.findViewWithTag("approved:9:10").setOnClickListener(v->editProfile(profile));
            b.card(12);b.txt("Machine history",19,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,637,339,32);
            String[] kinds={"steam","hot_water","group_flush","no_water_flow"};
            for(int i=0;i<4;i++){String k=kinds[i];b.button(13+i,new String[]{"Steam","Hot water","Flushes","Faults"}[i],false,()->history(k));}
        } catch(Exception e) {
            b.txt("Care records are unavailable. Original files retained.",18,DesignBoard.MUTED,true,Gravity.CENTER,14,100,367,60);
        }
        body.addView(b,-1,dp(750));
        body.addView(button("My water",()->{try{editProfile(store.profile());}catch(Exception ignored){}},false));
        body.addView(button("Water history",()->history("water"),false));
        body.addView(button("Care help",()->LightDialogs.builder(activity).setTitle("Care help")
          .setMessage("Run backflush on the machine before logging it. Follow Meraki’s instructions for descaling. Companion does not control Drain Mode or declare boilers safe to drain.")
          .setPositiveButton("Close",null).show(),false));
    }

    void show(LinearLayout body){

        try {
            JSONArray events=store.events();
            JSONObject ledger=new JSONObject().put("brews",new JSONObject());
            try{ledger.put("brews",usage.currentBrews());}catch(Exception ignored){}
            addTotals(body,events);
            addWarmup(body);
            addBackflush(body,events,ledger);
            LinearLayout pair=new LinearLayout(activity);
            boolean two=activity.getResources().getConfiguration().screenWidthDp>=380&&activity.getResources().getConfiguration().fontScale<=1.15f;
            if(two){pair.setOrientation(LinearLayout.HORIZONTAL);body.addView(pair);}
            LinearLayout left=new LinearLayout(activity),right=new LinearLayout(activity);left.setOrientation(LinearLayout.VERTICAL);right.setOrientation(LinearLayout.VERTICAL);
            if(two){pair.addView(left,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(8);pair.addView(right,lp);}
            else {body.addView(left);body.addView(right);}
            addDescale(left,events);addWater(right,events);addHealth(body);
            body.addView(button("Care help",()->LightDialogs.builder(activity).setTitle("Care help")
             .setMessage("Run backflush on the machine before logging it. Follow Meraki’s instructions for descaling. Companion does not control Drain Mode or declare boilers safe to drain. Log water actually added. Scale estimates require water calibration.")
             .setPositiveButton("Close",null).show(),false));
        } catch(Exception e){
            LinearLayout card=card(body);
            card.addView(text("Care records are unavailable",17,CompanionPalette.TEXT));
            card.addView(text("The original file was kept unchanged. Resolve the file error before adding records.",13,CompanionPalette.MUTED));
            card.addView(text(e.getMessage()==null?"":e.getMessage(),11,CompanionPalette.WARNING));
        }
    }

    private LinearLayout card(LinearLayout parent){
        LinearLayout box=new LinearLayout(activity);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(14),dp(10),dp(14),dp(12));
        GradientDrawable bg=new GradientDrawable();bg.setColor(CompanionPalette.CARD);bg.setCornerRadius(dp(22));bg.setStroke(dp(1.5f),CompanionPalette.CARD_BORDER);box.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(9);parent.addView(box,lp);return box;
    }
    private Button button(String label,Runnable run,boolean primary){
        Button b=new Button(activity);b.setText(label);b.setTextSize(14);b.setAllCaps(false);b.setSingleLine(false);b.setGravity(Gravity.CENTER);b.setTextColor(primary?0xffffffff:sage());b.setMinHeight(dp(48));
        GradientDrawable shape=new GradientDrawable();shape.setColor(primary?CompanionPalette.ACCENT:CompanionPalette.SURFACE);shape.setCornerRadius(dp(24));
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x332e7a52),shape,null));b.setOnClickListener(v->run.run());return b;
    }
    private void buttons(LinearLayout parent,Button... buttons){
        LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);for(int i=0;i<buttons.length;i++){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i>0)lp.leftMargin=dp(7);row.addView(buttons[i],lp);}parent.addView(row);
    }
    private void heading(LinearLayout card,String title,String status){
        TextView t=text(title,18,CompanionPalette.TEXT);t.setTypeface(activity.getResources().getFont(R.font.space_grotesk),Typeface.BOLD);card.addView(t);
        if(status!=null&&!status.isEmpty())card.addView(text(status,13,CompanionPalette.MUTED));
    }
    private void addTotals(LinearLayout body,JSONArray events)throws Exception{
        UsageTotals.Summary totals=usage.summary();int back=0;double liters=0;
        for(int i=0;i<events.length();i++){JSONObject e=events.getJSONObject(i);if(e.optString("kind").equals("backflush"))back++;if(e.optString("kind").equals("water"))liters+=e.optDouble("amount_l");}
        LinearLayout strip=new LinearLayout(activity);strip.setPadding(dp(12),dp(12),dp(12),dp(12));
        GradientDrawable bg=new GradientDrawable();bg.setColor(CompanionPalette.DARK_GREEN);bg.setCornerRadius(dp(20));strip.setBackground(bg);strip.setGravity(Gravity.CENTER_VERTICAL);
        String[] values={totals.shotCount,totals.groundWeight,Integer.toString(back),formatLiters(liters)};
        String[] names={"shots","ground","backflushes","water"};
        boolean narrow=activity.getResources().getConfiguration().fontScale>1.3f;
        LinearLayout totalRow=strip;
        if(narrow)strip.setOrientation(LinearLayout.VERTICAL);
        for(int i=0;i<4;i++){LinearLayout cell=new LinearLayout(activity);cell.setOrientation(LinearLayout.VERTICAL);
            cell.addView(text(values[i],20,0xffffffff));cell.addView(text(names[i],12,0xffe9f2ec));
            if(narrow){if(i%2==0){totalRow=new LinearLayout(activity);strip.addView(totalRow);}totalRow.addView(cell,new LinearLayout.LayoutParams(0,-2,1));}
            else strip.addView(cell,new LinearLayout.LayoutParams(0,-2,1));}
        body.addView(strip,new LinearLayout.LayoutParams(-1,-2));strip.setContentDescription("Open usage totals and monthly history");strip.setOnClickListener(v->totalsAction.run());
    }
    private DialGraphView warmGraph;
    private void addWarmup(LinearLayout body){
        LinearLayout box=card(body);heading(box,"Warm-up","");heatMessage=text("Ready was not observed",15,CompanionPalette.MUTED);box.addView(heatMessage);
        warmGraph=new DialGraphView(activity);box.addView(warmGraph,new LinearLayout.LayoutParams(-1,dp(155)));
    }
    private void addBackflush(LinearLayout body,JSONArray events,JSONObject ledger)throws Exception{
        JSONObject last=latest(events,"backflush");String status;int count=-1;int limit=storeProfileReminders().optInt("shots",60);
        if(last==null)status="No backflush has been logged yet.";
        else {
            long days=Duration.between(Instant.parse(last.getString("utc")),Instant.now()).toDays();int shots;
            try{shots=countShotsAfter(ledger,Instant.parse(last.getString("utc")));}catch(Exception e){shots=-1;}count=shots;
            JSONObject remind=storeProfileReminders();int dayLimit=remind.optInt("days",30),shotLimit=remind.optInt("shots",60);
            boolean due=days>=dayLimit||shots>=shotLimit;
            status="Last marked "+days+" days ago · "+(shots<0?"shot count unavailable":shots+" shots since.")+(due?" Backflush is due by the current reminder.":" Reminder: "+dayLimit+" days or "+shotLimit+" shots, whichever comes first.");
        }
        LinearLayout box=card(body);LinearLayout line=new LinearLayout(activity);line.setGravity(Gravity.CENTER_VERTICAL);box.addView(line);
        line.addView(new LimitRing(activity,count,limit),dp(88),dp(88));
        LinearLayout words=new LinearLayout(activity);words.setOrientation(LinearLayout.VERTICAL);words.setPadding(dp(9),0,0,0);heading(words,"Backflush",status);line.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        box.setOnClickListener(v->history("backflush"));
        
        buttons(box,button("Mark Done",()->markBackflush(),true),button("History",()->history("backflush"),false));
    }
    private JSONObject storeProfileReminders(){
        try {return store.backflushReminder();}
        catch(Exception e){return new JSONObject();}
    }
    private void addDescale(LinearLayout body,JSONArray events)throws Exception{
        JSONObject last=latest(events,"descale");String status;
        if(last==null)status="Not logged yet.";
        else {
            double liters=waterSince(events,Instant.parse(last.getString("utc")));
            long days=Duration.between(Instant.parse(last.getString("utc")),Instant.now()).toDays();
            status="Last marked "+days+" days ago · "+formatLiters(liters)+" logged water since.";
        }
        LinearLayout box=card(body);heading(box,"Descale",status);box.setOnClickListener(v->history("descale"));
        
        buttons(box,button("Mark Done",()->markDescale(),true),button("History",()->history("descale"),false));
    }
    private void addWater(LinearLayout body,JSONArray events)throws Exception{
        JSONObject profile=store.profile();String water=waterLabel(profile.optString("water"));String product=profile.optString("product","");
        StringBuilder status=new StringBuilder(water);if(!product.isEmpty())status.append(" · ").append(product);
        Object ppm=profile.opt("hardness_ppm");Object dh=profile.opt("hardness_dh");
        if(ppm instanceof Number)status.append(" · ").append(ppm).append(" ppm");else if(dh instanceof Number)status.append(" · ").append(dh).append(" °dH");
        JSONObject mostRecent=latest(events,"water");status.append(mostRecent==null?"\nNo batch logged yet.":"\nLast batch: "+formatDate(mostRecent.getString("utc")));
        LinearLayout box=card(body);heading(box,"Water",status.toString());box.setOnClickListener(v->editProfile(profile));
        buttons(box,button("Log water",()->logWater(profile),true),button("My water",()->editProfile(profile),false));
        box.addView(button("Water history",()->history("water"),false));
    }
    private android.widget.TextView boilerReading;
    private TextView heatMessage;
    void boiler(com.rotarypumpers.meraki.core.Sample sample,HeatTrace trace){
        if(boilerReading!=null)boilerReading.setText(sample==null?"Awaiting live readings":
            String.format(Locale.US,"Brew %.1f °C · Group %.1f °C · Steam %.1f °C",sample.registers[41]/10.0,sample.registers[42]/10.0,sample.registers[47]/10.0)+(sample.registers[34]==0?"":" · "+MachineError.label(sample.registers[34])));
        if(heatMessage!=null){
            if(trace.completedUtc!=null){String at=java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date.from(Instant.parse(trace.completedUtc)));
                heatMessage.setText("Ready in "+Math.round(trace.elapsed())+" s");}
            else heatMessage.setText(trace.ready?"Ready was not observed":trace.points.isEmpty()?"Ready was not observed":"Heating · "+Math.round(trace.elapsed())+" s");
        }
        if(warmGraph!=null)warmGraph.heat(trace);
    }
    private void addHealth(LinearLayout body){
        LinearLayout box=card(body);heading(box,"Machine history","");
        boilerReading=text("",12,CompanionPalette.MUTED);box.addView(boilerReading);
        buttons(box,button("Steam",()->history("steam"),false),button("Hot water",()->history("hot_water"),false));
        buttons(box,button("Flushes",()->history("group_flush"),false),button("Faults",()->history("no_water_flow"),false));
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
        LightDialogs.builder(activity).setTitle("Log a backflush").setMessage("Run the machine’s own Backflush program first. This only adds a phone log.")
         .setNegativeButton("Cancel",null).setPositiveButton("Choose cycles",(d,w)->
          LightDialogs.builder(activity).setTitle("Backflush cycles").setItems(new String[]{"2 cycles · recommended","1 cycle completed"},(x,which)->save(()->store.markBackflush(which==0?2:1),"Backflush logged · "+(which==0?"2 cycles":"1 cycle"))).setNegativeButton("Cancel",null).show()).show();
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
        LightDialogs.builder(activity).setTitle("Log water").setMessage("Log water actually added. Water logs record what you mix or open, not everything the machine used. Follow the machine’s water guidance.").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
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
