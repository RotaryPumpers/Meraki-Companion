package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.Instant;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;import com.rotarypumpers.meraki.sync.ForumSync;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class RecordScreen {
    private RecordScreen() {}
    static void cancelRecovery(MainActivity __activity) {__activity.connectionRequested=false;__activity.retryPending=false;__activity.connectionGeneration++;__activity.recoveryHandler.removeCallbacksAndMessages(null);}

    static void selectHeatMachine(MainActivity __activity, String machine) {
        if(machine.equals(__activity.heatMachine))return;
        __activity.heatMachine=machine;
        __activity.heatTrace=new HeatTrace();
        String encoded=__activity.getPreferences(0).getString("completed_heat_"+machine,null);
        if(encoded==null && !machine.isEmpty() && __activity.getPreferences(0).contains("completed_heat_")){
            encoded=__activity.getPreferences(0).getString("completed_heat_",null);
            __activity.getPreferences(0).edit().putString("completed_heat_"+machine,encoded).remove("completed_heat_").apply();
        }
        if(encoded!=null)try{__activity.heatTrace=HeatTrace.decode(encoded);
            if(__activity.heatTrace.completedUtc!=null&&!__activity.getPreferences(0).contains("last_completed_heat_seconds_"+machine))
                __activity.getPreferences(0).edit().putString("last_completed_heat_seconds_"+machine,Long.toString(Math.round(__activity.heatTrace.elapsed()))).apply();
        }catch(Exception e){android.util.Log.w("Companion","Unreadable saved heat-up",e);}
        __activity.getPreferences(0).edit().putString("heat_machine",machine).apply();
    }

    static void observeHeat(MainActivity __activity, Sample sample, String machine) {
        __activity.selectHeatMachine(machine);
        if(__activity.heatTrace.accept(sample)){
            try{SharedPreferences.Editor e=__activity.getPreferences(0).edit().putString("completed_heat_"+machine,__activity.heatTrace.encode());
                if(__activity.heatTrace.completedUtc!=null)e.putString("last_completed_heat_seconds_"+machine,Long.toString(Math.round(__activity.heatTrace.elapsed())));e.apply();}
            catch(Exception e){android.util.Log.w("Companion","Could not save heat-up",e);}
        }
    }

    static void updateBoiler(MainActivity __activity) {
        if(__activity.currentPage==4 && __activity.healthPage!=null)__activity.healthPage.boiler(__activity.recordFresh()?__activity.recordSample:null,__activity.heatTrace);
    }

    static void recordPauseFor(MainActivity __activity, Runnable action, boolean resume) {if(__activity.recordAction.active()||__activity.temperatureBusy.get()){__activity.toast("Finish the current settings operation first");return;}if(!__activity.busy.get()&&!__activity.running.get()&&!__activity.retryPending){if(resume){__activity.toast("Connect to check the machine first");return;}action.run();return;}if(!RecordPresentation.canAdjust(__activity.recordFresh(),__activity.recordSample,__activity.recordState)){__activity.toast("Wait until the machine is idle with fresh data");return;}LightDialogs.builder(__activity).setTitle(resume?"Apply recipe?":"Pause recording?").setMessage(resume?"Recording pauses while the recipe is applied, then reconnects after verification. No coffee starts from Companion.":"Recording pauses for this change. Machine-only adjustments do not edit your saved recipe; reconnect afterward.").setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{if(!RecordPresentation.canAdjust(__activity.recordFresh(),__activity.recordSample,__activity.recordState)){__activity.toast("Machine is no longer ready; no change sent");return;}__activity.disconnect();__activity.recordAction.begin(true,SystemClock.elapsedRealtime(),resume);__activity.recordPausePoll(action,resume);}).show();}

    static void recordPausePoll(MainActivity __activity, Runnable action, boolean resume) {RecordActionGate.Next next=__activity.recordAction.poll(SystemClock.elapsedRealtime(),__activity.busy.get(),__activity.foreground);if(next==RecordActionGate.Next.WAIT){__activity.recoveryHandler.postDelayed(()->__activity.recordPausePoll(action,resume),100);return;}if(next==RecordActionGate.Next.CANCEL){__activity.toast("Recording pause was cancelled; no settings sent");return;}action.run();if(!resume||!__activity.recipeOperation.active())__activity.recordAction.complete(false,__activity.foreground);__activity.refreshCompact();}

    static void startRecording(MainActivity __activity) {
        if(__activity.previewMode){__activity.toast("Preview only");return;}
        if(__activity.machineMaintenanceActive){__activity.toast("Machine maintenance is in progress");return;}
        __activity.cancelElectricalProbe();
        if(__activity.recordAction.active()){__activity.toast("Wait for the settings change to finish");return;}
        if(__activity.blockDuringRecipe())return;
        if(__activity.busy.get()||__activity.syncing.get()||__activity.temperatureBusy.get()) {__activity.toast("Wait for the current operation to finish");return;}
        if(!new SecureLinkCredentials(__activity).configured()){
            LightDialogs.builder(__activity).setTitle("Set up Companion on your Meraki?")
                .setMessage("Companion needs a small service installed on your Meraki to show live readings and record shots. It takes about 30 seconds, and you can remove it any time from Machine connection.")
                .setPositiveButton("Set up now",(d,w)->__activity.openPhoneSetup())
                .setNegativeButton("Not now",null).show();
            return;
        }
        if(__activity.getPreferences(0).getString("host","").isEmpty()){__activity.machineAddress();return;}
        __activity.cancelRecovery();__activity.recovery.reset(true);__activity.connectionRequested=true;__activity.startRecordingAttempt();
    }

    static void startRecordingAttempt(MainActivity __activity) {
        if(__activity.syncing.get()){__activity.cancelRecovery();__activity.show(false);__activity.status.setText("Recovery paused for forum sync. Tap Connect when finished.");return;}
        if(!__activity.connectionRequested||!__activity.foreground||!__activity.busy.compareAndSet(false,true))return;__activity.retryPending=false;final int generation=__activity.connectionGeneration;final boolean recovering=__activity.recovery.attempts()>0;__activity.running.set(true);String host=__activity.ip.getText().toString().trim();try{host=MachineAddress.privateIpv4(host);}catch(Exception e){__activity.running.set(false);__activity.busy.set(false);__activity.connectionRequested=false;__activity.toast(e.getMessage());return;}final JSONObject recordingRecipe=__activity.selectedRecipe==null?null:new JSONObject();if(recordingRecipe!=null)try{for(Iterator<String> keys=__activity.selectedRecipe.keys();keys.hasNext();){String k=keys.next();if(!k.equals("record_background")&&!k.equals("record_photo"))recordingRecipe.put(k,__activity.selectedRecipe.get(k));}}catch(Exception e){__activity.toast("Could not attach recipe");}
        JSONObject bagAtConnection=null;try{if(recordingRecipe!=null)bagAtConnection=new BagStore(__activity.getFilesDir()).find(recordingRecipe.optString("bag_id"));}catch(Exception e){__activity.toast("Bag age unavailable; recording will continue");}final JSONObject recordingBag=bagAtConnection;

        __activity.heldDose.clear();__activity.verifiedStockGeneration=-1;__activity.stockPin="";__activity.recordSample=null;__activity.recordSampleAt=0;__activity.recordDisplayWeight=null;__activity.recordState=Recorder.State.WAITING;__activity.recordStart=Double.NaN;__activity.recordGrindElapsed=Double.NaN;__activity.recordSettledDose=Double.NaN;__activity.recordBrewSeconds=Double.NaN;__activity.recordStoppedShot=null;__activity.recordConnectionMessage="";__activity.recordReferenceKey="";__activity.savedRecordMessage="";__activity.waterReceivedAt=0;__activity.renderWater();final String target=host;__activity.getPreferences(0).edit().putString("host",host).apply();__activity.live=new JSONArray();__activity.graphExpanded=false;__activity.chart.data(__activity.live);__activity.weight.setText("— g");__activity.scaleLabel.setText("Scale");__activity.detail.setText("Preparing verified ARM recording");synchronized(__activity){__activity.captures.clear();}__activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);__activity.connect.setEnabled(false);__activity.stop.setEnabled(true);__activity.ip.setEnabled(false);__activity.status.setText("Connecting & verifying");__activity.workflowStatus.setText("Waiting for samples");__activity.refreshCompact();
        __activity.worker.execute(()->{
            final boolean[] graphFrozen={false};
            final RecordScaleState recordScale=new RecordScaleState();
            final WaterLowState waterState=new WaterLowState();
            final TankMissingState tankState=new TankMissingState();
            final SteamReminderState steamState=new SteamReminderState();
            final CupReminderState cupState=new CupReminderState();if(recovering)cupState.skipInitialReminder();
            Recorder recorder=new Recorder(new Recorder.Listener(){
                public void backflush(){__activity.saveDetectedBackflush("settled");}
                public void groupFlush(Sample start,double seconds,double ml){
                    try{__activity.maintenance.logSession("group_flush",seconds,ml,Instant.parse(start.utc));}
                    catch(Exception e){throw new IllegalStateException("Group flush save failed",e);}
                }
                public void startSkipped(String reason){__activity.safeDiagnostic("brew_start_skipped",reason);__activity.runOnUiThread(()->{if(__activity.lastResult!=null)__activity.lastResult.setText(reason+". Recording stays connected for the next shot.");});}public void ground(GrindWorkflow.Result g){try{__activity.store.append("grinder-events.jsonl",JsonStore.grind(g));__activity.usage.grind(JsonStore.grind(g),recordingBag);recordScale.finished(g.settledDose);}catch(Exception e){throw new RuntimeException("Grind save failed",e);}}public void saved(Recorder.Shot s){try{JSONObject o=JsonStore.shot(s);ShotContext.attach(o,RecordGrindEntry.attach(__activity,o,recordingRecipe),recordingBag,java.time.ZoneId.systemDefault());
                    // Recorder callbacks run on the recording worker. Persist before it exits,
                    // including abort() during Activity destruction.
                    __activity.addShot(o);
                    MqttPublisher.saved(__activity,o);
                    __activity.diagnostic("shot_saved",s.complete?"complete":s.gaps.isEmpty()?"incomplete":"gapped");
                    __activity.runOnUiThread(()->{if(__activity.isDestroyed()||__activity.isFinishing())return;__activity.savedRecordMessage=ShotAssessment.savedResult(o);__activity.dashboardSaved=o;__activity.refreshCompact();});
                }catch(Exception e){throw new RuntimeException("Shot save failed",e);}}public void stopped(Recorder.Shot s){graphFrozen[0]=true;try{JSONObject ended=JsonStore.shot(s);__activity.runOnUiThread(()->{__activity.recordStoppedShot=ended;if(__activity.chart!=null)__activity.chart.shot(ended);});}catch(Exception e){__activity.safeDiagnostic("graph_stop",e.toString());}__activity.scheduleCapture(s.samples.get(0).utc);}},0.75);String exit="Disconnected";Throwable failure=null;
            try{__activity.log="session-"+System.currentTimeMillis()+".jsonl";__activity.store.pruneSessions(__activity.log);
                SecurePairing pairing;
                try {
                    pairing = new SecureLinkCredentials(__activity).load();
                } catch (Exception credentialError) {
                    throw new IOException("Stored pairing could not be read. Pair Secure Link again in Tools.");
                }
                pairing.requireHost(target);
                __activity.secureConnection = new SecureRecorderTransport(pairing.pin);
                if (!__activity.running.get()) return;
                __activity.secureConnection.connect(target, pairing.port, pairing.token);
                __activity.diagnostic("secure_transport", "certificate verified; awaiting recorder identity");
                __activity.runOnUiThread(() -> {
                    if (generation == __activity.connectionGeneration && __activity.running.get() && !recovering) {
                        __activity.status.setText("VERIFYING SECURE RECORDER");
                    }
                });
                final WaterSessions sessions=new WaterSessions();
                final double[] previousUptime={Double.NaN};
                SecureArmStream.Sink streamSink=new SecureArmStream.Sink(){
                    public void verifiedStockRecorder(){__activity.verifiedStockGeneration=generation;}
                    public void metadata(JSONObject metadata)throws Exception{metadata.put("transport","paired_tls");UpdateNotices.machineBuild(__activity,metadata.optString("display_build"));__activity.store.append(__activity.log,metadata);__activity.diagnostic("arm_stream_started","500 ms display-cache sampling; acknowledged storage on phone");}
                    public void sample(Sample s,JSONObject nativeRow)throws Exception{
                        if(!__activity.running.get())throw new IOException("Disconnected");
                        JSONObject raw=JsonStore.sample(s).put("source","arm_display_cache").put("native_seq",nativeRow.getLong("seq")).put("native_read_duration_ns",nativeRow.getLong("read_duration_ns")).put("native_gap_ns",nativeRow.getLong("gap_ns")).put("raw_preferences",nativeRow.getJSONArray("preferences")).put("native_delivery_queue_ns",nativeRow.optLong("delivery_queue_ns",0)).put("previous_phone_delivery_ns",nativeRow.optLong("previous_phone_delivery_ns",0)).put("previous_phone_processing_ns",nativeRow.optLong("previous_phone_processing_ns",0)).put("phone_interarrival_ns",nativeRow.optLong("phone_interarrival_ns",0)).put("previous_ack_wait_ns",nativeRow.optLong("previous_ack_wait_ns",0)).put("water_low",WaterLowState.low(s.registers));
                        __activity.store.appendSession(__activity.log,raw);
                    }
                    public void afterAcknowledged(Sample s,JSONObject nativeRow)throws Exception{
                        JSONObject raw=JsonStore.sample(s).put("water_low",WaterLowState.low(s.registers));
                        try { sessions.accept(s, __activity.maintenance); } catch(Exception err){__activity.safeDiagnostic("water_session_failed",err.toString());}
                        try { __activity.maintenance.observeFlowFault(s,pairing.pin); } catch(Exception err){__activity.safeDiagnostic("flow_fault_history_failed",err.toString());}
                        int waterEvent=waterState.accept(s.registers);
                        if(waterEvent!=0)__activity.store.append("diagnostics.jsonl",new JSONObject().put("companion_build",BuildConfig.VERSION_CODE).put("utc",s.utc).put("event",waterEvent>0?"water_low":"water_low_cleared").put("uptime",s.uptime).put("session",__activity.log));
                        int tankEvent=tankState.accept(s.registers);
                        if(tankEvent!=0)__activity.store.append("diagnostics.jsonl",new JSONObject().put("companion_build",BuildConfig.VERSION_CODE).put("utc",s.utc)
                            .put("event",tankEvent>0?"tank_removed":"tank_replaced").put("uptime",s.uptime).put("session",__activity.log));
                        final long receivedAt=SystemClock.elapsedRealtime();final long queuedMs=nativeRow.optLong("delivery_queue_ns",0)/1000000;
                    if(Double.isFinite(previousUptime[0])&&s.uptime-previousUptime[0]>0.75){__activity.store.append("diagnostics.jsonl",new JSONObject().put("companion_build",BuildConfig.VERSION_CODE).put("utc",Instant.now().toString()).put("event","sampling_gap").put("before_uptime",previousUptime[0]).put("after_uptime",s.uptime).put("duration_s",s.uptime-previousUptime[0]).put("native_read_duration_ms",nativeRow.getLong("read_duration_ns")/1e6).put("session",__activity.log));}
                    Recorder.State before=recorder.state;recorder.accept(s);boolean newShot=recorder.state==Recorder.State.RECORDING&&before!=Recorder.State.RECORDING;if(newShot)graphFrozen[0]=false;final boolean drawLive=!graphFrozen[0]&&s.active&&recorder.state==Recorder.State.RECORDING;final double observedBrewStart=recorder.startTime();
                    if(MqttPublisher.sharing()){
                        String mqttState=GrindWorkflow.grinding(s)?"grinding":s.active?"brewing":
                            (s.registers[24]==1||(s.registers[33]&0x4000)!=0)?"steaming":
                            recorder.state==Recorder.State.SETTLING?"settling":recorder.state==Recorder.State.READY?"ready":"waiting";
                        MqttPublisher.sample(s,mqttState,Double.isFinite(observedBrewStart)?Math.max(0,s.uptime-observedBrewStart):0);
                    }
                    final double observedGrindElapsed=recorder.grindElapsed(),observedSettledDose=recorder.settledDose(),observedBrewSeconds=recorder.stoppedSeconds();previousUptime[0]=s.uptime;final boolean steaming=s.registers[24]==1||(s.registers[33]&0x4000)!=0;final boolean steamPrompt=steamState.accept(s.uptime,steaming,GrindWorkflow.grinding(s)||s.active);final CupReminderState.Prompt cupPrompt=cupState.accept(recorder.state==Recorder.State.READY,GrindWorkflow.grinding(s),s.active);
                    // Count only the existing SteamReminderState completion signal, independently of popup preferences.
                    if(steamPrompt)try{__activity.maintenance.logSteamUse(Instant.parse(s.utc));}
                    catch(Exception err){__activity.safeDiagnostic("steam_use_history_failed",err.toString());}
                    final RecordScaleState.Display scaleDisplay=recordScale.accept(s,recorder.state,steaming);
                    String state=(GrindWorkflow.grinding(s)?"GRINDING":recorder.state==Recorder.State.TARING?"WAITING FOR TARE":recorder.state.toString())+(recorder.hasGaps()?" · DATA GAP":"");
                    final Recorder.State frameState=recorder.state;
                    __activity.runOnUiThread(()->{if(generation!=__activity.connectionGeneration||!__activity.running.get())return;__activity.lastWaterLow=WaterLowState.low(s.registers);__activity.lastTankMissing=WaterLowState.tankMissing(s.registers);__activity.waterReceivedAt=queuedMs>=3000?0:receivedAt;__activity.observeHeat(s,pairing.pin);__activity.flowFault=s.noWaterFlow();__activity.recordSample=s;__activity.recordState=frameState;__activity.recordSampleAt=Math.max(1,receivedAt-Math.max(0,queuedMs));__activity.quickSample(pairing.pin);__activity.updateBoiler();__activity.recordDisplayWeight=scaleDisplay.weight;__activity.recordDisplayLabel=scaleDisplay.label;__activity.recordDisplayMessage=scaleDisplay.message;__activity.recordStart=observedBrewStart;__activity.recordGrindElapsed=observedGrindElapsed;__activity.recordSettledDose=observedSettledDose;__activity.recordBrewSeconds=observedBrewSeconds;if(GrindWorkflow.grinding(s)||s.active||steaming)__activity.workflowReminder="";else if(steamPrompt)__activity.showCupReminder(CupReminderState.Prompt.STEAM);else if(cupPrompt!=CupReminderState.Prompt.NONE)__activity.showCupReminder(cupPrompt);if(newShot){__activity.live=new JSONArray();__activity.recordStoppedShot=null;if(__activity.chart instanceof RecordChart)((RecordChart)__activity.chart).start(observedBrewStart);}if(drawLive)__activity.live.put(raw);if(__activity.live.length()>400){JSONArray tail=new JSONArray();for(int i=__activity.live.length()-400;i<__activity.live.length();i++)tail.put(__activity.live.opt(i));__activity.live=tail;}if(__activity.detail!=null)__activity.detail.setText(RecordPresentation.observed(s));if(__activity.preInfusionLabel!=null)__activity.preInfusionLabel.setText(PreInfusionDisplay.summary(raw.optJSONObject("preferences")));if(drawLive&&__activity.chart!=null)__activity.chart.data(__activity.live);__activity.renderWater();});
                    }
                };
                new SecureArmStream(__activity.secureConnection).run(streamSink);
            }catch(Exception e){if(__activity.running.get()){failure=e;__activity.safeDiagnostic("recording_connection_failure",e.getClass().getSimpleName()+": "+String.valueOf(e.getMessage()));exit=ConnectionRecovery.message(e);}else exit="Disconnected";}
            finally{
                try{recorder.abort(exit);__activity.diagnostic("stopped",exit);}catch(Exception e){failure=new IOException("Could not save the interrupted recording",e);exit+="; saving incomplete record failed";}SecureRecorderTransport secure=__activity.secureConnection;if(secure!=null)secure.close();__activity.secureConnection=null;__activity.running.set(false);__activity.busy.set(false);final String message=exit;final Throwable endedFailure=failure;__activity.runOnUiThread(()->{
                if(__activity.isFinishing()||__activity.isDestroyed())return;
                if(generation!=__activity.connectionGeneration){if(!__activity.busy.get()&&!__activity.connectionRequested){__activity.show(false);__activity.status.setText("Disconnected");}return;}
                __activity.dismissCupReminder();__activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                int delay=__activity.recovery.nextDelaySeconds(endedFailure,__activity.connectionRequested,__activity.foreground);
                __activity.retryPending=delay>0;if(!__activity.retryPending)__activity.connectionRequested=false;
                __activity.recordConnectionMessage=__activity.retryPending?message+" Retry "+__activity.recovery.attempts()+"/"+__activity.recovery.limit()+" in "+delay+" seconds. Tap Cancel to stop retrying.":message;
                __activity.show(false);
                __activity.status.setText(__activity.retryPending?com.rotarypumpers.meraki.MainActivity.WAKING_MACHINE:message+(endedFailure!=null?"\nAutomatic recovery stopped. Tap Reconnect when ready.":""));
                if(__activity.retryPending)__activity.recoveryHandler.postDelayed(()->{if(generation==__activity.connectionGeneration&&__activity.connectionRequested&&__activity.foreground&&!__activity.busy.get())__activity.startRecordingAttempt();},delay*1000L);
            });}
        });
    }

    static void safeDiagnostic(MainActivity __activity, String event, String reason) {try{__activity.diagnostic(event,reason);}catch(Exception ignored){}}

    static void showConnectionError(MainActivity __activity, String message) {
        __activity.runOnUiThread(()->{
            if(__activity.isFinishing()||__activity.isDestroyed())return;
            TextView content=__activity.text(message,16,com.rotarypumpers.meraki.MainActivity.FG);content.setTextIsSelectable(true);content.setPadding(__activity.dp(22),__activity.dp(16),__activity.dp(22),__activity.dp(16));
            ScrollView scroll=new ScrollView(__activity);scroll.setBackgroundColor(com.rotarypumpers.meraki.MainActivity.BG);scroll.addView(content);
            LightDialogs.builder(__activity).setTitle("Forum connection error").setView(scroll).setPositiveButton("Close",null).setNeutralButton("Copy error",(dialog,which)->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)__activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("Forum connection error",message));__activity.toast("Error copied");
            }).show();
        });
    }

    static void disconnect(MainActivity __activity) {MqttPublisher.disconnected();__activity.heldDose.clear();__activity.recordAction.cancel();__activity.recordSampleAt=0;if(__activity.preInfusionLabel!=null)__activity.preInfusionLabel.setText("Pre-infusion · tap to read machine settings");__activity.cancelRecovery();__activity.dismissCupReminder();if(!__activity.removalScreenOn)__activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);__activity.running.set(false);__activity.waterReceivedAt=0;__activity.renderWater();if(__activity.connect!=null)__activity.connect.setEnabled(!__activity.busy.get());if(__activity.stop!=null)__activity.stop.setEnabled(false);if(__activity.status!=null)__activity.status.setText(__activity.busy.get()?"Disconnecting…":"Disconnected");SecureRecorderTransport secure=__activity.secureConnection;if(secure!=null)secure.close();}

}
