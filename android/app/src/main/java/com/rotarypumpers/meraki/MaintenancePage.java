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
        CareJobsLayout ui=new CareJobsLayout(activity);
        LinearLayout page=ui.column();page.setTag("care-content");page.setPadding(dp(14),dp(4),dp(14),dp(4));body.addView(page,-1,-2);
        LinearLayout header=ui.row();page.addView(header,-1,dp(36));
        header.addView(ui.text("Care",23,ui.ink,true),new LinearLayout.LayoutParams(0,-2,1));
        android.widget.ImageButton gear=new android.widget.ImageButton(activity);gear.setImageResource(R.drawable.menu_gear);gear.setColorFilter(ui.green);gear.setBackgroundColor(android.graphics.Color.TRANSPARENT);gear.setContentDescription("App tools and settings");gear.setOnClickListener(v->settings.run());header.addView(gear,dp(36),dp(36));
        try {
            JSONArray events=store.events();JSONObject profile=store.profile();Instant now=Instant.now();
            UsageTotals.Summary totals=usage.summary();int back=0;double liters=0;
            for(int i=0;i<events.length();i++){JSONObject e=events.getJSONObject(i);if("backflush".equals(e.optString("kind")))back++;if("water".equals(e.optString("kind")))liters+=e.optDouble("amount_l");}
            LinearLayout strip=ui.row();strip.setTag("care-stats");strip.setPadding(dp(4),dp(4),dp(4),dp(4));strip.setBackground(ui.shape(ui.green,0,18));page.addView(strip,-1,-2);
            String[] nums={totals.shotCount,totals.groundWeight.replaceAll("0+ kg$"," kg").replace(". kg"," kg"),Integer.toString(back),formatLiters(liters)};
            String[] labels={"shots","ground","backflushes","water"};
            for(int i=0;i<4;i++){LinearLayout cell=ui.column();cell.setGravity(Gravity.CENTER);strip.addView(cell,new LinearLayout.LayoutParams(0,-2,1));TextView n=ui.text(nums[i],17,0xffffffff,true),label=ui.text(labels[i],9,0xffe9f2ec,false);n.setGravity(Gravity.CENTER);label.setGravity(Gravity.CENTER);cell.addView(n,-1,-2);cell.addView(label,-1,-2);}
            strip.setOnClickListener(v->totalsAction.run());strip.setContentDescription("Usage totals and monthly history");
            LinearLayout warm=ui.card(page,"care-warm");LinearLayout warmTitle=ui.row();warm.addView(warmTitle,-1,-2);
            TextView heading=ui.text("Warm-up",15,ui.ink,true);warmTitle.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
            heatMessage=ui.text("Ready was not observed",12,ui.green,true);heatMessage.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);warmTitle.addView(heatMessage,new LinearLayout.LayoutParams(0,-2,1.3f));
            warmGraph=new DialGraphView(activity);warm.addView(warmGraph,-1,dp(64));
            JSONObject last=latest(events,"backflush");int limit=storeProfileReminders().optInt("shots",60),count=-1;String status="Not logged yet";
            if(last!=null){long days=Math.max(0,Duration.between(Instant.parse(last.getString("utc")),now).toDays());try{count=countShotsAfter(new JSONObject().put("brews",usage.currentBrews()),Instant.parse(last.getString("utc")));}catch(Exception ignored){}
                long left=storeProfileReminders().optInt("days",30)-days;status=days+" days ago · "+(left<=0||count>=limit?"due today":count<0?"due in "+left+" days":"due in "+(limit-count)+" shots");}
            LinearLayout backCard=ui.card(page,"care-backflush");LinearLayout br=ui.row();backCard.addView(br,-1,-2);br.addView(new LimitRing(activity,count,limit),dp(56),dp(56));
            LinearLayout words=ui.column();LinearLayout.LayoutParams w=new LinearLayout.LayoutParams(0,-2,1);w.leftMargin=dp(13);br.addView(words,w);words.addView(ui.text("Backflush",15,ui.ink,true),-1,-2);words.addView(ui.text(status,11,ui.muted,false),-1,-2);
            LinearLayout buttons=ui.row();LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.topMargin=dp(4);backCard.addView(buttons,bp);
            buttons.addView(ui.pill("Log backflush",true,actions::markBackflush),new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,-2,1);hp.leftMargin=dp(8);buttons.addView(ui.pill("History",false,()->actions.history("backflush")),hp);
            LinearLayout jobs=ui.card(page,"care-jobs");TextView title=ui.text("Care jobs",15,ui.ink,true);jobs.addView(title,-1,-2);
            title.setOnClickListener(v->LightDialogs.builder(activity).setTitle("Care jobs").setItems(new String[]{"My water","New water batch history","Care help"},(d,i)->{if(i==0)actions.editProfile(profile);else if(i==1)actions.history("water");else LightDialogs.builder(activity).setTitle("Care help").setMessage("Run backflush on the machine before logging it. Follow Meraki’s instructions for descaling. Companion does not control Drain Mode or declare boilers safe to drain.").setPositiveButton("Close",null).show();}).setNegativeButton("Cancel",null).show());
            CareDue.Job water=CareDue.water(events,now),steam=CareDue.steam(events,now),grinder=CareDue.grinder(events,now);
            ui.divider(jobs);ui.job(jobs,"New water batch",CareJobsLayout.status(water,CareDue.WATER_DAYS,false),CareJobsLayout.progress(water,CareDue.WATER_DAYS,false),water.due(),"Log water","water",()->actions.logWater(profile),()->actions.history("water"));
            ui.divider(jobs);ui.job(jobs,"Steam wand soak",CareJobsLayout.status(steam,CareDue.STEAM_DAYS,true),CareJobsLayout.progress(steam,CareDue.STEAM_DAYS,true),steam.due(),"Done","steam",actions::markSteamWandSoak,()->actions.history("steam_wand_soak"));
            ui.divider(jobs);ui.job(jobs,"Clean the grinder",CareJobsLayout.status(grinder,CareDue.GRINDER_DAYS,false),CareJobsLayout.progress(grinder,CareDue.GRINDER_DAYS,false),grinder.due(),"Done","grinder",actions::markGrinderClean,()->actions.history("grinder_clean"));
            JSONObject descale=latest(events,"descale");ui.divider(jobs);ui.job(jobs,"Descale",descale==null?"Not logged yet":formatDate(descale.optString("utc")),0,false,"Done","descale",actions::markDescale,()->actions.history("descale"));
            LinearLayout history=ui.card(page,"care-history");history.addView(ui.text("Machine history",15,ui.ink,true),-1,-2);LinearLayout historyRow=ui.row();history.addView(historyRow,-1,-2);
            String[] kinds={"steam","hot_water","group_flush","no_water_flow"},names={"Steam","Hot water","Flushes","Faults"};
            for(int i=0;i<4;i++){String k=kinds[i];TextView pill=ui.pill(names[i],false,()->actions.history(k));pill.setTextSize(10);pill.setPadding(dp(2),dp(2),dp(2),dp(2));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i>0)lp.leftMargin=dp(4);historyRow.addView(pill,lp);}
            double estimated=usage.estimatedWaterMl();if(estimated>0)strip.setContentDescription(String.format(Locale.US,"Usage totals and monthly history · %.1f ml estimated water from hand-entered shots (yield only)",estimated));
        }catch(Exception e){page.addView(ui.text("Care records are unavailable. Original files retained.",16,ui.muted,true));}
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
            addDescale(left,events);addWater(right,events);
            LinearLayout cleaning=new LinearLayout(activity);
            body.addView(cleaning);
            LinearLayout grinderColumn=new LinearLayout(activity),steamColumn=new LinearLayout(activity);
            grinderColumn.setOrientation(LinearLayout.VERTICAL);steamColumn.setOrientation(LinearLayout.VERTICAL);
            cleaning.addView(grinderColumn,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams steamLp=new LinearLayout.LayoutParams(0,-2,1);steamLp.leftMargin=dp(8);cleaning.addView(steamColumn,steamLp);
            CareDue.Job grinder=CareDue.grinder(events,Instant.now()),steam=CareDue.steam(events,Instant.now());
            LinearLayout grinderCard=card(grinderColumn);heading(grinderCard,"Clean the grinder",grinder.status(CareDue.GRINDER_DAYS));
            grinderCard.addView(button("Mark done",actions::markGrinderClean,false));
            LinearLayout steamCard=card(steamColumn);heading(steamCard,"Soak the steam wand",steam.status(CareDue.STEAM_DAYS)+" · "+steam.uses()+" / 15 steam uses");
            steamCard.addView(button("Mark done",actions::markSteamWandSoak,false));
            addHealth(body);
            body.addView(button("Care help",()->LightDialogs.builder(activity).setTitle("Care help")
             .setMessage("Run backflush on the machine before logging it. Follow Meraki’s instructions for descaling. Companion does not control Drain Mode or declare boilers safe to drain. Log each new water batch you mix or open. Scale estimates require water calibration.")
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
        if(CareDue.water(events,Instant.now()).due())status.append("\nDue now");
        LinearLayout box=card(body);heading(box,"New water batch",status.toString());box.setOnClickListener(v->actions.editProfile(profile));
        buttons(box,button("Log water",()->actions.logWater(profile),true),button("My water",()->actions.editProfile(profile),false));
        box.addView(button("New water batch history",()->actions.history("water"),false));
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
