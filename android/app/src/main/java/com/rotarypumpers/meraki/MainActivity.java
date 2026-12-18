package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.Instant;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;import com.rotarypumpers.meraki.sync.ForumSync;

public final class MainActivity extends Activity {
    private ShotReplay replay;
    private final ExecutorService electricalWorker=Executors.newSingleThreadExecutor();
    private final Handler electricalHandler=new Handler(Looper.getMainLooper());
    private volatile SecureRecorderTransport electricalProbe;
    private int electricalGeneration;
    private void cancelElectricalProbe(){
        electricalGeneration++;
        electricalHandler.removeCallbacksAndMessages(null);
        SecureRecorderTransport probe=electricalProbe;
        electricalProbe=null;
        if(probe!=null)probe.close();
    }
    private void showElectrical(ToolsSheet sheet){
        TextView line=sheet.statusLine("Electrical readings unavailable");
        sheet.onDismiss(this::cancelElectricalProbe);
        cancelElectricalProbe();
        final int generation=electricalGeneration;
        if(running.get()){
            Runnable refresh=new Runnable(){
                public void run(){
                    if(generation!=electricalGeneration)return;
                    PhoneSetupEngine.Electrical e=recordFresh()?PhoneSetupEngine.fromLive(recordSample):null;
                    line.setText(e==null?"Waiting for live electrical readings":e.summary());
                    if(running.get())electricalHandler.postDelayed(this,1000);
                }
            };
            refresh.run();return;
        }
        if(busy.get()||syncing.get()||temperatureBusy.get()||recordAction.active()||recipeOperation.active()){
            line.setText("Electrical readings unavailable during another operation");return;
        }
        SecureLinkCredentials credentials=new SecureLinkCredentials(this);
        if(!credentials.configured()){line.setText("Pair this phone to see electrical readings");return;}
        final SecurePairing pairing;
        final SecureRecorderTransport probe;
        try{
            pairing=credentials.load();
            String host=getPreferences(0).getString("host","");
            pairing.requireHost(host);
            probe=new SecureRecorderTransport(pairing.pin);
            electricalProbe=probe;
        }catch(Exception e){line.setText("Electrical readings unavailable · check pairing");return;}
        line.setText("Reading electrical values…");
        electricalWorker.execute(()->{
            PhoneSetupEngine.Electrical result=null;
            try{
                probe.connect(pairing.host,pairing.port,pairing.token);
                result=PhoneSetupEngine.fromLive(new SecureArmStream(probe).readSnapshot());
            }catch(Exception ignored){}finally{probe.close();}
            final PhoneSetupEngine.Electrical value=result;
            runOnUiThread(()->{
                if(generation!=electricalGeneration)return;
                electricalProbe=null;
                line.setText(value==null?"Electrical readings unavailable · check connection":value.summary());
            });
        });
    }
    private boolean machineMaintenanceActive;
    private boolean removalScreenOn;
    void keepRemovalScreenOn(boolean on){
        removalScreenOn=on;
        if(on)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    String maintenanceHost()throws Exception{
        if(RemovalScreen.pending(this))return new org.json.JSONObject(getSharedPreferences("removal_flow",0).getString("state","{}")).getString("host");
        SecureLinkCredentials credentials=new SecureLinkCredentials(this);
        return credentials.configured()?credentials.load().host:MachineAddress.privateIpv4(getPreferences(0).getString("host",""));
    }
    void prepareMachineMaintenance(Runnable ready,java.util.function.Consumer<String> failed){
        if(machineMaintenanceActive||syncing.get()||temperatureBusy.get()||recipeOperation.active()||recordAction.active()){
            failed.accept("Finish the current machine operation first.");return;
        }
        machineMaintenanceActive=true;cancelElectricalProbe();disconnect();
        Handler h=new Handler(Looper.getMainLooper());
        h.post(new Runnable(){int tries;
            public void run(){
                if(!busy.get()&&!running.get()){ready.run();return;}
                if(++tries>100){machineMaintenanceActive=false;failed.accept("Recording did not disconnect. Try again when it has stopped.");return;}
                h.postDelayed(this,100);
            }
        });
    }
    void finishMachineMaintenance(){machineMaintenanceActive=false;}
    private PairingQrController qrPairing;
    private boolean pairingAllowed(){return !machineMaintenanceActive&&!syncing.get()&&!busy.get()&&!running.get()&&!retryPending&&!temperatureBusy.get()&&!recipeOperation.active()&&!recordAction.active();}
    private PairingQrController qrPairing(){if(qrPairing==null)qrPairing=new PairingQrController(this,this::pairingAllowed,()->{show(false);startRecording();rememberPairedMachine(true);});return qrPairing;}

    private BeanconquerorController beanconqueror;
    private void sendBeanconqueror(JSONObject shot) {
        if (beanconqueror == null) beanconqueror = new BeanconquerorController(this, this::pairingAllowed);
        beanconqueror.share(shot, appVersion());
    }
    private VisualizerController visualizer;
    private VisualizerController visualizer(){if(visualizer==null)visualizer=new VisualizerController(this,()->!busy.get()&&!running.get()&&!retryPending&&!temperatureBusy.get()&&!recipeOperation.active());return visualizer;}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);visualizer().callback(intent);}

    private final RecipeOperationState recipeOperation=new RecipeOperationState();
    private RecipeProgressDialog recipeProgress;
    private volatile PreinfusionControlTransport piConnection;
    private volatile HomeControlTransport homeConnection;
    private TextView homeAppearanceNote;
    private final ExecutorService temperatureWorker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean temperatureBusy=new AtomicBoolean();
    private volatile boolean temperatureAllowed;
    private volatile TemperatureControlTransport temperatureConnection;
    private TextView temperatureLabel,temperatureWarning,yieldLabel,yieldWarning,doseLabel,doseWarning,recipeControlWarning;
    private volatile DoseControlTransport doseConnection;
    private volatile YieldControlTransport yieldConnection;
    private LinearLayout graphArea;private Button graphToggle;private boolean graphExpanded;private static final int SAGE=CompanionPalette.SAGE;

    private final Handler recoveryHandler=new Handler(Looper.getMainLooper());
    private final ConnectionRecovery recovery=new ConnectionRecovery();
    private static final String WAKING_MACHINE = "Waking your machine…";
    // Owned by the recording worker. Keep the last observed run across reconnects.
    private boolean connectionRequested,retryPending; private int connectionGeneration;
    private void cancelRecovery(){connectionRequested=false;retryPending=false;connectionGeneration++;recoveryHandler.removeCallbacksAndMessages(null);}

    private InlineReminderView recordAnimation;
    private TextView waterWarning;
    private String workflowReminder="";private boolean foreground,lastWaterLow,lastTankMissing;private long waterReceivedAt;
    private final Handler waterHandler=new Handler(Looper.getMainLooper());
    private final Runnable waterRefresh=new Runnable(){public void run(){renderWater();updateBoiler();if(foreground)waterHandler.postDelayed(this,1000);}};
    private void renderWater(){
        refreshCompact();
        if(waterWarning==null)return;
        waterWarning.setVisibility(lastWaterLow||lastTankMissing||flowFault?View.VISIBLE:View.GONE);
        if(!lastWaterLow&&!lastTankMissing&&!flowFault)return;
        boolean fresh=running.get()&&foreground&&waterReceivedAt>0&&SystemClock.elapsedRealtime()-waterReceivedAt<3000;
        String label=flowFault ? ("No water flow. Check the tank is seated and full. If it keeps happening, the pump may not be running; contact support or a technician."+(fresh?"":" (Last seen)")) : lastTankMissing
            ? (fresh?"Water tank removed\nReseat tank":"Water tank removed\nLast seen")
            : (fresh?"Water low\nRefill tank":"Water low\nLast seen");
        waterWarning.setText(label);
        waterWarning.setTextColor(fresh?0xff2e7a52:MUTED);
        waterWarning.setContentDescription(label.replace('\n',' '));
    }
    private UsageTotals usage;
    private MaintenanceStore maintenance;
    private RecipeStore recipes; private JSONObject selectedRecipe; private int journalLimit=30;
    private String journalQuery="",recipeQuery="";private int currentPage=0;private int journalFilter=0;private int journalScrollY=0;private boolean journalOldest=false;
    private final AtomicBoolean syncing=new AtomicBoolean(); private volatile boolean cancelSync;
    private final Map<String,JSONObject> captures=new HashMap<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();private final AtomicBoolean running=new AtomicBoolean(),busy=new AtomicBoolean();private volatile SecureRecorderTransport secureConnection;private JsonStore store;private volatile JSONArray shots=new JSONArray(),live=new JSONArray();private LinearLayout body;private TextView status,weight,scaleLabel,detail,workflowStatus,lastResult;private EditText ip;private Button connect,stop;private ShotChart chart;private String log;private Typeface face,serifFace;private static final int BG=CompanionPalette.BACKGROUND,FG=CompanionPalette.TEXT,MUTED=CompanionPalette.MUTED,GOLD=CompanionPalette.ACCENT;
    public void onCreate(Bundle saved){super.onCreate(saved);selectHeatMachine(getPreferences(0).getString("heat_machine",""));if(saved!=null)pendingShotExport=saved.getStringArrayList("pending_shot_export");face=getResources().getFont(R.font.space_grotesk);serifFace=Typeface.create(face,Typeface.BOLD);store=new JsonStore(getFilesDir());usage=new UsageTotals(getFilesDir());maintenance=new MaintenanceStore(getFilesDir());recipes=new RecipeStore(getFilesDir());try{String selected=getPreferences(0).getString("selected_recipe","");JSONArray savedRecipes=recipes.load();for(int i=0;i<savedRecipes.length();i++)if(selected.equals(savedRecipes.getJSONObject(i).optString("id")))selectedRecipe=savedRecipes.getJSONObject(i);}catch(Exception e){toast("Recipes could not be read; original file retained");}try{shots=store.load();if(CaptureColors.upgrade(shots))store.save(shots);}catch(Exception e){toast("Journal could not be read; original file retained");}try{usage.backfill(shots,new File(getFilesDir(),"grinder-events.jsonl"));}catch(Exception e){toast("Usage totals unavailable: "+e.getMessage());}rememberPairedMachine(false);show(false);if(BuildConfig.DEBUG&&"demo".equals(BuildConfig.BUILD_TYPE)&&getIntent().hasExtra("preview")){try{Class.forName("com.rotarypumpers.meraki.DemoPresentation").getMethod("start",MainActivity.class).invoke(null,this);}catch(Exception e){throw new IllegalStateException("Preview could not start",e);}}visualizer().callback(getIntent());if(saved==null&&BuildConfig.DEBUG&&"demo".equals(BuildConfig.BUILD_TYPE)&&getIntent().getBooleanExtra("show_picker",false)){machineMaintenance().pick();return;}}
    private String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(android.content.pm.PackageManager.NameNotFoundException e){return "Version unavailable";}}
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTypeface(face);v.setTextColor(color);v.setPadding(0,dp(7),0,dp(7));return v;}
    private Button button(String s,Runnable action){
        Button b=new Button(this);b.setText(s);b.setTypeface(face);b.setTextSize(14);b.setAllCaps(false);b.setSingleLine(false);b.setHorizontallyScrolling(false);b.setGravity(Gravity.CENTER);b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff7a8980,GOLD}));b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(12),dp(8),dp(12),dp(8));
        GradientDrawable shape=new GradientDrawable();shape.setColor(CompanionPalette.SURFACE);shape.setCornerRadius(dp(24));
        b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x332e7d55),shape,null));
        b.setOnClickListener(v->{if(!blockDuringRecipe())action.run();});return b;
    }
    private void actions(LinearLayout parent,Button... buttons){
        // Keep one container child so recipe navigation can safely replace page content.
        LinearLayout group=new LinearLayout(this);group.setOrientation(LinearLayout.VERTICAL);
        float available=getResources().getConfiguration().screenWidthDp-36;
        int columns=(getResources().getConfiguration().fontScale>1.15f||available/buttons.length<80)?2:buttons.length;
        for(int start=0;start<buttons.length;start+=columns){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            for(int i=start;i<Math.min(start+columns,buttons.length);i++){LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);if(i>start)bp.leftMargin=dp(8);row.addView(buttons[i],bp);}
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(4);rp.bottomMargin=dp(4);group.addView(row,rp);
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(4);lp.bottomMargin=dp(4);parent.addView(group,lp);
    }
    private void importJournal(){if(busy.get()){toast("Disconnect before importing");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);}
    private static final int EXPORT_RECENT_SHOTS = 6;
    private static final int EXPORT_CHOSEN_SHOTS = 7;
    private ArrayList<String> pendingShotExport;

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putStringArrayList("pending_shot_export", pendingShotExport);
    }
    private static final int RECENT_EXPORT_LIMIT = 10;

    private void shareShots() {
        if (busy.get()) {
            toast("Disconnect before exporting");
            return;
        }
        ToolsSheet sheet=new ToolsSheet(this,"Share shots…",()->show(true),false);
        sheet.row("Last 10 shots","",false,()->exportSelection(true));
        sheet.row("Choose shots…","",false,this::chooseShotsToExport);
        sheet.footer("Cancel",GOLD,()->{});
        sheet.show();
    }
    private void exportSelection(boolean recent){
                if (recent && JournalBrowse.select(shots, "", 0, false).length() == 0) {
                    toast("No saved shots to export");
                    return;
                }
                String filename = recent ? "meraki-last-10-shots.json" : "meraki-journal-backup.json";
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, filename);
                startActivityForResult(intent, recent ? EXPORT_RECENT_SHOTS : 2);

    }

    private void writeRecentShots(android.net.Uri destination) throws Exception {
        JSONArray ordered = JournalBrowse.select(shots, "", 0, false);
        JSONArray recent = new JSONArray();
        int count = Math.min(ordered.length(), RECENT_EXPORT_LIMIT);
        for (int index = 0; index < count; index++) {
            recent.put(ordered.getJSONObject(index));
        }
        writeShotExport(destination, recent);
    }

    private void chooseShotsToExport() {
        List<JSONObject> ordered = new ArrayList<>();
        JSONArray current = shots;
        for (int i = 0; i < current.length(); i++) {
            JSONObject shot = current.optJSONObject(i);
            if (shot != null) ordered.add(shot);
        }
        if (ordered.isEmpty()) {
            toast("No saved shots to export");
            return;
        }
        ordered.sort(Comparator.comparing((JSONObject shot) -> Instant.parse(shot.optString("start_utc"))).reversed());
        String[] labels = new String[ordered.size()];
        boolean[] checked = new boolean[ordered.size()];
        for (int i = 0; i < ordered.size(); i++) {
            JSONObject shot = ordered.get(i);
            labels[i] = JournalBrowse.name(shot) + "\n" + JournalBrowse.localTime(shot.optString("start_utc"));
        }
        AlertDialog dialog = LightDialogs.builder(this).setTitle("Choose shots…")
            .setMultiChoiceItems(labels, checked, (choiceDialog, index, selected) -> {
                checked[index] = selected;
                boolean any = false;
                for (boolean ticked : checked) any |= ticked;
                ((AlertDialog) choiceDialog).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(any);
            })
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Export", (choiceDialog, which) -> {
                ArrayList<String> ids = new ArrayList<>();
                for (int i = 0; i < checked.length; i++) {
                    if (checked[i]) ids.add(ordered.get(i).optString("start_utc"));
                }
                requestShotExport(ids, "meraki-chosen-shots.json");
            }).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    }

    private void requestShotExport(ArrayList<String> ids, String filename) {
        if (busy.get()) { toast("Disconnect before exporting"); return; }
        pendingShotExport = ids;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, filename);
        startActivityForResult(intent, EXPORT_CHOSEN_SHOTS);
    }

    private void writeChosenShots(android.net.Uri destination, List<String> ids) throws Exception {
        if (ids == null || ids.isEmpty()) throw new IOException("Choose shots again");
        Map<String, JSONObject> saved = new HashMap<>();
        JSONArray current = shots;
        for (int i = 0; i < current.length(); i++) {
            JSONObject shot = current.getJSONObject(i);
            saved.put(shot.getString("start_utc"), shot);
        }
        JSONArray chosen = new JSONArray();
        for (String id : ids) {
            JSONObject shot = saved.get(id);
            if (shot == null) throw new IOException("A selected shot is no longer available");
            chosen.put(shot);
        }
        writeShotExport(destination, chosen);
    }

    private void writeShotExport(android.net.Uri destination, JSONArray selected) throws Exception {
        try (OutputStream out = getContentResolver().openOutputStream(destination)) {
            if (out == null) throw new IOException("Cannot open destination");
            out.write(com.rotarypumpers.meraki.core.ShotPrivacy.exportShots(selected).toString(2).getBytes(StandardCharsets.UTF_8));
        }
        int count = selected.length();
        toast(count == 1 ? "1 shot exported" : count + " shots exported");
    }

    private void toolsMenu(){
        ToolsSheet sheet=new ToolsSheet(this,"Companion",null,false);
        String connection=recordFresh() && recordState==Recorder.State.READY ? "Connected · ready" :
                running.get() ? (recordFresh()?"Connected":"Connecting…") : "Disconnected";
        sheet.row("Machine connection",connection,true,this::machineConnectionSettings);
        sheet.row("Share & sync","Visualizer, Beanconqueror, MerakiThing, forum",true,this::shareMenu);
        sheet.row("Backup & restore","Back up or restore your journal",true,this::backupMenu);
        sheet.row("Help & updates","",true,this::helpMenu);
        sheet.row("Advanced","Testing and troubleshooting",true,this::advancedMenu);
        sheet.show();
    }

    private void shareMenu(){
        ToolsSheet sheet=new ToolsSheet(this,"Share & sync",this::toolsMenu,false);
        sheet.row("Visualizer","",false,()->visualizer().settings());
        sheet.row("Beanconqueror","Also on each shot",false,()->{
            if(beanconqueror==null)beanconqueror=new BeanconquerorController(this,this::pairingAllowed);
            beanconqueror.settings();
        });
        sheet.row("MerakiThing","",false,this::thingMenu);
        sheet.row("Forum","rotarypumpers.com",false,this::forumSettings);
        String forum=getPreferences(0).getString("last_forum_sync","");
        String thing=getPreferences(0).getString("last_thing_sync","");
        Instant forumTime=null;
        try{forumTime=Instant.parse(forum.substring(forum.lastIndexOf('\n')+1));}catch(RuntimeException ignored){}
        Instant thingTime=thing.isEmpty()?null:Instant.parse(thing);
        boolean latestThing=thingTime!=null && (forumTime==null || thingTime.isAfter(forumTime));
        Instant at=latestThing?thingTime:forumTime;
        String when=at==null?"No sync yet":java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(Date.from(at));
        String summary=at==null?when:when+", "+(latestThing?"MerakiThing":"forum");
        sheet.footer("Last sync: "+summary+" · Details",MUTED,()->LightDialogs.builder(this)
                .setTitle("Last sync details").setMessage(latestThing?"Shots and recipes synced with MerakiThing\n"+when:
                        forum.isEmpty()?"No sync yet.":forum).setPositiveButton("Close",null).show());
        sheet.show();
    }

    private void backupMenu(){
        ToolsSheet sheet=new ToolsSheet(this,"Backup & restore",this::toolsMenu,false);
        sheet.row("Back up everything","",false,()->{if(busy.get())toast("Disconnect before backing up");else exportSelection(false);});
        sheet.row("Restore from backup","From a Companion backup (JSON)",false,this::importJournal);
        sheet.show();
    }
    private void helpMenu(){
        ToolsSheet sheet=new ToolsSheet(this,"Help & updates",this::toolsMenu,false);
        sheet.row("Help","",false,this::recordHelp);
        sheet.row("Send to support","",false,this::sendToSupport);
        sheet.row("App notes","",false,()->AppNotes.show(this,appVersion()));
        sheet.row("Updates",UpdateNotice.appStatus(UpdateNotices.cached(this),appVersion(),true),true,this::updatesDialog);
        sheet.show();
    }
    private void advancedMenu(){
        ToolsSheet sheet=new ToolsSheet(this,"Advanced",this::toolsMenu,true);
        sheet.footer("For testing and troubleshooting",MUTED,null);
        sheet.row("Pair Secure Link (Beta)","",true,()->connectionAction(this::securePairingDialog));
        
        sheet.row("Load bundled recordings","",false,()->LightDialogs.builder(this).setTitle("Example recordings")
                .setMessage("No example recordings are included in this build. Your own saved shots appear under Shots.")
                .setPositiveButton("Close",null).show());
        sheet.preferenceSwitch("Steam reminder",getPreferences(0).getBoolean("steam_reminder",getPreferences(0).getBoolean("record_animation_steam",false)),on->
            getPreferences(0).edit().putBoolean("steam_reminder",on).apply());
        sheet.show();
    }

    private void updatesDialog(){
        UpdateNotice.Status status=UpdateNotices.cached(this);
        String mine=UpdateNotices.installedVersion(this);
        String machine=UpdateNotices.prefs(this).getString("machine_build","");
        ToolsSheet sheet=new ToolsSheet(this,"Updates",this::helpMenu,false);
        sheet.footer(UpdateNotice.displayStatus(status,machine,mine,SecureArmStream.recognizesBuild(machine)),FG,null);
        sheet.footer("Companion app "+mine+" · "+UpdateNotice.appStatus(status,mine,false),FG,null);
        String details=status==null?"":status.statusUrl;
        sheet.actions("Check now",()->new Thread(()->{
            try{UpdateNotices.check(this);}catch(Exception e){toast("Couldn't reach rotarypumpers.com");}
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&foreground)updatesDialog();});
        },"update-check").start(),"Details",details.isEmpty()?null:()->openUpdateLink(details));
        if(status!=null && UpdateNotice.appUpdateAvailable(status,mine)){
            sheet.row("Download Beta "+status.appRelease,"",false,()->openUpdateLink(status.appUrl));
        }
        sheet.preferenceSwitch("Notices",UpdateNotices.enabled(this),on->UpdateNotices.setEnabled(this,on));
        sheet.show();
    }

    private void openUpdateLink(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(ActivityNotFoundException e){toast("No browser available");}
    }
    private void thingMenu(){
        String saved=getPreferences(0).getString("thing_pair","");
        if(saved.isEmpty()){
            String host=getPreferences(0).getString("restored_thing_host","");
            if(host.isEmpty())scanThing();
            else {ToolsSheet sheet=new ToolsSheet(this,"MerakiThing",this::shareMenu,false);
                sheet.footer("Previous connection · "+host,MUTED,null);sheet.row("Pair again","",false,this::scanThing);sheet.show();}
            return;
        }
        LightDialogs.builder(this).setTitle("MerakiThing").setItems(new String[]{"Sync shots and recipes","Pair again"},(d,w)->{if(w==0)syncThing();else scanThing();}).show();
    }
    private void scanThing(){
        Intent scan=new Intent(this,PairingScanActivity.class);
        scan.setAction("com.google.zxing.client.android.SCAN");
        scan.putExtra("SCAN_FORMATS","QR_CODE");scan.putExtra("PROMPT_MESSAGE","Scan Pair Companion on the Thing");
        startActivityForResult(scan,8259);
    }
    private void syncThing(){
        if(!pairingAllowed()){toast("Finish recording before syncing");return;}
        worker.execute(()->{try{synchronized(this){
            JSONArray next=ThingJournal.sync(ThingJournal.pair(getPreferences(0).getString("thing_pair","")),shots);
            store.save(next);shots=next;
            String pairing=getPreferences(0).getString("thing_pair","");
            JSONObject baseline=new JSONObject(getPreferences(0).getString("thing_recipe_base","{}"));
            JSONArray sent=recipes.load();
            JSONObject result=ThingJournal.request(ThingJournal.pair(pairing),new JSONObject()
                .put("version",1).put("operation","recipes").put("recipes",sent).put("base",baseline));
            if(!result.has("recipes"))throw new java.io.IOException("Update MerakiThing to 0.18.0 for recipe sync");
            JSONArray merged=RecipeStore.decode(RecipeStore.encode(result.getJSONArray("recipes")));
            synchronized(recipes){
                if(!sent.toString().equals(recipes.load().toString()))
                    throw new java.io.IOException("Recipes changed during sync. Tap sync again.");
                recipes.save(merged);
                for(int i=0;i<merged.length();i++){
                    JSONObject r=merged.getJSONObject(i);
                    if(r.optString("id").equals(getPreferences(0).getString("selected_recipe","")))selectedRecipe=r;
                }
                getPreferences(0).edit().putString("thing_recipe_base",result.getJSONObject("base").toString()).commit();
            }
        }getPreferences(0).edit().putString("last_thing_sync",Instant.now().toString()).apply();runOnUiThread(()->show(true));toast("Shots and recipes synced");}catch(Exception e){toast("Journal sync: "+e.getMessage());}});
    }
    private void toast(String s){runOnUiThread(()->Toast.makeText(this,s,Toast.LENGTH_LONG).show());}
    private void show(boolean journal){showPage(journal?1:0);}
    private ApprovedPages approvedPages(){
        return new ApprovedPages(this,new ApprovedPages.Actions(){
            public View cover(JSONObject r){return recipeCover(r);}
            public View thumbnail(JSONObject r){return recipeThumbnail(r);}
            public String bag(JSONObject r){return bagAge(r);}
            public void run(String action,JSONObject r){
                switch(action){
                    case "settings":toolsMenu();break;
                    case "shots":show(true);break;
                    case "shot-search":shotSearchDialog();break;
                    case "filter-0":case "filter-1":case "filter-2":
                        journalFilter=action.charAt(7)-'0';journalLimit=30;journalScrollY=0;show(true);break;
                    case "details":showShotDetails(r);break;
                    case "replay":openReplay(r);break;
                    case "favourite":detailFavourite(r.optString("start_utc"));break;
                    case "compare":chooseComparison(r);break;
                    case "share":LightDialogs.builder(MainActivity.this).setTitle("Share shot").setItems(new String[]{"Visualizer","Beanconqueror"},(d,w)->{if(w==0)visualizer().share(r);else sendBeanconqueror(r);}).show();break;
                    case "more":shotOptions(r);break;
                    case "new":editRecipe(null);break;
                    case "library":recipeLibraryOptions();break;
                    case "feature":viewingRecipe=r.optString("id");showRecipes();break;
                    case "recipe-options":recipeOptions(r);break;
                    case "apply":viewingRecipe="";applyRecipe(r);break;
                    case "edit":editRecipe(r);break;
                }
            }
        });
    }
    private void shotSearchDialog(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(8),dp(20),dp(8));
        EditText input=new EditText(this);input.setSingleLine();input.setHint("Search coffee, notes or date");input.setText(journalQuery);panel.addView(input);
        AlertDialog dialog=LightDialogs.builder(this).setTitle("Search shots").setView(panel).setNegativeButton("Cancel",null)
          .setNeutralButton("Filters",(d,w)->journalFilters()).setPositiveButton("Search",(d,w)->{journalQuery=input.getText().toString().trim();journalLimit=30;journalScrollY=0;show(true);}).create();
        panel.addView(button(journalOldest?"Show newest first":"Show oldest first",()->{journalOldest=!journalOldest;journalLimit=30;journalScrollY=0;dialog.dismiss();show(true);}));
        panel.addView(button("Share shots",()->{dialog.dismiss();shareShots();}));
        panel.addView(button("Forum sync",()->{dialog.dismiss();showForumPanel();}));
        dialog.show();
    }
    private void detailFavourite(String id){
        annotations.execute(()->{try{
            saveFavourite(id);boolean chosen=currentShot(id,new JSONObject()).optBoolean("favourite");
            runOnUiThread(()->{if(currentPage!=3||isFinishing()||isDestroyed())return;
                View star=getWindow().getDecorView().findViewWithTag("approved:7:6");if(star instanceof TextView)((TextView)star).setText(chosen?"★":"☆");});
        }catch(Exception e){toast("Favourite could not be saved");}});
    }
    private void shotOptions(JSONObject shot){
        String id=shot.optString("start_utc");
        LightDialogs.builder(this).setTitle("Shot options").setItems(new String[]{"Save settings as recipe","Diagnostic graph","Delete this shot","Visualizer","Compare recent shots for this recipe","Beanconqueror","Assign brand…","Export this shot"},(d,w)->{
            if(w==0)recipeFromShot(shot);else if(w==1)showDiagnostic(shot);else if(w==2)confirmDelete(id);else if(w==3)visualizer().share(shot);else if(w==4)compareRecentShots(shot.optJSONObject("recipe"));else if(w==5)sendBeanconqueror(shot);else if(w==6)brandAssignments().shot(shot,()->showShotDetails(shot));else if(w==7)requestShotExport(new ArrayList<>(Collections.singletonList(id)),"meraki-shot.json");
        }).show();
    }
    private void recipeLibraryOptions(){
        LightDialogs.builder(this).setTitle("Recipe library").setItems(new String[]{"Search recipes","Import recipes","Export recipes","How recipes work","Home appearance"},(d,w)->{if(w==0)recipeSearch();else if(w==1)recipeFile(false);else if(w==2)recipeFile(true);else if(w==4)homeAppearanceDialog();else quickStart();}).show();
    }
    private void showPage(int page){
        closeDetailPage();final int restoreJournalY=journalScrollY;currentPage=page;
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,insets)->{shell.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());return insets;});
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        dashboard=null;recordNav=null;recordTabs=null;if(page!=0)dashboardSaved=null;
        ScrollView scroll;
        if(page==0){
            shell.addView(body,new LinearLayout.LayoutParams(-1,0,1));setContentView(shell);
            LinearLayout visible=body;body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
            compactRecord();body=visible;
            dashboard=new RecordDashboard(this,body,new RecordDashboard.Actions(){
                public View cover(JSONObject r){return recipeCover(r);}
                public void action(String name,int index,JSONObject item){dashboardAction(name,index,item);}
            });
            dashboardRefresh();recordNav=shell;dashboardHandler.removeCallbacks(dashboardTick);dashboardHandler.post(dashboardTick);
        }else{
            scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);
            if(page==1)scroll.setOnScrollChangeListener((View v,int x,int y,int oldX,int oldY)->journalScrollY=y);
            scroll.addView(body);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(shell);
            ApprovedPages pages=approvedPages();
            if(page==1){
                DesignBoard board=pages.shots(shots,selectedRecipe,journalFilter,journalOldest,journalQuery,journalLimit);body.addView(board,-1,dp(board.end-40));
                if(JournalBrowse.select(shots,journalQuery,journalFilter,journalOldest).length()>journalLimit){
                    LinearLayout more=new LinearLayout(this);more.setOrientation(LinearLayout.VERTICAL);more.setPadding(dp(14),0,dp(14),dp(12));body.addView(more);
                    more.addView(new RedesignUi(this).button("Show 30 more",false,()->{journalLimit+=30;show(true);}));
                }
                scroll.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener(){public void onGlobalLayout(){if(scroll.getViewTreeObserver().isAlive())scroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);scroll.scrollTo(0,restoreJournalY);}});
            }else if(page==2){
                try{
                    JSONArray all=recipes.load();List<JSONObject> list=new ArrayList<>();JSONObject featured=null;
                    for(int i=0;i<all.length();i++){JSONObject r=all.getJSONObject(i);
                        if(!(r.optString("name")+" "+r.optString("notes")).toLowerCase(Locale.ROOT).contains(recipeQuery.toLowerCase(Locale.ROOT)))continue;
                        list.add(r);if(r.optString("id").equals(viewingRecipe))featured=r;}
                    if(featured==null&&selectedRecipe!=null)for(JSONObject r:list)if(r.optString("id").equals(selectedRecipe.optString("id")))featured=r;
                    if(featured==null&&!list.isEmpty())featured=list.get(0);
                    DesignBoard board=pages.recipes(list,featured,selectedRecipe);body.addView(board,-1,dp(board.end-40));
                }catch(Exception e){toast("Recipes could not be read");}
            }else if(page==4){
                healthPage=new MaintenancePage(this,maintenance,usage,this::showMaintenance,()->{try{showUsageTotals(usage.summary());}catch(Exception e){toast("Totals unavailable");}});
                healthPage.showApproved(body,this::toolsMenu);updateBoiler();
            }
        }
        addTabBar(shell,page);
    }
    private ImageButton settingsButton(){
        ImageButton gear=new ImageButton(this);
        gear.setImageResource(R.drawable.menu_gear);
        gear.setColorFilter(GOLD);
        gear.setBackgroundColor(Color.TRANSPARENT);
        gear.setContentDescription("App tools and settings");
        gear.setOnClickListener(v->toolsMenu());
        return gear;
    }

    private LinearLayout pageHeader(String title,boolean back){
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=text(title,22,FG);
        if(back){ImageButton arrow=new ImageButton(this);arrow.setImageResource(R.drawable.back_arrow);arrow.setBackgroundColor(Color.TRANSPARENT);arrow.setColorFilter(CompanionPalette.ACCENT);arrow.setContentDescription("Back to shots");arrow.setOnClickListener(v->show(true));header.addView(arrow,new LinearLayout.LayoutParams(dp(48),dp(48)));}
        heading.setTypeface(serifFace);
        if(back){
            heading.setContentDescription("Shot details, back to Shots");
            heading.setOnClickListener(v->show(true));
        }
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        header.addView(settingsButton(),new LinearLayout.LayoutParams(dp(48),dp(48)));
        return header;
    }

    private void addTabBar(LinearLayout shell,int page){
        LinearLayout nav=new LinearLayout(this);nav.setPadding(dp(4),dp(6),dp(4),0);nav.setBackgroundColor(BG);nav.setTag("approved:tabs");
        String[] labels={"Record","Shots","Recipes","Care"};int[] pages={0,1,2,4};int[] icons={R.drawable.nav_record,R.drawable.nav_cup,R.drawable.nav_book,R.drawable.nav_tools};
        Runnable[] callbacks={()->show(false),()->show(true),this::showRecipes,()->showMaintenance()};
        for(int n=0;n<4;n++){
            boolean selected=pages[n]==page;LinearLayout tab=new LinearLayout(this);tab.setOrientation(LinearLayout.VERTICAL);tab.setGravity(Gravity.CENTER);
            tab.setBackground(new RedesignUi(this).shape(selected?0xffdcece3:Color.TRANSPARENT,0,12));
            ImageView icon=new ImageView(this);icon.setImageResource(icons[n]);icon.setColorFilter(selected?CompanionPalette.DARK_GREEN:CompanionPalette.MUTED);
            tab.addView(icon,dp(20),dp(20));
            tab.addView(new DesignBoard.Fit(this,labels[n],17,selected?CompanionPalette.DARK_GREEN:CompanionPalette.MUTED,selected,Gravity.CENTER),-1,dp(25));
            final Runnable action=callbacks[n];tab.setOnClickListener(v->action.run());tab.setSelected(selected);
            nav.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
        }
        shell.addView(nav,new LinearLayout.LayoutParams(-1,dp(64)));if(page==0)recordTabs=nav;
    }
    private void showMaintenance(){if(blockDuringRecipe())return;showPage(4);}
    private TextView preInfusionLabel,shotTimer,recordTarget,recordFlow,recordMatch,recordRecipeName;private Button recipeApplyButton,recordChange;private LinearLayout recordMini,recordHero;private ProgressBar recordProgress;
    private MaintenancePage healthPage;
    private HeatTrace heatTrace=new HeatTrace();
    private boolean flowFault;
    private String heatMachine;
    private void selectHeatMachine(String machine){
        if(machine.equals(heatMachine))return;
        heatMachine=machine;
        heatTrace=new HeatTrace();
        String encoded=getPreferences(0).getString("completed_heat_"+machine,null);
        if(encoded==null && !machine.isEmpty() && getPreferences(0).contains("completed_heat_")){
            encoded=getPreferences(0).getString("completed_heat_",null);
            getPreferences(0).edit().putString("completed_heat_"+machine,encoded).remove("completed_heat_").apply();
        }
        if(encoded!=null)try{heatTrace=HeatTrace.decode(encoded);
            if(heatTrace.completedUtc!=null&&!getPreferences(0).contains("last_completed_heat_seconds_"+machine))
                getPreferences(0).edit().putString("last_completed_heat_seconds_"+machine,Long.toString(Math.round(heatTrace.elapsed()))).apply();
        }catch(Exception e){android.util.Log.w("Companion","Unreadable saved heat-up",e);}
        getPreferences(0).edit().putString("heat_machine",machine).apply();
    }
    private void observeHeat(Sample sample,String machine){
        selectHeatMachine(machine);
        if(heatTrace.accept(sample)){
            try{SharedPreferences.Editor e=getPreferences(0).edit().putString("completed_heat_"+machine,heatTrace.encode());
                if(heatTrace.completedUtc!=null)e.putString("last_completed_heat_seconds_"+machine,Long.toString(Math.round(heatTrace.elapsed())));e.apply();}
            catch(Exception e){android.util.Log.w("Companion","Could not save heat-up",e);}
        }
    }
    private void updateBoiler(){
        if(currentPage==4 && healthPage!=null)healthPage.boiler(recordFresh()?recordSample:null,heatTrace);
    }
    private String savedRecordMessage="";

    // Only called by the isolated demo build. No transport is opened by these methods.
    private boolean previewMode;
    private JSONObject previewReference;
    void previewSeed(JSONObject recipe,JSONArray entries)throws Exception{
        if(!BuildConfig.DEBUG||!"demo".equals(BuildConfig.BUILD_TYPE))throw new IllegalStateException();
        previewMode=true;
        if(entries.length()>0){
            previewReference=new JSONObject(entries.getJSONObject(0).toString());
            JSONArray samples=previewReference.getJSONArray("samples");
            for(int i=0;i<samples.length();i++){JSONObject row=samples.getJSONObject(i);row.put("uptime",100+(row.getDouble("uptime")-100)*32/28.5);}
        }
        new BagStore(getFilesDir()).put(new JSONObject().put("id","12345678-1234-1234-1234-123456789099").put("name","Mayorga Winter Blend").put("roast_date",java.time.LocalDate.now().minusDays(37).toString()));
        recipe.put("bag_id","12345678-1234-1234-1234-123456789099");
        JSONArray library=new JSONArray().put(RecipeStore.validate(recipe));
        JSONObject second=new JSONObject(recipe.toString()).put("id","12345678-1234-1234-1234-123456789013").put("name","Bright single origin").put("dose_g",18.5).put("yield_g",37).put("grind",11);
        JSONObject third=new JSONObject(recipe.toString()).put("id","12345678-1234-1234-1234-123456789014").put("name","Evening decaf").put("dose_g",19).put("yield_g",38).put("grind",14);
        for(JSONObject other:new JSONObject[]{second,third}){other.remove("bag_id");other.remove("record_photo");other.put("record_background","home_color").put("home_color",other==second?"steel_blue":"dark_purple");}
        library.put(RecipeStore.validate(second)).put(RecipeStore.validate(third));
        JSONObject house=new JSONObject(recipe.toString()).put("id","12345678-1234-1234-1234-123456789015").put("name","House blend").put("grind",12).put("record_background","home_color").put("home_color","standard");
        house.remove("bag_id");house.remove("record_photo");library.put(RecipeStore.validate(house));
        JSONObject ledger=new JSONObject().put("version",1);JSONObject brews=new JSONObject(),grinds=new JSONObject();
        java.time.Instant now=java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS);
        for(int i=0;i<132;i++){String t=now.minusSeconds(i<12?3600L*(i+1):86400L*(i+1)).toString();brews.put(t,1);grinds.put(t,2300.0/132);}
        ledger.put("brews",brews).put("grinds",grinds);usage.merge(ledger);
        JSONObject care=maintenance.portable();JSONArray events=new JSONArray();JSONArray oldEvents=care.getJSONArray("events");
        for(int i=0;i<oldEvents.length();i++)if(!oldEvents.getJSONObject(i).optString("id").startsWith("preview-"))events.put(oldEvents.getJSONObject(i));
        care.put("events",events);
        for(int i=0;i<4;i++)events.put(new JSONObject().put("id","preview-back-"+i).put("kind","backflush").put("cycles",1).put("source","manual").put("utc",now.minusSeconds((5+i*7)*86400L).toString()));
        events.put(new JSONObject().put("id","preview-water").put("kind","water").put("amount_l",3.8).put("water","filtered").put("source","manual").put("utc",now.minusSeconds(15*86400L).toString()));
        maintenance.restorePortable(care);
        getPreferences(0).edit().putString("last_completed_heat_seconds_"+heatMachine,"226").putBoolean("record_animation_enabled",false).apply();
        recipes.save(library);selectedRecipe=library.getJSONObject(0);store.save(entries);shots=entries;
        getPreferences(0).edit().putString("selected_recipe",selectedRecipe.optString("id")).apply();
    }
    void previewFrame(String scene,double fraction,JSONObject shot)throws Exception{
        if(!previewMode)throw new IllegalStateException();
        if(scene.equals("offline")){running.set(false);recordSampleAt=0;refreshCompact();return;}
        int[] r=new int[112],pref=new int[13];r[4]=180;r[23]=360;r[11]=850;r[37]=13;pref[0]=1;r[41]=959;r[42]=882;r[47]=1261;r[62]=100;r[63]=100;r[52]=170;
        double uptime=100+fraction*30;
        if(scene.equals("brew")||scene.equals("drips"))r[41]=953;
        if(scene.equals("heat")){r[62]=60;r[63]=56;r[41]=667;r[42]=673;r[47]=682;}
        if(scene.equals("grind")){r[33]=0x40;r[38]=(int)Math.round(180*fraction);uptime=100+fraction*8.69;}
        if(scene.equals("brew")||scene.equals("drips")){r[22]=scene.equals("brew")?1:0;r[39]=(int)(360*fraction);uptime=100+fraction*31.91;}
        recordSample=new Sample(uptime,r,pref,java.time.Instant.now().toString());recordSampleAt=SystemClock.elapsedRealtime();running.set(true);
        recordState=scene.equals("brew")?Recorder.State.RECORDING:scene.equals("drips")?Recorder.State.SETTLING:Recorder.State.READY;
        recordDisplayWeight=scene.equals("grind")?GrindWorkflow.dose(recordSample):recordSample.weight;
        recordGrindElapsed=scene.equals("grind")?fraction*8.69:Double.NaN;recordStart=scene.equals("brew")||scene.equals("drips")?100:Double.NaN;
        if(scene.equals("heat")&&heatTrace.points.isEmpty()){
            for(int i=0;i<=12;i++){double f=i/12.;heatTrace.points.add(new double[]{134*(.08+.92*f),26+40.7*f,32+38*Math.min(1,f/.55)-2*Math.max(0,(f-.55)/.45),22+46.2*f,0});}
        }
        if(scene.equals("care")&&heatTrace.points.isEmpty()){
            for(int i=0;i<=16;i++){double f=i/16.;heatTrace.points.add(new double[]{226*(.08+.92*f),26+40.7*f,32+38*Math.min(1,f/.55)-2*Math.max(0,(f-.55)/.45),22+95*Math.pow(f,1.5),0});}
            heatTrace.ready=true;heatTrace.completedUtc=java.time.Instant.now().toString();
        }
        if(scene.startsWith("saved")){dashboardSaved=shot;recordSample=new Sample(140,r,pref,java.time.Instant.now().toString());}
        else if(!scene.equals("drips")&&!scene.equals("brew"))dashboardSaved=null;
        live=new JSONArray();JSONArray samples=shot.optJSONArray("samples");
        if(scene.equals("grind")){grindPlot=new JSONArray();for(int i=0;i<=20;i++){double f=fraction*i/20.;grindPlot.put(new JSONObject().put("uptime",100+f*8.69).put("weight_g",18*f));}}
        if(samples!=null&&(scene.equals("brew")||scene.equals("drips")))for(int i=0;i<samples.length();i++){
            JSONObject old=samples.getJSONObject(i);double t=old.optDouble("uptime")-100;
            if(t>uptime-100)break;live.put(old);
        }
        refreshCompact();
    }
    void previewLibrary(JSONArray entries,JSONArray library,JSONObject selected,String viewing,int page)throws Exception{
        if(!previewMode)throw new IllegalStateException();
        recipes.save(library);store.save(entries);shots=entries;selectedRecipe=selected;viewingRecipe=viewing;showPage(page);
    }
    void previewPage(String scene,JSONObject shot){
        if(!previewMode)throw new IllegalStateException();
        if(scene.equals("shots"))show(true);
        else if(scene.equals("details"))showShotDetails(shot);
        else if(scene.equals("recipes"))showRecipes();
        else if(scene.equals("care"))showMaintenance();
        else if(scene.equals("replay"))openReplay(shot);
        else show(false);
    }
    private RecordDashboard dashboard;private RecordDashboard.Data previousDashboard;
    private LinearLayout recordNav,recordTabs;
    private JSONObject dashboardSaved;
    private final ExecutorService annotations=Executors.newSingleThreadExecutor();
    private final android.os.Handler dashboardHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable dashboardTick=new Runnable(){public void run(){
        if(foreground&&currentPage==0&&dashboard!=null){dashboardRefresh();dashboardHandler.postDelayed(this,250);}
    }};
    private JSONArray grindPlot=new JSONArray(),dashboardRefShots;
    private String dashboardRefKey="";private JSONObject dashboardReference;
    private final com.rotarypumpers.meraki.core.GrindHold heldDose=new com.rotarypumpers.meraki.core.GrindHold();
    private void dashboardAction(String name,int index,JSONObject item){
        switch(name){
            case "connect": startRecording();break;
            case "disconnect":
                if(RecordPresentation.locked(recordSample,recordState))LightDialogs.builder(this).setTitle("Disconnect during recording?").setMessage("The current shot may be incomplete.").setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(d,w)->disconnect()).show();
                else disconnect();break;
            case "settings": toolsMenu();break;
            case "scan": qrPairing().scan();break;
            case "recipes": recordPauseFor(this::showRecipes,false);break;
            case "apply": recordPauseFor(()->requestRecipeControls(selectedRecipe),true);break;
            case "reset": quickSubmit(-1,0);break;
            case "quick": if(!blockDuringRecipe())quickEdit(index);break;
            case "warning":
                if(pendingRecipe())checkRecipeResult();else if(pendingTemperature())checkTemperatureResult();else if(pendingYield())checkYieldResult();else if(pendingDose())checkDoseResult();
                else LightDialogs.builder(this).setTitle("Machine status").setMessage(dashboardWarning()).setPositiveButton("Close",null).show();break;
            case "details": if(item!=null)showShotDetails(item);break;
            case "taste": case "favourite":
                if(item!=null)annotate(item.optString("start_utc"),name,item.optString("new_taste"));break;
        }
    }
    private String dashboardWarning(){
        ArrayList<String> w=new ArrayList<>();
        if(lastTankMissing)w.add("Water tank removed");else if(lastWaterLow)w.add("Water low");
        if(flowFault)w.add("Flow fault");
        if(recordFresh()&&recordSample!=null&&recordSample.registers[34]!=0)w.add(MachineError.label(recordSample.registers[34]));
        if(pendingRecipe())w.add("Check recipe change");if(pendingTemperature())w.add("Check temperature change");
        if(pendingYield())w.add("Check yield change");if(pendingDose())w.add("Check dose change");
        return android.text.TextUtils.join(" · ",w);
    }
    private void annotate(String id,String kind,String taste){
        annotations.execute(()->{try{
            if(kind.equals("favourite"))saveFavourite(id);
            else {String old=currentShot(id,new JSONObject()).optString("taste");saveTasteOnly(id,old.equals(taste)?"":taste);}
            runOnUiThread(()->{if(currentPage==0&&dashboardSaved!=null)try{dashboardSaved=currentShot(id,dashboardSaved);}catch(Exception ignored){}dashboardRefresh();});
        }catch(Exception e){toast("Could not save shot annotation");}});
    }
    private void dashboardRefresh(){
        if(currentPage!=0||dashboard==null)return;
        boolean fresh=recordFresh(), grind=fresh&&GrindWorkflow.grinding(recordSample);
        if(!fresh&&!running.get())heldDose.clear();
        boolean steam=fresh&&(recordSample.registers[24]==1||(recordSample.registers[33]&0x4000)!=0);
        if(!fresh&&running.get()&&recordSample!=null&&previousDashboard!=null){
            RecordDashboard.Data held=previousDashboard;held.delayed=true;held.connected=false;held.connecting=true;
            held.connection="Cancel";held.locked=false;held.motion=false;held.stream=false;dashboard.render(held);
            if(recordTabs!=null)recordTabs.setVisibility(View.VISIBLE);return;
        }
        RecordDashboard.Data d=new RecordDashboard.Data();
        previousDashboard=d;
        d.connected=fresh;d.connecting=!fresh&&(busy.get()||retryPending||running.get());d.paired=previewMode||new SecureLinkCredentials(this).configured()||!getPreferences(0).getString("host","").isEmpty();
        d.connection=fresh?"Connected":d.connecting?(fresh?"Disconnect":retryPending?"Cancel":"Cancel"):fresh?"Disconnect":"Connect";
        d.locked=fresh&&(grind||recordSample.active||recordState==Recorder.State.TARING||recordState==Recorder.State.SETTLING);
        d.mode=!fresh?"offline":grind?"grind":recordState==Recorder.State.TARING?"tare":recordState==Recorder.State.SETTLING?"drips":recordState==Recorder.State.RECORDING?"brew":!heatTrace.ready&&!heatTrace.points.isEmpty()?"heat":"ready";
        if(grind||fresh&&(recordSample.active||recordState==Recorder.State.TARING))dashboardSaved=null;
        if(!d.locked&&!grind&&dashboardSaved!=null)d.mode="saved";
        d.message=running.get()?(recordSample==null?"Connecting · waiting for data":"Delayed data · values held"):recordConnectionMessage.isEmpty()?"Connect before grinding or brewing":recordConnectionMessage;
        d.sample=fresh?recordSample:null;d.sampleAt=recordSampleAt;d.heat=heatTrace;d.recipe=quickBase!=null?quickBase:selectedRecipe;d.bagAge=bagAge(d.recipe);
        String refKey=(d.recipe==null?"":d.recipe.optString("id"))+"/"+(fresh?recordSample.registers[4]+"/"+recordSample.registers[23]+"/"+recordSample.registers[11]+"/"+recordSample.registers[37]+"/"+java.util.Arrays.toString(recordSample.preferences):"offline");
        if(!refKey.equals(dashboardRefKey)||dashboardRefShots!=shots){dashboardRefKey=refKey;dashboardRefShots=shots;dashboardReference=RecordPresentation.reference(d.recipe,fresh?recordSample:null,shots);}
        d.reference=previewMode?previewReference:dashboardReference;
        d.last=shots.length()==0?null:shots.optJSONObject(shots.length()-1);d.saved=dashboardSaved;
        // Ring motion follows the phone's own animation setting only. The old Record animations switch (cup and glass reminders) no longer affects it.
        d.motion=true;
        d.steamReminder=getPreferences(0).getBoolean("steam_reminder",getPreferences(0).getBoolean("record_animation_steam",false));
        d.canAdjust=RecordPresentation.canAdjust(fresh,recordSample,recordState);
        d.apply=d.canAdjust&&selectedRecipe!=null&&!RecordPresentation.matches(selectedRecipe,recordSample)&&quickBase==null&&!pendingRecipe()&&!pendingTemperature()&&!pendingYield()&&!pendingDose();
        d.quickEnabled=quickReady()&&!quickRetryRequired&&!quickRestore.consumed();
        d.warning=dashboardWarning();d.quickText=quickChanges==null?"":quickChanges.getText().toString();
        for(int i=0;i<4;i++)d.quickValues[i]=quickLabel(i,fresh?observedQuick(i):d.recipe==null?-1:quickValue(d.recipe,i),true);
        d.weight=fresh&&recordDisplayWeight!=null?recordDisplayWeight:Double.NaN;
        d.target=fresh?recordSample.registers[grind?4:23]/10.0:Double.NaN;
        d.time=grind?recordGrindElapsed:fresh&&Double.isFinite(recordStart)?Math.max(0,recordSample.uptime-recordStart):Double.NaN;
        if(d.mode.equals("drips")&&Double.isFinite(recordBrewSeconds))d.time=recordBrewSeconds;
        if(d.mode.equals("heat")){d.time=heatTrace.elapsed();String last=getPreferences(0).getString("last_completed_heat_seconds_"+heatMachine,"");d.lastHeat=last.isEmpty()?"":"Last time: ready in "+last+" s";}
        if(d.mode.equals("saved")){d.weight=dashboardSaved.optDouble("settled_yield_g",Double.NaN);d.time=dashboardSaved.optDouble("duration_estimate_s",Double.NaN);d.target=dashboardSaved.optDouble("yield_target_g",Double.NaN);}
        d.stream=fresh&&recordState==Recorder.State.RECORDING&&live.length()>1;
        if(d.stream){double[] rates=CupFlow.rates(live,.75);d.flow=rates[rates.length-1];d.stream=Double.isFinite(d.flow)&&d.flow>0;}
        d.water=fresh?recordSample.registers[52]/100.0:Double.NaN;d.boiler=fresh?recordSample.registers[41]/10.0:Double.NaN;
        if(grind&&recordDisplayWeight!=null)heldDose.observe(recordDisplayWeight,recordGrindElapsed,SystemClock.elapsedRealtime()); 
        if(fresh&&(recordSample.active||recordState==Recorder.State.TARING||recordState==Recorder.State.SETTLING)){heldDose.clear();}
        if(grind&&recordDisplayWeight!=null){
            double u=recordSample.uptime;JSONObject last=grindPlot.optJSONObject(grindPlot.length()-1);
            boolean newGrind=Double.isFinite(recordGrindElapsed)&&Double.isFinite(grindPlotElapsed)&&recordGrindElapsed<grindPlotElapsed;grindPlotElapsed=recordGrindElapsed;
            if(last!=null&&(newGrind||u<last.optDouble("uptime"))){grindPlot=new JSONArray();last=null;}
            if(last==null||u>last.optDouble("uptime"))try{grindPlot.put(new JSONObject().put("uptime",u).put("weight_g",recordDisplayWeight));}catch(Exception ignored){}
        }else if(!heldDose.valid(SystemClock.elapsedRealtime())){grindPlot=new JSONArray();grindPlotElapsed=Double.NaN;}
        if(grind)d.stream=true;
        if(d.mode.equals("ready")&&heldDose.valid(SystemClock.elapsedRealtime())){d.mode="held";d.settled=Double.isFinite(recordSettledDose);d.weight=d.settled?recordSettledDose:heldDose.weight();d.time=Double.isFinite(recordGrindElapsed)?recordGrindElapsed:heldDose.seconds();d.target=recordSample.registers[4]/10.;}
        d.live=grind||d.mode.equals("held")?grindPlot:live;
        dashboard.render(d);
        if(recordTabs!=null)recordTabs.setVisibility(d.locked?View.GONE:View.VISIBLE);
    }

    private Sample recordSample;private Recorder.State recordState=Recorder.State.WAITING;private long recordSampleAt;private Double recordDisplayWeight;private String recordDisplayLabel="Brew scale",recordDisplayMessage="",recordConnectionMessage="",recordReferenceKey="";private double recordStart=Double.NaN,recordGrindElapsed=Double.NaN,recordSettledDose=Double.NaN,recordBrewSeconds=Double.NaN,grindPlotElapsed=Double.NaN;private JSONObject recordStoppedShot;
    private final RecordActionGate recordAction=new RecordActionGate();
    private boolean recordFresh(){return RecordPresentation.fresh(running.get(),foreground,recordSampleAt,SystemClock.elapsedRealtime());}
    private void compactRecord(){
        boolean landscape=getResources().getConfiguration().screenHeightDp<500;
        LinearLayout connectionRow=new LinearLayout(this);connectionRow.setGravity(Gravity.CENTER_VERTICAL);status=text("Machine offline",12,0xffb6524b);connectionRow.addView(status,new LinearLayout.LayoutParams(0,-2,1));connect=button("Connect",this::startRecording);greenButton(connect);stop=button("Disconnect",this::disconnect);redButton(stop);stop.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);stop.setPadding(dp(12),dp(6),dp(12),dp(6));connectionRow.addView(connect,new LinearLayout.LayoutParams(-2,-2));connectionRow.addView(stop,new LinearLayout.LayoutParams(-2,-2));if(landscape){connectionRow.addView(settingsButton(),new LinearLayout.LayoutParams(dp(48),dp(48)));}body.addView(connectionRow);
        ip=new EditText(this);ip.setText(getPreferences(0).getString("host",""));
        LinearLayout hero=insightCard(body);
        LinearLayout.LayoutParams heroSize=(LinearLayout.LayoutParams)hero.getLayoutParams();
        heroSize.topMargin=dp(4);
        hero.setPadding(dp(14),dp(6),dp(14),dp(6));
        heroSize.height=-2;
        heroSize.weight=1;
        hero.setLayoutParams(heroSize);
        recordHero=hero;if(landscape){hero.setOrientation(LinearLayout.HORIZONTAL);hero.setPadding(dp(8),dp(6),dp(8),dp(6));}LinearLayout numbers=new LinearLayout(this);numbers.setOrientation(LinearLayout.VERTICAL);if(landscape)hero.addView(numbers,new LinearLayout.LayoutParams(dp(156),-2));else hero.addView(numbers);
        scaleLabel=text("Brew scale",11,MUTED);scaleLabel.setPadding(0,0,0,0);numbers.addView(scaleLabel);LinearLayout reading=new LinearLayout(this);reading.setGravity(Gravity.CENTER_VERTICAL);weight=text("— g",landscape?30:40,FG);weight.setTypeface(serifFace);weight.setPadding(0,0,0,0);weight.setSingleLine();weight.setAutoSizeTextTypeUniformWithConfiguration(24,landscape?32:44,1,android.util.TypedValue.COMPLEX_UNIT_SP);reading.addView(weight,new LinearLayout.LayoutParams(0,-2,1));shotTimer=text("— s",landscape?23:28,FG);shotTimer.setTypeface(serifFace);shotTimer.setPadding(0,0,0,0);shotTimer.setGravity(Gravity.RIGHT);shotTimer.setSingleLine();if(landscape){weight.setPadding(0,0,0,0);shotTimer.setPadding(0,0,0,0);}reading.addView(shotTimer,new LinearLayout.LayoutParams(-2,-2));if(landscape){reading.removeView(shotTimer);numbers.addView(reading);numbers.addView(shotTimer,new LinearLayout.LayoutParams(-1,-2));}else numbers.addView(reading);
        recordTarget=text("Recipe target —",11,MUTED);recordTarget.setPadding(0,0,0,dp(3));numbers.addView(recordTarget);recordProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);recordProgress.setMax(1000);recordProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff2e7a52));numbers.addView(recordProgress,new LinearLayout.LayoutParams(-1,dp(5)));
        graphArea=new LinearLayout(this);graphArea.setOrientation(LinearLayout.VERTICAL);chart=new RecordChart(this);recordReferenceKey="";((RecordChart)chart).start(recordStart);if(recordStoppedShot!=null)chart.shot(recordStoppedShot);else chart.data(live);FrameLayout graphLayers=new FrameLayout(this);recordAnimation=null;FrameLayout.LayoutParams animationBox=new FrameLayout.LayoutParams(dp(landscape?108:154),dp(landscape?108:154),Gravity.CENTER);graphLayers.addView(chart,new FrameLayout.LayoutParams(-1,-1));graphArea.addView(graphLayers,new LinearLayout.LayoutParams(-1,-1));
        // Keep the readouts at their natural height. Give the rest of the card to the plot.
        int minChart=((RecordChart)chart).minimumPlotHeight();
        graphArea.setMinimumHeight(minChart);graphLayers.setMinimumHeight(minChart);
        if(landscape)hero.addView(graphArea,new LinearLayout.LayoutParams(0,-1,1));
        else hero.addView(graphArea,new LinearLayout.LayoutParams(-1,minChart,1));
        recordFlow=text("Cup flow — g/s",11,MUTED);recordFlow.setPadding(0,dp(3),0,dp(2));numbers.addView(recordFlow);workflowStatus=text("Connect before grinding or brewing",11,MUTED);workflowStatus.setPadding(0,dp(3),0,0);if(landscape){numbers.addView(workflowStatus);workflowStatus.setVisibility(View.GONE);}else hero.addView(workflowStatus);
        LinearLayout recipeCard=insightCard(body);
        LinearLayout.LayoutParams recipeSize=(LinearLayout.LayoutParams)recipeCard.getLayoutParams();
        recipeSize.topMargin=dp(7);
        recipeCard.setLayoutParams(recipeSize);
        recipeCard.setPadding(dp(14),dp(7),dp(14),dp(8));
        recordMini=new LinearLayout(this);recordMini.setOrientation(LinearLayout.VERTICAL);
        recordRecipeName=text(selectedRecipe==null?"Choose a recipe":selectedRecipe.optString("name"),18,FG);recordRecipeName.setTypeface(serifFace);recordRecipeName.setGravity(Gravity.LEFT);recordMini.addView(recordRecipeName,new LinearLayout.LayoutParams(-1,-2));
        recordRecipeName.setPadding(0,0,0,dp(4));
        LinearLayout recipeInfo=new LinearLayout(this);
        recipeInfo.setGravity(Gravity.CENTER_VERTICAL);
        if(selectedRecipe!=null){
            LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(dp(42),dp(48));
            image.rightMargin=dp(10);
            recipeInfo.addView(recordThumbnail(selectedRecipe),image);
        }
        LinearLayout words=new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView targets=text(RecordPresentation.targets(selectedRecipe),11,MUTED);
        targets.setPadding(0,0,0,0);
        words.addView(targets);
        LinearLayout ageRow=new LinearLayout(this);
        ageRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView age=text(recordBagAge(),11,MUTED);
        age.setPadding(0,0,dp(4),0);
        ageRow.addView(age,new LinearLayout.LayoutParams(0,-2,1));
        recordChange=button("Change",()->recordPauseFor(this::showRecipes,false));
        recordChange.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);recordChange.setTextSize(14);recordChange.setMinWidth(0);recordChange.setMinimumWidth(0);recordChange.setBackgroundColor(Color.TRANSPARENT);
        recordChange.setPadding(dp(4),0,dp(4),0);recordChange.setMinHeight(dp(28));recordChange.setMinimumHeight(dp(28));
        ageRow.addView(recordChange,new LinearLayout.LayoutParams(-2,-2));
        words.addView(ageRow);
        recipeInfo.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        recordMini.addView(recipeInfo);
        recipeCard.addView(recordMini);

        quickChanges=text("",12,CompanionPalette.ACCENT);
        quickChanges.setPadding(0,dp(3),0,0);
        quickChanges.setVisibility(View.GONE);
        recipeCard.addView(quickChanges);
        addQuickControls(recipeCard);
        recordMatch=text("",11,MUTED);
        recordMatch.setPadding(0,dp(4),0,0);
        recipeCard.addView(recordMatch);
        recipeApplyButton=button("Apply recipe",()->recordPauseFor(()->requestRecipeControls(selectedRecipe),true));greenButton(recipeApplyButton);recipeCard.addView(recipeApplyButton,new LinearLayout.LayoutParams(-1,-2));
        // Existing pending-result controls remain reachable; old success receipts are not live status.
        temperatureLabel=new TextView(this);yieldLabel=new TextView(this);doseLabel=new TextView(this);temperatureWarning=text("",11,0xff966b2b);temperatureWarning.setOnClickListener(v->checkTemperatureResult());recipeCard.addView(temperatureWarning);yieldWarning=text("",11,0xff966b2b);yieldWarning.setOnClickListener(v->checkYieldResult());recipeCard.addView(yieldWarning);doseWarning=text("",11,0xff966b2b);doseWarning.setOnClickListener(v->checkDoseResult());recipeCard.addView(doseWarning);recipeControlWarning=text("",11,0xff966b2b);recipeControlWarning.setOnClickListener(v->checkRecipeResult());recipeCard.addView(recipeControlWarning);preInfusionLabel=new TextView(this);homeAppearanceNote=new TextView(this);detail=new TextView(this);updateTemperatureDisplay();updateYieldDisplay();updateDoseDisplay();updateRecipeControlDisplay();
        waterWarning=text("",12,GOLD);
        recipeCard.addView(waterWarning);
        lastResult=workflowStatus;
        if(!new SecureLinkCredentials(this).configured()&&getPreferences(0).getString("host","").isEmpty()){Button pair=button("Scan pairing code",()->qrPairing().scan());pair.setBackgroundColor(Color.TRANSPARENT);recipeCard.addView(pair);}
        renderWater();
    }
    private View recordThumbnail(JSONObject recipe){ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);try{if(RecipeBackground.mode(recipe).equals("photo")){byte[] b=new RecipeMediaStore(getFilesDir()).read(recipe.optString("record_photo"));android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(b,0,b.length,o);if(o.outWidth>0&&o.outWidth<=1600&&o.outHeight>0&&o.outHeight<=1600){image.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(b,0,b.length));return image;}}}catch(Exception|OutOfMemoryError ignored){}image.setImageResource(R.drawable.nav_cup);image.setImageTintList(android.content.res.ColorStateList.valueOf(GOLD));image.setPadding(dp(8),dp(8),dp(8),dp(8));GradientDrawable color=new GradientDrawable();color.setColor(RecipeBackground.homeColor(recipe));color.setCornerRadius(dp(8));image.setBackground(color);return image;}
    private String recordBagAge(){try{if(selectedRecipe==null)return "";JSONObject bag=new BagStore(getFilesDir()).find(selectedRecipe.optString("bag_id"));if(bag==null)return "";String label=BagTracking.current(bag);return bag.optString("name").equalsIgnoreCase(selectedRecipe.optString("name"))?label.substring(label.indexOf(" · ")+3):label;}catch(Exception e){return "Bag age unavailable";}}
    private void refreshCompact(){if(currentPage!=0||connect==null||graphArea==null)return;boolean fresh=recordFresh(),active=busy.get()||retryPending,locked=RecordPresentation.locked(recordSample,recordState),adjust=RecordPresentation.canAdjust(fresh,recordSample,recordState);connect.setVisibility(active?View.GONE:View.VISIBLE);stop.setVisibility(active?View.VISIBLE:View.GONE);connect.setEnabled(!active&&!temperatureBusy.get()&&!recordAction.active());stop.setEnabled(active);stop.setText(retryPending?"Cancel":"Disconnect");if(recordAction.waiting())status.setText("Pausing recording…");else if(retryPending||(running.get()&&recordSample==null&&recovery.attempts()>0))status.setText(WAKING_MACHINE);else if(running.get()&&!fresh)status.setText(recordSample==null?"Connecting · waiting for data":"Connected · delayed data");else if(fresh)status.setText("Connected · "+(GrindWorkflow.grinding(recordSample)?"Grinding":recordState==Recorder.State.RECORDING?"Recording":recordState==Recorder.State.TARING?"Taring":recordState==Recorder.State.SETTLING?"Final drips":recordState==Recorder.State.READY?"Ready":"Waiting"));else status.setText("Machine offline");status.setTextColor(fresh?SAGE:active?0xff966b2b:0xffb6524b);
        weight.setText(fresh&&recordDisplayWeight!=null?String.format(Locale.US,"%.1f g",recordDisplayWeight):"— g");scaleLabel.setText(fresh?recordDisplayLabel:"Brew scale");
        boolean grinder=fresh&&recordDisplayLabel.toLowerCase(Locale.ROOT).contains("grind");
        double elapsed=Double.NaN;
        if(grinder)elapsed=recordGrindElapsed;
        else if(fresh&&recordState==Recorder.State.READY)elapsed=0;
        else if(fresh&&Double.isFinite(recordStart)&&recordSample!=null)elapsed=Math.max(0,recordSample.uptime-recordStart);
        shotTimer.setText(Double.isFinite(elapsed)?String.format(Locale.US,"%.1f s",elapsed):"— s");
        double target=fresh&&recordSample!=null?(grinder?recordSample.registers[4]/10.0:recordSample.registers[23]/10.0):selectedRecipe==null?Double.NaN:selectedRecipe.optDouble("yield_g");recordTarget.setText(Double.isFinite(target)?String.format(Locale.US,(fresh?"Machine ":"Recipe ")+(grinder?"dose":"yield")+" target %.1f g",target):"Choose a recipe target");recordProgress.setProgress(fresh&&recordDisplayWeight!=null&&target>0&&(grinder||recordState==Recorder.State.RECORDING||recordState==Recorder.State.SETTLING)?(int)Math.max(0,Math.min(1000,recordDisplayWeight/target*1000)):0);
        String message=recordAction.waiting()?"Recording is pausing for your settings change":fresh?recordDisplayMessage:running.get()?"Waiting for fresh samples · readouts are held":"Connect before grinding or brewing";if(!fresh&&!recordConnectionMessage.isEmpty()&&!recordAction.waiting())message=recordConnectionMessage;if(fresh && (GrindWorkflow.grinding(recordSample)||recordSample.active))savedRecordMessage="";
        workflowStatus.setVisibility(View.VISIBLE);workflowStatus.setText(fresh&&!locked&&!recordAction.waiting()&&!savedRecordMessage.isEmpty()?savedRecordMessage:message);double flow=Double.NaN;if(fresh&&recordState==Recorder.State.RECORDING&&live.length()>0){double[] rates=CupFlow.rates(live,.75);flow=rates[rates.length-1];}recordFlow.setText(Double.isFinite(flow)?String.format(Locale.US,"Cup flow %.2f g/s",flow):"Cup flow — g/s");
        if(chart instanceof RecordChart){RecordChart liveChart=(RecordChart)chart;liveChart.visibleLive(fresh);String key=(selectedRecipe==null?"":selectedRecipe.optString("id"))+"/"+(fresh&&recordSample!=null?RecordPresentation.observed(recordSample)+"/"+recordSample.registers[37]+"/"+Sample.u32(recordSample.preferences,1)+"/"+Sample.u32(recordSample.preferences,5):"offline");if(!key.equals(recordReferenceKey)){recordReferenceKey=key;liveChart.context(selectedRecipe,RecordPresentation.reference(selectedRecipe,fresh?recordSample:null,shots));}}
        renderQuick();dashboardRefresh();boolean pending=pendingRecipe()||pendingTemperature()||pendingYield()||pendingDose()||getPreferences(0).contains("pi_request_id");boolean match=fresh&&RecordPresentation.matches(selectedRecipe,recordSample);recordMatch.setVisibility(fresh&&selectedRecipe!=null&&!match?View.VISIBLE:View.GONE);recordMatch.setText(!fresh?"":locked?"Recipe locked · pre-infusion "+(recordSample.preferences[0]==1?"on":"off"):selectedRecipe==null?"No recipe selected":(match?"Observed targets match recipe":"Machine targets differ")+" · pre-infusion "+(recordSample.preferences[0]==1?"on":"off"));if(quickBase!=null && !locked)recordMatch.setVisibility(View.GONE);recordMatch.setTextColor(fresh&&!locked&&match?SAGE:MUTED);recordMini.setAlpha(locked?.6f:1);recordChange.setEnabled(quickBase==null&&!temperatureBusy.get()&&!recordAction.active()&&(!active||adjust));recipeApplyButton.setVisibility(quickBase==null&&selectedRecipe!=null&&adjust&&!match&&!pending?View.VISIBLE:View.GONE);recipeApplyButton.setEnabled(adjust&&!temperatureBusy.get()&&!recordAction.active());temperatureWarning.setVisibility(pendingTemperature()?View.VISIBLE:View.GONE);yieldWarning.setVisibility(pendingYield()?View.VISIBLE:View.GONE);doseWarning.setVisibility(pendingDose()?View.VISIBLE:View.GONE);recipeControlWarning.setVisibility(pendingRecipe()?View.VISIBLE:View.GONE);
    }
    private void recordPauseFor(Runnable action,boolean resume){if(recordAction.active()||temperatureBusy.get()){toast("Finish the current settings operation first");return;}if(!busy.get()&&!running.get()&&!retryPending){if(resume){toast("Connect to check the machine first");return;}action.run();return;}if(!RecordPresentation.canAdjust(recordFresh(),recordSample,recordState)){toast("Wait until the machine is idle with fresh data");return;}LightDialogs.builder(this).setTitle(resume?"Apply recipe?":"Pause recording?").setMessage(resume?"Recording pauses while the recipe is applied, then reconnects after verification. No coffee starts from Companion.":"Recording pauses for this change. Machine-only adjustments do not edit your saved recipe; reconnect afterward.").setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{if(!RecordPresentation.canAdjust(recordFresh(),recordSample,recordState)){toast("Machine is no longer ready; no change sent");return;}disconnect();recordAction.begin(true,SystemClock.elapsedRealtime(),resume);recordPausePoll(action,resume);}).show();}
    private void recordPausePoll(Runnable action,boolean resume){RecordActionGate.Next next=recordAction.poll(SystemClock.elapsedRealtime(),busy.get(),foreground);if(next==RecordActionGate.Next.WAIT){recoveryHandler.postDelayed(()->recordPausePoll(action,resume),100);return;}if(next==RecordActionGate.Next.CANCEL){toast("Recording pause was cancelled; no settings sent");return;}action.run();if(!resume||!recipeOperation.active())recordAction.complete(false,foreground);refreshCompact();}
    private void quickStart(){LightDialogs.builder(this).setTitle("Getting started").setMessage("1. Setup: use the settings gear > Machine connection > Set up your Meraki. The phone saves a private backup, installs and pairs automatically. Keep both devices on your home Wi-Fi.\n\n2. Record: tap Connect before grinding. Wait for READY, then make coffee using the machine. Keep Companion visible through the final drips. Your shot saves automatically.\n\n3. Recipes: disconnect recording, then choose a recipe to apply its temperature, yield, grind dose and Home appearance. This uses a separate settings connection; it does not start grinding or brewing. Grind size stays manual. Recipes can leave pre-infusion unchanged or switch it On/Off; pressure and duration stay as set on the machine.\n\n4. If an update stops: check the machine settings, then tap the result message. Checking a result never resends a command.\n\nShots and recipes stay on this phone. Back them up in Settings; forum sync is optional.").setNegativeButton("Close",null).setPositiveButton("Machine connection",(d,w)->machineConnectionSettings()).show();}
    private void recordHelp(){LightDialogs.builder(this).setTitle("Recording & controls").setItems(new String[]{"Getting started","Recording details","Check temperature result","Check yield result","Check dose result","Check recipe result","App tools"},(d,w)->{if(w==0)quickStart();else if(w==2)checkTemperatureResult();else if(w==3)checkYieldResult();else if(w==4)checkDoseResult();else if(w==5)checkRecipeResult();else if(w==6)toolsMenu();else LightDialogs.builder(this).setTitle("Recording details").setMessage("Connect before grinding. Keep Companion visible while recording.\n\n"+(detail==null?"":detail.getText())+"\n\n"+getPreferences(0).getString("temperature_note","No temperature update recorded")+"\n\n"+getPreferences(0).getString("yield_note","No yield update recorded")+"\n\n"+appVersion()).setPositiveButton("Close",null).show();}).show();}
    private void updateYieldDisplay(){if(yieldLabel==null||yieldWarning==null)return;String note=getPreferences(0).getString("yield_note","");int verified=getPreferences(0).getInt("yield_last_verified",-1);yieldLabel.setText(verified>=10&&verified<=99?verified+" g":"— g");yieldLabel.setContentDescription(note.isEmpty()?"No yield update recorded":note);boolean warn=pendingYield()||(!note.isEmpty()&&!note.startsWith("Last yield update:"));yieldWarning.setVisibility(warn?View.VISIBLE:View.GONE);yieldWarning.setText(warn?note+" · Tap to check yield result":"");}
    private void updateTemperatureDisplay(){if(temperatureLabel==null||temperatureWarning==null)return;String note=getPreferences(0).getString("temperature_note","");java.util.regex.Matcher match=java.util.regex.Pattern.compile("Last temperature update: (\\d+)°C").matcher(note);int verified=getPreferences(0).getInt("temperature_last_verified",-1);if(match.find())verified=Integer.parseInt(match.group(1));temperatureLabel.setText(verified>=85&&verified<=96?verified+"°C":"— °C");temperatureLabel.setContentDescription(note.isEmpty()?"No temperature update recorded":note);boolean warning=pendingTemperature()||(!note.isEmpty()&&!note.startsWith("Last temperature update:"));temperatureWarning.setVisibility(warning?View.VISIBLE:View.GONE);temperatureWarning.setText(warning?note+" · Tap to check":"");}
    private LinearLayout insightCard(LinearLayout parent){LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(14),dp(10),dp(14),dp(12));GradientDrawable bg=new GradientDrawable();bg.setColor(CompanionPalette.CARD);bg.setCornerRadius(dp(22));bg.setStroke(Math.max(1,Math.round(getResources().getDisplayMetrics().density*1.5f)),CompanionPalette.CARD_BORDER);card.setBackground(bg);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);parent.addView(card,lp);return card;}
    private void metricRow(LinearLayout parent,String first,String second){LinearLayout row=new LinearLayout(this);for(String value:new String[]{first,second}){TextView cell=text(value,18,FG);cell.setGravity(Gravity.CENTER);row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));}parent.addView(row);}
    private void usageSummary(LinearLayout parent){
        try{UsageTotals.Summary t=usage.summary();LinearLayout card=insightCard(parent);card.addView(text(t.shotCount+" shots · "+t.grindCount+" measured grinds",14,FG));for(String period:usage.previousMachines())card.addView(text(period,11,MUTED));card.addView(text(t.groundWeight+" coffee ground · tracking details ›",11,MUTED));
            card.setOnClickListener(v->showUsageTotals(t));
        }catch(Exception e){parent.addView(text("Totals unavailable",12,MUTED));}
    }
    private void showUsageTotals(UsageTotals.Summary totals){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(8),dp(18),dp(12));
        panel.addView(text("Shots recorded",12,MUTED));panel.addView(text(totals.shotCount,24,FG));
        panel.addView(text(totals.shotsSinceUTC.isEmpty()?"No shots recorded yet":"Since "+JournalBrowse.localTime(totals.shotsSinceUTC).replace(" AM","\u00a0AM").replace(" PM","\u00a0PM"),12,MUTED));
        TextView grindTitle=text("Measured grinds",12,MUTED);grindTitle.setPadding(0,dp(20),0,dp(4));panel.addView(grindTitle);panel.addView(text(totals.grindCount,24,FG));
        panel.addView(text(totals.groundWeight.replace(" g","\u00a0g")+" coffee ground",16,FG));
        panel.addView(text(totals.grindsSinceUTC.isEmpty()?"No measured grinds recorded yet":"Since "+JournalBrowse.localTime(totals.grindsSinceUTC).replace(" AM","\u00a0AM").replace(" PM","\u00a0PM"),12,MUTED));
        Button monthly=button("Monthly totals…",()->showMonthlyTotals(YearMonth.now()));
        panel.addView(monthly);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);LightDialogs.builder(this).setTitle("Recorded totals").setView(scroll).setPositiveButton("Close",null).show();
    }
    private BrandAssignmentController brandAssignments(){return new BrandAssignmentController(this,usage,()->shots,()->!pairingAllowed(),worker);}
    private void showMonthlyTotals(YearMonth month){
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18),dp(8),dp(18),dp(12));
        try{
            UsageTotals.Monthly totals=usage.monthly(month,ZoneId.systemDefault());
            panel.addView(text(totals.totals.label(),20,FG));
            for(Map.Entry<String,UsageTotals.Counts> entry:totals.brands.entrySet()){
                String brand=entry.getKey().isEmpty()?"Unknown brand":entry.getKey();
                panel.addView(text(brand+" · "+entry.getValue().label(),14,FG));
            }
        }catch(Exception e){panel.addView(text("Monthly totals unavailable",14,FG));}
        Button assign=button("Assign brand…",()->{});panel.addView(assign);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(panel);
        AlertDialog monthlyDialog=LightDialogs.builder(this).setTitle(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")))
            .setView(scroll)
            .setNeutralButton("Previous",(dialog,which)->showMonthlyTotals(month.minusMonths(1)))
            .setNegativeButton("Next",(dialog,which)->showMonthlyTotals(month.plusMonths(1)))
            .setPositiveButton("Close",null).create();
        assign.setOnClickListener(v->{monthlyDialog.dismiss();brandAssignments().month(month,()->showMonthlyTotals(month));});
        monthlyDialog.show();
    }
    private void usageMetric(LinearLayout card,String label,String value){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setBaselineAligned(false);row.setPadding(0,dp(8),0,dp(8));
        TextView name=text(label,14,MUTED);name.setPadding(0,0,dp(12),0);name.setGravity(Gravity.CENTER_VERTICAL);row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView number=text(value,20,FG);number.setPadding(0,0,0,0);number.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);number.setSingleLine();number.setMaxWidth(dp(160));number.setAutoSizeTextTypeUniformWithConfiguration(14,20,1,android.util.TypedValue.COMPLEX_UNIT_SP);row.addView(number,new LinearLayout.LayoutParams(dp(140),-2));
        card.addView(row);
    }
    private TextView settingValue(LinearLayout row,String heading){LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);cell.setPadding(dp(4),0,dp(4),0);TextView title=text(heading,12,MUTED);title.setSingleLine();cell.addView(title,new LinearLayout.LayoutParams(-1,dp(Math.round(36*Math.max(1f,getResources().getConfiguration().fontScale)))));TextView value=text("",18,MUTED);value.setTypeface(Typeface.MONOSPACE);value.setSingleLine();value.setAutoSizeTextTypeUniformWithConfiguration(13,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);cell.addView(value,new LinearLayout.LayoutParams(-1,dp(Math.round(48*Math.max(1f,getResources().getConfiguration().fontScale)))));row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));return value;}
    private void updateDoseDisplay(){if(doseLabel==null||doseWarning==null)return;int raw=getPreferences(0).getInt("dose_last_verified",-1);doseLabel.setText(raw>=10&&raw<=309?String.format(Locale.US,"%.1f g",raw/10.0):"— g");String note=getPreferences(0).getString("dose_note","");doseLabel.setContentDescription(note.isEmpty()?"No dose update recorded":note);boolean warn=pendingDose()||(!note.isEmpty()&&!note.startsWith("Last dose update:"));doseWarning.setVisibility(warn?View.VISIBLE:View.GONE);doseWarning.setText(warn?note+" · Tap to check dose result":"");}

    private String fontAsset(String name)throws IOException{try(InputStream in=getAssets().open(name)){return java.util.Base64.getEncoder().encodeToString(readBounded(in,1024*1024));}}
    private void redButton(Button b){GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xfffaecea,0xfff3dfdc});shape.setCornerRadius(dp(9));shape.setStroke(dp(1),0xffb6524b);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22b6524b),shape,null));b.setTextColor(0xffb6524b);}
    private void greenButton(Button b){GradientDrawable shape=new GradientDrawable();shape.setColor(CompanionPalette.DARK_GREEN);shape.setCornerRadius(dp(24));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33a9cdb3),shape,null));b.setTextColor(0xffffffff);}
    private android.webkit.WebView detailWeb;
    private void closeDetailPage(){if(detailWeb!=null){detailWeb.removeJavascriptInterface("Companion");detailWeb.stopLoading();detailWeb.destroy();detailWeb=null;}}
    private JSONObject attributedShot(JSONObject shot){try{return usage.annotated(shot);}catch(Exception e){toast("Brand attribution unavailable; original shot retained");return shot;}}
    private JSONObject currentShot(String id,JSONObject fallback){for(int i=0;i<shots.length();i++){JSONObject s=shots.optJSONObject(i);if(s!=null&&id.equals(s.optString("start_utc")))return attributedShot(s);}return attributedShot(fallback);}
    private void showShotDetails(JSONObject original){
        try{
            final JSONObject s=attributedShot(original);
            closeDetailPage();currentPage=3;String id=s.getString("start_utc");String template;byte[] font;
            try(InputStream in=getAssets().open("shot-detail.html")){template=new String(readBounded(in,1024*1024),StandardCharsets.UTF_8);}try(InputStream in=getAssets().open("detail-sans.ttf")){font=readBounded(in,1024*1024);}
            String encodedFont=java.util.Base64.getEncoder().encodeToString(font);String html=ShotDetailPage.render(template,encodedFont,encodedFont,encodedFont,ShotDetailPage.data(s,shots));
            android.webkit.WebView web=new android.webkit.WebView(this);detailWeb=web;web.setBackgroundColor(CompanionPalette.BACKGROUND);
            android.webkit.WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setBlockNetworkLoads(true);settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSupportMultipleWindows(false);settings.setTextZoom(Math.round(getResources().getConfiguration().fontScale*100));
            web.setWebViewClient(new android.webkit.WebViewClient(){@Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v,android.webkit.WebResourceRequest request){return true;}@Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v,String url){return true;}});
            web.addJavascriptInterface(new Object(){
                @android.webkit.JavascriptInterface public void height(int height){runOnUiThread(()->{
                    if(detailWeb==web&&height>0&&height<30000){ViewGroup.LayoutParams lp=web.getLayoutParams();if(lp!=null&&lp.height!=dp(height)){lp.height=dp(height);web.setLayoutParams(lp);}}
                });}
                @android.webkit.JavascriptInterface public void action(String action){runOnUiThread(()->{if(detailWeb!=web||isFinishing())return;JSONObject shot=currentShot(id,s);switch(action){case "record":show(false);break;case "shots":case "back":show(true);break;case "recipes":showRecipes();break;case "tools":toolsMenu();break;case "replay":openReplay(shot);break;case "compare":chooseComparison(shot);break;case "favourite":annotations.execute(()->{try{saveFavourite(id);boolean value=currentShot(id,s).optBoolean("favourite");runOnUiThread(()->{if(detailWeb==web)web.evaluateJavascript("window.favoriteSaved("+value+")",null);});}catch(Exception e){toast("Favourite could not be saved");}});break;case "share":visualizer().share(shot);break;case "beanconqueror":sendBeanconqueror(shot);break;case "more":LightDialogs.builder(MainActivity.this).setTitle("Shot options").setItems(new String[]{"Save settings as recipe","Diagnostic graph","Delete this shot","Visualizer","Compare recent shots for this recipe","Beanconqueror","Assign brand…","Export this shot"},(d,w)->{if(w==0)recipeFromShot(shot);else if(w==1)showDiagnostic(shot);else if(w==2)confirmDelete(id);else if(w==3)visualizer().share(shot);else if(w==4)compareRecentShots(shot.optJSONObject("recipe"));else if(w==5)sendBeanconqueror(shot);else if(w==6)brandAssignments().shot(shot,()->showShotDetails(shot));else if(w==7)requestShotExport(new ArrayList<>(Collections.singletonList(id)),"meraki-shot.json");}).show();break;default:break;}});}
                @android.webkit.JavascriptInterface public void taste(String taste){runOnUiThread(()->{
                    if(detailWeb!=web||isFinishing())return;
                    if(!java.util.Arrays.asList("Sour","Balanced","Bitter","Liked","Sharp","Harsh/dry").contains(taste)){web.evaluateJavascript("window.tasteSaveFailed()",null);toast("Invalid taste");return;}
                    annotations.execute(()->{try{String chosen=currentShot(id,s).optString("taste");saveTasteOnly(id,chosen.equals(taste)?"":taste);runOnUiThread(()->{if(detailWeb==web)web.evaluateJavascript("window.tasteSaved("+JSONObject.quote(chosen.equals(taste)?"":taste)+")",null);});}catch(Exception e){runOnUiThread(()->{if(detailWeb==web)web.evaluateJavascript("window.tasteSaveFailed()",null);});toast("Taste could not be saved");}});
                });}
                @android.webkit.JavascriptInterface public void save(String taste,String note){runOnUiThread(()->{if(detailWeb!=web||isFinishing())return;if(note==null||note.length()>8000||taste==null||taste.length()>256){toast("Invalid tasting note");return;}annotations.execute(()->{try{saveTaste(id,note,taste);runOnUiThread(()->{if(detailWeb==web)web.evaluateJavascript("window.noteSaved('Tasting note saved')",null);});}catch(Exception e){toast("Could not save tasting note");}});});}
            },"Companion");
            LinearLayout host=new LinearLayout(this);
            host.setOrientation(LinearLayout.VERTICAL);
            host.setBackgroundColor(BG);
            host.setOnApplyWindowInsetsListener((v,insets)->{host.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());return insets;});
            String title=JournalBrowse.name(s);
            ScrollView scroller=new ScrollView(this);scroller.setVerticalScrollBarEnabled(false);LinearLayout content=new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);scroller.addView(content);
            host.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
            JSONObject ref=previewMode&&shots.length()>0?shots.optJSONObject(0):RecordPresentation.reference(s.optJSONObject("recipe"),null,shots);
            content.addView(approvedPages().details(s,ref),-1,dp(760));
            html=html.replace("</head>","<style>body > :not(#tasteCard):not(script){display:none!important} #tasteCard h3{display:none!important} #tasteCard{margin:0 14px 14px!important}</style></head>");
            web.setVerticalScrollBarEnabled(false);web.setOverScrollMode(View.OVER_SCROLL_NEVER);
            content.addView(web,new LinearLayout.LayoutParams(-1,dp(160)));
            addTabBar(host,1);
            setContentView(host);
            web.loadDataWithBaseURL("https://companion.invalid/",html,"text/html","UTF-8",null);
        }catch(Exception e){toast("Shot details could not open: "+e.getMessage());show(true);}
    }
    private synchronized void saveTasteOnly(String id,String taste)throws Exception{saveTaste(id,currentShot(id,new JSONObject()).optString("notes"),taste);}
    private synchronized void saveTaste(String id,String note,String taste)throws Exception{JSONArray next=new JSONArray(shots.toString());for(int i=0;i<next.length();i++){JSONObject s=next.getJSONObject(i);if(id.equals(s.optString("start_utc"))){s.put("notes",note);s.put("taste",taste);}}store.save(next);shots=next;}

    private boolean journalSearchOpen;
    private void journal(){
        RedesignUi ui=new RedesignUi(this);
        boolean stacked=ui.narrow();LinearLayout controls=ui.row();android.widget.HorizontalScrollView filterScroll=new android.widget.HorizontalScrollView(this);filterScroll.setHorizontalScrollBarEnabled(false);filterScroll.addView(controls);body.addView(filterScroll);
        for(int i=0;i<3;i++){final int f=i;Button chip=ui.outlined(JournalBrowse.FILTERS[i],journalFilter==i,()->{journalFilter=f;journalLimit=30;journalScrollY=0;show(true);});LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.leftMargin=dp(i==0?0:5);controls.addView(chip,cp);}
        Button find=ui.button("⌕",false,()->{journalSearchOpen=!journalSearchOpen;show(true);});find.setContentDescription("Search and more filters");
        find.setText("");find.setCompoundDrawablesWithIntrinsicBounds(R.drawable.search_icon,0,0,0);LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(dp(48),dp(48));fp.leftMargin=dp(5);controls.addView(find,fp);
        if(journalSearchOpen||!journalQuery.isEmpty()||journalFilter>2){
            EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(FG);search.setHintTextColor(MUTED);search.setHint("Search coffee, notes or date");search.setText(journalQuery);body.addView(search);
            LinearLayout more=ui.row();android.widget.HorizontalScrollView moreScroll=new android.widget.HorizontalScrollView(this);moreScroll.setHorizontalScrollBarEnabled(false);moreScroll.addView(more);body.addView(moreScroll);
            Button filters=ui.outlined("More filters",false,this::journalFilters),sort=ui.button(journalOldest?"Oldest ↑":"Newest ↓",false,()->{journalOldest=!journalOldest;show(true);});
            more.addView(filters);more.addView(sort);
            LinearLayout sharing=ui.row();android.widget.HorizontalScrollView shareScroll=new android.widget.HorizontalScrollView(this);shareScroll.setHorizontalScrollBarEnabled(false);shareScroll.addView(sharing);body.addView(shareScroll);Button share=ui.button("Share shots",false,this::shareShots),forum=ui.button("Forum sync",false,this::showForumPanel);
            sharing.addView(share);sharing.addView(forum);
            LinearLayout results=ui.column();body.addView(results);renderJournal(results);
            watchSearch(search,()->{journalQuery=search.getText().toString().trim();journalLimit=30;renderJournal(results);});return;
        }
        LinearLayout results=ui.column();body.addView(results);renderJournal(results);
    }
    private void watchSearch(EditText field,Runnable changed){field.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int n){}public void onTextChanged(CharSequence s,int a,int b,int c){changed.run();}public void afterTextChanged(android.text.Editable e){}});}
    private String journalDay(String stamp){
        try{java.time.LocalDate d=java.time.Instant.parse(stamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate(),now=java.time.LocalDate.now();
            return d.equals(now)?"Today":d.equals(now.minusDays(1))?"Yesterday":d.format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.getDefault()));
        }catch(Exception e){return "Date unavailable";}
    }
    private void renderJournal(LinearLayout results){
        results.removeAllViews();RedesignUi ui=new RedesignUi(this);
        List<JSONObject> dial=ShotDial.dialingIn(selectedRecipe,shots);
        if(dial.size()>=3){
            LinearLayout box=ui.card(results);LinearLayout dialHeader=ui.row();box.addView(dialHeader);ui.weight(dialHeader,ui.label("Dialing in",16,FG,true),0);dialHeader.addView(ui.label(selectedRecipe.optString("name"),13,MUTED,false));
            box.addView(new DialingInView(this,selectedRecipe,shots),-1,dp(130));
            box.addView(ui.label("Green band: your recipe time window",13,SAGE,false));
        }
        JSONArray visible=JournalBrowse.select(shots,journalQuery,journalFilter,journalOldest);
        if(visible.length()==0)results.addView(ui.label(shots.length()==0?"Your saved shots will appear here after recording.":"No matching shots. Try another search or clear the filter.",15,MUTED,false));
        String day="";
        for(int i=0;i<Math.min(visible.length(),journalLimit);i++){
            JSONObject shot=visible.optJSONObject(i);String next=journalDay(shot.optString("start_utc"));
            if(!next.equals(day)){day=next;TextView heading=ui.label(day,17,FG,true);ui.add(results,heading,12);}
            LinearLayout card=ui.card(results),row=ui.row();card.addView(row);
            if(!ui.narrow())row.addView(new ShotSparkline(this,shot),dp(74),dp(48));
            LinearLayout words=ui.column();ui.weight(row,words,10);
            words.addView(ui.label(JournalBrowse.name(shot)+(shot.optBoolean("favourite")?"  ★":""),16,FG,true));
            String stamp=JournalBrowse.localTime(shot.optString("start_utc"));if(next.equals("Today")||next.equals("Yesterday"))stamp=stamp.substring(stamp.lastIndexOf(" · ")+3);words.addView(ui.label(stamp,13,MUTED,false));
            ShotDial.Verdict v=ShotDial.assess(shot,RecordPresentation.reference(shot.optJSONObject("recipe"),null,shots));
            if(v.positive||!v.title.equals("Shot saved"))words.addView(ui.label(v.positive?"On target":v.title,13,v.positive?CompanionPalette.ACCENT:CompanionPalette.WARNING,true));
            String quality=JournalBrowse.quality(shot);if(!quality.equals("Complete"))words.addView(ui.label(quality+" · "+MachineError.history(shot),12,CompanionPalette.WARNING,false));
            LinearLayout values=ui.column();row.addView(values);double y=shot.optDouble("settled_yield_g",Double.NaN),t=shot.optDouble("duration_estimate_s",Double.NaN);
            values.addView(ui.label(Double.isFinite(y)?String.format(Locale.US,"%.1f g",y):"—",19,FG,true));
            values.addView(ui.label(Double.isFinite(t)?String.format(Locale.US,"%.1f s",t):"—",14,MUTED,false));
            card.setOnClickListener(vv->showShotDetails(shot));card.setContentDescription("Open shot: "+JournalBrowse.name(shot));
        }
        if(visible.length()>journalLimit)results.addView(ui.button("Show 30 more",false,()->{journalLimit+=30;renderJournal(results);}));
    }
    private void showForumPanel(){LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);LinearLayout prior=body;body=panel;forumControls();body=prior;ScrollView scroll=new ScrollView(this);scroll.addView(panel);LightDialogs.builder(this).setTitle("Private forum sync").setView(scroll).setPositiveButton("Close",null).show();}
    private void journalFilters(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(16),dp(12),dp(16),dp(12));panel.setBackgroundColor(BG);
        panel.addView(text("Needs review includes incomplete recordings and data gaps. Short events under 15 seconds are kept separately.",12,MUTED));
        AlertDialog dialog=LightDialogs.builder(this).setTitle("Show shots").setView(panel).create();
        for(int i=0;i<JournalBrowse.FILTERS.length;i++){final int chosen=i;panel.addView(button((i==journalFilter?"✓ ":"")+JournalBrowse.FILTERS[i],()->{journalFilter=chosen;journalLimit=30;journalScrollY=0;dialog.dismiss();show(true);}));}
        panel.addView(button("Cancel",dialog::dismiss));dialog.show();
    }
    private void toggleFavourite(String id){
        if(busy.get()){toast("Disconnect before changing favourites");return;}
        worker.execute(()->{try{saveFavourite(id);runOnUiThread(()->show(true));}catch(Exception e){toast("Favourite could not be saved");}});
    }
    private synchronized void saveFavourite(String id)throws Exception{
        JSONArray next=new JSONArray(shots.toString());for(int i=0;i<next.length();i++){JSONObject s=next.getJSONObject(i);if(id.equals(s.optString("start_utc")))s.put("favourite",!s.optBoolean("favourite"));}store.save(next);shots=next;
    }
    private void compareRecentShots(JSONObject recipe) {
        String id = recipe == null ? "" : recipe.optString("id");
        if (id.isEmpty()) {
            toast("This shot has no saved recipe");
            return;
        }
        JSONArray ordered = JournalBrowse.select(shots, "", 0, false);
        JSONArray recent = new JSONArray();
        for (int index = 0; index < ordered.length() && recent.length() < 10; index++) {
            JSONObject shot = ordered.optJSONObject(index);
            JSONObject savedRecipe = shot.optJSONObject("recipe");
            if (!shot.optBoolean("demo") && savedRecipe != null && id.equals(savedRecipe.optString("id"))) {
                recent.put(shot);
            }
        }
        if (recent.length() == 0) {
            toast("No saved shots for this recipe");
            return;
        }

        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(4), dp(16), dp(12));
        scroll.addView(panel);
        RecentShotChart overlay = new RecentShotChart(this, recent);
        panel.addView(overlay, new LinearLayout.LayoutParams(-1, dp(218)));
        panel.addView(text("Newest first · Tap a shot to isolate its curve", 12, 0xff5b6860));
        for (int index = 0; index < recent.length(); index++) {
            JSONObject shot = recent.optJSONObject(index);
            JSONObject grind = shot.optJSONObject("grind_workflow");
            double weight = grind == null ? Double.NaN : grind.optDouble("settled_dose_g");
            if (grind != null && grind.optBoolean("cup_movement_detected")) weight = Double.NaN;
            double duration = shot.optDouble("duration_estimate_s");
            String brewTime = Double.isFinite(duration)
                ? String.format(Locale.US, "%.1f s", duration) : "Brew time unavailable";
            String dose = Double.isFinite(weight) && weight > 0
                ? String.format(Locale.US, "%.2f g measured grind", weight) : "Grind weight unavailable";
            String quality = JournalBrowse.review(shot) ? " · " + JournalBrowse.quality(shot) : "";
            String missing = overlay.hasCurve(index) ? "" : " · Curve unavailable";
            TextView row = text((index + 1) + "   " + brewTime + "  ·  " + dose + "\n"
                + JournalBrowse.localTime(shot.optString("start_utc")) + quality + missing,
                13, 0xff16201b);
            android.graphics.drawable.GradientDrawable swatch = new android.graphics.drawable.GradientDrawable();
            swatch.setColor(RecentShotChart.color(index));
            swatch.setCornerRadius(dp(2));
            swatch.setBounds(0, 0, dp(10), dp(10));
            row.setCompoundDrawablesRelative(swatch, null, null, null);
            row.setCompoundDrawablePadding(dp(8));
            row.setMinHeight(dp(48));
            final int traceIndex = index;
            if (overlay.hasCurve(index)) row.setOnClickListener(view -> overlay.toggleTrace(traceIndex));
            panel.addView(row);
        }
        LightDialogs.builder(this).setTitle("Recent shots · " + recipe.optString("name"))
            .setView(scroll).setPositiveButton("Done", null).show();
    }

    private void chooseComparison(JSONObject shot){
        try{new ReplayTimeline(shot);}catch(Exception e){toast(e.getMessage());return;}
        JSONArray choices=ShotAssessment.candidates(JournalBrowse.select(shots,"",0,true),shot);if(choices.length()==0){toast("Record another shot to compare");return;}
        String[] labels=new String[choices.length()];for(int i=0;i<labels.length;i++){
            JSONObject s=choices.optJSONObject(i);JSONObject r=s.optJSONObject("recipe");
            labels[i]=(s.optBoolean("favourite")?"★ ":"")+(r==null?"Shot":r.optString("name"))+" · "+s.optString("start_utc")+"\n"+ShotAssessment.result(s);
        }
        LightDialogs.builder(this).setTitle("Compare with · favourites first").setItems(labels,(d,n)->{try{if(replay!=null)replay.dismiss();replay=new ShotReplay(this,shot,choices.optJSONObject(n));replay.show();}catch(Exception e){toast(e.getMessage());}}).setNegativeButton("Cancel",null).show();
    }
    private void openReplay(JSONObject s){try{if(replay!=null)replay.dismiss();replay=new ShotReplay(this,s);replay.show();}catch(Exception e){toast(e.getMessage());}}
    private void showRecipes(){
        if(quickBase!=null){toast("Reset next-shot changes before changing recipes");return;}
        if(blockDuringRecipe())return;
        if(busy.get()){toast("Disconnect before managing recipes");return;}showPage(2);
    }
    private void recipeSearch(){
        EditText input=new EditText(this);input.setSingleLine();input.setHint("Search recipes");input.setText(recipeQuery);
        LightDialogs.builder(this).setTitle("Search recipes").setView(input).setNegativeButton("Cancel",null).setNeutralButton("Clear",(d,w)->{recipeQuery="";showRecipes();}).setPositiveButton("Search",(d,w)->{recipeQuery=input.getText().toString().trim();showRecipes();}).show();
    }
    private void applyRecipe(JSONObject r){selectedRecipe=r;getPreferences(0).edit().putString("selected_recipe",r.optString("id")).apply();show(false);requestRecipeControls(r);}
    private String viewingRecipe="";
    private View recipeCover(JSONObject r){
        if(RecipeBackground.mode(r).equals("photo")){
            ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            try{byte[] b=new RecipeMediaStore(getFilesDir()).read(r.optString("record_photo"));android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(b,0,b.length,o);if(o.outWidth>0&&o.outWidth<=1600&&o.outHeight<=1600){image.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(b,0,b.length));return new CropBagView(this,((android.graphics.drawable.BitmapDrawable)image.getDrawable()).getBitmap());}}catch(Exception|OutOfMemoryError ignored){}
        }
        return new RecipeCoverView(this,RecipeBackground.homeColor(r));
    }
    /** A small copy of the recipe photo for list rows, or null when there is none. */
    private View recipeThumbnail(JSONObject r){
        if(!RecipeBackground.mode(r).equals("photo"))return null;
        try{
            byte[] b=new RecipeMediaStore(getFilesDir()).read(r.optString("record_photo"));
            android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(b,0,b.length,o);
            if(o.outWidth<=0||o.outHeight<=0||o.outWidth>1600||o.outHeight>1600)return null;
            int sample=1;while(Math.max(o.outWidth,o.outHeight)/(sample*2)>=dp(88))sample*=2;
            o.inJustDecodeBounds=false;o.inSampleSize=sample;
            android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeByteArray(b,0,b.length,o);
            return image==null?null:new CropBagView(this,image);
        }catch(Exception|OutOfMemoryError ignored){return null;}
    }
    private void renderRecipes(LinearLayout results){results.removeAllViews();RedesignUi ui=new RedesignUi(this);
        try{JSONArray saved=recipes.load();List<JSONObject> list=new ArrayList<>();JSONObject featured=null;
            for(int i=0;i<saved.length();i++){JSONObject r=saved.getJSONObject(i);
                if(r.optString("id").equals(viewingRecipe))featured=r;
                if((r.optString("name")+" "+r.optString("notes")).toLowerCase(Locale.ROOT).contains(recipeQuery.toLowerCase(Locale.ROOT)))list.add(r);}
            if(featured==null&&selectedRecipe!=null)featured=selectedRecipe;
            if(featured!=null&&list.contains(featured)||featured!=null&&recipeQuery.isEmpty()){
                final JSONObject r=featured;boolean selected=selectedRecipe!=null&&selectedRecipe.optString("id").equals(r.optString("id"));
                LinearLayout outer=ui.column();outer.setBackground(ui.shape(CompanionPalette.CARD,CompanionPalette.CARD_BORDER,22));outer.setClipToOutline(true);ui.add(results,outer,10);FrameLayout photo=new FrameLayout(this);outer.addView(photo,-1,dp(230));photo.addView(recipeCover(r),-1,-1);
                TextView badge=ui.label(selected?"Your next shot":"Recipe preview",13,CompanionPalette.DARK_GREEN,true);badge.setPadding(dp(10),dp(5),dp(10),dp(5));badge.setBackground(ui.shape(CompanionPalette.SURFACE,0,14));FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);bp.setMargins(dp(10),dp(10),0,0);photo.addView(badge,bp);
                LinearLayout card=ui.column();card.setPadding(dp(14),dp(12),dp(14),dp(12));outer.addView(card);
                LinearLayout nameRow=ui.row();card.addView(nameRow);ui.weight(nameRow,ui.label(r.optString("name"),23,FG,true),0);
                Button options=ui.button("⋯",false,()->recipeOptions(r));options.setContentDescription("Recipe options");nameRow.addView(options,dp(48),dp(48));String bag=recipeBagLabel(r);if(!bag.isEmpty())card.addView(ui.label(bag,14,MUTED,false));
                String[] labels={"Dose","Yield","Time","Grind","Temp","Pre-infusion"};
                String[] values=RecipeCardLabels.tiles(r);
                int cols=ui.narrow()?1:3;LinearLayout row=null;for(int i=0;i<6;i++){if(i%cols==0){row=ui.row();ui.add(card,row,5);}LinearLayout tile=ui.tile(labels[i],values[i]);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,-1,1);tp.leftMargin=dp(i%cols==0?0:5);row.addView(tile,tp);}
                LinearLayout actions=ui.narrow()?ui.column():ui.row();ui.add(card,actions,8);
                if(ui.narrow()){
                    ui.add(actions,ui.button(selected?"Apply to machine":"Use recipe",true,()->{viewingRecipe="";applyRecipe(r);}),4);
                    ui.add(actions,ui.button("Edit",false,()->editRecipe(r)),4);
                }else{
                    ui.weight(actions,ui.button(selected?"Apply to machine":"Use recipe",true,()->{viewingRecipe="";applyRecipe(r);}),0);
                    ui.weight(actions,ui.button("Edit",false,()->editRecipe(r)),6);
                }
                
            }
            int cols=ui.narrow()?1:2;LinearLayout row=null;int count=0;
            for(JSONObject r:list){if(featured!=null&&r.optString("id").equals(featured.optString("id")))continue;
                if(count%cols==0){row=ui.row();ui.add(results,row,8);}count++;
                LinearLayout card=ui.column();card.setBackground(ui.shape(CompanionPalette.CARD,CompanionPalette.CARD_BORDER,22));card.setClipToOutline(true);
                LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(0,-1,1);cardParams.leftMargin=dp(count%cols==1?0:8);row.addView(card,cardParams);card.addView(recipeCover(r),-1,dp(94));
                LinearLayout cardText=ui.column();cardText.setPadding(dp(10),dp(8),dp(10),dp(8));card.addView(cardText);
                cardText.addView(ui.label(r.optString("name"),17,FG,true));
                cardText.addView(ui.label(RecipeCardLabels.doseYield(r),15,MUTED,false));
                card.setOnClickListener(v->{viewingRecipe=r.optString("id");renderRecipes(results);});
                Button more=ui.button("Options",false,()->recipeOptions(r));cardText.addView(more);
            }
            if(list.isEmpty())results.addView(ui.label("No matching recipes. Create one or clear the search.",15,MUTED,false));
        }catch(Exception e){toast("Cannot read recipes: "+e.getMessage());}
    }
    private void saveRecordBackground(String id,String mode,String photo)throws Exception{
        JSONArray all=recipes.load(),next=new JSONArray();JSONObject updated=null;
        for(int i=0;i<all.length();i++){JSONObject r=all.getJSONObject(i);if(id.equals(r.optString("id"))){r.put("record_background",mode);if(photo!=null)r.put("record_photo",photo);r=RecipeStore.validate(r);updated=r;}next.put(r);}
        if(updated==null)throw new IOException("Recipe no longer exists");recipes.save(next);if(selectedRecipe!=null&&id.equals(selectedRecipe.optString("id")))selectedRecipe=updated;showRecipes();toast("Record background saved");
    }
    private void recordPhotoResult(int result,Intent data){
        String id=getPreferences(0).getString("pending_recipe_photo","");getPreferences(0).edit().remove("pending_recipe_photo").apply();
        if(result!=RESULT_OK||data==null||data.getData()==null||id.isEmpty())return;
        if(!pairingAllowed()){toast("Background unchanged. Disconnect recording before choosing a photo");return;}
        final android.net.Uri uri=data.getData();worker.execute(()->{try{byte[] bytes=RecordCardAppearance.photo(this,uri);String photo=new RecipeMediaStore(getFilesDir()).put(bytes);runOnUiThread(()->{try{if(!pairingAllowed())throw new IOException("Finish the current task first");saveRecordBackground(id,"photo",photo);}catch(Exception e){toast("Background unchanged: "+e.getMessage());}});}catch(Exception|OutOfMemoryError e){toast("Photo could not be used; previous background kept");}});
    }
    private void recipeOptions(JSONObject r){LightDialogs.builder(this).setTitle(r.optString("name")).setItems(new String[]{"Edit","Duplicate","Deselect","Delete…","Compare recent shots for this recipe"},(d,w)->{if(w==0)editRecipe(r);else if(w==1)duplicateRecipe(r);else if(w==4)compareRecentShots(r);else if(w==2){if(selectedRecipe!=null&&selectedRecipe.optString("id").equals(r.optString("id"))){selectedRecipe=null;getPreferences(0).edit().remove("selected_recipe").apply();showRecipes();toast("Recipe deselected; machine settings unchanged");}}else LightDialogs.builder(this).setTitle("Delete recipe?").setMessage("Saved shots keep their attached recipe. Remove this library recipe?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(x,y)->{try{JSONArray next=new JSONArray(),all=recipes.load();for(int i=0;i<all.length();i++)if(!r.optString("id").equals(all.getJSONObject(i).optString("id")))next.put(all.getJSONObject(i));recipes.save(next);if(selectedRecipe!=null&&selectedRecipe.optString("id").equals(r.optString("id"))){selectedRecipe=null;getPreferences(0).edit().remove("selected_recipe").apply();}showRecipes();}catch(Exception e){toast("Recipe could not be removed");}}).show();}).show();}
    private void duplicateRecipe(JSONObject recipe){try{JSONObject copy=new JSONObject(recipe.toString());copy.put("id",UUID.randomUUID().toString());String name=copy.optString("name");copy.put("name",name.substring(0,Math.min(name.length(),73))+" (copy)");editRecipe(copy);}catch(Exception e){toast("Could not duplicate recipe");}}
    private void recipeFile(boolean export){Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);if(export)intent.putExtra(Intent.EXTRA_TITLE,"RP-Companion-Recipes-"+java.time.LocalDate.now()+".json");startActivityForResult(intent,export?5:4);}
    private void recipeFromShot(JSONObject shot){try{editRecipe(new JSONObject().put("id",UUID.randomUUID().toString()).put("name","Recipe from shot").put("dose_g",shot.optDouble("dose_target_g",18)).put("yield_g",shot.optDouble("yield_target_g",shot.optDouble("settled_yield_g",36))).put("brew_c",shot.optDouble("brew_target_c",93)).put("grind",shot.optInt("grind_setting",13)).put("time_s",shot.has("duration_estimate_s")?shot.getDouble("duration_estimate_s"):null).put("notes",""));}catch(Exception e){toast(e.getMessage());}}
    private void editRecipe(JSONObject original){
        if(!pairingAllowed()){toast("Disconnect recording and finish the current task before editing recipes");return;}
        try{new RecipeEditor(this,original,(r,bag,photo)->{
            if(!pairingAllowed())throw new IOException("Finish the current task before saving");
            if(bag!=null)new BagStore(getFilesDir()).put(bag);
            JSONArray all=recipes.load(),next=new JSONArray();boolean found=false;for(int i=0;i<all.length();i++){JSONObject old=all.getJSONObject(i);if(old.getString("id").equals(r.getString("id"))){next.put(r);found=true;}else next.put(old);}if(!found)next.put(r);recipes.save(next);if(selectedRecipe!=null&&selectedRecipe.optString("id").equals(r.getString("id")))selectedRecipe=r;showRecipes();if(photo){getPreferences(0).edit().putString("pending_recipe_photo",r.getString("id")).apply();startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),8043);}
        }).show();}catch(Exception e){toast("Recipe editor unavailable: "+e.getMessage());}
    }
    private String bagAge(JSONObject r){if(r==null)return "";String label=recipeBagLabel(r);int split=label.indexOf(" · ");return split<0?"":label.substring(split+3);}
    private String recipeBagLabel(JSONObject r){try{JSONObject bag=new BagStore(getFilesDir()).find(r.optString("bag_id"));return bag==null?"":BagTracking.current(bag);}catch(Exception e){return "Bag unavailable";}}
    private void showDiagnostic(JSONObject shot){LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(14),dp(12),dp(14),dp(12));panel.setBackgroundColor(BG);panel.addView(text("Full saved recording, including final drips and settling. P1 is electrical power, not pressure.",13,MUTED));JSONArray rows=shot.optJSONArray("samples");if(rows!=null&&rows.length()>0){JSONArray regs=rows.optJSONObject(rows.length()-1).optJSONArray("registers");if(regs!=null&&regs.length()>57)panel.addView(text("Bean-chamber interlock: "+((regs.optInt(33)&0x100)!=0?"reported seated":"reported open")+" · register 57: "+regs.optInt(57),12,MUTED));}ShotChart graph=new ShotChart(this);graph.diagnostic(shot);panel.addView(graph,new LinearLayout.LayoutParams(-1,dp(360)));LightDialogs.builder(this).setTitle("Diagnostic graph").setView(panel).setPositiveButton("Close",null).show();}
    private boolean pendingTemperature(){return getPreferences(0).contains("temperature_request_id");}
    private void temperatureNote(String note){
        java.util.regex.Matcher previous=java.util.regex.Pattern.compile("Last temperature update: (\\d+)°C").matcher(getPreferences(0).getString("temperature_note",""));if(previous.find())getPreferences(0).edit().putInt("temperature_last_verified",Integer.parseInt(previous.group(1))).apply();
        getPreferences(0).edit().putString("temperature_note",note).apply();
        runOnUiThread(()->{updateTemperatureDisplay();});
    }
    private void temperaturePicker(){
        if(blockDuringRecipe())return;
        NumberPicker picker=new NumberPicker(LightDialogs.context(this));picker.setMinValue(85);picker.setMaxValue(96);picker.setWrapSelectorWheel(false);int initial=93;
        if(selectedRecipe!=null)try{initial=TemperatureRequest.celsius(selectedRecipe.optDouble("brew_c",Double.NaN));}catch(Exception ignored){}
        picker.setValue(initial);
        LightDialogs.builder(this).setTitle("Brew temperature (°C)").setMessage("Dose and yield stay unchanged. Leave the machine idle and keep its touchscreen clear during the update.").setView(picker).setNegativeButton("Cancel",null).setPositiveButton("Set temperature",(d,w)->requestTemperature(picker.getValue())).show();
    }
    private void requestTemperature(double requested){
        if(getPreferences(0).contains("pi_request_id")){toast("Check the pending pre-infusion result first");readPreinfusion();return;}
        if(pendingRecipe()){checkRecipeResult();return;}
        if(pendingDose()){checkDoseResult();return;}

        final int celsius;try{celsius=TemperatureRequest.celsius(requested);}catch(Exception e){temperatureNote("Recipe selected; temperature not applied: "+e.getMessage());return;}
        if(pendingYield()){toast("Check the pending yield result first");checkYieldResult();return;}
        if(pendingTemperature()){temperatureNote("Previous temperature result needs checking before another update");checkTemperatureResult();return;}
        if(!new SecureLinkCredentials(this).configured()){temperatureNote("Temperature not applied · pair Secure Link and start the temperature service");return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current settings operation to finish");return;}
        temperatureNote("Checking temperature control…");
        temperatureWorker.execute(()->{
            TemperatureControlTransport transport=null;boolean submitted=false;
            try{
                SecurePairing pairing=new SecureLinkCredentials(this).load();transport=new TemperatureControlTransport(pairing.pin);temperatureConnection=transport;
                if(!temperatureAllowed)throw new IOException("App paused before update");
                transport.connect(pairing.host,9444,pairing.token);JSONObject capabilities=transport.capabilities();
                if(!temperatureAllowed)throw new IOException("App paused before update");
                String id=UUID.randomUUID().toString(),epoch=capabilities.getString("epoch");
                if(!getPreferences(0).edit().putString("temperature_request_id",id).putString("temperature_epoch",epoch).putString("temperature_host",pairing.host).putString("temperature_pin",pairing.pin).putInt("temperature_target",celsius).commit())throw new IOException("Could not save pending temperature request");
                submitted=true;temperatureNote("Setting brew temperature to "+celsius+"°C…");
                finishTemperature(transport.setTemperature(id,epoch,celsius),celsius);
            }catch(Exception e){temperatureNote(submitted?"Temperature result not confirmed · check temperature result before trying again":"Temperature not applied · control service unavailable or connection failed");}
            finally{if(transport!=null)transport.close();temperatureConnection=null;temperatureBusy.set(false);}
        });
    }
    private void finishTemperature(JSONObject result,int target)throws Exception{
        String outcome=result.getString("status");
        if(outcome.equals("verified")||outcome.equals("unchanged")){
            if(result.optInt("celsius",-1)!=target)throw new IOException("Temperature result differs from pending target");
            if(!getPreferences(0).edit().remove("temperature_request_id").remove("temperature_epoch").remove("temperature_host").remove("temperature_pin").remove("temperature_target").commit())throw new IOException("Could not retain temperature result");
            getPreferences(0).edit().putInt("temperature_last_verified",target).apply();
            temperatureNote("Last temperature update: "+target+"°C · "+(outcome.equals("unchanged")?"already set":"verified")+" · dose and yield unchanged");toast("Temperature "+target+"°C · "+outcome);
        }else if(outcome.equals("busy")||outcome.equals("rejected")){
            if(!getPreferences(0).edit().remove("temperature_request_id").remove("temperature_epoch").remove("temperature_host").remove("temperature_pin").remove("temperature_target").commit())throw new IOException("Could not save declined request");
            temperatureNote(outcome.equals("busy")?"Temperature not applied · another update is running":"Temperature request declined · machine settings unchanged");
        }else{
            temperatureNote(outcome.equals("pending")?"Temperature update still running · check again shortly":"Temperature result not verified · check the machine before another update");
            if(!outcome.equals("pending"))runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check machine settings").setMessage("The last update was not fully verified. Check the displayed temperature, dose and yield before starting another update. The command will not be retried automatically.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{getPreferences(0).edit().remove("temperature_request_id").remove("temperature_epoch").remove("temperature_host").remove("temperature_pin").remove("temperature_target").apply();temperatureNote("Previous result dismissed after machine check");}).show();});
        }
    }
    private void checkTemperatureResult(){
        if(!pendingTemperature()){LightDialogs.builder(this).setTitle("Temperature result").setMessage("This checks the previous request; it never resends a temperature command.\n\n"+getPreferences(0).getString("temperature_note","No temperature update has been requested.")).setPositiveButton("Close",null).show();return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current settings operation to finish");return;}
        temperatureWorker.execute(()->{
            TemperatureControlTransport transport=null;
            try{
                SecurePairing pairing=new SecureLinkCredentials(this).load();
                if(!pairing.host.equals(getPreferences(0).getString("temperature_host",""))||!pairing.pin.equals(getPreferences(0).getString("temperature_pin","")))throw new IOException("Pending request belongs to another pairing");
                transport=new TemperatureControlTransport(pairing.pin);temperatureConnection=transport;
                if(!temperatureAllowed)throw new IOException("App paused");transport.connect(pairing.host,9444,pairing.token);transport.capabilities();
                if(!temperatureAllowed)throw new IOException("App paused");
                finishTemperature(transport.result(getPreferences(0).getString("temperature_request_id",""),getPreferences(0).getString("temperature_epoch","")),getPreferences(0).getInt("temperature_target",-1));
            }catch(Exception e){temperatureNote("Last temperature result unavailable · check the machine; no command resent");runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check machine settings").setMessage("The previous result is unavailable. After checking the machine’s temperature, dose and yield, you can clear this pending result. No command will be resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{getPreferences(0).edit().remove("temperature_request_id").remove("temperature_epoch").remove("temperature_host").remove("temperature_pin").remove("temperature_target").apply();temperatureNote("Previous result dismissed after machine check");}).show();});}
            finally{if(transport!=null)transport.close();temperatureConnection=null;temperatureBusy.set(false);}
        });
    }
    private boolean pendingYield(){return getPreferences(0).contains("yield_request_id");}
    private void yieldNote(String note){
        java.util.regex.Matcher previous=java.util.regex.Pattern.compile("Last yield update: (\\d+) g").matcher(getPreferences(0).getString("yield_note",""));if(previous.find())getPreferences(0).edit().putInt("yield_last_verified",Integer.parseInt(previous.group(1))).apply();
        getPreferences(0).edit().putString("yield_note",note).apply();
        runOnUiThread(()->{updateYieldDisplay();});
    }
    private void yieldPicker(){
        if(blockDuringRecipe())return;
        NumberPicker picker=new NumberPicker(LightDialogs.context(this));picker.setMinValue(10);picker.setMaxValue(99);picker.setWrapSelectorWheel(false);int initial=getPreferences(0).getInt("yield_last_verified",36);
        if(selectedRecipe!=null)try{initial=YieldRequest.grams(selectedRecipe.optDouble("yield_g",Double.NaN));}catch(Exception ignored){}
        picker.setValue(initial);
        LightDialogs.builder(this).setTitle("Brew yield (g)").setMessage("Temperature and dose stay unchanged. Leave the machine idle and keep its touchscreen clear during the update.").setView(picker).setNegativeButton("Cancel",null).setPositiveButton("Set yield",(d,w)->requestYield(picker.getValue())).show();
    }
    private void requestYield(double requested){
        if(getPreferences(0).contains("pi_request_id")){toast("Check the pending pre-infusion result first");readPreinfusion();return;}
        if(pendingRecipe()){checkRecipeResult();return;}
        if(pendingDose()){checkDoseResult();return;}

        final int grams;try{grams=YieldRequest.grams(requested);}catch(Exception e){yieldNote("Yield not applied: "+e.getMessage());return;}
        if(pendingTemperature()){toast("Check the pending temperature result first");checkTemperatureResult();return;}
        if(pendingYield()){yieldNote("Previous yield result needs checking before another update");checkYieldResult();return;}
        if(!new SecureLinkCredentials(this).configured()){yieldNote("Yield not applied · pair Secure Link and start the yield service");return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current settings operation to finish");return;}
        yieldNote("Checking yield control…");
        temperatureWorker.execute(()->{
            YieldControlTransport transport=null;boolean submitted=false;
            try{
                SecurePairing pairing=new SecureLinkCredentials(this).load();transport=new YieldControlTransport(pairing.pin);yieldConnection=transport;
                if(!temperatureAllowed)throw new IOException("App paused before update");
                transport.connect(pairing.host,9444,pairing.token);JSONObject capabilities=transport.capabilities();
                if(!temperatureAllowed)throw new IOException("App paused before update");
                String id=UUID.randomUUID().toString(),epoch=capabilities.getString("epoch");
                if(!getPreferences(0).edit().putString("yield_request_id",id).putString("yield_epoch",epoch).putString("yield_host",pairing.host).putString("yield_pin",pairing.pin).putInt("yield_target",grams).commit())throw new IOException("Could not save pending yield request");
                submitted=true;yieldNote("Setting brew yield to "+grams+" g…");
                finishYield(transport.setYield(id,epoch,grams),grams);
            }catch(Exception e){yieldNote(submitted?"Yield result not confirmed · check yield result before trying again":"Yield not applied · control service unavailable or connection failed");}
            finally{if(transport!=null)transport.close();yieldConnection=null;temperatureBusy.set(false);}
        });
    }
    private void finishYield(JSONObject result,int target)throws Exception{
        String outcome=result.getString("status");
        if(outcome.equals("verified")||outcome.equals("unchanged")){
            if(result.optInt("grams",-1)!=target)throw new IOException("Yield result differs from pending target");
            if(!getPreferences(0).edit().remove("yield_request_id").remove("yield_epoch").remove("yield_host").remove("yield_pin").remove("yield_target").commit())throw new IOException("Could not retain yield result");
            getPreferences(0).edit().putInt("yield_last_verified",target).apply();
            yieldNote("Last yield update: "+target+" g · "+(outcome.equals("unchanged")?"already set":"verified")+" · temperature and dose unchanged");toast("Yield "+target+" g · "+outcome);
        }else if(outcome.equals("busy")||outcome.equals("rejected")){
            if(!getPreferences(0).edit().remove("yield_request_id").remove("yield_epoch").remove("yield_host").remove("yield_pin").remove("yield_target").commit())throw new IOException("Could not save declined request");
            yieldNote(outcome.equals("busy")?"Yield not applied · another update is running":"Yield request declined · machine settings unchanged");
        }else{
            yieldNote(outcome.equals("pending")?"Yield update still running · check again shortly":"Yield result not verified · check the machine before another update");
            if(!outcome.equals("pending"))runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check machine settings").setMessage("The last update was not fully verified. Check the displayed yield, dose and temperature before starting another update. The command will not be retried automatically.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{getPreferences(0).edit().remove("yield_request_id").remove("yield_epoch").remove("yield_host").remove("yield_pin").remove("yield_target").apply();yieldNote("Previous result dismissed after machine check");}).show();});
        }
    }
    private void checkYieldResult(){
        if(!pendingYield()){LightDialogs.builder(this).setTitle("Yield result").setMessage("This checks the previous request; it never resends a yield command.\n\n"+getPreferences(0).getString("yield_note","No yield update has been requested.")).setPositiveButton("Close",null).show();return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current settings operation to finish");return;}
        temperatureWorker.execute(()->{
            YieldControlTransport transport=null;
            try{
                SecurePairing pairing=new SecureLinkCredentials(this).load();
                if(!pairing.host.equals(getPreferences(0).getString("yield_host",""))||!pairing.pin.equals(getPreferences(0).getString("yield_pin","")))throw new IOException("Pending request belongs to another pairing");
                transport=new YieldControlTransport(pairing.pin);yieldConnection=transport;
                if(!temperatureAllowed)throw new IOException("App paused");transport.connect(pairing.host,9444,pairing.token);transport.capabilities();
                if(!temperatureAllowed)throw new IOException("App paused");
                finishYield(transport.result(getPreferences(0).getString("yield_request_id",""),getPreferences(0).getString("yield_epoch","")),getPreferences(0).getInt("yield_target",-1));
            }catch(Exception e){yieldNote("Last yield result unavailable · check the machine; no command resent");runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check machine settings").setMessage("The previous result is unavailable. After checking the machine’s yield, dose and temperature, you can clear this pending result. No command will be resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{getPreferences(0).edit().remove("yield_request_id").remove("yield_epoch").remove("yield_host").remove("yield_pin").remove("yield_target").apply();yieldNote("Previous result dismissed after machine check");}).show();});}
            finally{if(transport!=null)transport.close();yieldConnection=null;temperatureBusy.set(false);}
        });
    }
    private boolean pendingDose(){return getPreferences(0).contains("dose_request_id");}
    private void doseNote(String note){getPreferences(0).edit().putString("dose_note",note).apply();runOnUiThread(this::updateDoseDisplay);}
    private void dosePicker(){
        if(blockDuringRecipe())return;
        NumberPicker picker=new NumberPicker(LightDialogs.context(this));picker.setMinValue(10);picker.setMaxValue(309);picker.setWrapSelectorWheel(false);String[] labels=new String[300];for(int i=0;i<300;i++)labels[i]=String.format(Locale.US,"%.1f g",(i+10)/10.0);picker.setDisplayedValues(labels);picker.setValue(getPreferences(0).getInt("dose_last_verified",180));
        LightDialogs.builder(this).setTitle("Target grind dose").setMessage("Temperature and brew yield stay unchanged. This sets the target; it does not start grinding.").setView(picker).setNegativeButton("Cancel",null).setPositiveButton("Set dose",(d,w)->requestDose(picker.getValue()/10.0)).show();
    }
    private void requestDose(double requested){
        if(getPreferences(0).contains("pi_request_id")){toast("Check the pending pre-infusion result first");readPreinfusion();return;}
        if(pendingRecipe()){checkRecipeResult();return;}
        if(pendingYield()){checkYieldResult();return;}

        final int raw;try{raw=DoseRequest.raw(requested);}catch(Exception e){doseNote("Dose not applied: "+e.getMessage());return;}
        if(pendingTemperature()){toast("Check the pending temperature result first");checkTemperatureResult();return;}
        if(pendingDose()){doseNote("Previous dose result needs checking before another update");checkDoseResult();return;}
        if(!new SecureLinkCredentials(this).configured()){doseNote("Dose not applied · pair Secure Link and start the dose service");return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current settings operation to finish");return;}
        doseNote("Checking dose control…");
        temperatureWorker.execute(()->{
            DoseControlTransport transport=null;boolean submitted=false;
            try{
                SecurePairing pairing=new SecureLinkCredentials(this).load();transport=new DoseControlTransport(pairing.pin);doseConnection=transport;
                if(!temperatureAllowed)throw new IOException("App paused before update");
                transport.connect(pairing.host,9444,pairing.token);JSONObject capabilities=transport.capabilities();
                if(!temperatureAllowed)throw new IOException("App paused before update");
                String id=UUID.randomUUID().toString(),epoch=capabilities.getString("epoch");
                if(!getPreferences(0).edit().putString("dose_request_id",id).putString("dose_epoch",epoch).putString("dose_host",pairing.host).putString("dose_pin",pairing.pin).putInt("dose_target",raw).commit())throw new IOException("Could not save pending dose request");
                submitted=true;doseNote("Setting brew dose to "+String.format(Locale.US,"%.1f",raw/10.0)+" g…");
                finishDose(transport.setDose(id,epoch,raw),raw);
            }catch(Exception e){doseNote(submitted?"Dose result not confirmed · check dose result before trying again":"Dose not applied · control service unavailable or connection failed");}
            finally{if(transport!=null)transport.close();doseConnection=null;temperatureBusy.set(false);}
        });
    }
    private void finishDose(JSONObject result,int target)throws Exception{
        String outcome=result.getString("status");
        if(outcome.equals("verified")||outcome.equals("unchanged")){
            if(result.optInt("dose_raw",-1)!=target)throw new IOException("Dose result differs from pending target");
            if(!getPreferences(0).edit().remove("dose_request_id").remove("dose_epoch").remove("dose_host").remove("dose_pin").remove("dose_target").commit())throw new IOException("Could not retain dose result");
            getPreferences(0).edit().putInt("dose_last_verified",target).apply();
            doseNote("Last dose update: "+String.format(Locale.US,"%.1f",target/10.0)+" g · "+(outcome.equals("unchanged")?"already set":"verified")+" · temperature and yield unchanged");toast(String.format(Locale.US,"Dose %.1f g · %s",target/10.0,outcome));
        }else if(outcome.equals("busy")||outcome.equals("rejected")){
            if(!getPreferences(0).edit().remove("dose_request_id").remove("dose_epoch").remove("dose_host").remove("dose_pin").remove("dose_target").commit())throw new IOException("Could not save declined request");
            doseNote(outcome.equals("busy")?"Dose not applied · another update is running":"Dose request declined · machine settings unchanged");
        }else{
            doseNote(outcome.equals("pending")?"Dose update still running · check again shortly":"Dose result not verified · check the machine before another update");
            if(!outcome.equals("pending"))runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check machine settings").setMessage("The last update was not fully verified. Check the displayed dose, yield and temperature before starting another update. The command will not be retried automatically.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{getPreferences(0).edit().remove("dose_request_id").remove("dose_epoch").remove("dose_host").remove("dose_pin").remove("dose_target").apply();doseNote("Previous result dismissed after machine check");}).show();});
        }
    }
    private void checkDoseResult(){
        if(!pendingDose()){LightDialogs.builder(this).setTitle("Dose result").setMessage("This checks the previous request; it never resends a dose command.\n\n"+getPreferences(0).getString("dose_note","No dose update has been requested.")).setPositiveButton("Close",null).show();return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current settings operation to finish");return;}
        temperatureWorker.execute(()->{
            DoseControlTransport transport=null;
            try{
                SecurePairing pairing=new SecureLinkCredentials(this).load();
                if(!pairing.host.equals(getPreferences(0).getString("dose_host",""))||!pairing.pin.equals(getPreferences(0).getString("dose_pin","")))throw new IOException("Pending request belongs to another pairing");
                transport=new DoseControlTransport(pairing.pin);doseConnection=transport;
                if(!temperatureAllowed)throw new IOException("App paused");transport.connect(pairing.host,9444,pairing.token);transport.capabilities();
                if(!temperatureAllowed)throw new IOException("App paused");
                finishDose(transport.result(getPreferences(0).getString("dose_request_id",""),getPreferences(0).getString("dose_epoch","")),getPreferences(0).getInt("dose_target",-1));
            }catch(Exception e){doseNote("Last dose result unavailable · check the machine; no command resent");runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check machine settings").setMessage("The previous result is unavailable. After checking the machine’s dose, yield and temperature, you can clear this pending result. No command will be resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{getPreferences(0).edit().remove("dose_request_id").remove("dose_epoch").remove("dose_host").remove("dose_pin").remove("dose_target").apply();doseNote("Previous result dismissed after machine check");}).show();});}
            finally{if(transport!=null)transport.close();doseConnection=null;temperatureBusy.set(false);}
        });
    }
    private void readPreinfusion(){
        if(blockDuringRecipe())return;
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current update");return;}
        temperatureWorker.execute(()->{PreinfusionControlTransport t=null;try{
            SecurePairing p=new SecureLinkCredentials(this).load();t=new PreinfusionControlTransport(p.pin);piConnection=t;t.connect(p.host,9444,p.token);JSONObject caps=t.capabilities();if(!caps.optBoolean("preinfusion_navigation_home"))throw new IOException("Pre-infusion needs the updated machine service");String epoch=caps.getString("epoch");
            String pending=getPreferences(0).getString("pi_request_id","");
            if(!pending.isEmpty()){
                if(!p.host.equals(getPreferences(0).getString("pi_host",""))||!p.pin.equals(getPreferences(0).getString("pi_pin","")))throw new IOException("Pairing changed; check the machine");
                JSONObject r=t.exchange(PreinfusionState.result(pending,getPreferences(0).getString("pi_epoch","")));String status=r.optString("status");
                if(status.equals("verified")||status.equals("unchanged")){JSONObject got=r.getJSONObject("preinfusion");if(got.getBoolean("enabled")!=getPreferences(0).getBoolean("pi_target",!got.getBoolean("enabled"))||!PreinfusionState.sameSettings(got,new JSONObject(getPreferences(0).getString("pi_expected","{}"))))throw new IOException("Previous result differs from request");clearPI();toast("Previous pre-infusion update verified. Tap Pre-infusion to read again.");}
                else if(status.equals("pending")||status.equals("busy")){toast("Previous update is still running. No command resent.");}
                else runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check pre-infusion on machine").setMessage("The previous change was not confirmed. Check On/Off, pressure and time on the machine before clearing this result. Nothing is resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->clearPI()).show();});
                return;
            }
            JSONObject r=t.exchange(PreinfusionState.query(UUID.randomUUID().toString(),epoch));if(!r.optString("status").equals("verified"))throw new IOException(r.optString("message","Settings unavailable"));
            JSONObject state=r.getJSONObject("preinfusion");String summary=PreinfusionState.summary(state);long readAt=SystemClock.elapsedRealtime();
            runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;
                LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(4),dp(18),dp(12));
                panel.addView(text("Read from machine just now",12,MUTED));
                preinfusionRow(panel,"State",state.optBoolean("enabled")?"On":"Off");
                preinfusionRow(panel,"Pressure",state.optInt("pressure_bar")+" bar");
                preinfusionRow(panel,"Duration",state.optInt("duration_s")+" seconds");
                Button toggle=button(state.optBoolean("enabled")?"Turn pre-infusion off":"Turn pre-infusion on",()->{});greenButton(toggle);LinearLayout.LayoutParams toggleLayout=new LinearLayout.LayoutParams(-1,-2);toggleLayout.topMargin=dp(12);panel.addView(toggle,toggleLayout);
                AlertDialog dialog=LightDialogs.builder(this).setTitle("Pre-infusion").setView(panel).setNegativeButton("Close",null).setNeutralButton("Refresh",(d,w)->readPreinfusion()).create();
                toggle.setOnClickListener(v->{
                    if(SystemClock.elapsedRealtime()-readAt>15000){toast("Refresh pre-infusion before changing it");return;}
                    if(running.get()){toast("Disconnect recording before changing pre-infusion");return;}
                    dialog.dismiss();
                    LightDialogs.builder(this).setTitle(state.optBoolean("enabled")?"Turn pre-infusion off?":"Turn pre-infusion on?").setMessage("Companion will open Pre-infusion, apply the change and return the machine to Home. Pressure, duration, temperature, dose and yield will stay unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Apply",(x,y)->setPreinfusion(state,!state.optBoolean("enabled"),epoch,p)).show();
                });dialog.show();
            });
        }catch(Exception e){if(getPreferences(0).contains("pi_request_id"))runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check pre-infusion on machine").setMessage("The previous result is unavailable. Check the machine before clearing it. No command is resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->clearPI()).show();});else toast("Pre-infusion: "+e.getMessage());}finally{if(t!=null)t.close();piConnection=null;temperatureBusy.set(false);}});
    }
    private void preinfusionRow(LinearLayout parent,String label,String value){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(5),0,dp(5));
        TextView name=text(label,14,MUTED);name.setPadding(0,dp(4),dp(12),dp(4));row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView reading=text(value,16,FG);reading.setGravity(Gravity.RIGHT);reading.setPadding(0,dp(4),0,dp(4));row.addView(reading,new LinearLayout.LayoutParams(-2,-2));parent.addView(row);
        View divider=new View(this);divider.setBackgroundColor(0xffe2e8e3);parent.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private void clearPI(){getPreferences(0).edit().remove("pi_request_id").remove("pi_epoch").remove("pi_host").remove("pi_pin").remove("pi_target").remove("pi_expected").apply();}
    private void setPreinfusion(JSONObject expected,boolean enabled,String readEpoch,SecurePairing pairing){
        if(!temperatureAllowed||running.get()||!temperatureBusy.compareAndSet(false,true)){toast("Wait for recording or the current update to finish");return;}
        temperatureWorker.execute(()->{PreinfusionControlTransport t=null;boolean journaled=false;try{
            if(getPreferences(0).contains("pi_request_id")||pendingTemperature()||pendingYield()||pendingDose()||getPreferences(0).contains("home_request_id")||getPreferences(0).getBoolean("recipe_pending",false))throw new IOException("Check the previous settings result first");
            t=new PreinfusionControlTransport(pairing.pin);piConnection=t;t.connect(pairing.host,9444,pairing.token);JSONObject caps=t.capabilities();if(!temperatureAllowed)throw new IOException("App paused");if(!readEpoch.equals(caps.getString("epoch")))throw new IOException("Machine service changed; refresh settings");
            String id=UUID.randomUUID().toString();JSONObject request=PreinfusionState.set(id,readEpoch,enabled,expected);
            if(!getPreferences(0).edit().putString("pi_request_id",id).putString("pi_epoch",readEpoch).putString("pi_host",pairing.host).putString("pi_pin",pairing.pin).putBoolean("pi_target",enabled).putString("pi_expected",expected.toString()).commit())throw new IOException("Could not save update progress");journaled=true;
            JSONObject r=t.exchange(request);String status=r.optString("status");
            if(status.equals("verified")||status.equals("unchanged")){clearPI();String message="Pre-infusion "+(enabled?"on":"off")+" · verified";toast(message);runOnUiThread(()->{if(preInfusionLabel!=null){preInfusionLabel.setText(message+" · last update");recoveryHandler.postDelayed(()->{if(!running.get()&&preInfusionLabel!=null)preInfusionLabel.setText("Pre-infusion · tap to read machine settings");},15000);}});}
            else if(status.equals("rejected")||status.equals("busy")){clearPI();toast(r.optString("message","No update sent"));}
            else toast("Pre-infusion not confirmed. Tap Pre-infusion to check the result; no resend.");
        }catch(Exception e){toast(journaled?"Pre-infusion not confirmed. Tap Pre-infusion to check; no resend.":"Pre-infusion: "+e.getMessage());}finally{if(t!=null)t.close();piConnection=null;temperatureBusy.set(false);}});
    }
    private void homeNote(String value){getPreferences(0).edit().putString("home_note",value).apply();runOnUiThread(()->{if(homeAppearanceNote!=null){homeAppearanceNote.setText(value);homeAppearanceNote.setVisibility(View.VISIBLE);}});}
    private void homeAppearanceDialog(){
        if(blockDuringRecipe())return;
        LightDialogs.builder(this).setTitle("Home appearance").setItems(new String[]{"Choose color and name","Restore standard Home","Check appearance"},(d,w)->{if(w==1){try{requestHome(HomeAppearance.value("standard",""));}catch(Exception e){toast(e.getMessage());}}else if(w==2)checkHomeAppearance();else{
            LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(8),dp(18),dp(8));Spinner colors=new Spinner(LightDialogs.context(this));colors.setAdapter(new ArrayAdapter<String>(LightDialogs.context(this),android.R.layout.simple_spinner_dropdown_item,HomeAppearance.LABELS));colors.setSelection(1);form.addView(colors);EditText name=new EditText(this);name.setTextColor(FG);name.setSingleLine();name.setHint("Name on Home");name.setText(selectedRecipe==null?"House Espresso":HomeAppearance.suggest(selectedRecipe.optString("name")));name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});form.addView(name);
            LightDialogs.builder(this).setTitle("Home appearance").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Apply",(a,b)->{try{requestHome(HomeAppearance.value(HomeAppearance.COLORS[colors.getSelectedItemPosition()],name.getText().toString().trim()));}catch(Exception e){toast(e.getMessage());}}).show();}}).show();
    }
    private void requestHome(JSONObject home){
        if(blockDuringRecipe())return;
        if(getPreferences(0).contains("pi_request_id")){toast("Check the pending pre-infusion result first");readPreinfusion();return;}
        if(!new SecureLinkCredentials(this).configured()){homeNote("Pair Secure Link to change Home appearance");return;}
        if(getPreferences(0).contains("home_request_id")){checkHomeAppearance();return;}
        if(pendingRecipe()||pendingTemperature()||pendingYield()||pendingDose()){toast("Check the previous settings result first");return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current update");return;}
        temperatureWorker.execute(()->{try{applyHomeAppearance(home);}catch(Exception e){homeNote("Home appearance not confirmed · tap Check appearance");}finally{temperatureBusy.set(false);}});
    }
    private void applyHomeAppearance(JSONObject home)throws Exception{
        if(getPreferences(0).contains("home_request_id"))throw new IOException("Previous Home result needs checking");
        if(!temperatureAllowed||(recipeOperation.active()&&!recipeOperation.permits(temperatureAllowed)))throw new IOException("App paused");SecurePairing pairing=new SecureLinkCredentials(this).load();HomeControlTransport t=new HomeControlTransport(pairing.pin);homeConnection=t;
        try{t.connect(pairing.host,9444,pairing.token);JSONObject capabilities=t.capabilities();if(!temperatureAllowed||(recipeOperation.active()&&!recipeOperation.permits(temperatureAllowed)))throw new IOException("App paused");String id=UUID.randomUUID().toString(),epoch=capabilities.getString("epoch");
            if(!getPreferences(0).edit().putString("home_request_id",id).putString("home_epoch",epoch).putString("home_host",pairing.host).putString("home_pin",pairing.pin).commit())throw new IOException("Could not save Home request");
            if(recipeOperation.active()&&!recipeOperation.permits(temperatureAllowed))throw new IOException("Recipe interrupted");finishHome(t.setHome(id,epoch,home));
        }finally{t.close();homeConnection=null;}
    }
    private void finishHome(JSONObject r)throws Exception{
        String status=r.getString("status");if(Arrays.asList("applied","unchanged","deferred","busy","rejected","error").contains(status)){getPreferences(0).edit().remove("home_request_id").remove("home_epoch").remove("home_host").remove("home_pin").commit();}
        JSONObject home=r.optJSONObject("home");homeNote(status.equals("deferred")?"Home appearance saved · waiting for Home":status.equals("applied")||status.equals("unchanged")||status.equals("standard")?"Home · "+HomeAppearance.summary(home==null?new JSONObject():home):"Home appearance · "+r.optString("message","Check the machine"));
    }
    private void checkHomeAppearance(){
        if(!new SecureLinkCredentials(this).configured()){homeNote("Pair Secure Link to check Home appearance");return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current update");return;}
        temperatureWorker.execute(()->{HomeControlTransport t=null;try{SecurePairing pairing=new SecureLinkCredentials(this).load();t=new HomeControlTransport(pairing.pin);homeConnection=t;t.connect(pairing.host,9444,pairing.token);JSONObject cap=t.capabilities();String pending=getPreferences(0).getString("home_request_id","");
            if(!pending.isEmpty()){if(!pairing.host.equals(getPreferences(0).getString("home_host",""))||!pairing.pin.equals(getPreferences(0).getString("home_pin","")))throw new IOException("Pairing changed");JSONObject res=t.result(pending,getPreferences(0).getString("home_epoch",""));if(res.optString("status").equals("unknown")){homeNote("Previous Home result unavailable · no command resent");runOnUiThread(()->LightDialogs.builder(this).setTitle("Check Home appearance").setMessage("Check the machine. Clearing this result does not resend anything.").setNegativeButton("Keep pending",null).setPositiveButton("I checked Home",(a,b)->getPreferences(0).edit().remove("home_request_id").remove("home_epoch").remove("home_host").remove("home_pin").apply()).show());}else finishHome(res);}
            else {finishHome(t.getHome(UUID.randomUUID().toString(),cap.getString("epoch")));toast("Home appearance checked · see the result on Record");}
        }catch(Exception e){homeNote("Home appearance unavailable · no command resent");if(getPreferences(0).contains("home_request_id"))runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Check Home appearance").setMessage("Check the machine before clearing the previous Home result. Nothing will be resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked Home",(a,b)->getPreferences(0).edit().remove("home_request_id").remove("home_epoch").remove("home_host").remove("home_pin").apply()).show();});}finally{if(t!=null)t.close();homeConnection=null;temperatureBusy.set(false);}});
    }
    private boolean pendingRecipe(){return getPreferences(0).getBoolean("recipe_pending",false);}
    private boolean blockDuringRecipe(){if(!recipeOperation.active())return false;if(recipeOperation.permits(temperatureAllowed)&&foreground)showRecipeProgress();else toast("Recipe is stopping · wait for its result");return true;}
    private void showRecipeProgress(){if(!foreground||!recipeOperation.permits(temperatureAllowed)||isFinishing()||isDestroyed())return;if(recipeProgress==null)recipeProgress=new RecipeProgressDialog(this);recipeProgress.show(getPreferences(0).getString("recipe_control_note","Checking machine settings…"));}
    private void recipeControlNote(String note){getPreferences(0).edit().putString("recipe_control_note",note).apply();runOnUiThread(()->{updateRecipeControlDisplay();if(recipeOperation.active())showRecipeProgress();});}
    private void updateRecipeControlDisplay(){if(recipeControlWarning==null)return;String note=getPreferences(0).getString("recipe_control_note","");if(pendingRecipe()&&(note.startsWith("Recipe stopped")||note.startsWith("Recipe result uncertain")))note=RecipeResultText.stopped(getPreferences(0).getInt("recipe_completed",0),getPreferences(0).getInt("recipe_total",3),getPreferences(0).getString("recipe_step","setting"),getPreferences(0).getString("recipe_last_step_result",note));recipeControlWarning.setVisibility(pendingRecipe()?View.VISIBLE:View.GONE);recipeControlWarning.setTextColor(0xff966b2b);recipeControlWarning.setText((note.isEmpty()?"Recipe result needs checking":note)+(pendingRecipe()?" · Tap to check":""));}
    private RecipePreinfusion.Transport recipePITransport(SecurePairing pairing,String epoch){return new RecipePreinfusion.Transport(){
        public boolean allowed(){return recipeOperation.permits(temperatureAllowed)&&!running.get()&&!retryPending;}
        private JSONObject exchange(JSONObject request)throws Exception{if(!allowed())throw new IOException("App paused or recording connected");try(PreinfusionControlTransport t=new PreinfusionControlTransport(pairing.pin)){piConnection=t;t.connect(pairing.host,9444,pairing.token);JSONObject caps=t.capabilities();if(!caps.optBoolean("preinfusion_navigation_home")||!epoch.equals(caps.getString("epoch"))||!allowed())throw new IOException("Pre-infusion service changed or app paused");return t.exchange(request);}finally{piConnection=null;}}
        public JSONObject read()throws Exception{
            // Only retry read-only queries while the display and saved settings settle.
            for(int attempt=0;attempt<4;attempt++){
                try{
                    JSONObject r=exchange(PreinfusionState.query(UUID.randomUUID().toString(),epoch));
                    String status=r.optString("status");
                    if(status.equals("verified"))return r.getJSONObject("preinfusion");
                    if(!status.equals("incomplete")&&!status.equals("busy"))break;
                }catch(PreinfusionControlTransport.SavedSettingsUnconfirmed retryable){
                    // The response was authenticated but its saved settings are still unconfirmed.
                }
                if(attempt<3&&allowed())Thread.sleep(900);
                else break;
            }
            throw new IOException("Pre-infusion unavailable");
        }
        public JSONObject set(String id,boolean enabled,JSONObject expected)throws Exception{return exchange(PreinfusionState.set(id,epoch,enabled,expected));}
    };}
    private void finishRecipePIJournal()throws IOException{if(!getPreferences(0).edit().remove("recipe_pending").remove("recipe_step").remove("recipe_request_id").remove("pi_request_id").remove("pi_epoch").remove("pi_host").remove("pi_pin").remove("pi_target").remove("pi_expected").putInt("recipe_completed",4).commit())throw new IOException("Cannot save recipe completion");}
    private static final String[] QUICK_NAMES = {"Dose", "Yield", "Temp", "Pre-inf."};
    private static final String[] QUICK_KEYS = {"dose_g", "yield_g", "brew_c", "preinfusion_mode"};
    private final QuickControlButton[] quickButtons = new QuickControlButton[4];
    private Button quickReset;
    private TextView quickChanges;
    private volatile int verifiedStockGeneration = -1;
    private String stockPin = "";
    private JSONObject quickBase;
    private final NextShotRecipe.RestoreWindow quickRestore = new NextShotRecipe.RestoreWindow();
    private boolean quickRetryRequired;
    private String quickReconnectPin="";

    private int quickValue(JSONObject recipe, int field) {
        if (field == 3) {
            String mode = recipe.optString(QUICK_KEYS[field], "keep");
            if ("keep".equals(mode)) return recordFresh() && recordSample != null ? recordSample.preferences[0] : -1;
            return "on".equals(mode) ? 1 : 0;
        }
        double n = recipe.optDouble(QUICK_KEYS[field], Double.NaN);
        return Double.isFinite(n) ? (int)Math.round(n * (field == 0 ? 10 : 1)) : -1;
    }

    private int observedQuick(int field) {
        switch (field) {
            case 0: return recordSample.registers[4];
            case 1: return recordSample.registers[23] / 10;
            case 2: return recordSample.registers[11] / 10 + 5;
            default: return recordSample.preferences[0];
        }
    }

    private String quickLabel(int field, int value, boolean detail) {
        if (value < 0) return "—";
        switch (field) {
            case 0: return String.format(Locale.US, "%.1f g", value / 10.0);
            case 1: return detail ? String.format(Locale.US, "%.1f g", (double)value) : value + " g";
            case 2: return value + "°";
            default: return value == 1 ? "On" : "Off";
        }
    }

    private void addQuickControls(LinearLayout recipeCard) {
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(0,dp(3),0,0);
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView caption=text("Next shot only",12,MUTED);
        caption.setPadding(0,0,0,0);
        heading.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        quickReset = button("Reset",()->quickSubmit(-1,0));
        quickReset.setBackgroundColor(Color.TRANSPARENT);
        quickReset.setEnabled(false);
        quickReset.setPadding(dp(4),0,dp(4),0);quickReset.setMinHeight(dp(28));quickReset.setMinimumHeight(dp(28));
        heading.addView(quickReset,new LinearLayout.LayoutParams(-2,-2));
        footer.addView(heading);
        LinearLayout row = new LinearLayout(this);
        for (int i=0;i<4;i++) {
            final int field=i;
            QuickControlButton b=new QuickControlButton(this,QUICK_NAMES[i],face);
            b.setOnClickListener(v->{if(!blockDuringRecipe())quickEdit(field);});
            quickButtons[i]=b;
            b.setEnabled(false);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(i>0) lp.leftMargin=dp(6);
            row.addView(b,lp);
        }
        LinearLayout.LayoutParams rowSize=new LinearLayout.LayoutParams(-1,-2);
        rowSize.topMargin=dp(6);
        footer.addView(row,rowSize);
        if(getResources().getConfiguration().screenHeightDp<500)footer.setVisibility(View.GONE);
        recipeCard.addView(footer);
    }

    private boolean quickReady() {
        boolean pending=temperatureBusy.get() || recordAction.active() || recipeOperation.active()
                || pendingRecipe() || pendingTemperature() || pendingYield() || pendingDose()
                || getPreferences(0).contains("pi_request_id") || getPreferences(0).contains("home_request_id");
        return (selectedRecipe!=null || quickBase!=null) && NextShotRecipe.allow(
                !stockPin.isEmpty() && verifiedStockGeneration==connectionGeneration,
                pending,recordFresh(),recordSample,recordState);
    }

    private void renderQuick() {
        if(quickReset==null || quickChanges==null)return;
        boolean observed=recordFresh() && recordSample!=null && !stockPin.isEmpty();
        JSONObject base=quickBase!=null ? quickBase : selectedRecipe;
        StringBuilder changes=new StringBuilder();
        for(int i=0;i<4;i++){
            int original=base==null ? -1 : quickValue(base,i);
            int value=observed ? observedQuick(i) : original;
            boolean changed=quickBase!=null && observed && original!=value;
            QuickControlButton b=quickButtons[i];
            b.display(quickLabel(i,value,false),changed);
            b.setEnabled(quickReady() && !quickRetryRequired && !quickRestore.consumed());
            b.setAlpha(b.isEnabled()?1f:.55f);
            if(changed){
                if(changes.length()>0)changes.append('\n');
                String before=quickLabel(i,original,true);
                if(i<2)before=before.replace(" g","");
                changes.append(QUICK_NAMES[i]).append(" ").append(before)
                    .append(" → ").append(quickLabel(i,value,true)).append(" (this shot)");
            }
        }
        if(quickBase!=null && quickRestore.repeatedBrew())changes.append("\nNext-shot change still active");
        if(quickRetryRequired && quickBase!=null)changes.append("\nCheck machine settings, then Reset.");
        quickChanges.setText(changes.toString().trim());
        quickChanges.setVisibility(changes.length()>0?View.VISIBLE:View.GONE);
        quickReset.setEnabled(quickReady() && quickBase!=null);
    }

    private void quickEdit(int field) {
        if(!quickReady() || quickRetryRequired || quickRestore.consumed())return;
        int observed=observedQuick(field);
        if(field==3){
            final int generation=connectionGeneration;
            final JSONObject recipe=selectedRecipe;
            final int target=observed==1?0:1;
            String action=target==1?"On":"Off";
            LightDialogs.builder(this).setTitle("Turn pre-infusion "+action+" for the next shot?")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Turn "+action,(dialog,which)->{
                    if(generation==connectionGeneration && recipe==selectedRecipe && quickReady()
                            && observed==observedQuick(field))quickSubmit(field,target);
                }).show();
            return;
        }
        int[] low={10,10,85}, high={309,99,96};
        int[] value={Math.max(low[field],Math.min(high[field],observed))};
        String pin=stockPin;
        JSONObject recipe=selectedRecipe;
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        TextView readout=text(quickLabel(field,value[0],false),20,FG);
        readout.setGravity(Gravity.CENTER);
        Button minus=button("−",()->{}),plus=button("+",()->{});
        Runnable draw=()->{readout.setText(quickLabel(field,value[0],false));minus.setEnabled(value[0]>low[field]);plus.setEnabled(value[0]<high[field]);};
        minus.setOnClickListener(v->{value[0]--;draw.run();});plus.setOnClickListener(v->{value[0]++;draw.run();});
        row.addView(minus);row.addView(readout,new LinearLayout.LayoutParams(dp(100),-2));row.addView(plus);draw.run();
        LightDialogs.builder(this).setTitle(QUICK_NAMES[field]+" for next shot").setView(row)
            .setNegativeButton("Cancel",null).setPositiveButton("Apply",(dialog,which)->{
                if(recipe==selectedRecipe && pin.equals(stockPin) && quickReady() && observed==observedQuick(field))
                    quickSubmit(field,value[0]);
            }).show();
    }

    private void quickSubmit(int field,int value) {
        if(!quickReady() || (field>=0 && (quickRetryRequired || quickRestore.consumed())))return;
        if(field>=0 && value==observedQuick(field))return;
        try{
            int[] observed={observedQuick(0),observedQuick(1),observedQuick(2),observedQuick(3)};
            JSONObject base=quickBase!=null ? quickBase : NextShotRecipe.baseline(selectedRecipe,observed[3]);
            JSONObject target=NextShotRecipe.target(base,observed,field,value);
            boolean restore=true;
            for(int i=0;i<4;i++)restore &= quickValue(base,i)==quickValue(target,i);
            final String pin=stockPin;
            if(!getPreferences(0).edit().putString("quick_base_"+pin,base.toString()).commit())
                throw new IOException("Could not save the recipe for Reset");
            quickBase=base;
            quickRetryRequired=true;
            disconnect();
            recordAction.begin(true,SystemClock.elapsedRealtime(),true);
            final boolean returning=restore;
            recordPausePoll(()->requestRecipeControls(target,pin,returning),true);
        }catch(Exception e){toast("Next-shot settings: "+e.getMessage());}
    }

    private void quickSample(String pin) {
        if(!pin.equals(stockPin)){
            stockPin=pin;
            String saved=getPreferences(0).getString("quick_base_"+pin,"");
            try{quickBase=saved.isEmpty()?null:new JSONObject(saved);}catch(JSONException e){quickBase=null;}
            quickRestore.connected(quickBase!=null && !pin.equals(quickReconnectPin));
            quickReconnectPin="";
        }
        if(quickBase==null){quickRetryRequired=false;return;}
        boolean steaming=recordSample.registers[24]==1 || (recordSample.registers[33]&0x4000)!=0;
        if(quickRestore.sample(SystemClock.elapsedRealtime(),recordSample.active,steaming,quickReady()) && !quickRetryRequired)
            quickSubmit(-1,0);
    }

    private void requestRecipeControls(JSONObject recipe){requestRecipeControls(recipe,"",false);}
    private void requestRecipeControls(JSONObject recipe,String quickPin,boolean returning){
        if(blockDuringRecipe())return;
        if(busy.get()||running.get()||retryPending){toast("Disconnect recording before applying a recipe");return;}
        if(pendingRecipe()){checkRecipeResult();return;}
        final String recipePIMode;try{recipePIMode=RecipePreinfusion.mode(recipe);}catch(Exception e){recipeControlNote("Recipe not applied · "+e.getMessage());return;}
        final int recipeTotal=recipePIMode.equals("keep")?3:4;
        if(getPreferences(0).contains("pi_request_id")){toast("Check the pending pre-infusion result first");readPreinfusion();return;}
        final JSONObject recipeHome;try{recipeHome=HomeAppearance.recipe(recipe);}catch(Exception e){recipeControlNote("Recipe not applied · "+e.getMessage());return;}
        final RecipeControls.Plan plan;try{plan=new RecipeControls.Plan(recipe.getDouble("brew_c"),recipe.getDouble("yield_g"),recipe.getDouble("dose_g"),Double.NaN);}catch(Exception e){recipeControlNote("Recipe settings not applied: "+e.getMessage());return;}
        if(getPreferences(0).contains("home_request_id")){checkHomeAppearance();return;}
        if(pendingRecipe()){checkRecipeResult();return;}
        if(pendingTemperature()){checkTemperatureResult();return;}if(pendingYield()){checkYieldResult();return;}if(pendingDose()){checkDoseResult();return;}
        if(!new SecureLinkCredentials(this).configured()){recipeControlNote("Recipe settings not applied · pair Secure Link first");return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current settings operation to finish");return;}
        if(!recipeOperation.begin()){temperatureBusy.set(false);return;}
        recipeControlNote("Checking machine settings…");
        temperatureWorker.execute(()->{
            final String[] epoch={""};final int[] done={0};final boolean[] homeAvailable={false};final JSONObject[] recipePIExpected={null};
            try{
                final SecurePairing pairing=new SecureLinkCredentials(this).load();
                if(!quickPin.isEmpty() && !quickPin.equals(pairing.pin))throw new IOException("Machine pairing changed");
                RecipeControls.Journal journal=new RecipeControls.Journal(){
                    public boolean hasPending(){return pendingRecipe();}
                    public void begin(RecipeControls.Plan p)throws IOException{if(!getPreferences(0).edit().putBoolean("recipe_pending",true).putInt("recipe_temperature",p.temperatureC).putInt("recipe_yield",p.yieldGrams).putInt("recipe_dose",p.doseRaw).putInt("recipe_completed",0).putInt("recipe_total",recipeTotal).putString("recipe_host",pairing.host).putString("recipe_pin",pairing.pin).putString("recipe_epoch",epoch[0]).remove("recipe_request_id").remove("recipe_step").commit())throw new IOException("Cannot save recipe progress");}
                    public void before(String kind,int target,String id)throws IOException{if(!getPreferences(0).edit().putString("recipe_step",kind).putString("recipe_request_id",id).putInt("recipe_target",target).commit())throw new IOException("Cannot save pending recipe step");recipeControlNote("Step "+(done[0]+1)+" of "+recipeTotal+" · "+(kind.equals("set_temperature")?"Temperature: "+target+"°C":kind.equals("set_yield")?"Yield: "+target+" g":"Dose: "+String.format(Locale.US,"%.1f g",target/10.0)));}
                    public void confirmed(String kind,int target,String id)throws IOException{done[0]++;String noteKey=kind.equals("set_temperature")?"temperature_note":kind.equals("set_yield")?"yield_note":"dose_note";String note=kind.equals("set_temperature")?"Last temperature update: "+target+"°C · verified via recipe":kind.equals("set_yield")?"Last yield update: "+target+" g · verified via recipe":"Last dose update: "+String.format(Locale.US,"%.1f",target/10.0)+" g · verified via recipe";String key=kind.equals("set_temperature")?"temperature_last_verified":kind.equals("set_yield")?"yield_last_verified":"dose_last_verified";if(!getPreferences(0).edit().putInt(key,target).putString(noteKey,note).putInt("recipe_completed",done[0]).remove("recipe_request_id").commit())throw new IOException("Cannot save verified recipe step");}
                    public void complete()throws IOException{if(recipePIMode.equals("keep")){if(!getPreferences(0).edit().remove("recipe_pending").remove("recipe_step").remove("recipe_request_id").commit())throw new IOException("Cannot retain recipe completion");}else if(!getPreferences(0).edit().putString("recipe_step","preinfusion_ready").remove("recipe_request_id").commit())throw new IOException("Cannot retain recipe progress");}
                };
                RecipeControls.Transport transport=new RecipeControls.Transport(){
                    public boolean allowed(){return recipeOperation.permits(temperatureAllowed)&&!running.get()&&!retryPending;}
                    public boolean allThreeAvailable()throws IOException{
                        TemperatureControlTransport t=null;try{if(!recipeOperation.permits(temperatureAllowed))return false;t=new TemperatureControlTransport(pairing.pin);temperatureConnection=t;t.connect(pairing.host,9444,pairing.token);JSONObject c=t.capabilities();epoch[0]=c.getString("epoch");homeAvailable[0]=c.optBoolean("home_appearance");HomeAppearance.requireService(recipeHome,homeAvailable[0]);if(!recipePIMode.equals("keep")){if(!c.optBoolean("preinfusion_navigation_home"))throw new IOException("Recipe pre-infusion needs the updated machine service");t.close();t=null;temperatureConnection=null;try{recipePIExpected[0]=RecipePreinfusion.prepare(recipePIMode,recipePITransport(pairing,epoch[0]));}catch(Exception piError){throw new IOException(piError);}}if(!c.optBoolean("recipe_return_home"))throw new IOException("Recipe Home return needs the updated machine service");if(!c.optBoolean("navigation_ready_guard"))throw new IOException("Recipe stability needs the updated machine service");return recipeOperation.permits(temperatureAllowed)&&c.optBoolean("yield")&&c.optBoolean("dose");}catch(Exception e){throw new IOException(e);}finally{if(t!=null)t.close();temperatureConnection=null;}
                    }
                    public RecipeControls.Outcome set(String kind,int target,String id)throws IOException{
                        JSONObject r;try{
                            if(!recipeOperation.permits(temperatureAllowed))throw new IOException("Recipe interrupted");
                            if(kind.equals("set_temperature")){try(TemperatureControlTransport t=new TemperatureControlTransport(pairing.pin)){temperatureConnection=t;t.connect(pairing.host,9444,pairing.token);if(!epoch[0].equals(t.capabilities().getString("epoch"))||!recipeOperation.permits(temperatureAllowed))throw new IOException("Control session changed or app paused");r=t.setTemperature(id,epoch[0],target);}}
                            else if(kind.equals("set_yield")){try(YieldControlTransport t=new YieldControlTransport(pairing.pin)){yieldConnection=t;t.connect(pairing.host,9444,pairing.token);if(!epoch[0].equals(t.capabilities().getString("epoch"))||!recipeOperation.permits(temperatureAllowed))throw new IOException("Control session changed or app paused");r=t.setYield(id,epoch[0],target);}}
                            else{try(DoseControlTransport t=new DoseControlTransport(pairing.pin)){doseConnection=t;t.connect(pairing.host,9444,pairing.token);if(!epoch[0].equals(t.capabilities().getString("epoch"))||!recipeOperation.permits(temperatureAllowed))throw new IOException("Control session changed or app paused");r=t.setDoseForRecipe(id,epoch[0],target);}}
                            String status=r.getString("status");getPreferences(0).edit().putString("recipe_last_step_result",r.optString("message",status)).commit();safeDiagnostic("recipe_step_result",kind+" status="+status+" detail="+r.optString("message",""));String key=kind.equals("set_temperature")?"celsius":kind.equals("set_yield")?"grams":"dose_raw";
                            return new RecipeControls.Outcome(status,r.optInt(key,-1),status.equals("verified")||status.equals("unchanged"),status.equals("verified"),r.optInt("celsius",-1),r.optInt("yield_raw",-1)/10,r.optInt("dose_raw",-1));
                        }catch(Exception e){throw new IOException(e);}finally{temperatureConnection=null;yieldConnection=null;doseConnection=null;}
                    }
                };
                RecipeControls.Progress progress=RecipeControls.apply(plan,journal,transport);
                if(progress.complete&&!recipePIMode.equals("keep")){
                    recipeControlNote("Step 4 of 4 · Pre-infusion: "+(recipePIMode.equals("on")?"On":"Off"));
                    RecipePreinfusion.apply(progress,recipePIMode,recipePIExpected[0],recipePITransport(pairing,epoch[0]),new RecipePreinfusion.Journal(){
                        public void before(String id,boolean target,JSONObject expected)throws Exception{if(!getPreferences(0).edit().putString("recipe_step","set_preinfusion").putString("recipe_request_id",id).putString("pi_request_id",id).putString("pi_epoch",epoch[0]).putString("pi_host",pairing.host).putString("pi_pin",pairing.pin).putBoolean("pi_target",target).putString("pi_expected",expected.toString()).commit())throw new IOException("Cannot save recipe pre-infusion progress");}
                        public void confirmed(String id)throws Exception{/* Completion is committed together below. */}
                    });
                    finishRecipePIJournal();
                    runOnUiThread(()->{if(preInfusionLabel!=null)preInfusionLabel.setText("Pre-infusion "+recipePIMode+" · verified via recipe");});
                }
                try{RecipeHomeCompletion.apply(progress,()->{if(homeAvailable[0]){recipeControlNote("Finishing · Home appearance");applyHomeAppearance(recipeHome);}else homeNote("Home appearance unavailable on this service");});}catch(Exception appearanceError){homeNote("Home appearance not confirmed · check Home appearance");safeDiagnostic("home_appearance",appearanceError.getMessage());}
                if(progress.complete && !quickPin.isEmpty()){
                    if(returning && !getPreferences(0).edit().remove("quick_base_"+quickPin).commit())
                        throw new IOException("Could not finish Reset");
                    runOnUiThread(()->{quickRetryRequired=false;quickRestore.connected(false);
                        if(returning)quickBase=null;});
                }
                recipeControlNote(progress.complete?(recipeTotal==4?"Recipe verified · temperature, yield, dose and pre-infusion · Home screen":"Recipe verified · temperature, yield and dose · pre-infusion left unchanged · Home screen"):RecipeResultText.stopped(progress.completed,recipeTotal,progress.stoppedAt,getPreferences(0).getString("recipe_last_step_result","Check the machine before continuing")));
            }catch(Exception e){safeDiagnostic("recipe_apply",e.getMessage());recipeControlNote(pendingRecipe()?(done[0]==3&&!recipePIMode.equals("keep")?"Temperature, yield and dose applied · pre-infusion needs checking": "Recipe stopped · "+getPreferences(0).getInt("recipe_completed",0)+" of"+recipeTotal+" verified · "+e.getMessage()):"Recipe settings not applied · "+e.getMessage());}
            finally{temperatureBusy.set(false);runOnUiThread(()->{recipeOperation.finish();if(recipeProgress!=null)recipeProgress.dismiss();updateTemperatureDisplay();updateYieldDisplay();updateDoseDisplay();boolean resume=recordAction.complete(!pendingRecipe()&&getPreferences(0).getString("recipe_control_note","").startsWith("Recipe verified"),foreground);refreshCompact();if(resume){quickReconnectPin=returning?"":quickPin;toast("Recipe settings verified · reconnecting recording");startRecording();}});}
        });
    }
    private void recipeResultDialog(String detail){runOnUiThread(()->{if(!temperatureAllowed||isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Recipe result").setMessage(detail+"\n\nNo command will be resent. Check temperature, yield, dose and pre-infusion before clearing this result.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->{getPreferences(0).edit().remove("recipe_pending").remove("recipe_request_id").remove("recipe_step").remove("pi_request_id").remove("pi_epoch").remove("pi_host").remove("pi_pin").remove("pi_target").remove("pi_expected").commit();recipeControlNote("Previous recipe result cleared after machine check");}).show();});}
    private void checkRecipeResult(){
        if(!pendingRecipe()){LightDialogs.builder(this).setTitle("Recipe result").setMessage(getPreferences(0).getString("recipe_control_note","No recipe settings update requested.")).setPositiveButton("Close",null).show();return;}
        if(!temperatureAllowed||!temperatureBusy.compareAndSet(false,true)){toast("Wait for the current settings operation to finish");return;}
        temperatureWorker.execute(()->{
            try{
                SecurePairing pairing=new SecureLinkCredentials(this).load();String id=getPreferences(0).getString("recipe_request_id","");
                if(!pairing.host.equals(getPreferences(0).getString("recipe_host",""))||!pairing.pin.equals(getPreferences(0).getString("recipe_pin","")))throw new IOException("Pairing differs from pending recipe");
                if(id.isEmpty()){recipeResultDialog(getPreferences(0).getInt("recipe_completed",0)+" of"+getPreferences(0).getInt("recipe_total",3)+" steps were verified. Remaining steps will not resume automatically.");return;}
                String kind=getPreferences(0).getString("recipe_step",""),epoch=getPreferences(0).getString("recipe_epoch","");JSONObject r;
                if(kind.equals("set_temperature")){try(TemperatureControlTransport t=new TemperatureControlTransport(pairing.pin)){temperatureConnection=t;if(!temperatureAllowed)throw new IOException("App paused");t.connect(pairing.host,9444,pairing.token);t.capabilities();r=t.result(id,epoch);}}
                else if(kind.equals("set_yield")){try(YieldControlTransport t=new YieldControlTransport(pairing.pin)){yieldConnection=t;if(!temperatureAllowed)throw new IOException("App paused");t.connect(pairing.host,9444,pairing.token);t.capabilities();r=t.result(id,epoch);}}
                else if(kind.equals("set_dose")){try(DoseControlTransport t=new DoseControlTransport(pairing.pin)){doseConnection=t;if(!temperatureAllowed)throw new IOException("App paused");t.connect(pairing.host,9444,pairing.token);t.capabilities();r=t.result(id,epoch);}}
                else if(kind.equals("set_preinfusion")){try(PreinfusionControlTransport t=new PreinfusionControlTransport(pairing.pin)){piConnection=t;if(!temperatureAllowed)throw new IOException("App paused");t.connect(pairing.host,9444,pairing.token);t.capabilities();r=t.exchange(PreinfusionState.result(id,epoch));}JSONObject got=r.optJSONObject("preinfusion");if(r.optString("status").equals("verified")||r.optString("status").equals("unchanged")){if(got==null||got.getBoolean("enabled")!=getPreferences(0).getBoolean("pi_target",!got.getBoolean("enabled"))||!PreinfusionState.sameSettings(got,new JSONObject(getPreferences(0).getString("pi_expected","{}")))||!got.optBoolean("saved_match")||!got.optBoolean("settings_preserved")||(r.optString("status").equals("verified")&&!got.optBoolean("native_reply")))throw new IOException("Pre-infusion result differs from requested recipe");}}
                else throw new IOException("Unknown recipe step");
                String outcome=r.getString("status");if(kind.equals("set_dose")&&(outcome.equals("verified")||outcome.equals("unchanged"))&&!r.optBoolean("home_verified"))outcome="settings verified; Home return not verified";if(outcome.equals("pending")){recipeControlNote("Recipe step still running · tap to check again");return;}
                recipeResultDialog((outcome.equals("verified")||outcome.equals("unchanged"))?"Last "+kind.replace("set_","")+" result: "+outcome+". "+r.optString("message","")+"\nRemaining steps were not resumed.":RecipeResultText.stopped(getPreferences(0).getInt("recipe_completed",0),getPreferences(0).getInt("recipe_total",3),kind,r.optString("message",outcome)));
            }catch(Exception e){recipeResultDialog("Recipe result unavailable. Check all three displayed settings.");}
            finally{temperatureConnection=null;yieldConnection=null;doseConnection=null;piConnection=null;temperatureBusy.set(false);}
        });
    }
    private boolean setupReconnectPending;
    private void reconnectAfterSetup(){
        if(!setupReconnectPending||!foreground||currentPage!=0)return;
        setupReconnectPending=false;
        if(!running.get()&&!busy.get())startRecording();
    }
    protected void onResume(){super.onResume();foreground=true;dashboardHandler.removeCallbacks(dashboardTick);dashboardHandler.post(dashboardTick);temperatureAllowed=true;UpdateNotices.onAppOpen(this);waterHandler.removeCallbacks(waterRefresh);waterHandler.post(waterRefresh);new Handler(Looper.getMainLooper()).post(this::reconnectAfterSetup);}
    protected void onPause(){cancelElectricalProbe();recordAction.cancel();recipeOperation.interrupt();if(recipeProgress!=null)recipeProgress.dismiss();temperatureAllowed=false;TemperatureControlTransport control=temperatureConnection;if(control!=null)control.close();YieldControlTransport yield=yieldConnection;if(yield!=null)yield.close();DoseControlTransport dose=doseConnection;if(dose!=null)dose.close();HomeControlTransport home=homeConnection;if(home!=null)home.close();PreinfusionControlTransport pi=piConnection;if(pi!=null)pi.close();foreground=false;waterHandler.removeCallbacks(waterRefresh);renderWater();if(retryPending)disconnect();dismissCupReminder();dashboardHandler.removeCallbacks(dashboardTick);if(replay!=null)replay.pause();super.onPause();}
    private void startRecording(){
        if(previewMode){toast("Preview only");return;}
        if(machineMaintenanceActive){toast("Machine maintenance is in progress");return;}
        cancelElectricalProbe();
        if(recordAction.active()){toast("Wait for the settings change to finish");return;}
        if(blockDuringRecipe())return;
        if(busy.get()||syncing.get()||temperatureBusy.get()) {toast("Wait for the current operation to finish");return;}
        if(!new SecureLinkCredentials(this).configured()){
            LightDialogs.builder(this).setTitle("Set up Companion on your Meraki?")
                .setMessage("Companion needs a small service installed on your Meraki to show live readings and record shots. It takes about 30 seconds, and you can remove it any time from Machine connection.")
                .setPositiveButton("Set up now",(d,w)->openPhoneSetup())
                .setNegativeButton("Not now",null).show();
            return;
        }
        if(getPreferences(0).getString("host","").isEmpty()){machineAddress();return;}
        cancelRecovery();recovery.reset(true);connectionRequested=true;startRecordingAttempt();
    }
    private void startRecordingAttempt(){
        if(syncing.get()){cancelRecovery();show(false);status.setText("Recovery paused for forum sync. Tap Connect when finished.");return;}
        if(!connectionRequested||!foreground||!busy.compareAndSet(false,true))return;retryPending=false;final int generation=connectionGeneration;final boolean recovering=recovery.attempts()>0;running.set(true);String host=ip.getText().toString().trim();try{host=MachineAddress.privateIpv4(host);}catch(Exception e){running.set(false);busy.set(false);connectionRequested=false;toast(e.getMessage());return;}final JSONObject recordingRecipe=selectedRecipe==null?null:new JSONObject();if(recordingRecipe!=null)try{for(Iterator<String> keys=selectedRecipe.keys();keys.hasNext();){String k=keys.next();if(!k.equals("record_background")&&!k.equals("record_photo"))recordingRecipe.put(k,selectedRecipe.get(k));}}catch(Exception e){toast("Could not attach recipe");}
        JSONObject bagAtConnection=null;try{if(recordingRecipe!=null)bagAtConnection=new BagStore(getFilesDir()).find(recordingRecipe.optString("bag_id"));}catch(Exception e){toast("Bag age unavailable; recording will continue");}final JSONObject recordingBag=bagAtConnection;

        heldDose.clear();verifiedStockGeneration=-1;stockPin="";recordSample=null;recordSampleAt=0;recordDisplayWeight=null;recordState=Recorder.State.WAITING;recordStart=Double.NaN;recordGrindElapsed=Double.NaN;recordSettledDose=Double.NaN;recordBrewSeconds=Double.NaN;recordStoppedShot=null;recordConnectionMessage="";recordReferenceKey="";savedRecordMessage="";waterReceivedAt=0;renderWater();final String target=host;getPreferences(0).edit().putString("host",host).apply();live=new JSONArray();graphExpanded=false;chart.data(live);weight.setText("— g");scaleLabel.setText("Scale");detail.setText("Preparing verified ARM recording");synchronized(this){captures.clear();}getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);connect.setEnabled(false);stop.setEnabled(true);ip.setEnabled(false);status.setText("Connecting & verifying");workflowStatus.setText("Waiting for samples");refreshCompact();
        worker.execute(()->{
            final boolean[] graphFrozen={false};
            final RecordScaleState recordScale=new RecordScaleState();
            final WaterLowState waterState=new WaterLowState();
            final TankMissingState tankState=new TankMissingState();
            final SteamReminderState steamState=new SteamReminderState();
            final CupReminderState cupState=new CupReminderState();if(recovering)cupState.skipInitialReminder();
            Recorder recorder=new Recorder(new Recorder.Listener(){
                public void backflush(){saveDetectedBackflush("settled");}
                public void groupFlush(Sample start,double seconds,double ml){
                    try{maintenance.logSession("group_flush",seconds,ml,Instant.parse(start.utc));}
                    catch(Exception e){throw new IllegalStateException("Group flush save failed",e);}
                }
                public void startSkipped(String reason){safeDiagnostic("brew_start_skipped",reason);runOnUiThread(()->{if(lastResult!=null)lastResult.setText(reason+". Recording stays connected for the next shot.");});}public void ground(GrindWorkflow.Result g){try{store.append("grinder-events.jsonl",JsonStore.grind(g));usage.grind(JsonStore.grind(g),recordingBag);recordScale.finished(g.settledDose);}catch(Exception e){throw new RuntimeException("Grind save failed",e);}}public void saved(Recorder.Shot s){try{JSONObject o=JsonStore.shot(s);ShotContext.attach(o,recordingRecipe,recordingBag,java.time.ZoneId.systemDefault());
                    // Recorder callbacks run on the recording worker. Persist before it exits,
                    // including abort() during Activity destruction.
                    addShot(o);
                    diagnostic("shot_saved",s.complete?"complete":s.gaps.isEmpty()?"incomplete":"gapped");
                    runOnUiThread(()->{if(isDestroyed()||isFinishing())return;savedRecordMessage=ShotAssessment.savedResult(o);dashboardSaved=o;refreshCompact();});
                }catch(Exception e){throw new RuntimeException("Shot save failed",e);}}public void stopped(Recorder.Shot s){graphFrozen[0]=true;try{JSONObject ended=JsonStore.shot(s);runOnUiThread(()->{recordStoppedShot=ended;if(chart!=null)chart.shot(ended);});}catch(Exception e){safeDiagnostic("graph_stop",e.toString());}scheduleCapture(s.samples.get(0).utc);}},0.75);String exit="Disconnected";Throwable failure=null;
            try{log="session-"+System.currentTimeMillis()+".jsonl";store.pruneSessions(log);
                SecurePairing pairing;
                try {
                    pairing = new SecureLinkCredentials(MainActivity.this).load();
                } catch (Exception credentialError) {
                    throw new IOException("Stored pairing could not be read. Pair Secure Link again in Tools.");
                }
                pairing.requireHost(target);
                secureConnection = new SecureRecorderTransport(pairing.pin);
                if (!running.get()) return;
                secureConnection.connect(target, pairing.port, pairing.token);
                diagnostic("secure_transport", "certificate verified; awaiting recorder identity");
                runOnUiThread(() -> {
                    if (generation == connectionGeneration && running.get() && !recovering) {
                        status.setText("VERIFYING SECURE RECORDER");
                    }
                });
                final WaterSessions sessions=new WaterSessions();
                final double[] previousUptime={Double.NaN};
                SecureArmStream.Sink streamSink=new SecureArmStream.Sink(){
                    public void verifiedStockRecorder(){verifiedStockGeneration=generation;}
                    public void metadata(JSONObject metadata)throws Exception{metadata.put("transport","paired_tls");UpdateNotices.machineBuild(MainActivity.this,metadata.optString("display_build"));store.append(log,metadata);diagnostic("arm_stream_started","500 ms display-cache sampling; acknowledged storage on phone");}
                    public void sample(Sample s,JSONObject nativeRow)throws Exception{
                        if(!running.get())throw new IOException("Disconnected");
                        JSONObject raw=JsonStore.sample(s).put("source","arm_display_cache").put("native_seq",nativeRow.getLong("seq")).put("native_read_duration_ns",nativeRow.getLong("read_duration_ns")).put("native_gap_ns",nativeRow.getLong("gap_ns")).put("raw_preferences",nativeRow.getJSONArray("preferences")).put("native_delivery_queue_ns",nativeRow.optLong("delivery_queue_ns",0)).put("previous_phone_delivery_ns",nativeRow.optLong("previous_phone_delivery_ns",0)).put("previous_phone_processing_ns",nativeRow.optLong("previous_phone_processing_ns",0)).put("phone_interarrival_ns",nativeRow.optLong("phone_interarrival_ns",0)).put("previous_ack_wait_ns",nativeRow.optLong("previous_ack_wait_ns",0)).put("water_low",WaterLowState.low(s.registers));
                        store.appendSession(log,raw);
                    }
                    public void afterAcknowledged(Sample s,JSONObject nativeRow)throws Exception{
                        JSONObject raw=JsonStore.sample(s).put("water_low",WaterLowState.low(s.registers));
                        try { sessions.accept(s, maintenance); } catch(Exception err){safeDiagnostic("water_session_failed",err.toString());}
                        try { maintenance.observeFlowFault(s,pairing.pin); } catch(Exception err){safeDiagnostic("flow_fault_history_failed",err.toString());}
                        int waterEvent=waterState.accept(s.registers);
                        if(waterEvent!=0)store.append("diagnostics.jsonl",new JSONObject().put("utc",s.utc).put("event",waterEvent>0?"water_low":"water_low_cleared").put("uptime",s.uptime).put("session",log));
                        int tankEvent=tankState.accept(s.registers);
                        if(tankEvent!=0)store.append("diagnostics.jsonl",new JSONObject().put("utc",s.utc)
                            .put("event",tankEvent>0?"tank_removed":"tank_replaced").put("uptime",s.uptime).put("session",log));
                        final long receivedAt=SystemClock.elapsedRealtime();final long queuedMs=nativeRow.optLong("delivery_queue_ns",0)/1000000;
                    if(Double.isFinite(previousUptime[0])&&s.uptime-previousUptime[0]>0.75){store.append("diagnostics.jsonl",new JSONObject().put("utc",Instant.now().toString()).put("event","sampling_gap").put("before_uptime",previousUptime[0]).put("after_uptime",s.uptime).put("duration_s",s.uptime-previousUptime[0]).put("native_read_duration_ms",nativeRow.getLong("read_duration_ns")/1e6).put("session",log));}
                    Recorder.State before=recorder.state;recorder.accept(s);boolean newShot=recorder.state==Recorder.State.RECORDING&&before!=Recorder.State.RECORDING;if(newShot)graphFrozen[0]=false;final boolean drawLive=!graphFrozen[0]&&s.active&&recorder.state==Recorder.State.RECORDING;final double observedBrewStart=recorder.startTime();
                    final double observedGrindElapsed=recorder.grindElapsed(),observedSettledDose=recorder.settledDose(),observedBrewSeconds=recorder.stoppedSeconds();previousUptime[0]=s.uptime;final boolean steaming=s.registers[24]==1||(s.registers[33]&0x4000)!=0;final boolean steamPrompt=steamState.accept(s.uptime,steaming,GrindWorkflow.grinding(s)||s.active);final CupReminderState.Prompt cupPrompt=cupState.accept(recorder.state==Recorder.State.READY,GrindWorkflow.grinding(s),s.active);
                    final RecordScaleState.Display scaleDisplay=recordScale.accept(s,recorder.state,steaming);
                    String state=(GrindWorkflow.grinding(s)?"GRINDING":recorder.state==Recorder.State.TARING?"WAITING FOR TARE":recorder.state.toString())+(recorder.hasGaps()?" · DATA GAP":"");
                    final Recorder.State frameState=recorder.state;
                    runOnUiThread(()->{if(generation!=connectionGeneration||!running.get())return;lastWaterLow=WaterLowState.low(s.registers);lastTankMissing=WaterLowState.tankMissing(s.registers);waterReceivedAt=queuedMs>=3000?0:receivedAt;observeHeat(s,pairing.pin);flowFault=s.noWaterFlow();recordSample=s;recordState=frameState;recordSampleAt=Math.max(1,receivedAt-Math.max(0,queuedMs));quickSample(pairing.pin);updateBoiler();recordDisplayWeight=scaleDisplay.weight;recordDisplayLabel=scaleDisplay.label;recordDisplayMessage=scaleDisplay.message;recordStart=observedBrewStart;recordGrindElapsed=observedGrindElapsed;recordSettledDose=observedSettledDose;recordBrewSeconds=observedBrewSeconds;if(GrindWorkflow.grinding(s)||s.active||steaming)workflowReminder="";else if(steamPrompt)showCupReminder(CupReminderState.Prompt.STEAM);else if(cupPrompt!=CupReminderState.Prompt.NONE)showCupReminder(cupPrompt);if(newShot){live=new JSONArray();recordStoppedShot=null;if(chart instanceof RecordChart)((RecordChart)chart).start(observedBrewStart);}if(drawLive)live.put(raw);if(live.length()>400){JSONArray tail=new JSONArray();for(int i=live.length()-400;i<live.length();i++)tail.put(live.opt(i));live=tail;}if(detail!=null)detail.setText(RecordPresentation.observed(s));if(preInfusionLabel!=null)preInfusionLabel.setText(PreInfusionDisplay.summary(raw.optJSONObject("preferences")));if(drawLive&&chart!=null)chart.data(live);renderWater();});
                    }
                };
                new SecureArmStream(secureConnection).run(streamSink);
            }catch(Exception e){if(running.get()){failure=e;safeDiagnostic("recording_connection_failure",e.getClass().getSimpleName()+": "+String.valueOf(e.getMessage()));exit=ConnectionRecovery.message(e);}else exit="Disconnected";}
            finally{
                try{recorder.abort(exit);diagnostic("stopped",exit);}catch(Exception e){failure=new IOException("Could not save the interrupted recording",e);exit+="; saving incomplete record failed";}SecureRecorderTransport secure=secureConnection;if(secure!=null)secure.close();secureConnection=null;running.set(false);busy.set(false);final String message=exit;final Throwable endedFailure=failure;runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                if(generation!=connectionGeneration){if(!busy.get()&&!connectionRequested){show(false);status.setText("Disconnected");}return;}
                dismissCupReminder();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                int delay=recovery.nextDelaySeconds(endedFailure,connectionRequested,foreground);
                retryPending=delay>0;if(!retryPending)connectionRequested=false;
                recordConnectionMessage=retryPending?message+" Retry "+recovery.attempts()+"/"+recovery.limit()+" in "+delay+" seconds. Tap Cancel to stop retrying.":message;
                show(false);
                status.setText(retryPending?WAKING_MACHINE:message+(endedFailure!=null?"\nAutomatic recovery stopped. Tap Reconnect when ready.":""));
                if(retryPending)recoveryHandler.postDelayed(()->{if(generation==connectionGeneration&&connectionRequested&&foreground&&!busy.get())startRecordingAttempt();},delay*1000L);
            });}
        });
    }

    
    private void saveDetectedBackflush(String reason) {
        try {
            maintenance.logDetectedBackflush(1);
        } catch (Exception error) {
            safeDiagnostic("backflush_log_failed", error.toString());
            return;
        }
        safeDiagnostic("backflush_detected", reason);
    }

    private void openPhoneSetup(){if(pairingAllowed())startActivityForResult(new Intent(this,PhoneSetupActivity.class).putExtra("scenario",BuildConfig.DEBUG?getIntent().getStringExtra("scenario"):""),7812);}
    private MachineMaintenance machineMaintenance;
    private MachineMaintenance machineMaintenance(){if(machineMaintenance==null)machineMaintenance=new MachineMaintenance(this);return machineMaintenance;}
    private void machineConnectionSettings(){
        ToolsSheet sheet=new ToolsSheet(this,"Machine connection",this::toolsMenu,false);
        if(!new SecureLinkCredentials(this).configured()&&!RemovalScreen.pending(this))
            sheet.statusLine("No Meraki set up yet. Tap Set up your Meraki to start.");
        String machine=UpdateNotices.prefs(this).getString("machine_build","");
        boolean connected=running.get() && (recordFresh() || verifiedStockGeneration==connectionGeneration);
        sheet.footer((connected?"Connected":"Not connected")+" · "+
                (machine.isEmpty()?"Display version unknown":"Meraki display "+machine),MUTED,null);
        showElectrical(sheet);
        sheet.row("Set up your Meraki","Install from this phone",false,()->connectionAction(this::openPhoneSetup));
        sheet.row("Pair this phone","",true,()->connectionAction(this::phonePairingChooser));
        sheet.row("Machine address","",false,()->connectionAction(this::machineAddress));
        sheet.row("Machine software",machineMaintenance().summary(),false,()->machineMaintenance().check());
        sheet.footer(RemovalScreen.pending(this)?"Resume Companion removal":"Remove Companion from the machine",CompanionPalette.DANGER,()->new RemovalScreen(this).show());
        try{
            boolean undo=usage.canUndoReset();
            sheet.footer(undo?"Undo machine reset":"Replaced your machine?",MUTED,
                    ()->{if(undo)changeMachinePeriod(true);else confirmMachineReset(false);});
        }catch(Exception e){sheet.footer("Machine counts unavailable",MUTED,null);}
        sheet.footer("Forget pairing",CompanionPalette.DANGER,()->connectionAction(()->LightDialogs.builder(this)
                .setTitle("Forget machine pairing?").setMessage("Your shots and recipes stay on this phone. Secure Link will require pairing again.")
                .setNegativeButton("Cancel",null).setPositiveButton("Forget",(d,w)->{
                    try{
                        new SecureLinkCredentials(this).clear();
                        UpdateNotices.prefs(this).edit().remove("machine_build").apply();
                        show(false);
                    }catch(Exception e){toast("Could not forget pairing");}
                }).show()));
        sheet.show();
    }
    private void phonePairingChooser(){
        ToolsSheet sheet=new ToolsSheet(this,"Pair this phone",this::machineConnectionSettings,false);
        sheet.row("Pair with this machine","Verify and replace saved pairing",false,()->startActivityForResult(new Intent(this,PhoneSetupActivity.class).putExtra("pair_only",true),7812));
        sheet.row("Scan code","",false,()->qrPairing().scan());
        sheet.row("Import pairing file","",false,()->qrPairing().importFile());
        sheet.show();
    }
    private void connectionAction(Runnable action){
        if(pairingAllowed())action.run();
        else toast("Disconnect recording and finish the current update before changing machine connection");
    }
    private void confirmMachineReset(boolean detected){
        String title=detected?"This looks like a different Meraki. Start counts fresh?":"Start counts for a new machine?";
        ToolsSheet sheet=new ToolsSheet(this,title,null,false);
        sheet.footer("Shot and grind counts start at 0 from today. Your journal, shots and recipes are kept. The old totals are saved as 'Previous machine'.",FG,null);
        sheet.actions("Cancel",()->{}, "Start fresh",()->changeMachinePeriod(false));
        sheet.show();
    }
    private void changeMachinePeriod(boolean undo){
        try{
            usage.changePeriod(undo);
            if(currentPage==0 || currentPage==1 || currentPage==4)showPage(currentPage);
            toast(undo?"Previous machine counts restored":"New machine counts started");
        }catch(Exception e){toast("Could not change machine counts: "+e.getMessage());}
    }

    private void rememberPairedMachine(boolean prompt){
        try{
            SecureLinkCredentials credentials=new SecureLinkCredentials(this);
            if(!credentials.configured())return;
            String identity=credentials.load().pin;
            SharedPreferences prefs=getSharedPreferences("machine_period_identity",MODE_PRIVATE);
            String last=prefs.getString("last","");
            if(last.equals(identity))return;
            if(!last.isEmpty())UpdateNotices.prefs(this).edit().remove("machine_build").apply();
            if(prefs.edit().putString("last",identity).commit() && prompt && !last.isEmpty())confirmMachineReset(true);
        }catch(Exception ignored){/* Pairing remains available through Machine connection. */}
    }
    private void machineAddress(){EditText address=new EditText(this);address.setSingleLine();address.setText(getPreferences(0).getString("host",""));address.setInputType(android.text.InputType.TYPE_CLASS_PHONE);AlertDialog dialog=LightDialogs.builder(this).setTitle("Machine address").setView(address).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{try{String host=MachineAddress.privateIpv4(address.getText().toString().trim());getPreferences(0).edit().putString("host",host).apply();dialog.dismiss();show(false);}catch(Exception e){address.setError(e.getMessage());}}));dialog.show();}
    private void securePairingDialog(){
        SecureLinkCredentials credentials=new SecureLinkCredentials(this);SecurePairing prior=null;
        if(credentials.configured())try{prior=credentials.load();}catch(Exception e){toast("Stored pairing cannot be read; enter a new pairing");}
        final SecurePairing saved=prior;
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(8),dp(18),dp(8));
        form.addView(text("Wake your Meraki and use the same home Wi-Fi. An installed Secure Link 0.2.0 service starts with the machine. For easiest setup use the settings gear > Machine connection > Pair this phone > Scan code or Import pairing file. This manual form accepts the full phone-pairing.json block below, or a fingerprint and key. Machine screenshots are not yet available over Secure Link.",13,MUTED));
        EditText hostField=new EditText(this);hostField.setSingleLine(true);hostField.setHint("Meraki IP address");hostField.setText(saved==null?getPreferences(0).getString("host",""):saved.host);form.addView(hostField);
        EditText fingerprint=new EditText(this);fingerprint.setHint("Certificate fingerprint (64 characters)");fingerprint.setText(saved==null?"":saved.pin);fingerprint.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);fingerprint.setSaveEnabled(false);form.addView(fingerprint);
        EditText keyField=new EditText(this);keyField.setSingleLine(true);keyField.setHint(saved==null?"Pairing key":"Leave blank to keep saved key");keyField.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);keyField.setSaveEnabled(false);keyField.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);form.addView(keyField);
        EditText pairingBlock=new EditText(this);pairingBlock.setHint("Optional: paste complete phone-pairing.json");pairingBlock.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);pairingBlock.setMinLines(2);pairingBlock.setMaxLines(4);pairingBlock.setSaveEnabled(false);pairingBlock.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);form.addView(pairingBlock);
        form.addView(text("The pairing block contains a secret. Do not share it or use device-private.json. Pasting a block replaces both values above when saved.",12,MUTED));
        TextView error=text("",12,CompanionPalette.ACCENT);form.addView(error);
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        AlertDialog dialog=LightDialogs.builder(this).setTitle("Pair Secure Link").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save pairing",null).create();
        dialog.setOnShowListener(d->{dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{String entered=keyField.getText().toString().trim();if(entered.isEmpty()&&saved!=null)entered=saved.token;
                String block=pairingBlock.getText().toString().trim();
                SecurePairing pairing=block.isEmpty()?new SecurePairing(hostField.getText().toString().trim(),fingerprint.getText().toString().trim(),entered):SecurePairing.fromPhoneFile(hostField.getText().toString().trim(),block);
                credentials.save(pairing);getPreferences(0).edit().putString("host",pairing.host).apply();keyField.setText("");pairingBlock.setText("");dialog.dismiss();show(false);toast("Pairing saved. Tap Reconnect to verify and record.");rememberPairedMachine(true);
            }catch(Exception e){error.setText("Could not save pairing. Check the address and phone-pairing.json block, or both 64-character values.");}
        });});
        dialog.setOnDismissListener(d->{keyField.setText("");pairingBlock.setText("");});dialog.show();
    }

    private void dismissCupReminder(){workflowReminder="";renderWater();}
    private void renderRecordAnimation(boolean fresh){
        if(recordAnimation==null)return;String kind="";
        if(fresh&&recordSample!=null){if(recordSample.registers[24]==1||(recordSample.registers[33]&0x4000)!=0)kind="steam";else if(GrindWorkflow.grinding(recordSample))kind="dose";else if(recordSample.active||recordState==Recorder.State.TARING||recordState==Recorder.State.SETTLING)kind="brew";else kind=workflowReminder;
        if(!kind.isEmpty()&&!getPreferences(0).getBoolean("record_animation_"+kind,false))kind="";}
        recordAnimation.setVisibility(kind.isEmpty()?View.GONE:View.VISIBLE);recordAnimation.show(kind,!kind.isEmpty()&&foreground);
    }
    private void showCupReminder(CupReminderState.Prompt prompt){
        boolean brew=prompt==CupReminderState.Prompt.BREW;boolean steam=prompt==CupReminderState.Prompt.STEAM;
        String key=steam?"record_animation_steam":brew?"record_animation_brew":"record_animation_dose";
        if(!steam||!foreground||!running.get()||isFinishing()||!getPreferences(0).getBoolean("steam_reminder",getPreferences(0).getBoolean(key,false)))return;
        workflowReminder=steam?"steam":brew?"brew":"dose";
    }

    private void safeDiagnostic(String event,String reason){try{diagnostic(event,reason);}catch(Exception ignored){}}
    private void scheduleCapture(String id) {
        try {
            attachCapture(id, new JSONObject().put("status", "unavailable")
                    .put("reason", "Machine screenshots are not yet supported over Secure Link."));
        } catch (Exception error) {
            safeDiagnostic("screen_save_failed", error.toString());
        }
    }
    private synchronized void attachCapture(String id,JSONObject capture)throws Exception{
        JSONArray next=new JSONArray(shots.toString());for(int i=0;i<next.length();i++){JSONObject shot=next.getJSONObject(i);if(id.equals(shot.optString("start_utc"))){shot.put("screen_capture",capture);store.save(next);shots=next;return;}}captures.put(id,capture);
    }
    private void editNotes(String id){
        if(busy.get()){toast("Disconnect before editing notes");return;}
        String existing="";for(int i=0;i<shots.length();i++)if(id.equals(shots.optJSONObject(i).optString("start_utc")))existing=shots.optJSONObject(i).optString("notes");
        EditText input=new EditText(this);input.setTypeface(face);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setMinLines(4);input.setHint("Taste, beans, puck prep, what to change next time…");input.setText(existing);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8000)});
        LightDialogs.builder(this).setTitle("Shot notes").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{String note=input.getText().toString();worker.execute(()->{try{saveNotes(id,note);runOnUiThread(()->show(true));}catch(Exception e){toast("Notes could not be saved");}});}).show();
    }
    private synchronized void saveNotes(String id,String note)throws Exception{JSONArray next=new JSONArray(shots.toString());for(int i=0;i<next.length();i++)if(id.equals(next.getJSONObject(i).optString("start_utc")))next.getJSONObject(i).put("notes",note);store.save(next);shots=next;}
    private void showCapture(JSONObject capture){try{byte[] png=java.util.Base64.getDecoder().decode(capture.getString("png_base64"));android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(png,0,png.length);if(bitmap==null)throw new IOException("Invalid PNG");RoundCaptureView image=new RoundCaptureView(this,bitmap);LightDialogs.builder(this).setTitle("Brew screen").setView(image).setPositiveButton("Close",null).show();}catch(Exception e){toast("Screenshot could not be opened");}}

    private void showConnectionError(String message){
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            TextView content=text(message,16,FG);content.setTextIsSelectable(true);content.setPadding(dp(22),dp(16),dp(22),dp(16));
            ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.addView(content);
            LightDialogs.builder(this).setTitle("Forum connection error").setView(scroll).setPositiveButton("Close",null).setNeutralButton("Copy error",(dialog,which)->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("Forum connection error",message));toast("Error copied");
            }).show();
        });
    }
    private void forumControls(){
        ForumCredentials credentials=new ForumCredentials(this);
        body.addView(text(credentials.configured()?"Private sync · "+credentials.username():"Private journal · stored on this phone",12,MUTED));
        if(credentials.configured())actions(body,button(syncing.get()?"Syncing…":"Sync now",this::confirmSync),button("Forum journal",()->openForum(credentials.base())));
        else actions(body,button("Connect forum",this::forumSettings));
        String last=getPreferences(0).getString("last_forum_sync","");
        if(!last.isEmpty()){
            String headline=last.startsWith("Sync complete")?"Last sync complete": "Last sync stopped · see Tools";
            try{String time=last.substring(last.lastIndexOf('\n')+1);headline+=" · "+java.time.ZonedDateTime.ofInstant(Instant.parse(time),java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("MMM d, h:mm a"));}catch(Exception ignored){}
            body.addView(text(headline,11,MUTED));
        }
    }
    private void openForum(String base){try{String url=ForumSync.normalizeBase(base)+"/index.php?my-shot-journal/";startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}catch(Exception e){toast("Could not open forum");}}
    private void forumSettings(){
        if(busy.get()||syncing.get()){toast("Disconnect and finish syncing before changing the connection");return;}
        ForumCredentials credentials=new ForumCredentials(this);
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(20),dp(8),dp(20),dp(8));
        form.addView(text("On the forum, open My Shot Journal and generate a connection key. Paste it below. This is not your forum password.",14,MUTED));
        String savedFingerprint="No saved connection";
        if(credentials.configured()){try{savedFingerprint=ForumSync.fingerprint(credentials.token());}catch(Exception e){savedFingerprint="Saved key could not be read";}}
        TextView fp=text("Saved key fingerprint: "+savedFingerprint,14,FG);fp.setTextIsSelectable(true);form.addView(fp);
        form.addView(text("Compare with the fingerprint in forum connection settings. This identifier is safe to share; it cannot be used as a connection key.",12,MUTED));
        EditText base=new EditText(this);base.setSingleLine();base.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);base.setText(credentials.base());form.addView(base);
        form.addView(button("Open My Shot Journal",()->openForum(base.getText().toString())));
        EditText key=new EditText(this);key.setSingleLine();key.setHint("Paste connection key");key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(key);
        TextView pasted=text("Pasted key fingerprint: —",13,MUTED);pasted.setTextIsSelectable(true);form.addView(pasted);
        key.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){}public void afterTextChanged(android.text.Editable value){try{pasted.setText("Pasted key fingerprint: "+ForumSync.fingerprint(value.toString().trim()));}catch(Exception e){pasted.setText("Pasted key fingerprint: enter a complete key");}}});
        AlertDialog dialog=LightDialogs.builder(this).setTitle("Private journal connection").setView(form).setNegativeButton("Cancel",null).setNeutralButton("Forget connection",(d,w)->{credentials.clear();getPreferences(0).edit().remove("last_forum_sync").apply();show(true);toast("Forgot phone connection. Revoke the key on the forum to disable it there.");}).setPositiveButton("Verify connection",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            final String address,token=key.getText().toString().trim();try{address=ForumSync.normalizeBase(base.getText().toString());ForumSync.validateKey(token);}catch(Exception e){toast(e.getMessage());return;}
            if(!syncing.compareAndSet(false,true))return;dialog.dismiss();toast("Verifying forum account…");
            worker.execute(()->{try{JSONObject who=new ForumSync().whoami(address,token);runOnUiThread(()->{syncing.set(false);if(isFinishing()||isDestroyed())return;LightDialogs.builder(this).setTitle("Connect to "+who.optString("username")+"?").setMessage("Forum: "+address+"\nMember ID: "+who.optInt("user_id")+"\nNo shots have been uploaded yet.").setNegativeButton("Cancel",null).setPositiveButton("Connect",(confirmDialog,which)->{try{credentials.save(address,token,who.optInt("user_id"),who.optString("username"));getPreferences(0).edit().remove("last_forum_sync").apply();show(true);}catch(Exception e){toast("Could not securely save the connection");}}).show();});}catch(Exception e){syncing.set(false);showConnectionError("Connection failed: "+e.getMessage());}});
        }));dialog.show();
    }
    private void confirmSync(){
        if(busy.get()){toast("Disconnect from the machine before syncing");return;}
        if(syncing.get()){toast("Sync is already running");return;}
        ForumCredentials credentials=new ForumCredentials(this);if(!credentials.configured()){forumSettings();return;}
        if(shots.length()==0){toast("No journal entries to upload");return;}
        LightDialogs.builder(this).setTitle("Sync private journal?").setMessage("Upload "+shots.length()+" saved events, including incomplete events, notes and screenshots, to "+credentials.username()+" on "+credentials.base()+"?\n\nExisting entries will be updated. Nothing is posted publicly. Phone deletions do not delete forum copies.").setNegativeButton("Cancel",null).setPositiveButton("Sync",(d,w)->syncForum(credentials)).show();
    }
    private void syncForum(ForumCredentials credentials){
        if(busy.get()||!syncing.compareAndSet(false,true))return;cancelSync=false;
        final JSONArray snapshot;try{snapshot=new JSONArray(shots.toString());}catch(Exception e){syncing.set(false);toast("Could not read journal");return;}
        AlertDialog progress=LightDialogs.builder(this).setTitle("Sync to Rotary Pumpers").setMessage("Checking connection…").setNegativeButton("Stop after current entry",(d,w)->cancelSync=true).setCancelable(false).create();progress.show();
        worker.execute(()->{
            int created=0,updated=0,unchanged=0,done=0;String failure=null;
            try{
                String base=credentials.base(),key=credentials.token();int uid=credentials.uid();ForumSync client=new ForumSync();JSONObject who=client.whoami(base,key);
                if(who.getInt("user_id")!=uid)throw new IOException("Account identity changed. Reconnect before uploading.");
                for(int i=0;i<snapshot.length()&&!cancelSync;i++){
                    Thread.sleep(1100);if(cancelSync)break;final int current=i+1;runOnUiThread(()->progress.setMessage("Uploading entry "+current+" of "+snapshot.length()+"…"));
                    JSONObject shot=snapshot.getJSONObject(i),reply=client.upload(base,key,shot);
                    if(reply.getInt("user_id")!=uid||!shot.getString("start_utc").equals(reply.optString("start_utc")))throw new IOException("Unexpected sync acknowledgement");
                    switch(reply.optString("result")){case "created":created++;break;case "updated":updated++;break;case "unchanged":unchanged++;break;default:throw new IOException("Unexpected upload result");}done++;
                }
            }catch(Exception e){failure=e.getMessage();}
            final String message=(failure!=null?"Sync stopped: "+failure:cancelSync?"Sync stopped by you":"Sync complete")+"\n"+done+" / "+snapshot.length()+" entries confirmed · "+created+" new · "+updated+" updated · "+unchanged+" unchanged"+(done<snapshot.length()?"\nTap Sync again to retry safely.":"");
            getPreferences(0).edit().putString("last_forum_sync",message+"\n"+Instant.now().toString()).apply();syncing.set(false);
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;progress.dismiss();show(true);LightDialogs.builder(this).setTitle("Forum sync").setMessage(message).setPositiveButton("OK",null).show();});
        });
    }

    private void sendToSupport(){if(busy.get()){toast("Disconnect before creating a support ZIP");return;}Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"meraki-support-"+System.currentTimeMillis()+".zip");startActivityForResult(intent,3);}
    private void confirmDelete(String id){if(busy.get()){toast("Disconnect before deleting a shot");return;}LightDialogs.builder(this).setTitle("Delete this shot?").setMessage("Remove this entry from your journal? This cannot be undone here. Raw recording logs are kept.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(dialog,which)->worker.execute(()->{try{deleteShot(id);runOnUiThread(()->show(true));}catch(Exception e){toast("Could not delete shot: "+e.getMessage());}})).show();}
    private synchronized void deleteShot(String id)throws Exception{shots=store.delete(shots,id);}

    private void disconnect(){heldDose.clear();recordAction.cancel();recordSampleAt=0;if(preInfusionLabel!=null)preInfusionLabel.setText("Pre-infusion · tap to read machine settings");cancelRecovery();dismissCupReminder();if(!removalScreenOn)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);running.set(false);waterReceivedAt=0;renderWater();if(connect!=null)connect.setEnabled(!busy.get());if(stop!=null)stop.setEnabled(false);if(status!=null)status.setText(busy.get()?"Disconnecting…":"Disconnected");SecureRecorderTransport secure=secureConnection;if(secure!=null)secure.close();}
    private void diagnostic(String event,String reason)throws Exception{store.append("diagnostics.jsonl",new JSONObject().put("utc",Instant.now().toString()).put("event",event).put("reason",reason));}
    private synchronized void addShot(JSONObject o)throws Exception{CaptureColors.upgradeCapture(o.optJSONObject("screen_capture"));usage.shot(o);String id=o.getString("start_utc");JSONObject cap=captures.remove(id);if(cap!=null)o.put("screen_capture",cap);for(int i=0;i<shots.length();i++)if(id.equals(shots.getJSONObject(i).optString("start_utc")))return;JSONArray next=new JSONArray(shots.toString());next.put(o);List<JSONObject> ordered=new ArrayList<>();for(int i=0;i<next.length();i++)ordered.add(next.getJSONObject(i));ordered.sort(Comparator.comparing(x->x.optString("start_utc")));JSONArray sorted=new JSONArray();for(JSONObject x:ordered)sorted.put(x);store.save(sorted);shots=sorted;}
    private void loadDemo(){if(busy.get()){toast("Disconnect before loading saved recordings");return;}worker.execute(()->{try(InputStream in=getAssets().open("recordings.json")){JSONArray data=new JSONArray(new String(readBounded(in,64*1024*1024),StandardCharsets.UTF_8));for(int i=0;i<data.length();i++)addShot(JsonStore.validateImported(data.getJSONObject(i)).put("demo",true));runOnUiThread(()->show(true));}catch(Exception e){toast("Import failed: "+e.getMessage());}});}
    protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==7812){if(result==RESULT_OK&&new SecureLinkCredentials(this).configured()){show(false);setupReconnectPending=true;new Handler(Looper.getMainLooper()).post(this::reconnectAfterSetup);}return;}if(request==MachineMaintenance.PICK_PACKAGE){if(result==RESULT_OK&&data!=null&&data.getData()!=null)machineMaintenance().selected(data.getData());return;}if(request==8259){if(result==RESULT_OK&&data!=null){try{JSONObject c=ThingJournal.pair(data.getStringExtra(PairingScanActivity.RESULT));getPreferences(0).edit().putString("thing_pair",c.toString()).apply();syncThing();}catch(Exception e){toast("Could not pair: "+e.getMessage());}}return;}if(qrPairing().result(request,result,data))return;if(visualizer().fileResult(request,result,data))return;if(request==8043){recordPhotoResult(result,data);return;}if(request==EXPORT_CHOSEN_SHOTS){
        ArrayList<String> ids=pendingShotExport;
        pendingShotExport=null;
        if(result==RESULT_OK&&data!=null&&data.getData()!=null){
            worker.execute(()->{try{writeChosenShots(data.getData(),ids);}catch(Exception e){toast("Export failed: "+e.getMessage());}});
        }
        return;
    }if(result!=RESULT_OK||data==null||data.getData()==null)return;worker.execute(()->{try{if(request==4){try(InputStream in=getContentResolver().openInputStream(data.getData())){recipes.importText(new String(readBounded(in,RecipeMediaStore.MAX_BACKUP_BYTES),StandardCharsets.UTF_8));}runOnUiThread(this::showRecipes);toast("Recipes imported; existing recipes retained");}else if(request==5){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot open destination");out.write(recipes.exportText().getBytes(StandardCharsets.UTF_8));}toast("Recipe backup saved");}else if(request==3){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot open destination");LogArchive.writeSupport(getFilesDir(),out,JournalBrowse.select(shots,"",0,false),maintenance.events(),BuildConfig.VERSION_NAME,UpdateNotices.prefs(this).getString("machine_build",""));}toast("Support ZIP saved");}else if(request==EXPORT_RECENT_SHOTS){writeRecentShots(data.getData());}else if(request==2){byte[] backupBytes=fullBackup().toString().getBytes(StandardCharsets.UTF_8);if(backupBytes.length>192*1024*1024)throw new IOException("Full backup exceeds supported import size");try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot open backup destination");out.write(backupBytes);}toast("Backup saved");}else if(request==1){importShots(data.getData());}}catch(Exception e){toast("File operation failed: "+e.getMessage());}});}
    private static boolean portableString(String key){
        return key.equals("selected_recipe")||key.equals("bc_grinder_name")||key.equals("bc_method_name")
            ||key.matches("bc_bean_name_[0-9a-fA-F-]{36}")||key.equals("last_thing_sync");
    }
    private JSONObject fullBackup() throws Exception {
        SharedPreferences prefs=getPreferences(0);
        JSONObject options=new JSONObject().put("notices",UpdateNotices.enabled(this));
        for(String key:prefs.getAll().keySet()){
            if(portableString(key))options.put(key,prefs.getString(key,""));
            if(key.matches("record_animation_(dose|brew|steam|enabled)")||key.equals("steam_reminder"))options.put(key,prefs.getBoolean(key,false));
        }
        // Animations are on until the switch is used. Without this line the backup says off.
        options.put("record_animation_enabled",prefs.getBoolean("record_animation_enabled",true));
        ForumCredentials forum=new ForumCredentials(this);
        options.put("forum_base",forum.base()).put("forum_username",forum.username());
        JSONObject thing=new JSONObject(prefs.getString("thing_pair","{}"));
        options.put("thing_host",thing.optString("host",prefs.getString("restored_thing_host","")));
        JSONObject visualizerAccount=new VisualizerVault(this).read("tokens");
        options.put("visualizer_name",visualizerAccount==null?prefs.getString("restored_visualizer_name",""):visualizerAccount.optString("account_name"));
        return JournalBackup.export(getFilesDir(),shots,usage,maintenance,options,prefs.getString("completed_heat_"+heatMachine,null));
    }
    private void restoreOptions(JSONObject backup) throws Exception {
        JSONObject options=backup.getJSONObject("settings");
        SharedPreferences.Editor edit=getPreferences(0).edit();
        for(java.util.Iterator<String> it=options.keys();it.hasNext();){
            String key=it.next();
            if(portableString(key))edit.putString(key,options.getString(key));
            if(key.matches("record_animation_(dose|brew|steam|enabled)")||key.equals("steam_reminder"))edit.putBoolean(key,options.getBoolean(key));
        }
        if(!new ForumCredentials(this).configured())getSharedPreferences("forum_connection",0).edit()
            .putString("base",options.optString("forum_base","https://www.rotarypumpers.com"))
            .putString("username",options.optString("forum_username")).apply();
        edit.putString("restored_thing_host",options.optString("thing_host"));
        edit.putString("restored_visualizer_name",options.optString("visualizer_name"));
        String encoded=backup.has("last_heat_up")?backup.getJSONObject("last_heat_up").toString():null;
        if(encoded!=null)edit.putString("completed_heat_"+heatMachine,encoded);
        if(!edit.commit())throw new IOException("Could not restore app preferences");
        UpdateNotices.setEnabled(this,options.optBoolean("notices",true));
        JSONArray list=recipes.load();
        runOnUiThread(()->{
            if(encoded!=null)try{heatTrace=HeatTrace.decode(encoded);}catch(Exception e){toast("Could not load restored heat-up");}
            for(int i=0;i<list.length();i++){JSONObject r=list.optJSONObject(i);if(r.optString("id").equals(options.optString("selected_recipe")))selectedRecipe=r;}
        });
    }
    private void importShots(android.net.Uri source) throws Exception {
        String raw;
        try (InputStream in = getContentResolver().openInputStream(source)) {
            if (in == null) throw new IOException("Cannot open source");
            raw = new String(readBounded(in, 192*1024*1024), StandardCharsets.UTF_8).trim();
        }
        JSONObject backup = raw.startsWith("[") ? null : new JSONObject(raw);
        JSONArray candidates = backup == null ? new JSONArray(raw)
            : backup.has("shots") ? backup.getJSONArray("shots") : new JSONArray().put(backup);
        boolean full=backup!=null && JournalBackup.FORMAT.equals(backup.optString("format"));
        if(full)JournalBackup.validate(backup);
        if(backup!=null && backup.optString("format").startsWith("meraki-companion-backup-") && !full && !"meraki-companion-backup-v1".equals(backup.optString("format")))throw new IOException("Unsupported backup version");
        if (!full && candidates.length() > 1000) throw new IOException("Too many records");
        JSONArray bags = backup == null || !backup.has("bags") ? null : backup.getJSONArray("bags");
        if (bags != null) BagStore.validate(bags);
        if (backup != null && backup.has("usage_totals")) MachinePeriods.validate(backup.getJSONObject("usage_totals"));
        JSONArray validated = JsonStore.validImportedShots(candidates);
        if(full && validated.length()!=candidates.length())throw new IOException("Backup contains an unreadable shot");
        if(full)JournalBackup.restoreLibrary(getFilesDir(),maintenance,backup);
        int imported = saveImportedShots(validated);
        if (backup != null && backup.has("usage_totals")) usage.merge(backup.getJSONObject("usage_totals"));
        if (bags != null && !full) new BagStore(getFilesDir()).merge(bags);
        if(full)restoreOptions(backup);
        runOnUiThread(() -> show(true));
        toast("Imported " + imported + ", skipped " + (candidates.length() - imported));
    }

    private synchronized int saveImportedShots(JSONArray validated) throws Exception {
        Set<String> ids = new HashSet<>();
        List<JSONObject> merged = new ArrayList<>();
        for (int i = 0; i < shots.length(); i++) {
            JSONObject shot = shots.getJSONObject(i);
            ids.add(shot.getString("start_utc"));
            merged.add(shot);
        }
        List<JSONObject> added = new ArrayList<>();
        for (int i = 0; i < validated.length(); i++) {
            JSONObject shot = validated.getJSONObject(i);
            if (!ids.add(shot.getString("start_utc"))) continue;
            CaptureColors.upgradeCapture(shot.optJSONObject("screen_capture"));
            added.add(shot);
        }
        if (added.isEmpty()) return 0;
        merged.addAll(added);
        merged.sort(Comparator.comparing(shot -> shot.optString("start_utc")));
        JSONArray next = new JSONArray(merged);
        usage.importedShots(added);
        store.save(next);
        shots = next;
        return added.size();
    }

    private static byte[] readBounded(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>max)throw new IOException("File exceeds size limit");out.write(buffer,0,n);}return out.toByteArray();}
    @Override public void onBackPressed(){if(currentPage==3){show(true);return;}if(currentPage==4){show(false);return;}if(currentPage==1||currentPage==2){show(false);return;}super.onBackPressed();}
    protected void onStop(){super.onStop();disconnect();}
    protected void onDestroy(){if(qrPairing!=null)qrPairing.destroy();if(visualizer!=null)visualizer.destroy();closeDetailPage();if(replay!=null)replay.dismiss();cancelSync=true;disconnect();worker.shutdown();annotations.shutdown();dashboardHandler.removeCallbacks(dashboardTick);electricalWorker.shutdownNow();temperatureWorker.shutdownNow();TemperatureControlTransport control=temperatureConnection;if(control!=null)control.close();YieldControlTransport yield=yieldConnection;if(yield!=null)yield.close();DoseControlTransport dose=doseConnection;if(dose!=null)dose.close();HomeControlTransport home=homeConnection;if(home!=null)home.close();PreinfusionControlTransport pi=piConnection;if(pi!=null)pi.close();super.onDestroy();}
}
