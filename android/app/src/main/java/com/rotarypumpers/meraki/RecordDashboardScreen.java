package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.Instant;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;import com.rotarypumpers.meraki.sync.ForumSync;



final class RecordDashboardScreen {
    private RecordDashboardScreen() {}
    static void renderWater(MainActivity __activity) {
        __activity.refreshCompact();
        if(__activity.waterWarning==null)return;
        __activity.waterWarning.setVisibility(__activity.lastWaterLow||__activity.lastTankMissing||__activity.flowFault?View.VISIBLE:View.GONE);
        if(!__activity.lastWaterLow&&!__activity.lastTankMissing&&!__activity.flowFault)return;
        boolean fresh=__activity.running.get()&&__activity.foreground&&__activity.waterReceivedAt>0&&SystemClock.elapsedRealtime()-__activity.waterReceivedAt<3000;
        String label=__activity.flowFault ? ("No water flow. Check the tank is seated and full. If it keeps happening, the pump may not be running; contact support or a technician."+(fresh?"":" (Last seen)")) : __activity.lastTankMissing
            ? (fresh?"Water tank removed\nReseat tank":"Water tank removed\nLast seen")
            : (fresh?"Water low\nRefill tank":"Water low\nLast seen");
        __activity.waterWarning.setText(label);
        __activity.waterWarning.setTextColor(fresh?0xff2e7a52:com.rotarypumpers.meraki.MainActivity.MUTED);
        __activity.waterWarning.setContentDescription(label.replace('\n',' '));
    }

    static void showMaintenance(MainActivity __activity) {if(__activity.blockDuringRecipe())return;__activity.showPage(4);}

    static void dashboardAction(MainActivity __activity, String name, int index, JSONObject item) {
        switch(name){
            case "connect": __activity.startRecording();break;
            case "disconnect":
                if(RecordPresentation.locked(__activity.recordSample,__activity.recordState))LightDialogs.builder(__activity).setTitle("Disconnect during recording?").setMessage("The current shot may be incomplete.").setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(d,w)->__activity.disconnect()).show();
                else __activity.disconnect();break;
            case "settings": __activity.toolsMenu();break;
            case "scan": __activity.qrPairing().scan();break;
            case "grind-entry": RecordGrindEntry.show(__activity);break;
            case "recipes": __activity.recordPauseFor(__activity::showRecipes,false);break;
            case "apply": __activity.recordPauseFor(()->__activity.requestRecipeControls(__activity.selectedRecipe),true);break;
            case "reset": __activity.quickSubmit(-1,0);break;
            case "quick": if(!__activity.blockDuringRecipe())__activity.quickEdit(index);break;
            case "warning":
                if(PendingApplyCheck.quickPending(__activity)||(__activity.pendingRecipe()&&PendingApplyCheck.idle(__activity)))PendingApplyCheck.show(__activity);else if(__activity.pendingRecipe())__activity.checkRecipeResult();else if(__activity.pendingTemperature())__activity.checkTemperatureResult();else if(__activity.pendingYield())__activity.checkYieldResult();else if(__activity.pendingDose())__activity.checkDoseResult();
                else LightDialogs.builder(__activity).setTitle("Machine status").setMessage(__activity.dashboardWarning()).setPositiveButton("Close",null).show();break;
            case "details": if(item!=null)__activity.showShotDetails(item);break;


            case "taste": case "favourite":
                if(item!=null)__activity.annotate(item.optString("start_utc"),name,item.optString("new_taste"));break;
        }
    }

    static String dashboardWarning(MainActivity __activity) {
        ArrayList<String> w=new ArrayList<>();
        if(__activity.lastTankMissing)w.add("Water tank removed");else if(__activity.lastWaterLow)w.add("Water low");
        if(__activity.flowFault)w.add("Flow fault");
        if(__activity.recordFresh()&&__activity.recordSample!=null&&__activity.recordSample.registers[34]!=0)w.add(MachineError.label(__activity.recordSample.registers[34]));
        if(__activity.pendingRecipe())w.add("Check recipe change");else if(PendingApplyCheck.quickPending(__activity))w.add("Check next-shot settings");if(__activity.pendingTemperature())w.add("Check temperature change");
        if(__activity.pendingYield())w.add("Check yield change");if(__activity.pendingDose())w.add("Check dose change");
        return android.text.TextUtils.join(" · ",w);
    }

    static void annotate(MainActivity __activity, String id, String kind, String taste) {
        __activity.annotations.execute(()->{try{
            if(kind.equals("favourite"))__activity.saveFavourite(id);
            else {String old=__activity.currentShot(id,new JSONObject()).optString("taste");__activity.saveTasteOnly(id,old.equals(taste)?"":taste);}
            __activity.runOnUiThread(()->{if(__activity.currentPage==0&&__activity.dashboardSaved!=null)try{__activity.dashboardSaved=__activity.currentShot(id,__activity.dashboardSaved);}catch(Exception ignored){}__activity.dashboardRefresh();});
        }catch(Exception e){__activity.toast("Could not save shot annotation");}});
    }

    static void dashboardRefresh(MainActivity __activity) {
        if(__activity.currentPage!=0||__activity.dashboard==null)return;
        MerakiPlusFeedUi.update(__activity);
        boolean fresh=__activity.recordFresh(), grind=fresh&&GrindWorkflow.grinding(__activity.recordSample);
        if(!fresh&&!__activity.running.get())__activity.heldDose.clear();
        boolean steam=fresh&&(__activity.recordSample.registers[24]==1||(__activity.recordSample.registers[33]&0x4000)!=0);
        if(!fresh&&__activity.running.get()&&__activity.recordSample!=null&&__activity.previousDashboard!=null){
            RecordDashboard.Data held=__activity.previousDashboard;held.delayed=true;held.connected=false;held.connecting=true;
            held.connection="Cancel";held.locked=false;held.motion=false;held.stream=false;__activity.dashboard.render(held);
            if(__activity.recordTabs!=null)__activity.recordTabs.setVisibility(View.VISIBLE);return;
        }
        RecordDashboard.Data d=new RecordDashboard.Data();
        __activity.previousDashboard=d;
        d.connected=fresh;d.connecting=!fresh&&(__activity.busy.get()||__activity.retryPending||__activity.running.get());d.paired=__activity.previewMode||new SecureLinkCredentials(__activity).configured()||!__activity.getPreferences(0).getString("host","").isEmpty();
        d.connection=fresh?"Connected":d.connecting?(fresh?"Disconnect":__activity.retryPending?"Cancel":"Cancel"):fresh?"Disconnect":"Connect";
        d.locked=fresh&&(grind||__activity.recordSample.active||__activity.recordState==Recorder.State.TARING||__activity.recordState==Recorder.State.SETTLING);
        d.mode=!fresh?"offline":grind?"grind":__activity.recordState==Recorder.State.TARING?"tare":__activity.recordState==Recorder.State.SETTLING?"drips":__activity.recordState==Recorder.State.RECORDING?"brew":!__activity.heatTrace.ready&&!__activity.heatTrace.points.isEmpty()?"heat":"ready";
        if(grind||fresh&&(__activity.recordSample.active||__activity.recordState==Recorder.State.TARING))__activity.dashboardSaved=null;
        if(!d.locked&&!grind&&__activity.dashboardSaved!=null)d.mode="saved";
        d.message=__activity.running.get()?(__activity.recordSample==null?"Connecting · waiting for data":"Delayed data · values held"):__activity.recordConnectionMessage.isEmpty()?"Connect before grinding or brewing":__activity.recordConnectionMessage;
        d.sample=fresh?__activity.recordSample:null;d.sampleAt=__activity.recordSampleAt;d.heat=__activity.heatTrace;d.recipe=__activity.quickBase!=null?__activity.quickBase:__activity.selectedRecipe;d.bagAge=__activity.bagAge(d.recipe);d.enteredGrind=RecordGrindEntry.unassigned(__activity);
        if(d.recipe!=null&&__activity.selectedRecipe!=null&&__activity.selectedRecipe.has("grind")&&d.recipe.optString("id").equals(__activity.selectedRecipe.optString("id"))&&(!d.recipe.has("grind")||d.recipe.optDouble("grind")!=__activity.selectedRecipe.optDouble("grind"))){try{d.recipe=new JSONObject(d.recipe.toString()).put("grind",__activity.selectedRecipe.get("grind"));}catch(JSONException ignored){}}
        String refKey=(d.recipe==null?"":d.recipe.optString("id"))+"/"+(fresh?__activity.recordSample.registers[4]+"/"+__activity.recordSample.registers[23]+"/"+__activity.recordSample.registers[11]+"/"+__activity.recordSample.registers[37]+"/"+java.util.Arrays.toString(__activity.recordSample.preferences):"offline");
        if(!refKey.equals(__activity.dashboardRefKey)||__activity.dashboardRefShots!=__activity.shots){__activity.dashboardRefKey=refKey;__activity.dashboardRefShots=__activity.shots;__activity.dashboardReference=GhostShot.live(__activity.selectedRecipe!=null?__activity.selectedRecipe:d.recipe,fresh?__activity.recordSample:null,__activity.shots,GhostSettings.enabled(__activity));}
        GhostShot.Reference ghost=__activity.dashboardReference;
        if(d.mode.equals("saved")&&__activity.dashboardSaved!=null){
            boolean enabled=GhostSettings.enabled(__activity);
            if(__activity.dashboardSavedFor!=__activity.dashboardSaved||__activity.dashboardSavedShots!=__activity.shots||__activity.dashboardSavedGhostEnabled!=enabled){
                __activity.dashboardSavedFor=__activity.dashboardSaved;__activity.dashboardSavedShots=__activity.shots;__activity.dashboardSavedGhostEnabled=enabled;
                __activity.dashboardSavedGhost=GhostShot.forShot(__activity.dashboardSaved,__activity.shots,enabled,GhostChoice.currentRecipe(__activity,__activity.dashboardSaved));
                __activity.dashboardSavedHint=DialHintSettings.enabled(__activity)?__activity.dialAdvice(__activity.dashboardSaved).text:"";
            }
            ghost=__activity.dashboardSavedGhost;
        }
        d.reference=__activity.previewMode?__activity.previewReference:ghost==null?null:ghost.shot;
        d.ghostLabel=__activity.previewMode&&__activity.previewReference!=null?new GhostShot.Reference(__activity.previewReference,true).label:ghost==null?"":ghost.label;
        if(d.reference==null&&GhostSettings.enabled(__activity))d.ghostLabel=GhostSettings.NO_GHOST;
        DialIn.Advice advice=__activity.dashboardSaved==null||!DialHintSettings.enabled(__activity)?null:__activity.dialAdvice(__activity.dashboardSaved);
        d.hint=advice==null?"":advice.text;
        __activity.dashboardSavedHint=d.hint;


        d.dialHistorical=advice!=null&&!DialInScreen.isCurrentHint(__activity,__activity.dashboardSaved);

        d.last=__activity.shots.length()==0?null:__activity.shots.optJSONObject(__activity.shots.length()-1);d.saved=__activity.dashboardSaved;
        // Ring motion follows the phone's own animation setting only. The old Record animations switch (cup and glass reminders) no longer affects it.
        d.motion=true;
        d.steamReminder=__activity.getPreferences(0).getBoolean("steam_reminder",__activity.getPreferences(0).getBoolean("record_animation_steam",false));
        d.canAdjust=RecordPresentation.canAdjust(fresh,__activity.recordSample,__activity.recordState);
        d.apply=d.canAdjust&&__activity.selectedRecipe!=null&&!RecordPresentation.matches(__activity.selectedRecipe,__activity.recordSample)&&__activity.quickBase==null&&!__activity.pendingRecipe()&&!__activity.pendingTemperature()&&!__activity.pendingYield()&&!__activity.pendingDose();
        d.quickEnabled=__activity.quickReady()&&!__activity.quickRetryRequired&&!__activity.quickRestore.consumed();
        d.warning=__activity.dashboardWarning();d.quickText=__activity.quickChanges==null?"":__activity.quickChanges.getText().toString();
        for(int i=0;i<4;i++)d.quickValues[i]=__activity.quickLabel(i,fresh?__activity.observedQuick(i):d.recipe==null?-1:__activity.quickValue(d.recipe,i),true);
        d.weight=fresh&&__activity.recordDisplayWeight!=null?__activity.recordDisplayWeight:Double.NaN;
        d.target=fresh?__activity.recordSample.registers[grind?4:23]/10.0:Double.NaN;
        d.time=grind?__activity.recordGrindElapsed:fresh&&Double.isFinite(__activity.recordStart)?Math.max(0,__activity.recordSample.uptime-__activity.recordStart):Double.NaN;
        if(d.mode.equals("drips")&&Double.isFinite(__activity.recordBrewSeconds))d.time=__activity.recordBrewSeconds;
        if(d.mode.equals("heat")){d.time=__activity.heatTrace.elapsed();String last=__activity.getPreferences(0).getString("last_completed_heat_seconds_"+__activity.heatMachine,"");d.lastHeat=last.isEmpty()?"":"Last time: ready in "+last+" s";}
        if(d.mode.equals("saved")){d.weight=__activity.dashboardSaved.optDouble("settled_yield_g",Double.NaN);d.time=__activity.dashboardSaved.optDouble("duration_estimate_s",Double.NaN);d.target=__activity.dashboardSaved.optDouble("yield_target_g",Double.NaN);}
        d.stream=fresh&&__activity.recordState==Recorder.State.RECORDING&&__activity.live.length()>1;
        if(d.stream){double[] rates=CupFlow.rates(__activity.live,.75);d.flow=rates[rates.length-1];d.stream=Double.isFinite(d.flow)&&d.flow>0;}
        d.water=fresh?__activity.recordSample.registers[52]/100.0:Double.NaN;d.boiler=fresh?__activity.recordSample.registers[41]/10.0:Double.NaN;
        if(grind&&__activity.recordDisplayWeight!=null)__activity.heldDose.observe(__activity.recordDisplayWeight,__activity.recordGrindElapsed,SystemClock.elapsedRealtime()); 
        if(fresh&&(__activity.recordSample.active||__activity.recordState==Recorder.State.TARING||__activity.recordState==Recorder.State.SETTLING)){__activity.heldDose.clear();}
        if(grind&&__activity.recordDisplayWeight!=null){
            double u=__activity.recordSample.uptime;JSONObject last=__activity.grindPlot.optJSONObject(__activity.grindPlot.length()-1);
            boolean newGrind=Double.isFinite(__activity.recordGrindElapsed)&&Double.isFinite(__activity.grindPlotElapsed)&&__activity.recordGrindElapsed<__activity.grindPlotElapsed;__activity.grindPlotElapsed=__activity.recordGrindElapsed;
            if(last!=null&&(newGrind||u<last.optDouble("uptime"))){__activity.grindPlot=new JSONArray();last=null;}
            if(last==null||u>last.optDouble("uptime"))try{__activity.grindPlot.put(new JSONObject().put("uptime",u).put("weight_g",__activity.recordDisplayWeight));}catch(Exception ignored){}
        }else if(!__activity.heldDose.valid(SystemClock.elapsedRealtime())){__activity.grindPlot=new JSONArray();__activity.grindPlotElapsed=Double.NaN;}
        if(grind)d.stream=true;
        if(d.mode.equals("ready")&&__activity.heldDose.valid(SystemClock.elapsedRealtime())){d.mode="held";d.settled=Double.isFinite(__activity.recordSettledDose);d.weight=d.settled?__activity.recordSettledDose:__activity.heldDose.weight();d.time=Double.isFinite(__activity.recordGrindElapsed)?__activity.recordGrindElapsed:__activity.heldDose.seconds();d.target=__activity.recordSample.registers[4]/10.;}
        d.live=grind||d.mode.equals("held")?__activity.grindPlot:__activity.live;
        __activity.dashboard.render(d);
        if(__activity.recordTabs!=null)__activity.recordTabs.setVisibility(d.locked?View.GONE:View.VISIBLE);
    }

    static void dismissCupReminder(MainActivity __activity) {__activity.workflowReminder="";__activity.renderWater();}

    static void renderRecordAnimation(MainActivity __activity, boolean fresh) {
        if(__activity.recordAnimation==null)return;String kind="";
        if(fresh&&__activity.recordSample!=null){if(__activity.recordSample.registers[24]==1||(__activity.recordSample.registers[33]&0x4000)!=0)kind="steam";else if(GrindWorkflow.grinding(__activity.recordSample))kind="dose";else if(__activity.recordSample.active||__activity.recordState==Recorder.State.TARING||__activity.recordState==Recorder.State.SETTLING)kind="brew";else kind=__activity.workflowReminder;
        if(!kind.isEmpty()&&!__activity.getPreferences(0).getBoolean("record_animation_"+kind,false))kind="";}
        __activity.recordAnimation.setVisibility(kind.isEmpty()?View.GONE:View.VISIBLE);__activity.recordAnimation.show(kind,!kind.isEmpty()&&__activity.foreground);
    }

    static void showCupReminder(MainActivity __activity, CupReminderState.Prompt prompt) {
        boolean brew=prompt==CupReminderState.Prompt.BREW;boolean steam=prompt==CupReminderState.Prompt.STEAM;
        String key=steam?"record_animation_steam":brew?"record_animation_brew":"record_animation_dose";
        if(!steam||!__activity.foreground||!__activity.running.get()||__activity.isFinishing()||!__activity.getPreferences(0).getBoolean("steam_reminder",__activity.getPreferences(0).getBoolean(key,false)))return;
        __activity.workflowReminder=steam?"steam":brew?"brew":"dose";
    }

}
