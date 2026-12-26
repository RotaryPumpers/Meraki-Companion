package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.Instant;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;import com.rotarypumpers.meraki.sync.ForumSync;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class SettingsScreen {
    private SettingsScreen() {}
    static void cancelElectricalProbe(MainActivity __activity) {
        __activity.electricalGeneration++;
        __activity.electricalHandler.removeCallbacksAndMessages(null);
        SecureRecorderTransport probe=__activity.electricalProbe;
        __activity.electricalProbe=null;
        if(probe!=null)probe.close();
    }

    static void showElectrical(MainActivity __activity, ToolsSheet sheet) {
        TextView line=sheet.statusLine("Electrical readings unavailable");
        sheet.onDismiss(__activity::cancelElectricalProbe);
        __activity.cancelElectricalProbe();
        final int generation=__activity.electricalGeneration;
        if(__activity.running.get()){
            Runnable refresh=new Runnable(){
                public void run(){
                    if(generation!=__activity.electricalGeneration)return;
                    PhoneSetupEngine.Electrical e=__activity.recordFresh()?PhoneSetupEngine.fromLive(__activity.recordSample):null;
                    line.setText(e==null?"Waiting for live electrical readings":e.summary());
                    if(__activity.running.get())__activity.electricalHandler.postDelayed(this,1000);
                }
            };
            refresh.run();return;
        }
        if(__activity.busy.get()||__activity.syncing.get()||__activity.temperatureBusy.get()||__activity.recordAction.active()||__activity.recipeOperation.active()){
            line.setText("Electrical readings unavailable during another operation");return;
        }
        SecureLinkCredentials credentials=new SecureLinkCredentials(__activity);
        if(!credentials.configured()){line.setText("Pair this phone to see electrical readings");return;}
        final SecurePairing pairing;
        final SecureRecorderTransport probe;
        try{
            pairing=credentials.load();
            String host=__activity.getPreferences(0).getString("host","");
            pairing.requireHost(host);
            probe=new SecureRecorderTransport(pairing.pin);
            __activity.electricalProbe=probe;
        }catch(Exception e){line.setText("Electrical readings unavailable · check pairing");return;}
        line.setText("Reading electrical values…");
        __activity.electricalWorker.execute(()->{
            PhoneSetupEngine.Electrical result=null;
            try{
                probe.connect(pairing.host,pairing.port,pairing.token);
                result=PhoneSetupEngine.fromLive(new SecureArmStream(probe).readSnapshot());
            }catch(Exception ignored){}finally{probe.close();}
            final PhoneSetupEngine.Electrical value=result;
            __activity.runOnUiThread(()->{
                if(generation!=__activity.electricalGeneration)return;
                __activity.electricalProbe=null;
                line.setText(value==null?"Electrical readings unavailable · check connection":value.summary());
            });
        });
    }

    static void toolsMenu(MainActivity __activity) {
        ToolsSheet sheet=new ToolsSheet(__activity,"Companion",null,false);
        String connection=__activity.recordFresh() && __activity.recordState==Recorder.State.READY ? "Connected · ready" :
                __activity.running.get() ? (__activity.recordFresh()?"Connected":"Connecting…") : "Disconnected";
        sheet.row("Machine connection",connection,true,__activity::machineConnectionSettings);
        sheet.row("Share & sync","Visualizer, Beanconqueror, MerakiThing, forum",true,__activity::shareMenu);
        sheet.preferenceSwitch("Ghost shot",GhostSettings.enabled(__activity),on->{GhostSettings.set(__activity,on);__activity.dashboardRefKey="";__activity.recordReferenceKey="";__activity.show(true);GhostSettings.explainFirstEnable(__activity,on);});
        sheet.preferenceSwitch("Show dial-in hints",DialHintSettings.enabled(__activity),on->{DialHintSettings.set(__activity,on);__activity.dashboardSavedFor=null;__activity.dashboardSavedHint="";DialInScreen.refreshDialScreen(__activity);});
        sheet.footer("Suggestions after each shot for grind, dose and time.",MainActivity.MUTED,null);
        sheet.row("Meraki+ feed (MQTT)",new MerakiPlusFeedSettings(__activity).enabled()?"Feed enabled":"Feed off",true,()->MerakiPlusFeedUi.settings(__activity));
        sheet.row("Home Assistant / MQTT",new MqttSettings(__activity).enabled()?"Sharing enabled":"Sharing off",true,()->__activity.startActivity(new Intent(__activity,MqttSettingsActivity.class)));
        if(RecapScreen.eligible(__activity))sheet.row("Your Year to Date","",true,()->RecapScreen.open(__activity));
        sheet.row("Backup & restore","Back up or restore your journal",true,__activity::backupMenu);
        sheet.row("Help & updates","",true,__activity::helpMenu);
        sheet.row("Advanced","Testing and troubleshooting",true,__activity::advancedMenu);
        sheet.show();
    }

    static void helpMenu(MainActivity __activity) {
        ToolsSheet sheet=new ToolsSheet(__activity,"Help & updates",__activity::toolsMenu,false);
        sheet.row("Help","",false,__activity::recordHelp);
        sheet.row("Send to support","",false,__activity::sendToSupport);
        sheet.row("App notes","",false,()->AppNotes.show(__activity,__activity.appVersion()));
        sheet.row("Updates",UpdateNotice.appStatus(UpdateNotices.cached(__activity),__activity.appVersion(),true),true,__activity::updatesDialog);
        sheet.show();
    }

    static void advancedMenu(MainActivity __activity) {
        ToolsSheet sheet=new ToolsSheet(__activity,"Advanced",__activity::toolsMenu,true);
        sheet.footer("For testing and troubleshooting",com.rotarypumpers.meraki.MainActivity.MUTED,null);
        sheet.row("Pair Secure Link (Beta)","",true,()->__activity.connectionAction(__activity::securePairingDialog));
        
        sheet.row("Load bundled recordings","",false,()->LightDialogs.builder(__activity).setTitle("Example recordings")
                .setMessage("No example recordings are included in this build. Your own saved shots appear under Shots.")
                .setPositiveButton("Close",null).show());
        sheet.preferenceSwitch("Steam reminder",__activity.getPreferences(0).getBoolean("steam_reminder",__activity.getPreferences(0).getBoolean("record_animation_steam",false)),on->
            __activity.getPreferences(0).edit().putBoolean("steam_reminder",on).apply());
        sheet.show();
    }

    static void updatesDialog(MainActivity __activity) {
        UpdateNotice.Status status=UpdateNotices.cached(__activity);
        String mine=UpdateNotices.installedVersion(__activity);
        String machine=UpdateNotices.prefs(__activity).getString("machine_build","");
        ToolsSheet sheet=new ToolsSheet(__activity,"Updates",__activity::helpMenu,false);
        sheet.footer(UpdateNotice.displayStatus(status,machine,mine,SecureArmStream.recognizesBuild(machine)),com.rotarypumpers.meraki.MainActivity.FG,null);
        sheet.footer("Companion app "+mine+" · "+UpdateNotice.appStatus(status,mine,false),com.rotarypumpers.meraki.MainActivity.FG,null);
        String details=status==null?"":status.statusUrl;
        sheet.actions("Check now",()->new Thread(()->{
            try{UpdateNotices.check(__activity);}catch(Exception e){__activity.toast("Couldn't reach rotarypumpers.com");}
            __activity.runOnUiThread(()->{if(!__activity.isFinishing()&&!__activity.isDestroyed()&&__activity.foreground)__activity.updatesDialog();});
        },"update-check").start(),"Details",details.isEmpty()?null:()->__activity.openUpdateLink(details));
        if(status!=null && UpdateNotice.appUpdateAvailable(status,mine)){
            sheet.row("Download Beta "+status.appRelease,"",false,()->__activity.openUpdateLink(status.appUrl));
        }
        sheet.preferenceSwitch("Notices",UpdateNotices.enabled(__activity),on->UpdateNotices.setEnabled(__activity,on));
        sheet.show();
    }

    static void openUpdateLink(MainActivity __activity, String url) {
        try{__activity.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(ActivityNotFoundException e){__activity.toast("No browser available");}
    }

    static void thingMenu(MainActivity __activity) {
        String saved=__activity.getPreferences(0).getString("thing_pair","");
        if(saved.isEmpty()){
            String host=__activity.getPreferences(0).getString("restored_thing_host","");
            if(host.isEmpty())__activity.scanThing();
            else {ToolsSheet sheet=new ToolsSheet(__activity,"MerakiThing",__activity::shareMenu,false);
                sheet.footer("Previous connection · "+host,com.rotarypumpers.meraki.MainActivity.MUTED,null);sheet.row("Pair again","",false,__activity::scanThing);sheet.show();}
            return;
        }
        LightDialogs.builder(__activity).setTitle("MerakiThing").setItems(new String[]{"Sync shots and recipes","Pair again"},(d,w)->{if(w==0)__activity.syncThing();else __activity.scanThing();}).show();
    }

    static void scanThing(MainActivity __activity) {
        Intent scan=new Intent(__activity,PairingScanActivity.class);
        scan.setAction("com.google.zxing.client.android.SCAN");
        scan.putExtra("SCAN_FORMATS","QR_CODE");scan.putExtra("PROMPT_MESSAGE","Scan Pair Companion on the Thing");
        __activity.startActivityForResult(scan,8259);
    }

    static void syncThing(MainActivity __activity) {
        if(!__activity.pairingAllowed()){__activity.toast("Finish recording before syncing");return;}
        __activity.worker.execute(()->{try{synchronized(__activity){
            JSONArray next=ThingJournal.sync(ThingJournal.pair(__activity.getPreferences(0).getString("thing_pair","")),__activity.shots);
            __activity.store.save(next);__activity.shots=next;
            String pairing=__activity.getPreferences(0).getString("thing_pair","");
            JSONObject baseline=new JSONObject(__activity.getPreferences(0).getString("thing_recipe_base","{}"));
            JSONArray sent=__activity.recipes.load();
            JSONObject result=ThingJournal.request(ThingJournal.pair(pairing),new JSONObject()
                .put("version",1).put("operation","recipes").put("recipes",sent).put("base",baseline));
            if(!result.has("recipes"))throw new java.io.IOException("Update MerakiThing to 0.18.0 for recipe sync");
            JSONArray merged=RecipeStore.decode(RecipeStore.encode(result.getJSONArray("recipes")));
            synchronized(__activity.recipes){
                if(!sent.toString().equals(__activity.recipes.load().toString()))
                    throw new java.io.IOException("Recipes changed during sync. Tap sync again.");
                __activity.recipes.save(merged);
                for(int i=0;i<merged.length();i++){
                    JSONObject r=merged.getJSONObject(i);
                    if(r.optString("id").equals(__activity.getPreferences(0).getString("selected_recipe","")))__activity.selectedRecipe=r;
                }
                __activity.getPreferences(0).edit().putString("thing_recipe_base",result.getJSONObject("base").toString()).commit();
            }
        }__activity.getPreferences(0).edit().putString("last_thing_sync",Instant.now().toString()).apply();__activity.runOnUiThread(()->__activity.show(true));__activity.toast("Shots and recipes synced");}catch(Exception e){__activity.toast("Journal sync: "+e.getMessage());}});
    }

    static void forumControls(MainActivity __activity) {
        ForumCredentials credentials=new ForumCredentials(__activity);
        __activity.body.addView(__activity.text(credentials.configured()?"Private sync · "+credentials.username():"Private journal · stored on this phone",12,com.rotarypumpers.meraki.MainActivity.MUTED));
        if(credentials.configured())__activity.actions(__activity.body,__activity.button(__activity.syncing.get()?"Syncing…":"Sync now",__activity::confirmSync),__activity.button("Forum journal",()->__activity.openForum(credentials.base())));
        else __activity.actions(__activity.body,__activity.button("Connect forum",__activity::forumSettings));
        String last=__activity.getPreferences(0).getString("last_forum_sync","");
        if(!last.isEmpty()){
            String headline=last.startsWith("Sync complete")?"Last sync complete": "Last sync stopped · see Tools";
            try{String time=last.substring(last.lastIndexOf('\n')+1);headline+=" · "+java.time.ZonedDateTime.ofInstant(Instant.parse(time),java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("MMM d, h:mm a"));}catch(Exception ignored){}
            __activity.body.addView(__activity.text(headline,11,com.rotarypumpers.meraki.MainActivity.MUTED));
        }
    }

    static void openForum(MainActivity __activity, String base) {try{String url=ForumSync.normalizeBase(base)+"/index.php?my-shot-journal/";__activity.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}catch(Exception e){__activity.toast("Could not open forum");}}

    static void forumSettings(MainActivity __activity) {
        if(__activity.busy.get()||__activity.syncing.get()){__activity.toast("Disconnect and finish syncing before changing the connection");return;}
        ForumCredentials credentials=new ForumCredentials(__activity);
        LinearLayout form=new LinearLayout(__activity);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(__activity.dp(20),__activity.dp(8),__activity.dp(20),__activity.dp(8));
        form.addView(__activity.text("On the forum, open My Shot Journal and generate a connection key. Paste it below. This is not your forum password.",14,com.rotarypumpers.meraki.MainActivity.MUTED));
        String savedFingerprint="No saved connection";
        if(credentials.configured()){try{savedFingerprint=ForumSync.fingerprint(credentials.token());}catch(Exception e){savedFingerprint="Saved key could not be read";}}
        TextView fp=__activity.text("Saved key fingerprint: "+savedFingerprint,14,com.rotarypumpers.meraki.MainActivity.FG);fp.setTextIsSelectable(true);form.addView(fp);
        form.addView(__activity.text("Compare with the fingerprint in forum connection settings. This identifier is safe to share; it cannot be used as a connection key.",12,com.rotarypumpers.meraki.MainActivity.MUTED));
        EditText base=new EditText(__activity);base.setSingleLine();base.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);base.setText(credentials.base());form.addView(base);
        form.addView(__activity.button("Open My Shot Journal",()->__activity.openForum(base.getText().toString())));
        EditText key=new EditText(__activity);key.setSingleLine();key.setHint("Paste connection key");key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(key);
        TextView pasted=__activity.text("Pasted key fingerprint: —",13,com.rotarypumpers.meraki.MainActivity.MUTED);pasted.setTextIsSelectable(true);form.addView(pasted);
        key.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){}public void afterTextChanged(android.text.Editable value){try{pasted.setText("Pasted key fingerprint: "+ForumSync.fingerprint(value.toString().trim()));}catch(Exception e){pasted.setText("Pasted key fingerprint: enter a complete key");}}});
        AlertDialog dialog=LightDialogs.builder(__activity).setTitle("Private journal connection").setView(form).setNegativeButton("Cancel",null).setNeutralButton("Forget connection",(d,w)->{credentials.clear();__activity.getPreferences(0).edit().remove("last_forum_sync").apply();__activity.show(true);__activity.toast("Forgot phone connection. Revoke the key on the forum to disable it there.");}).setPositiveButton("Verify connection",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            final String address,token=key.getText().toString().trim();try{address=ForumSync.normalizeBase(base.getText().toString());ForumSync.validateKey(token);}catch(Exception e){__activity.toast(e.getMessage());return;}
            if(!__activity.syncing.compareAndSet(false,true))return;dialog.dismiss();__activity.toast("Verifying forum account…");
            __activity.worker.execute(()->{try{JSONObject who=new ForumSync().whoami(address,token);__activity.runOnUiThread(()->{__activity.syncing.set(false);if(__activity.isFinishing()||__activity.isDestroyed())return;LightDialogs.builder(__activity).setTitle("Connect to "+who.optString("username")+"?").setMessage("Forum: "+address+"\nMember ID: "+who.optInt("user_id")+"\nNo shots have been uploaded yet.").setNegativeButton("Cancel",null).setPositiveButton("Connect",(confirmDialog,which)->{try{credentials.save(address,token,who.optInt("user_id"),who.optString("username"));__activity.getPreferences(0).edit().remove("last_forum_sync").apply();__activity.show(true);}catch(Exception e){__activity.toast("Could not securely save the connection");}}).show();});}catch(Exception e){__activity.syncing.set(false);__activity.showConnectionError("Connection failed: "+e.getMessage());}});
        }));dialog.show();
    }

    static void confirmSync(MainActivity __activity) {
        if(__activity.busy.get()){__activity.toast("Disconnect from the machine before syncing");return;}
        if(__activity.syncing.get()){__activity.toast("Sync is already running");return;}
        ForumCredentials credentials=new ForumCredentials(__activity);if(!credentials.configured()){__activity.forumSettings();return;}
        if(__activity.shots.length()==0){__activity.toast("No journal entries to upload");return;}
        LightDialogs.builder(__activity).setTitle("Sync private journal?").setMessage("Upload "+__activity.shots.length()+" saved events, including incomplete events, notes and screenshots, to "+credentials.username()+" on "+credentials.base()+"?\n\nExisting entries will be updated. Nothing is posted publicly. Phone deletions do not delete forum copies.").setNegativeButton("Cancel",null).setPositiveButton("Sync",(d,w)->__activity.syncForum(credentials)).show();
    }

    static void syncForum(MainActivity __activity, ForumCredentials credentials) {
        if(__activity.busy.get()||!__activity.syncing.compareAndSet(false,true))return;__activity.cancelSync=false;
        final JSONArray snapshot;try{snapshot=new JSONArray(__activity.shots.toString());}catch(Exception e){__activity.syncing.set(false);__activity.toast("Could not read journal");return;}
        AlertDialog progress=LightDialogs.builder(__activity).setTitle("Sync to Rotary Pumpers").setMessage("Checking connection…").setNegativeButton("Stop after current entry",(d,w)->__activity.cancelSync=true).setCancelable(false).create();progress.show();
        __activity.worker.execute(()->{
            int created=0,updated=0,unchanged=0,done=0;String failure=null;
            try{
                String base=credentials.base(),key=credentials.token();int uid=credentials.uid();ForumSync client=new ForumSync();JSONObject who=client.whoami(base,key);
                if(who.getInt("user_id")!=uid)throw new IOException("Account identity changed. Reconnect before uploading.");
                for(int i=0;i<snapshot.length()&&!__activity.cancelSync;i++){
                    Thread.sleep(1100);if(__activity.cancelSync)break;final int current=i+1;__activity.runOnUiThread(()->progress.setMessage("Uploading entry "+current+" of "+snapshot.length()+"…"));
                    JSONObject shot=snapshot.getJSONObject(i),reply=client.upload(base,key,shot);
                    if(reply.getInt("user_id")!=uid||!shot.getString("start_utc").equals(reply.optString("start_utc")))throw new IOException("Unexpected sync acknowledgement");
                    switch(reply.optString("result")){case "created":created++;break;case "updated":updated++;break;case "unchanged":unchanged++;break;default:throw new IOException("Unexpected upload result");}done++;
                }
            }catch(Exception e){failure=e.getMessage();}
            final String message=(failure!=null?"Sync stopped: "+failure:__activity.cancelSync?"Sync stopped by you":"Sync complete")+"\n"+done+" / "+snapshot.length()+" entries confirmed · "+created+" new · "+updated+" updated · "+unchanged+" unchanged"+(done<snapshot.length()?"\nTap Sync again to retry safely.":"");
            __activity.getPreferences(0).edit().putString("last_forum_sync",message+"\n"+Instant.now().toString()).apply();__activity.syncing.set(false);
            __activity.runOnUiThread(()->{if(__activity.isFinishing()||__activity.isDestroyed())return;progress.dismiss();__activity.show(true);LightDialogs.builder(__activity).setTitle("Forum sync").setMessage(message).setPositiveButton("OK",null).show();});
        });
    }

}
