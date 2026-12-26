package com.rotarypumpers.meraki;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
    private static final String[] JOB_KINDS={"grinder_clean","steam_wand_soak","water","backflush","descale"};
    private static final String[] JOB_LABELS={"Clean the grinder","Steam wand soak","New water batch","Backflush","Descale"};
    void markBackflush(){backflushDialog(null,null);}
    private void backflushDialog(JSONObject moving,String historyKind){
        int[] cycles={2};
        LightDialogs.builder(activity).setTitle(moving==null?"Log backflush now?":"Move to Backflush")
            .setView(backflushNote())
            .setSingleChoiceItems(new String[]{"2 cycles · recommended","1 cycle completed"},0,(d,w)->cycles[0]=w==0?2:1)
            .setNegativeButton("Cancel",null).setPositiveButton(moving==null?"Mark Done":"Move",(d,w)->{
                if(moving==null)saveManual(()->store.addBackflush(cycles[0]),"Backflush");
                else saveEdit(()->store.moveManual(moving.getString("id"),"backflush",cycles[0],0,null,null),historyKind);
            }).show();
    }
    private View backflushNote(){
        TextView note=page.text("Run the machine’s own Backflush program first. This only adds a phone log.",14,CompanionPalette.MUTED);
        note.setPadding(page.dp(20),page.dp(12),page.dp(20),page.dp(8));return note;
    }
    void markGrinderClean(){confirm("Log grinder cleaning now?",null,store::addGrinderClean,"Grinder cleaning");}
    void markSteamWandSoak(){confirm("Log steam wand soak now?",null,store::addSteamWandSoak,"Steam wand soak");}
    void markDescale(){confirm("Log descale now?","This records that you completed a descale using Meraki's instructions. Companion will not start Drain Mode or control a valve.",store::addDescale,"Descale");}
    private void confirm(String title,String message,ManualChange change,String job){
        AlertDialog.Builder dialog=LightDialogs.builder(activity).setTitle(title).setNegativeButton("Cancel",null)
            .setPositiveButton("Mark Done",(d,w)->saveManual(change,job));
        if(message!=null)dialog.setMessage(message);
        dialog.show();
    }
    private interface Change { void run() throws Exception; }
    private interface ManualChange { String run() throws Exception; }
    private void saveManual(ManualChange change,String job){
        try{
            String id=change.run();refresh.run();
            CareUndoNotice.show(activity,job+" logged",()->{
                try{store.removeManual(id);refresh.run();}catch(Exception e){failure(e);}
            });
        }catch(Exception e){failure(e);}
    }
    private void failure(Exception e){ReadableMessage.show(activity,"Not saved: "+(e.getMessage()==null?"maintenance record error":e.getMessage()));}
    private void saveEdit(Change change,String historyKind){
        try{change.run();refresh.run();history(historyKind);}catch(Exception e){failure(e);}
    }

    void editProfile(JSONObject current){
        LinearLayout form=form();Spinner type=spinner(current.optString("water"));form.addView(page.text("My water",13,CompanionPalette.MUTED));form.addView(type);
        EditText product=input("Additives (optional)",current.optString("product",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);product.setHint("Additives or product, e.g. Third Wave / Lotus");form.addView(product);
        EditText ppm=input("ppm (optional)",number(current.opt("hardness_ppm")),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);form.addView(ppm);
        EditText dh=input("°dH (optional)",number(current.opt("hardness_dh")),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);form.addView(dh);
        LightDialogs.builder(activity).setTitle("My water").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            try{store.updateProfile(waterId(type.getSelectedItemPosition()),product.getText().toString(),parseOptional(ppm.getText().toString()),parseOptional(dh.getText().toString()));ReadableMessage.show(activity,"Water profile saved");refresh.run();}
            catch(Exception e){ReadableMessage.show(activity,"Water profile not saved: "+e.getMessage());}
        }).show();
    }
    void logWater(JSONObject profile){waterForm(profile,null,null);}
    private void waterForm(JSONObject profile,JSONObject moving,String historyKind){
        LinearLayout form=form();Spinner type=spinner(profile.optString("water"));form.addView(page.text("Water type",13,CompanionPalette.MUTED));form.addView(type);
        EditText product=input("Additives (optional)",profile.optString("product",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);product.setHint("Additives or product, e.g. Third Wave / Lotus");form.addView(product);
        form.addView(page.text("Amount",13,CompanionPalette.MUTED));
        EditText amount=input("Litres",String.format(Locale.US,"%.3f",3.785),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout amountRow=new LinearLayout(activity);amountRow.setGravity(Gravity.CENTER_VERTICAL);amountRow.addView(amount,new LinearLayout.LayoutParams(0,-2,1));
        TextView litersUnit=page.text("L",16,CompanionPalette.TEXT);litersUnit.setGravity(Gravity.CENTER);litersUnit.setPadding(page.dp(12),0,page.dp(4),0);amountRow.addView(litersUnit,new LinearLayout.LayoutParams(page.dp(32),-2));form.addView(amountRow);
        long[] when={System.currentTimeMillis()};Button date=page.button("When: Now",()->{},false);date.setOnClickListener(v->pickDateTime(when,()->date.setText("When: "+DateTimeFormatter.ofPattern("MMM d, h:mm a",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(when[0])))));if(moving==null)form.addView(date);
        LinearLayout presets=new LinearLayout(activity);presets.setOrientation(LinearLayout.VERTICAL);
        String[] labels={"1 gal","½ gal","1 L","2 L","Other"};double[] values={3.785,1.893,1,2,Double.NaN};
        int[][] rows={{0,1,2},{3,4}};
        for(int[] indexes:rows){LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);for(int j=0;j<indexes.length;j++){
            final int index=indexes[j];Button choice=page.button(labels[index],()->{if(Double.isFinite(values[index]))amount.setText(String.format(Locale.US,"%.3f",values[index]));else{amount.setText("");amount.requestFocus();}},false);
            choice.setTextSize(11);choice.setSingleLine(true);choice.setMinHeight(page.dp(38));choice.setMinimumHeight(page.dp(38));choice.setPadding(page.dp(3),page.dp(1),page.dp(3),page.dp(1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(j>0)lp.leftMargin=page.dp(5);row.addView(choice,lp);
        }presets.addView(row);}
        form.addView(presets);
        LightDialogs.builder(activity).setTitle(moving==null?"Log new water batch now?":"Move to New water batch").setMessage("Log a new water batch you mix or open, not everything the machine used. Follow the machine’s water guidance.").setView(form).setNegativeButton("Cancel",null).setPositiveButton(moving==null?"Mark Done":"Move",(d,w)->{
            try{double liters=Double.parseDouble(amount.getText().toString().trim());String water=waterId(type.getSelectedItemPosition()),additives=product.getText().toString();
                if(moving==null)saveManual(()->store.addWater(liters,water,additives,Instant.ofEpochMilli(when[0])),"New water batch");
                else saveEdit(()->store.moveManual(moving.getString("id"),"water",0,liters,water,additives),historyKind);}
            catch(Exception e){ReadableMessage.show(activity,"Water not logged: "+(e.getMessage()==null?"enter a valid amount":e.getMessage()));}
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
            List<JSONObject> selected=historyEvents(store.events(),kind);
            TextView footer=page.text("Tap ⋯ to fix an entry you logged by mistake.",13,CompanionPalette.MUTED);
            footer.setPadding(page.dp(20),page.dp(12),page.dp(20),page.dp(8));
            AlertDialog.Builder builder=LightDialogs.builder(activity).setTitle("Maintenance history").setView(footer).setPositiveButton("Close",null);
            if(selected.isEmpty()){builder.setMessage("No records yet.").show();return;}
            String[] labels=new String[selected.size()];for(int i=0;i<selected.size();i++)labels[i]=eventLabel(selected.get(i));
            AlertDialog[] dialog={null};
            ArrayAdapter<String> adapter=new ArrayAdapter<String>(LightDialogs.context(activity),android.R.layout.simple_list_item_1,labels){
                @Override public View getView(int position,View convertView,ViewGroup parent){
                    JSONObject event=selected.get(position);
                    LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(page.dp(20),page.dp(8),page.dp(12),page.dp(8));
                    TextView label=page.text(getItem(position),15,CompanionPalette.TEXT);
                    row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                    if(MaintenanceStore.editable(event)){
                        Button edit=page.button("⋯",()->{dialog[0].dismiss();eventOptions(event,kind);},false);
                        edit.setTag("care-edit-"+event.optString("id"));
                        edit.setContentDescription("Edit "+eventLabel(event));edit.setMinHeight(page.dp(48));
                        row.addView(edit,new LinearLayout.LayoutParams(page.dp(56),-2));
                    }
                    return row;
                }
            };
            dialog[0]=builder.setAdapter(adapter,(d,n)->eventOptions(selected.get(n),kind)).show();
        }catch(Exception e){ReadableMessage.show(activity,"History unavailable: "+e.getMessage());}
    }
    /** Only the Faults button deliberately groups two machine fault kinds. */
    static List<JSONObject> historyEvents(JSONArray events,String kind)throws Exception{
        List<JSONObject> selected=new ArrayList<>();
        for(int i=0;i<events.length();i++){
            JSONObject event=events.getJSONObject(i);String actual=event.optString("kind");
            boolean match=kind==null||kind.equals(actual);
            if("no_water_flow".equals(kind))match="no_water_flow".equals(actual)||"tank_removed".equals(actual);
            if("water".equals(kind))match=MaintenanceStore.waterBatch(event);
            if(match)selected.add(event);
        }
        selected.sort((a,b)->b.optString("utc").compareTo(a.optString("utc")));
        return selected;
    }
    static String eventLabel(JSONObject e){
        String at=MaintenancePage.formatDate(e.optString("utc"));String kind=e.optString("kind");
        if(kind.equals("backflush"))return "Backflush · "+e.optInt("cycles")+" cycles\n"+at;
        if(kind.equals("tank_removed"))return "Tank removed · "+("shot".equals(e.optString("activity"))?"shot stopped":"hot water stopped by the machine")+String.format(Locale.US," · %.1f s · %.1f g · ",e.optDouble("duration_s"),e.optDouble("amount_g"))+at;
        if(kind.equals("no_water_flow"))return "No water flow · "+at;
        if(kind.equals("group_flush"))return "Group flush · "+Math.round(e.optDouble("duration_s"))+" s · "+Math.round(e.optDouble("ml"))+" ml · "+at;
        if(kind.equals("steam")||kind.equals("hot_water"))return (kind.equals("steam")?"Steam":e.optBoolean("interrupted")?"Hot water · interrupted":"Hot water")+" · "+Math.round(e.optDouble("duration_s"))+" s"+(kind.equals("steam")?"":" · "+Math.round(e.optDouble("ml"))+" ml")+" · "+at;
        if(kind.equals("descale"))return "Descale · manually logged\n"+at;
        if(kind.equals("grinder_clean"))return "Clean the grinder · manually logged\n"+at;
        if(kind.equals("steam_wand_soak"))return "Steam wand soak · manually logged\n"+at;
        if(kind.equals("steam_use"))return "Steam use · "+at;
        if(MaintenanceStore.waterBatch(e)){
            String label="New water batch";
            if(Double.isFinite(e.optDouble("amount_l")))label+=" · "+String.format(Locale.US,"%.2f L",e.optDouble("amount_l"));
            if(!e.optString("water").isEmpty())label+=" · "+waterLabel(e.optString("water"));
            if(!e.optString("product").isEmpty())label+=" · "+e.optString("product");
            return label+"\n"+at;
        }
        if(kind.equals("tank_refill"))return "Tank refill · "+at;
        return "Maintenance entry · "+at;
    }
    private void eventOptions(JSONObject event,String historyKind){
        if(!MaintenanceStore.editable(event)){LightDialogs.builder(activity).setTitle(eventLabel(event)).setPositiveButton("Close",null).show();return;}
        LightDialogs.builder(activity).setTitle(eventLabel(event)).setItems(new String[]{"Move to…","Change date/time","Delete"},(d,w)->{
            if(w==0)LightDialogs.builder(activity).setTitle("Move to…").setItems(JOB_LABELS,(x,index)->{
                String target=JOB_KINDS[index];
                if(target.equals(event.optString("kind"))){history(historyKind);return;}
                if("backflush".equals(target))backflushDialog(event,historyKind);
                else if("water".equals(target)){try{waterForm(store.profile(),event,historyKind);}catch(Exception e){failure(e);}}
                else saveEdit(()->store.moveManual(event.getString("id"),target,0,0,null,null),historyKind);
            }).setNegativeButton("Cancel",null).show();
            else if(w==1){
                long[] when={Instant.parse(event.optString("utc")).toEpochMilli()};
                pickDateTime(when,()->saveEdit(()->store.changeManualDate(event.getString("id"),Instant.ofEpochMilli(when[0])),historyKind));
            }else LightDialogs.builder(activity).setTitle("Delete this entry?").setNegativeButton("Cancel",null)
                .setPositiveButton("Delete",(x,y)->saveEdit(()->store.removeManual(event.getString("id")),historyKind)).show();
        }).setNegativeButton("Cancel",null).show();
    }
}
