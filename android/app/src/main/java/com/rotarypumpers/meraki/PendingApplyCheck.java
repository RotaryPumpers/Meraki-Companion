package com.rotarypumpers.meraki;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.rotarypumpers.meraki.core.RecordPresentation;
import org.json.JSONObject;
import java.util.Locale;

/** Read-only recovery of a stale Apply block. Never submits or restores machine settings. */
final class PendingApplyCheck {
    private PendingApplyCheck() {}
    static boolean quickPending(MainActivity a) {
        return a.quickRetryRequired || a.quickRestore.consumed();
    }
    static boolean controlsPending(MainActivity a) {
        SharedPreferences p=a.getPreferences(0);
        return a.pendingRecipe() || a.pendingTemperature() || a.pendingYield() || a.pendingDose()
            || p.contains("pi_request_id") || p.contains("home_request_id") || quickPending(a);
    }
    static boolean idle(MainActivity a) {return idle(a,false);}
    private static boolean idle(MainActivity a,boolean ownsReadLock) {
        return a.foreground && a.temperatureAllowed && (ownsReadLock?a.temperatureBusy.get():!a.temperatureBusy.get()) && !a.recipeOperation.active()
            && !a.recordAction.active() && !a.stockPin.isEmpty() && a.verifiedStockGeneration==a.connectionGeneration
            && RecordPresentation.canAdjust(a.recordFresh(),a.recordSample,a.recordState);
    }
    static JSONObject recipePlan(SharedPreferences p) {
        try {
            if(!p.getBoolean("recipe_pending",false))return null;
            int dose=p.getInt("recipe_dose",-1),yield=p.getInt("recipe_yield",-1),temp=p.getInt("recipe_temperature",-1);
            if(dose<10||dose>309||yield<10||yield>99||temp<85||temp>96)return null;
            String mode=p.getString("recipe_pi_mode","");
            if(p.getInt("recipe_total",3)==3)mode="keep";
            else if(p.contains("pi_target")&&"set_preinfusion".equals(p.getString("recipe_step","")))mode=p.getBoolean("pi_target",false)?"on":"off";
            return new JSONObject().put("dose_g",dose/10.0).put("yield_g",yield).put("brew_c",temp).put("preinfusion_mode",mode.isEmpty()?"unknown":mode);
        } catch(Exception e){return null;}
    }
    static String settings(JSONObject r) {
        if(r==null)return "Original settings are unavailable.";
        String mode=r.optString("preinfusion_mode","keep");
        return String.format(Locale.US,"Dose %.1f g · yield %.0f g · temperature %.0f°C%s",
            r.optDouble("dose_g"),r.optDouble("yield_g"),r.optDouble("brew_c"),
            mode.equals("keep")?"":mode.equals("unknown")?" · pre-infusion not recorded":" · pre-infusion "+mode);
    }
    static String step(String raw) {
        switch(raw){case "set_dose":return "dose";case "set_yield":return "yield";
            case "set_temperature":return "temperature";case "set_preinfusion":case "preinfusion_ready":return "pre-infusion";default:return "recipe settings";}
    }
    static String description(MainActivity a) {
        SharedPreferences p=a.getPreferences(0);StringBuilder s=new StringBuilder();
        JSONObject base=a.quickBase,plan=recipePlan(p);
        if(base!=null&&(quickPending(a)||a.pendingRecipe())){
            s.append("A next-shot change or its reset has not been confirmed.\nOriginal settings: ").append(settings(base)).append('.');
            if(plan!=null){
                String[] keys={"dose_g","yield_g","brew_c"},names={"Dose","Yield","Temperature"};
                for(int i=0;i<keys.length;i++)if(plan.optDouble(keys[i])!=base.optDouble(keys[i])){
                    String format=i==0?"%.1f g":i==1?"%.0f g":"%.0f°C";
                    s.append("\n").append(names[i]).append(" was requested at ").append(String.format(Locale.US,format,plan.optDouble(keys[i])))
                        .append(" for the next shot; original setting is ").append(String.format(Locale.US,format,base.optDouble(keys[i]))).append('.');
                }
                s.append("\nLast requested: ").append(settings(plan)).append('.');
            }
            if(p.contains("pi_target")&&a.pendingRecipe())s.append("\nRequested pre-infusion: ").append(p.getBoolean("pi_target",false)?"on":"off").append('.');
        }else if(quickPending(a))s.append("A next-shot reset has not been confirmed. The original change is unavailable.");
        if(a.pendingRecipe()){
            if(s.length()>0)s.append("\n\n");
            s.append("The previous recipe change is still pending");
            String stage=p.getString("recipe_step","");
            if(!stage.isEmpty())s.append(" at ").append(step(stage));
            s.append(" (").append(p.getInt("recipe_completed",0)).append(" of ").append(p.getInt("recipe_total",3)).append(" steps verified).");
            if(base==null&&plan!=null)s.append("\nRequested: ").append(settings(plan)).append('.');
        }
        for(RecipeControlScreen.Control c:RecipeControlScreen.Control.values())if(c.pending(a)){
            int target=p.getInt(c.field("target"),-1);
            s.append("\n\n").append(c.label).append(" change awaiting confirmation");
            if(target>=0)s.append(": ").append(c.format(target));
            s.append('.');
        }
        if(p.contains("pi_request_id"))s.append("\n\nPre-infusion change awaiting confirmation: ").append(p.getBoolean("pi_target",false)?"on":"off").append('.');
        if(p.contains("home_request_id"))s.append("\n\nHome appearance change awaiting confirmation.");
        if(s.length()==0)s.append("Connect to the idle machine and check pending settings first.");
        else {
            if(idle(a)){s.append("\n\nMachine now: ").append(RecordPresentation.observed(a.recordSample)).append('.');
                if(base!=null)s.append("\nDifferent from original: ").append(differences(a,base));
                if(plan!=null)s.append("\nDifferent from requested: ").append(differences(a,plan));
            }
            s.append("\n\nCheck the live settings now. Nothing will be sent to the machine.");
        }
        if(!idle(a))s.append("\nThe machine must be connected, idle and not applying another change.");
        return s.toString().trim();
    }
    static void message(MainActivity a,String title,String text){
        LightDialogs.builder(a).setTitle(title).setMessage(text).setPositiveButton("OK",null).show();
    }
    static void show(MainActivity a) {
        if(!controlsPending(a)){message(a,"Apply unavailable",description(a));return;}
        LightDialogs.builder(a).setTitle("Check pending settings").setMessage(description(a))
            .setNegativeButton("Close",null).setPositiveButton("Check with machine now",(d,w)->check(a)).show();
    }
    static void check(MainActivity a) {
        if(!idle(a)||!a.temperatureBusy.compareAndSet(false,true)){message(a,"Check pending settings","Connect to the idle machine and wait for any settings operation to finish. Nothing was changed.");return;}
        final int generation=a.connectionGeneration;final String pin=a.stockPin;
        final long sampleAt=a.recordSampleAt, deadline=SystemClock.elapsedRealtime()+3500;
        Handler handler=new Handler(Looper.getMainLooper());
        handler.post(new Runnable(){public void run(){
            if(a.isFinishing()||a.isDestroyed()||!a.foreground){a.temperatureBusy.set(false);return;}
            if(generation!=a.connectionGeneration||!pin.equals(a.stockPin)||!idle(a,true)){
                a.temperatureBusy.set(false);
                message(a,"Check pending settings","The connection or machine state changed. Nothing was cleared or sent. Try again when the machine is idle.");return;
            }
            if(a.recordSampleAt<=sampleAt){
                if(SystemClock.elapsedRealtime()<deadline){handler.postDelayed(this,100);return;}
                a.temperatureBusy.set(false);message(a,"Check pending settings","No new machine reading arrived. Nothing was cleared or sent.");return;
            }
            // Release on the UI thread immediately before comparing the new sample.
            // While held, quickReady is false and the automatic reset cannot start.
            a.temperatureBusy.set(false);
            String result=reconcile(a);
            a.refreshCompact();a.refreshDialScreen();
            if(controlsPending(a)&&a.pendingRecipe()){
                LightDialogs.builder(a).setTitle("Pending settings").setMessage(result)
                    .setNegativeButton("Close",null).setPositiveButton("Check previous recipe result",(d,w)->a.checkRecipeResult()).show();
            }else if(a.pendingTemperature()||a.pendingYield()||a.pendingDose()||a.getPreferences(0).contains("pi_request_id")||a.getPreferences(0).contains("home_request_id")){
                LightDialogs.builder(a).setTitle("Pending settings").setMessage(result).setNegativeButton("Close",null)
                    .setPositiveButton("Check previous result",(d,w)->{
                        if(a.pendingTemperature())a.checkTemperatureResult();else if(a.pendingYield())a.checkYieldResult();
                        else if(a.pendingDose())a.checkDoseResult();else if(a.getPreferences(0).contains("pi_request_id"))a.readPreinfusion();else a.checkHomeAppearance();
                    }).show();
            }else message(a,"Pending settings",result);
        }});
    }
    static String differences(MainActivity a,JSONObject expected){
        StringBuilder diff=new StringBuilder();
        for(int i=0;i<4;i++){
            if(i==3&&!java.util.Set.of("on","off").contains(expected.optString("preinfusion_mode"))){
                if(!"keep".equals(expected.optString("preinfusion_mode")))diff.append("Pre-infusion target not recorded. ");
                continue;
            }
            int target=a.quickValue(expected,i),actual=a.observedQuick(i);
            // Yield is deliberately compared at full register precision, not rounded for display.
            boolean equal=i==1?expected.optDouble("yield_g")==a.recordSample.registers[23]/10.0:target==actual;
            if(!equal)diff.append(MainActivity.QUICK_NAMES[i]).append(": ").append(i==1?String.format(Locale.US,"%.1f g",a.recordSample.registers[23]/10.0):a.quickLabel(i,actual,true))
                .append(" now, expected ").append(a.quickLabel(i,target,true)).append(". ");
        }
        return diff.length()==0?"None.":diff.toString();
    }
    private static boolean matches(JSONObject expected,MainActivity a){
        return expected!=null&&!expected.optString("preinfusion_mode","unknown").equals("unknown")&&RecordPresentation.matches(expected,a.recordSample);
    }
    /** Called before any automatic next-shot restore, on authenticated live idle samples only. */
    static void onSample(MainActivity a){
        if((quickPending(a)||a.pendingRecipe())&&idle(a))reconcile(a);
    }
    /** Must run on the UI thread with a fresh authenticated idle sample. */
    static String reconcile(MainActivity a) {
        if(!idle(a))return "Machine readings are not ready. Nothing was cleared.";
        SharedPreferences p=a.getPreferences(0);boolean recipePending=a.pendingRecipe();
        if(!recipePending&&!quickPending(a))return "No pending settings.";
        boolean separate=a.pendingTemperature()||a.pendingYield()||a.pendingDose()||p.contains("home_request_id")||p.contains("pi_request_id");
        if(separate)return "A separate settings result still needs checking. No pending settings were cleared. Use the existing machine status check for that result.";
        if(recipePending&&!a.stockPin.equals(p.getString("recipe_pin","")))
            return "The previous recipe result belongs to a different connection. Nothing was cleared.";
        JSONObject base=a.quickBase,plan=recipePlan(p);
        boolean original=base!=null&&java.util.Set.of("on","off").contains(base.optString("preinfusion_mode"))&&matches(base,a);
        // Old journals without pre-infusion provenance are not guessed. A three-step recipe
        // explicitly leaves pre-infusion unchanged; a new journal records its actual requested mode.
        boolean requested=recipePending&&matches(plan,a);
        boolean noBase=base==null&&!recipePending&&matches(a.selectedRecipe,a);
        if(!original&&!requested&&!noBase){
            JSONObject expected=base!=null?base:plan!=null?plan:a.selectedRecipe;
            return "The machine does not match the "+(base!=null?"original next-shot settings":"requested settings")+
                ".\n\nExpected: "+settings(expected)+"\nMachine now: "+RecordPresentation.observed(a.recordSample)+
                (expected==null?"":"\n"+differences(a,expected))+
                (base!=null&&plan!=null?"\nRequested settings: "+settings(plan)+"\n"+differences(a,plan):"")+
                "\n\nNothing was cleared or sent. "+(base!=null&&!recipePending?"Use Reset if you want to restore the original settings.":"Check the previous result before continuing.");
        }
        SharedPreferences.Editor edit=p.edit();
        // When the requested one-shot value is really active, retain its restore point
        // and re-arm the existing next-shot window. It must not become a permanent change.
        if(original&&base!=null)edit.remove("quick_base_"+a.stockPin);
        if(recipePending)edit.remove("recipe_pending").remove("recipe_request_id").remove("recipe_step").remove("recipe_pi_mode")
            .putString("recipe_control_note","Previous recipe result cleared after live settings check");
        if(!edit.commit())return "Could not save the cleared result. Nothing was sent. Try again.";
        if(original||noBase)a.quickBase=null;
        a.quickRetryRequired=false;a.quickRestore.connected(false);
        a.safeDiagnostic("pending_apply_checked","Matching live settings; stale local pending state cleared");
        return "The machine already matches "+(original?"the original next-shot settings":"the expected settings")+
            ". The pending block has been cleared. No settings were sent. You can continue.";
    }
}
