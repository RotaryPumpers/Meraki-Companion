package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.io.*;import com.rotarypumpers.meraki.core.*;



final class RecipeQuickChanges {
    private RecipeQuickChanges() {}
    static int quickValue(MainActivity __activity, JSONObject recipe, int field) {
        if (field == 3) {
            String mode = recipe.optString(com.rotarypumpers.meraki.MainActivity.QUICK_KEYS[field], "keep");
            if ("keep".equals(mode)) return __activity.recordFresh() && __activity.recordSample != null ? __activity.recordSample.preferences[0] : -1;
            return "on".equals(mode) ? 1 : 0;
        }
        double n = recipe.optDouble(com.rotarypumpers.meraki.MainActivity.QUICK_KEYS[field], Double.NaN);
        return Double.isFinite(n) ? (int)Math.round(n * (field == 0 ? 10 : 1)) : -1;
    }

    static int observedQuick(MainActivity __activity, int field) {
        switch (field) {
            case 0: return __activity.recordSample.registers[4];
            case 1: return __activity.recordSample.registers[23] / 10;
            case 2: return __activity.recordSample.registers[11] / 10 + 5;
            default: return __activity.recordSample.preferences[0];
        }
    }

    static String quickLabel(MainActivity __activity, int field, int value, boolean detail) {
        if (value < 0) return "—";
        switch (field) {
            case 0: return String.format(Locale.US, "%.1f g", value / 10.0);
            case 1: return detail ? String.format(Locale.US, "%.1f g", (double)value) : value + " g";
            case 2: return value + "°";
            default: return value == 1 ? "On" : "Off";
        }
    }

    static void addQuickControls(MainActivity __activity, LinearLayout recipeCard) {
        LinearLayout footer = new LinearLayout(__activity);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(0,__activity.dp(3),0,0);
        LinearLayout heading = new LinearLayout(__activity);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView caption=__activity.text("Next shot only",12,com.rotarypumpers.meraki.MainActivity.MUTED);
        caption.setPadding(0,0,0,0);
        heading.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        __activity.quickReset = __activity.button("Reset",()->__activity.quickSubmit(-1,0));
        __activity.quickReset.setBackgroundColor(Color.TRANSPARENT);
        __activity.quickReset.setEnabled(false);
        __activity.quickReset.setPadding(__activity.dp(4),0,__activity.dp(4),0);__activity.quickReset.setMinHeight(__activity.dp(28));__activity.quickReset.setMinimumHeight(__activity.dp(28));
        heading.addView(__activity.quickReset,new LinearLayout.LayoutParams(-2,-2));
        footer.addView(heading);
        LinearLayout row = new LinearLayout(__activity);
        for (int i=0;i<4;i++) {
            final int field=i;
            QuickControlButton b=new QuickControlButton(__activity,com.rotarypumpers.meraki.MainActivity.QUICK_NAMES[i],__activity.face);
            b.setOnClickListener(v->{if(!__activity.blockDuringRecipe())__activity.quickEdit(field);});
            __activity.quickButtons[i]=b;
            b.setEnabled(false);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(i>0) lp.leftMargin=__activity.dp(6);
            row.addView(b,lp);
        }
        LinearLayout.LayoutParams rowSize=new LinearLayout.LayoutParams(-1,-2);
        rowSize.topMargin=__activity.dp(6);
        footer.addView(row,rowSize);
        if(__activity.getResources().getConfiguration().screenHeightDp<500)footer.setVisibility(View.GONE);
        recipeCard.addView(footer);
    }

    static boolean quickReady(MainActivity __activity) {
        boolean pending=__activity.temperatureBusy.get() || __activity.recordAction.active() || __activity.recipeOperation.active()
                || __activity.pendingRecipe() || __activity.pendingTemperature() || __activity.pendingYield() || __activity.pendingDose()
                || __activity.getPreferences(0).contains("pi_request_id") || __activity.getPreferences(0).contains("home_request_id");
        return (__activity.selectedRecipe!=null || __activity.quickBase!=null) && NextShotRecipe.allow(
                !__activity.stockPin.isEmpty() && __activity.verifiedStockGeneration==__activity.connectionGeneration,
                pending,__activity.recordFresh(),__activity.recordSample,__activity.recordState);
    }

    static void renderQuick(MainActivity __activity) {
        if(__activity.quickReset==null || __activity.quickChanges==null)return;
        boolean observed=__activity.recordFresh() && __activity.recordSample!=null && !__activity.stockPin.isEmpty();
        JSONObject base=__activity.quickBase!=null ? __activity.quickBase : __activity.selectedRecipe;
        StringBuilder changes=new StringBuilder();
        for(int i=0;i<4;i++){
            int original=base==null ? -1 : __activity.quickValue(base,i);
            int value=observed ? __activity.observedQuick(i) : original;
            boolean changed=__activity.quickBase!=null && observed && original!=value;
            QuickControlButton b=__activity.quickButtons[i];
            b.display(__activity.quickLabel(i,value,false),changed);
            b.setEnabled(__activity.quickReady() && !__activity.quickRetryRequired && !__activity.quickRestore.consumed());
            b.setAlpha(b.isEnabled()?1f:.55f);
            if(changed){
                if(changes.length()>0)changes.append('\n');
                String before=__activity.quickLabel(i,original,true);
                if(i<2)before=before.replace(" g","");
                changes.append(com.rotarypumpers.meraki.MainActivity.QUICK_NAMES[i]).append(" ").append(before)
                    .append(" → ").append(__activity.quickLabel(i,value,true)).append(" (this shot)");
            }
        }
        if(__activity.quickBase!=null && __activity.quickRestore.repeatedBrew())changes.append("\nNext-shot change still active");
        if(__activity.quickRetryRequired && __activity.quickBase!=null)changes.append("\nCheck machine settings, then Reset.");
        __activity.quickChanges.setText(changes.toString().trim());
        __activity.quickChanges.setVisibility(changes.length()>0?View.VISIBLE:View.GONE);
        __activity.quickReset.setEnabled(__activity.quickReady() && __activity.quickBase!=null);
    }

    static void quickEdit(MainActivity __activity, int field) {
        if(!__activity.quickReady() || __activity.quickRetryRequired || __activity.quickRestore.consumed())return;
        int observed=__activity.observedQuick(field);
        if(field==3){
            final int generation=__activity.connectionGeneration;
            final JSONObject recipe=__activity.selectedRecipe;
            final int target=observed==1?0:1;
            String action=target==1?"On":"Off";
            LightDialogs.builder(__activity).setTitle("Turn pre-infusion "+action+" for the next shot?")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Turn "+action,(dialog,which)->{
                    if(generation==__activity.connectionGeneration && recipe==__activity.selectedRecipe && __activity.quickReady()
                            && observed==__activity.observedQuick(field))__activity.quickSubmit(field,target);
                }).show();
            return;
        }
        int[] low={10,10,85}, high={309,99,96};
        int[] value={Math.max(low[field],Math.min(high[field],observed))};
        String pin=__activity.stockPin;
        JSONObject recipe=__activity.selectedRecipe;
        LinearLayout row=new LinearLayout(__activity);
        row.setGravity(Gravity.CENTER);
        TextView readout=__activity.text(__activity.quickLabel(field,value[0],false),20,com.rotarypumpers.meraki.MainActivity.FG);
        readout.setGravity(Gravity.CENTER);
        Button minus=__activity.button("−",()->{}),plus=__activity.button("+",()->{});
        Runnable draw=()->{readout.setText(__activity.quickLabel(field,value[0],false));minus.setEnabled(value[0]>low[field]);plus.setEnabled(value[0]<high[field]);};
        minus.setOnClickListener(v->{value[0]--;draw.run();});plus.setOnClickListener(v->{value[0]++;draw.run();});
        row.addView(minus);row.addView(readout,new LinearLayout.LayoutParams(__activity.dp(100),-2));row.addView(plus);draw.run();
        LightDialogs.builder(__activity).setTitle(com.rotarypumpers.meraki.MainActivity.QUICK_NAMES[field]+" for next shot").setView(row)
            .setNegativeButton("Cancel",null).setPositiveButton("Apply",(dialog,which)->{
                if(recipe==__activity.selectedRecipe && pin.equals(__activity.stockPin) && __activity.quickReady() && observed==__activity.observedQuick(field))
                    __activity.quickSubmit(field,value[0]);
            }).show();
    }

    static void quickSubmit(MainActivity __activity, int field, int value) { __activity.quickSubmit(field,value,null); }

    static void quickSubmit(MainActivity __activity, int field, int value, Runnable verified) {
        if(!__activity.quickReady() || (field>=0 && (__activity.quickRetryRequired || __activity.quickRestore.consumed())))return;
        if(field>=0 && value==__activity.observedQuick(field))return;
        try{
            int[] observed={__activity.observedQuick(0),__activity.observedQuick(1),__activity.observedQuick(2),__activity.observedQuick(3)};
            JSONObject base=__activity.quickBase!=null ? __activity.quickBase : NextShotRecipe.baseline(__activity.selectedRecipe,observed[3]);
            JSONObject target=NextShotRecipe.target(base,observed,field,value);
            boolean restore=true;
            for(int i=0;i<4;i++)restore &= __activity.quickValue(base,i)==__activity.quickValue(target,i);
            final String pin=__activity.stockPin;
            if(!__activity.getPreferences(0).edit().putString("quick_base_"+pin,base.toString()).commit())
                throw new IOException("Could not save the recipe for Reset");
            __activity.quickBase=base;
            __activity.quickRetryRequired=true;
            __activity.disconnect();
            __activity.recordAction.begin(true,SystemClock.elapsedRealtime(),true);
            final boolean returning=restore;
            __activity.recordPausePoll(()->__activity.requestRecipeControls(target,pin,returning,verified),true);
        }catch(Exception e){__activity.toast("Next-shot settings: "+e.getMessage());}
    }

    static void quickSample(MainActivity __activity, String pin) {
        if(!pin.equals(__activity.stockPin)){
            __activity.stockPin=pin;
            String saved=__activity.getPreferences(0).getString("quick_base_"+pin,"");
            try{__activity.quickBase=saved.isEmpty()?null:new JSONObject(saved);}catch(JSONException e){__activity.quickBase=null;}
            __activity.quickRestore.connected(__activity.quickBase!=null && !pin.equals(__activity.quickReconnectPin));
            __activity.quickReconnectPin="";
        }
        PendingApplyCheck.onSample(__activity);
        if(__activity.quickBase==null){__activity.quickRetryRequired=false;return;}
        boolean steaming=__activity.recordSample.registers[24]==1 || (__activity.recordSample.registers[33]&0x4000)!=0;
        if(__activity.quickRestore.sample(SystemClock.elapsedRealtime(),__activity.recordSample.active,steaming,__activity.quickReady()) && !__activity.quickRetryRequired)
            __activity.quickSubmit(-1,0);
    }

}
