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
    private final Activity activity;
    private final MaintenanceStore store;
    private final UsageTotals usage;
    private final Runnable refresh,totalsAction;
    private final MaintenanceActions actions;
    int dp(float value){return (int)(value*activity.getResources().getDisplayMetrics().density+0.5f);}
    TextView text(String value,int size,int color){TextView v=new TextView(activity);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setTypeface(activity.getResources().getFont(R.font.space_grotesk));v.setFontFeatureSettings("tnum");v.setPadding(0,dp(5),0,dp(5));return v;}
    private int sage(){return CompanionPalette.ACCENT;}

    MaintenancePage(Activity activity,MaintenanceStore store,UsageTotals usage,Runnable refresh,Runnable totalsAction){this.activity=activity;this.store=store;this.usage=usage;this.refresh=refresh;this.totalsAction=totalsAction;this.actions=new MaintenanceActions(this,activity,store,refresh);}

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
            View log=b.button(6,"Log backflush",false,actions::markBackflush);log.setBackground(b.ui.shape(DesignBoard.GREEN,0,24));((TextView)log).setTextColor(0xffffffff);b.button(7,"History",false,()->actions.history("backflush"));
            JSONObject descale=latest(events,"descale");b.card(8);b.txt("Descale",19,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,513,152,26);
            b.txt(descale==null?"Not logged yet.":java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.parse(descale.optString("utc"))),16,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,28,539,152,30);
            b.button(9,"Mark done",false,actions::markDescale);
            View desc=b.findViewWithTag("approved:9:8");desc.setOnClickListener(v->actions.history("descale"));
            b.card(10);b.txt("Water",19,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,215,513,152,26);
            JSONObject water=latest(events,"water");String info=water==null?MaintenanceActions.waterLabel(profile.optString("water")):formatLiters(water.optDouble("amount_l"))+", "+java.time.format.DateTimeFormatter.ofPattern("MMM d",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.parse(water.optString("utc")));
            b.txt(info,16,DesignBoard.MUTED,false,Gravity.CENTER_VERTICAL,215,539,152,30);
            b.button(11,"Log water",false,()->actions.logWater(profile));b.findViewWithTag("approved:9:10").setOnClickListener(v->actions.editProfile(profile));
            b.card(12);b.txt("Machine history",19,DesignBoard.TEXT,true,Gravity.CENTER_VERTICAL,28,637,339,32);
            String[] kinds={"steam","hot_water","group_flush","no_water_flow"};
            for(int i=0;i<4;i++){String k=kinds[i];b.button(13+i,new String[]{"Steam","Hot water","Flushes","Faults"}[i],false,()->actions.history(k));}
        } catch(Exception e) {
            b.txt("Care records are unavailable. Original files retained.",18,DesignBoard.MUTED,true,Gravity.CENTER,14,100,367,60);
        }
        body.addView(b,-1,dp(750));
        try{double estimated=usage.estimatedWaterMl();if(estimated>0){TextView line=new TextView(activity);line.setText(String.format(Locale.US,"%.1f ml estimated water from hand-entered shots (yield only)",estimated));line.setTextColor(DesignBoard.MUTED);line.setPadding(dp(14),dp(8),dp(14),dp(8));body.addView(line);}}catch(Exception ignored){}
        body.addView(button("My water",()->{try{actions.editProfile(store.profile());}catch(Exception ignored){}},false));
        body.addView(button("Water history",()->actions.history("water"),false));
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
    Button button(String label,Runnable run,boolean primary){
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
        box.setOnClickListener(v->actions.history("backflush"));
        
        buttons(box,button("Mark Done",()->actions.markBackflush(),true),button("History",()->actions.history("backflush"),false));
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
        LinearLayout box=card(body);heading(box,"Descale",status);box.setOnClickListener(v->actions.history("descale"));
        
        buttons(box,button("Mark Done",()->actions.markDescale(),true),button("History",()->actions.history("descale"),false));
    }
    private void addWater(LinearLayout body,JSONArray events)throws Exception{
        JSONObject profile=store.profile();String water=MaintenanceActions.waterLabel(profile.optString("water"));String product=profile.optString("product","");
        StringBuilder status=new StringBuilder(water);if(!product.isEmpty())status.append(" · ").append(product);
        Object ppm=profile.opt("hardness_ppm");Object dh=profile.opt("hardness_dh");
        if(ppm instanceof Number)status.append(" · ").append(ppm).append(" ppm");else if(dh instanceof Number)status.append(" · ").append(dh).append(" °dH");
        JSONObject mostRecent=latest(events,"water");status.append(mostRecent==null?"\nNo batch logged yet.":"\nLast batch: "+formatDate(mostRecent.getString("utc")));
        LinearLayout box=card(body);heading(box,"Water",status.toString());box.setOnClickListener(v->actions.editProfile(profile));
        buttons(box,button("Log water",()->actions.logWater(profile),true),button("My water",()->actions.editProfile(profile),false));
        box.addView(button("Water history",()->actions.history("water"),false));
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
        buttons(box,button("Steam",()->actions.history("steam"),false),button("Hot water",()->actions.history("hot_water"),false));
        buttons(box,button("Flushes",()->actions.history("group_flush"),false),button("Faults",()->actions.history("no_water_flow"),false));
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
    static String formatDate(String utc){try{return DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.parse(utc));}catch(Exception e){return utc;}}
}
