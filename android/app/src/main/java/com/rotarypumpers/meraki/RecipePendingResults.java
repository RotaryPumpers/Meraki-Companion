package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.io.*;import com.rotarypumpers.meraki.core.*;


import static com.rotarypumpers.meraki.RecipeControlScreen.*;
final class RecipePendingResults {
    private RecipePendingResults() {}
    static void finishTemperature(MainActivity __activity, JSONObject result, int target) throws Exception {finishControl(__activity,Control.TEMPERATURE,result,target);}
    static void checkTemperatureResult(MainActivity __activity) {checkControl(__activity,Control.TEMPERATURE);}
    static void finishYield(MainActivity __activity, JSONObject result, int target) throws Exception {finishControl(__activity,Control.YIELD,result,target);}
    static void checkYieldResult(MainActivity __activity) {checkControl(__activity,Control.YIELD);}
    static void finishDose(MainActivity __activity, JSONObject result, int target) throws Exception {finishControl(__activity,Control.DOSE,result,target);}
    static void checkDoseResult(MainActivity __activity) {checkControl(__activity,Control.DOSE);}
    static void finishControl(MainActivity a,Control c,JSONObject result,int target)throws Exception{
        String outcome=result.getString("status");
        if(outcome.equals("verified")||outcome.equals("unchanged")){
            if(result.optInt(c.resultKey,-1)!=target)throw new IOException(c.label+" result differs from pending target");
            if(!c.clearPending(a).commit())throw new IOException("Could not retain "+c.key+" result");
            a.getPreferences(0).edit().putInt(c.field("last_verified"),target).apply();
            c.note(a,"Last "+c.key+" update: "+c.format(target)+" · "+(outcome.equals("unchanged")?"already set":"verified")+" · "+c.preserved+" unchanged");
            a.toast(c.label+" "+c.format(target)+" · "+outcome);
        }else if(outcome.equals("busy")||outcome.equals("rejected")){
            if(!c.clearPending(a).commit())throw new IOException("Could not save declined request");
            c.note(a,outcome.equals("busy")?c.label+" not applied · another update is running":c.label+" request declined · machine settings unchanged");
        }else{
            c.note(a,outcome.equals("pending")?c.label+" update still running · check again shortly":c.label+" result not verified · check the machine before another update");
            if(!outcome.equals("pending"))confirmControlCheck(a,c,false);
        }
    }
    static void confirmControlCheck(MainActivity a,Control c,boolean unavailable){
        a.runOnUiThread(()->{
            if(!a.temperatureAllowed||a.isFinishing()||a.isDestroyed())return;
            LightDialogs.builder(a).setTitle("Check machine settings").setMessage(unavailable?
                "The previous result is unavailable. After checking the machine’s "+c.checkOrder+", you can clear this pending result. No command will be resent.":
                "The last update was not fully verified. Check the displayed "+c.checkOrder+" before starting another update. The command will not be retried automatically.")
                .setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{
                    c.clearPending(a).apply();c.note(a,"Previous result dismissed after machine check");
                }).show();
        });
    }
    static void checkControl(MainActivity a,Control c){
        if(!c.pending(a)){
            LightDialogs.builder(a).setTitle(c.label+" result").setMessage("This checks the previous request; it never resends a "+c.key+" command.\n\n"+
                a.getPreferences(0).getString(c.field("note"),"No "+c.key+" update has been requested.")).setPositiveButton("Close",null).show();return;
        }
        if(!acquireControl(a))return;
        a.temperatureWorker.execute(()->{
            ControlConnection transport=null;
            try{
                SecurePairing pairing=new SecureLinkCredentials(a).load();
                if(!pairing.host.equals(a.getPreferences(0).getString(c.field("host"),""))||!pairing.pin.equals(a.getPreferences(0).getString(c.field("pin"),"")))throw new IOException("Pending request belongs to another pairing");
                transport=new ControlConnection(a,c,pairing.pin);
                if(!a.temperatureAllowed)throw new IOException("App paused");transport.connect(pairing);transport.capabilities();
                if(!a.temperatureAllowed)throw new IOException("App paused");
                finishControl(a,c,transport.result(a.getPreferences(0).getString(c.field("request_id"),""),a.getPreferences(0).getString(c.field("epoch"),"")),a.getPreferences(0).getInt(c.field("target"),-1));
            }catch(Exception e){
                c.note(a,"Last "+c.key+" result unavailable · check the machine; no command resent");confirmControlCheck(a,c,true);
            }finally{if(transport!=null)transport.close();c.clearConnection(a);a.temperatureBusy.set(false);}
        });
    }

    static void recipeResultDialog(MainActivity __activity, String detail) {__activity.runOnUiThread(()->{if(!__activity.temperatureAllowed||__activity.isFinishing()||__activity.isDestroyed())return;LightDialogs.builder(__activity).setTitle("Recipe result").setMessage(detail+"\n\nNo command will be resent. Check temperature, yield, dose and pre-infusion before clearing this result.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{__activity.getPreferences(0).edit().remove("recipe_pending").remove("recipe_request_id").remove("recipe_step").remove("pi_request_id").remove("pi_epoch").remove("pi_host").remove("pi_pin").remove("pi_target").remove("pi_expected").commit();__activity.recipeControlNote("Previous recipe result cleared after machine check");}).show();});}

    static void checkRecipeResult(MainActivity __activity) {
        if(!__activity.pendingRecipe()){LightDialogs.builder(__activity).setTitle("Recipe result").setMessage(__activity.getPreferences(0).getString("recipe_control_note","No recipe settings update requested.")).setPositiveButton("Close",null).show();return;}
        if(!__activity.temperatureAllowed||!__activity.temperatureBusy.compareAndSet(false,true)){__activity.toast("Wait for the current settings operation to finish");return;}
        __activity.temperatureWorker.execute(()->{
            try{
                SecurePairing pairing=new SecureLinkCredentials(__activity).load();String id=__activity.getPreferences(0).getString("recipe_request_id","");
                if(!pairing.host.equals(__activity.getPreferences(0).getString("recipe_host",""))||!pairing.pin.equals(__activity.getPreferences(0).getString("recipe_pin","")))throw new IOException("Pairing differs from pending recipe");
                if(id.isEmpty()){__activity.recipeResultDialog(__activity.getPreferences(0).getInt("recipe_completed",0)+" of"+__activity.getPreferences(0).getInt("recipe_total",3)+" steps were verified. Remaining steps will not resume automatically.");return;}
                String kind=__activity.getPreferences(0).getString("recipe_step",""),epoch=__activity.getPreferences(0).getString("recipe_epoch","");JSONObject r;
                if(kind.equals("set_temperature")){try(TemperatureControlTransport t=new TemperatureControlTransport(pairing.pin)){__activity.temperatureConnection=t;if(!__activity.temperatureAllowed)throw new IOException("App paused");t.connect(pairing.host,9444,pairing.token);t.capabilities();r=t.result(id,epoch);}}
                else if(kind.equals("set_yield")){try(YieldControlTransport t=new YieldControlTransport(pairing.pin)){__activity.yieldConnection=t;if(!__activity.temperatureAllowed)throw new IOException("App paused");t.connect(pairing.host,9444,pairing.token);t.capabilities();r=t.result(id,epoch);}}
                else if(kind.equals("set_dose")){try(DoseControlTransport t=new DoseControlTransport(pairing.pin)){__activity.doseConnection=t;if(!__activity.temperatureAllowed)throw new IOException("App paused");t.connect(pairing.host,9444,pairing.token);t.capabilities();r=t.result(id,epoch);}}
                else if(kind.equals("set_preinfusion")){try(PreinfusionControlTransport t=new PreinfusionControlTransport(pairing.pin)){__activity.piConnection=t;if(!__activity.temperatureAllowed)throw new IOException("App paused");t.connect(pairing.host,9444,pairing.token);t.capabilities();r=t.exchange(PreinfusionState.result(id,epoch));}JSONObject got=r.optJSONObject("preinfusion");if(r.optString("status").equals("verified")||r.optString("status").equals("unchanged")){if(got==null||got.getBoolean("enabled")!=__activity.getPreferences(0).getBoolean("pi_target",!got.getBoolean("enabled"))||!PreinfusionState.sameSettings(got,new JSONObject(__activity.getPreferences(0).getString("pi_expected","{}")))||!got.optBoolean("saved_match")||!got.optBoolean("settings_preserved")||(r.optString("status").equals("verified")&&!got.optBoolean("native_reply")))throw new IOException("Pre-infusion result differs from requested recipe");}}
                else throw new IOException("Unknown recipe step");
                String outcome=r.getString("status");if(kind.equals("set_dose")&&(outcome.equals("verified")||outcome.equals("unchanged"))&&!r.optBoolean("home_verified"))outcome="settings verified; Home return not verified";if(outcome.equals("pending")){__activity.recipeControlNote("Recipe step still running · tap to check again");return;}
                __activity.recipeResultDialog((outcome.equals("verified")||outcome.equals("unchanged"))?"Last "+kind.replace("set_","")+" result: "+outcome+". "+r.optString("message","")+"\nRemaining steps were not resumed.":RecipeResultText.stopped(__activity.getPreferences(0).getInt("recipe_completed",0),__activity.getPreferences(0).getInt("recipe_total",3),kind,r.optString("message",outcome)));
            }catch(Exception e){__activity.recipeResultDialog("Recipe result unavailable. Check all three displayed settings.");}
            finally{__activity.temperatureConnection=null;__activity.yieldConnection=null;__activity.doseConnection=null;__activity.piConnection=null;__activity.temperatureBusy.set(false);}
        });
    }

}
