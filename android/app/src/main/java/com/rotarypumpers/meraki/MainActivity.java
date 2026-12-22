package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Typeface;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.YearMonth;import java.io.*;import com.rotarypumpers.meraki.core.*;

public final class MainActivity extends Activity {
    ShotReplay replay;
    final ExecutorService electricalWorker=Executors.newSingleThreadExecutor();
    final Handler electricalHandler=new Handler(Looper.getMainLooper());
    volatile SecureRecorderTransport electricalProbe;
    int electricalGeneration;
    void cancelElectricalProbe(){SettingsScreen.cancelElectricalProbe(this);}
    void showElectrical(ToolsSheet sheet){SettingsScreen.showElectrical(this, sheet);}
    boolean machineMaintenanceActive;
    boolean removalScreenOn;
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
    PairingQrController qrPairing;
    boolean pairingAllowed(){return !machineMaintenanceActive&&!syncing.get()&&!busy.get()&&!running.get()&&!retryPending&&!temperatureBusy.get()&&!recipeOperation.active()&&!recordAction.active();}
    PairingQrController qrPairing(){if(qrPairing==null)qrPairing=new PairingQrController(this,this::pairingAllowed,()->{show(false);startRecording();rememberPairedMachine(true);});return qrPairing;}

    BeanconquerorController beanconqueror;
    void sendBeanconqueror(JSONObject shot) {BackupExportScreen.sendBeanconqueror(this, shot);}
    VisualizerController visualizer;
    VisualizerController visualizer(){return BackupExportScreen.visualizer(this);}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);visualizer().callback(intent);}

    final RecipeOperationState recipeOperation=new RecipeOperationState();
    RecipeProgressDialog recipeProgress;
    volatile PreinfusionControlTransport piConnection;
    volatile HomeControlTransport homeConnection;
    TextView homeAppearanceNote;
    final ExecutorService temperatureWorker=Executors.newSingleThreadExecutor();
    final AtomicBoolean temperatureBusy=new AtomicBoolean();
    volatile boolean temperatureAllowed;
    volatile TemperatureControlTransport temperatureConnection;
    TextView temperatureLabel,temperatureWarning,yieldLabel,yieldWarning,doseLabel,doseWarning,recipeControlWarning;
    volatile DoseControlTransport doseConnection;
    volatile YieldControlTransport yieldConnection;
    LinearLayout graphArea;Button graphToggle;boolean graphExpanded;static final int SAGE=CompanionPalette.SAGE;

    final Handler recoveryHandler=new Handler(Looper.getMainLooper());
    final ConnectionRecovery recovery=new ConnectionRecovery();
    static final String WAKING_MACHINE = "Waking your machine…";
    // Owned by the recording worker. Keep the last observed run across reconnects.
    boolean connectionRequested,retryPending; int connectionGeneration;
    void cancelRecovery(){RecordScreen.cancelRecovery(this);}

    InlineReminderView recordAnimation;
    TextView waterWarning;
    String workflowReminder="";boolean foreground,lastWaterLow,lastTankMissing;long waterReceivedAt;
    final Handler waterHandler=new Handler(Looper.getMainLooper());
    final Runnable waterRefresh=new Runnable(){public void run(){renderWater();updateBoiler();if(foreground)waterHandler.postDelayed(this,1000);}};
    void renderWater(){RecordDashboardScreen.renderWater(this);}
    UsageTotals usage;
    MaintenanceStore maintenance;
    RecipeStore recipes; JSONObject selectedRecipe; int journalLimit=30;
    String journalQuery="",recipeQuery="";int currentPage=0;int journalFilter=0;int journalScrollY=0;boolean journalOldest=false;
    final AtomicBoolean syncing=new AtomicBoolean(); volatile boolean cancelSync;
    final Map<String,JSONObject> captures=new HashMap<>();
    final ExecutorService worker=Executors.newSingleThreadExecutor();final AtomicBoolean running=new AtomicBoolean(),busy=new AtomicBoolean();volatile SecureRecorderTransport secureConnection;JsonStore store;volatile JSONArray shots=new JSONArray(),live=new JSONArray();LinearLayout body;TextView status,weight,scaleLabel,detail,workflowStatus,lastResult;EditText ip;Button connect,stop;ShotChart chart;String log;Typeface face,serifFace;static final int BG=CompanionPalette.BACKGROUND,FG=CompanionPalette.TEXT,MUTED=CompanionPalette.MUTED,GOLD=CompanionPalette.ACCENT;
    public void onCreate(Bundle saved){super.onCreate(saved);mqttOwner=new java.lang.ref.WeakReference<>(this);selectHeatMachine(getPreferences(0).getString("heat_machine",""));if(saved!=null)pendingShotExport=saved.getStringArrayList("pending_shot_export");face=getResources().getFont(R.font.space_grotesk);serifFace=Typeface.create(face,Typeface.BOLD);store=new JsonStore(getFilesDir());usage=new UsageTotals(getFilesDir());maintenance=new MaintenanceStore(getFilesDir());recipes=new RecipeStore(getFilesDir());try{String selected=getPreferences(0).getString("selected_recipe","");JSONArray savedRecipes=recipes.load();for(int i=0;i<savedRecipes.length();i++)if(selected.equals(savedRecipes.getJSONObject(i).optString("id")))selectedRecipe=savedRecipes.getJSONObject(i);}catch(Exception e){toast("Recipes could not be read; original file retained");}try{shots=store.load();if(CaptureColors.upgrade(shots))store.save(shots);}catch(Exception e){toast("Journal could not be read; original file retained");}try{usage.backfill(shots,new File(getFilesDir(),"grinder-events.jsonl"));}catch(Exception e){toast("Usage totals unavailable: "+e.getMessage());}rememberPairedMachine(false);show(false);
        if(new MqttSettings(this).enabled())try{MqttPublisher.start(this);}catch(RuntimeException ignored){}if(BuildConfig.DEBUG&&"demo".equals(BuildConfig.BUILD_TYPE)&&getIntent().hasExtra("preview")){try{Class.forName("com.rotarypumpers.meraki.DemoPresentation").getMethod("start",MainActivity.class).invoke(null,this);}catch(Exception e){throw new IllegalStateException("Preview could not start",e);}}visualizer().callback(getIntent());if(saved==null&&BuildConfig.DEBUG&&"demo".equals(BuildConfig.BUILD_TYPE)&&getIntent().getBooleanExtra("show_picker",false)){machineMaintenance().pick();return;}}
    String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(android.content.pm.PackageManager.NameNotFoundException e){return "Version unavailable";}}
    int dp(int n){return ActivityUi.dp(this, n);}
    TextView text(String s,int size,int color){return ActivityUi.text(this, s, size, color);}
    Button button(String s,Runnable action){return ActivityUi.button(this, s, action);}
    void actions(LinearLayout parent,Button... buttons){ActivityUi.actions(this, parent, buttons);}
    void importJournal(){BackupExportScreen.importJournal(this);}
    ArrayList<String> pendingShotExport;

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putStringArrayList("pending_shot_export", pendingShotExport);
    }

    void shareShots() {BackupExportScreen.shareShots(this);}
    void exportSelection(boolean recent){BackupExportScreen.exportSelection(this, recent);}

    void writeRecentShots(android.net.Uri destination) throws Exception {BackupExportScreen.writeRecentShots(this, destination);}

    void chooseShotsToExport() {BackupExportScreen.chooseShotsToExport(this);}

    void requestShotExport(ArrayList<String> ids, String filename) {BackupExportScreen.requestShotExport(this, ids, filename);}

    void writeChosenShots(android.net.Uri destination, List<String> ids) throws Exception {BackupExportScreen.writeChosenShots(this, destination, ids);}

    void writeShotExport(android.net.Uri destination, JSONArray selected) throws Exception {BackupExportScreen.writeShotExport(this, destination, selected);}

    void toolsMenu(){SettingsScreen.toolsMenu(this);}

    void shareMenu(){BackupExportScreen.shareMenu(this);}

    void backupMenu(){BackupExportScreen.backupMenu(this);}
    void helpMenu(){SettingsScreen.helpMenu(this);}
    void advancedMenu(){SettingsScreen.advancedMenu(this);}

    void updatesDialog(){SettingsScreen.updatesDialog(this);}

    void openUpdateLink(String url){SettingsScreen.openUpdateLink(this, url);}
    void thingMenu(){SettingsScreen.thingMenu(this);}
    void scanThing(){SettingsScreen.scanThing(this);}
    void syncThing(){SettingsScreen.syncThing(this);}
    void toast(String s){runOnUiThread(()->Toast.makeText(this,s,Toast.LENGTH_LONG).show());}
    void show(boolean journal){showPage(journal?1:0);}
    ApprovedPages approvedPages(){return ActivityUi.approvedPages(this);}
    void shotSearchDialog(){ShotsScreen.shotSearchDialog(this);}
    void detailFavourite(String id){ShotsScreen.detailFavourite(this, id);}
    void shotOptions(JSONObject shot){ShotsScreen.shotOptions(this, shot);}
    void recipeLibraryOptions(){RecipesScreen.recipeLibraryOptions(this);}
    void showPage(int page){ActivityUi.showPage(this, page);}
    ImageButton settingsButton(){return ActivityUi.settingsButton(this);}

    LinearLayout pageHeader(String title,boolean back){return ActivityUi.pageHeader(this, title, back);}

    void addTabBar(LinearLayout shell,int page){ActivityUi.addTabBar(this, shell, page);}
    void showMaintenance(){RecordDashboardScreen.showMaintenance(this);}
    TextView preInfusionLabel,shotTimer,recordTarget,recordFlow,recordMatch,recordRecipeName;Button recipeApplyButton,recordChange;LinearLayout recordMini,recordHero;ProgressBar recordProgress;
    MaintenancePage healthPage;
    HeatTrace heatTrace=new HeatTrace();
    boolean flowFault;
    String heatMachine;
    void selectHeatMachine(String machine){RecordScreen.selectHeatMachine(this, machine);}
    void observeHeat(Sample sample,String machine){RecordScreen.observeHeat(this, sample, machine);}
    void updateBoiler(){RecordScreen.updateBoiler(this);}
    String savedRecordMessage="";

    // Only called by the isolated demo build. No transport is opened by these methods.
    boolean previewMode;
    JSONObject previewReference;
    void previewSeed(JSONObject recipe,JSONArray entries)throws Exception{PreviewScreens.previewSeed(this, recipe, entries);}
    void previewFrame(String scene,double fraction,JSONObject shot)throws Exception{PreviewScreens.previewFrame(this, scene, fraction, shot);}
    void previewLibrary(JSONArray entries,JSONArray library,JSONObject selected,String viewing,int page)throws Exception{PreviewScreens.previewLibrary(this, entries, library, selected, viewing, page);}
    void previewPage(String scene,JSONObject shot){PreviewScreens.previewPage(this, scene, shot);}
    RecordDashboard dashboard;RecordDashboard.Data previousDashboard;
    LinearLayout recordNav,recordTabs;
    JSONObject dashboardSaved;
    final ExecutorService annotations=Executors.newSingleThreadExecutor();
    final android.os.Handler dashboardHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    final Runnable dashboardTick=new Runnable(){public void run(){
        if(foreground&&currentPage==0&&dashboard!=null){dashboardRefresh();dashboardHandler.postDelayed(this,250);}
    }};
    JSONArray grindPlot=new JSONArray(),dashboardRefShots;
    String dashboardRefKey="";GhostShot.Reference dashboardReference,dashboardSavedGhost;
    JSONObject dashboardSavedFor;JSONArray dashboardSavedShots;boolean dashboardSavedGhostEnabled;
    String dashboardSavedHint="";
    final com.rotarypumpers.meraki.core.GrindHold heldDose=new com.rotarypumpers.meraki.core.GrindHold();
    void dashboardAction(String name,int index,JSONObject item){RecordDashboardScreen.dashboardAction(this, name, index, item);}
    String dashboardWarning(){return RecordDashboardScreen.dashboardWarning(this);}
    void annotate(String id,String kind,String taste){RecordDashboardScreen.annotate(this, id, kind, taste);}
    void dashboardRefresh(){RecordDashboardScreen.dashboardRefresh(this);}

    Sample recordSample;Recorder.State recordState=Recorder.State.WAITING;long recordSampleAt;Double recordDisplayWeight;String recordDisplayLabel="Brew scale",recordDisplayMessage="",recordConnectionMessage="",recordReferenceKey="";double recordStart=Double.NaN,recordGrindElapsed=Double.NaN,recordSettledDose=Double.NaN,recordBrewSeconds=Double.NaN,grindPlotElapsed=Double.NaN;JSONObject recordStoppedShot;
    final RecordActionGate recordAction=new RecordActionGate();
    boolean recordFresh(){return RecordCompactScreen.recordFresh(this);}
    void compactRecord(){RecordCompactScreen.compactRecord(this);}
    View recordThumbnail(JSONObject recipe){return RecordCompactScreen.recordThumbnail(this, recipe);}
    String recordBagAge(){return RecordCompactScreen.recordBagAge(this);}
    void refreshCompact(){RecordCompactScreen.refreshCompact(this);}
    void recordPauseFor(Runnable action,boolean resume){RecordScreen.recordPauseFor(this, action, resume);}
    void recordPausePoll(Runnable action,boolean resume){RecordScreen.recordPausePoll(this, action, resume);}
    void quickStart(){RecordHelp.quickStart(this);}
    void recordHelp(){RecordHelp.recordHelp(this);}
    void updateYieldDisplay(){RecordCompactScreen.updateYieldDisplay(this);}
    void updateTemperatureDisplay(){RecordCompactScreen.updateTemperatureDisplay(this);}
    LinearLayout insightCard(LinearLayout parent){return RecordCompactScreen.insightCard(this, parent);}
    void metricRow(LinearLayout parent,String first,String second){RecordCompactScreen.metricRow(this, parent, first, second);}
    void usageSummary(LinearLayout parent){ActivityUi.usageSummary(this, parent);}
    void showUsageTotals(UsageTotals.Summary totals){ActivityUi.showUsageTotals(this, totals);}
    BrandAssignmentController brandAssignments(){return ActivityUi.brandAssignments(this);}
    void showMonthlyTotals(YearMonth month){ActivityUi.showMonthlyTotals(this, month);}
    void usageMetric(LinearLayout card,String label,String value){ActivityUi.usageMetric(this, card, label, value);}
    TextView settingValue(LinearLayout row,String heading){return ActivityUi.settingValue(this, row, heading);}
    void updateDoseDisplay(){RecipesScreen.updateDoseDisplay(this);}

    String fontAsset(String name)throws IOException{return ActivityUi.fontAsset(this, name);}
    void redButton(Button b){ActivityUi.redButton(this, b);}
    void greenButton(Button b){ActivityUi.greenButton(this, b);}
    android.webkit.WebView detailWeb;
    void closeDetailPage(){ShotsScreen.closeDetailPage(this);}
    JSONObject attributedShot(JSONObject shot){return ShotsScreen.attributedShot(this, shot);}
    JSONObject currentShot(String id,JSONObject fallback){return ShotsScreen.currentShot(this, id, fallback);}
    void showShotDetails(JSONObject original){ShotsScreen.showShotDetails(this, original);}
    synchronized void saveTasteOnly(String id,String taste)throws Exception{ShotsScreen.saveTasteOnly(this, id, taste);}
    synchronized void markBalancedTarget(String id)throws Exception{DialInScreen.markBalancedTarget(this, id);}
    synchronized void ensureFavourite(String id)throws Exception{ShotsScreen.ensureFavourite(this, id);}
    synchronized void saveTaste(String id,String note,String taste)throws Exception{ShotsScreen.saveTaste(this, id, note, taste);}

    boolean journalSearchOpen;
    void journal(){ShotsScreen.journal(this);}
    void watchSearch(EditText field,Runnable changed){ShotsScreen.watchSearch(this, field, changed);}
    String journalDay(String stamp){return ShotsScreen.journalDay(this, stamp);}
    void renderJournal(LinearLayout results){ShotsScreen.renderJournal(this, results);}
    void showForumPanel(){ShotsScreen.showForumPanel(this);}
    void journalFilters(){ShotsScreen.journalFilters(this);}
    void toggleFavourite(String id){ShotsScreen.toggleFavourite(this, id);}
    synchronized void saveFavourite(String id)throws Exception{ShotsScreen.saveFavourite(this, id);}
    void compareRecentShots(JSONObject recipe) {ShotsScreen.compareRecentShots(this, recipe);}

    void chooseComparison(JSONObject shot){ShotsScreen.chooseComparison(this, shot);}
    void openReplay(JSONObject s){ShotsScreen.openReplay(this, s);}
    void showRecipes(){RecipesScreen.showRecipes(this);}
    void recipeSearch(){RecipesScreen.recipeSearch(this);}
    void applyRecipe(JSONObject r){RecipesScreen.applyRecipe(this, r);}
    String viewingRecipe="";
    View recipeCover(JSONObject r){return RecipesScreen.recipeCover(this, r);}
    /** A small copy of the recipe photo for list rows, or null when there is none. */
    View recipeThumbnail(JSONObject r){return RecipesScreen.recipeThumbnail(this, r);}
    void renderRecipes(LinearLayout results){RecipesScreen.renderRecipes(this, results);}
    void saveRecordBackground(String id,String mode,String photo)throws Exception{RecipesScreen.saveRecordBackground(this, id, mode, photo);}
    void recordPhotoResult(int result,Intent data){RecipesScreen.recordPhotoResult(this, result, data);}
    void recipeOptions(JSONObject r){RecipesScreen.recipeOptions(this, r);}
    void duplicateRecipe(JSONObject recipe){RecipesScreen.duplicateRecipe(this, recipe);}
    void recipeFile(boolean export){RecipesScreen.recipeFile(this, export);}
    void recipeFromShot(JSONObject shot){RecipesScreen.recipeFromShot(this, shot);}
    void editRecipe(JSONObject original){RecipesScreen.editRecipe(this, original);}
    String bagAge(JSONObject r){return RecipesScreen.bagAge(this, r);}
    String recipeBagLabel(JSONObject r){return RecipesScreen.recipeBagLabel(this, r);}
    void showDiagnostic(JSONObject shot){ShotsScreen.showDiagnostic(this, shot);}
    boolean pendingTemperature(){return RecipeControlScreen.pendingTemperature(this);}
    void temperatureNote(String note){RecipeControlScreen.temperatureNote(this, note);}
    void temperaturePicker(){RecipeControlScreen.temperaturePicker(this);}
    void requestTemperature(double requested){RecipeControlScreen.requestTemperature(this, requested);}
    void finishTemperature(JSONObject result,int target)throws Exception{RecipePendingResults.finishTemperature(this, result, target);}
    void checkTemperatureResult(){RecipePendingResults.checkTemperatureResult(this);}
    boolean pendingYield(){return RecipeControlScreen.pendingYield(this);}
    void yieldNote(String note){RecipeControlScreen.yieldNote(this, note);}
    void yieldPicker(){RecipeControlScreen.yieldPicker(this);}
    void requestYield(double requested){RecipeControlScreen.requestYield(this, requested);}
    void finishYield(JSONObject result,int target)throws Exception{RecipePendingResults.finishYield(this, result, target);}
    void checkYieldResult(){RecipePendingResults.checkYieldResult(this);}
    boolean pendingDose(){return RecipeControlScreen.pendingDose(this);}
    void doseNote(String note){RecipeControlScreen.doseNote(this, note);}
    void dosePicker(){RecipeControlScreen.dosePicker(this);}
    void requestDose(double requested){RecipeControlScreen.requestDose(this, requested);}
    void finishDose(JSONObject result,int target)throws Exception{RecipePendingResults.finishDose(this, result, target);}
    void checkDoseResult(){RecipePendingResults.checkDoseResult(this);}
    void readPreinfusion(){RecipeControlScreen.readPreinfusion(this);}
    void preinfusionRow(LinearLayout parent,String label,String value){RecipeControlScreen.preinfusionRow(this, parent, label, value);}
    void clearPI(){RecipeControlScreen.clearPI(this);}
    void setPreinfusion(JSONObject expected,boolean enabled,String readEpoch,SecurePairing pairing){RecipeControlScreen.setPreinfusion(this, expected, enabled, readEpoch, pairing);}
    void homeNote(String value){RecipeControlScreen.homeNote(this, value);}
    void homeAppearanceDialog(){RecipeControlScreen.homeAppearanceDialog(this);}
    void requestHome(JSONObject home){RecipeControlScreen.requestHome(this, home);}
    void applyHomeAppearance(JSONObject home)throws Exception{RecipeControlScreen.applyHomeAppearance(this, home);}
    void finishHome(JSONObject r)throws Exception{RecipeControlScreen.finishHome(this, r);}
    void checkHomeAppearance(){RecipeControlScreen.checkHomeAppearance(this);}
    boolean pendingRecipe(){return RecipeApply.pendingRecipe(this);}
    boolean blockDuringRecipe(){return RecipeApply.blockDuringRecipe(this);}
    void showRecipeProgress(){RecipeApply.showRecipeProgress(this);}
    void recipeControlNote(String note){RecipeApply.recipeControlNote(this, note);}
    void updateRecipeControlDisplay(){RecipeApply.updateRecipeControlDisplay(this);}
    RecipePreinfusion.Transport recipePITransport(SecurePairing pairing,String epoch){return RecipeApply.recipePITransport(this, pairing, epoch);}
    void finishRecipePIJournal()throws IOException{RecipeApply.finishRecipePIJournal(this);}
    String detailShotId="";
    String latestShotId(){return DialInScreen.latestShotId(this);}
    JSONArray dialHistory(){return DialInScreen.dialHistory(this);}
    void storeDialHistory(JSONArray changes,String shot){DialInScreen.storeDialHistory(this, changes, shot);}
    DialIn.Advice dialAdvice(JSONObject shot){return DialInScreen.dialAdvice(this, shot);}
    boolean dialReady(JSONObject shot,DialIn.Field field,double before){return DialInScreen.dialReady(this, shot, field, before);}
    boolean dialAllowedLive(DialIn.Field field,double value){return DialInScreen.dialAllowedLive(this, field, value);}
    void dialApply(JSONObject original){DialInScreen.dialApply(this, original);}
    void dialUndo(){DialInScreen.dialUndo(this);}
    void refreshDialScreen(){DialInScreen.refreshDialScreen(this);}
    void renderDialPanel(LinearLayout panel,JSONObject shot){DialInScreen.renderDialPanel(this, panel, shot);}
    void dialSave(JSONObject original){DialInScreen.dialSave(this, original);}

    static final String[] QUICK_NAMES = {"Dose", "Yield", "Temp", "Pre-inf."};
    static final String[] QUICK_KEYS = {"dose_g", "yield_g", "brew_c", "preinfusion_mode"};
    final QuickControlButton[] quickButtons = new QuickControlButton[4];
    Button quickReset;
    TextView quickChanges;
    volatile int verifiedStockGeneration = -1;
    String stockPin = "";
    JSONObject quickBase;
    final NextShotRecipe.RestoreWindow quickRestore = new NextShotRecipe.RestoreWindow();
    boolean quickRetryRequired;
    String quickReconnectPin="";

    int quickValue(JSONObject recipe, int field) {return RecipeQuickChanges.quickValue(this, recipe, field);}

    int observedQuick(int field) {return RecipeQuickChanges.observedQuick(this, field);}

    String quickLabel(int field, int value, boolean detail) {return RecipeQuickChanges.quickLabel(this, field, value, detail);}

    void addQuickControls(LinearLayout recipeCard) {RecipeQuickChanges.addQuickControls(this, recipeCard);}

    boolean quickReady() {return RecipeQuickChanges.quickReady(this);}

    void renderQuick() {RecipeQuickChanges.renderQuick(this);}

    void quickEdit(int field) {RecipeQuickChanges.quickEdit(this, field);}

    void quickSubmit(int field,int value) {RecipeQuickChanges.quickSubmit(this, field, value);}
    void quickSubmit(int field,int value,Runnable verified) {RecipeQuickChanges.quickSubmit(this, field, value, verified);}

    void quickSample(String pin) {RecipeQuickChanges.quickSample(this, pin);}

    void requestRecipeControls(JSONObject recipe){RecipeApply.requestRecipeControls(this, recipe);}
    void requestRecipeControls(JSONObject recipe,String quickPin,boolean returning){RecipeApply.requestRecipeControls(this, recipe, quickPin, returning);}
    void requestRecipeControls(JSONObject recipe,String quickPin,boolean returning,Runnable verified){RecipeApply.requestRecipeControls(this, recipe, quickPin, returning, verified);}
    void recipeResultDialog(String detail){RecipePendingResults.recipeResultDialog(this, detail);}
    void checkRecipeResult(){RecipePendingResults.checkRecipeResult(this);}
    boolean setupReconnectPending;
    void reconnectAfterSetup(){
        if(!setupReconnectPending||!foreground||currentPage!=0)return;
        setupReconnectPending=false;
        if(!running.get()&&!busy.get())startRecording();
    }
    protected void onResume(){super.onResume();foreground=true;dashboardHandler.removeCallbacks(dashboardTick);dashboardHandler.post(dashboardTick);temperatureAllowed=true;UpdateNotices.onAppOpen(this);waterHandler.removeCallbacks(waterRefresh);waterHandler.post(waterRefresh);new Handler(Looper.getMainLooper()).post(this::reconnectAfterSetup);}
    protected void onPause(){cancelElectricalProbe();recordAction.cancel();recipeOperation.interrupt();if(recipeProgress!=null)recipeProgress.dismiss();temperatureAllowed=false;TemperatureControlTransport control=temperatureConnection;if(control!=null)control.close();YieldControlTransport yield=yieldConnection;if(yield!=null)yield.close();DoseControlTransport dose=doseConnection;if(dose!=null)dose.close();HomeControlTransport home=homeConnection;if(home!=null)home.close();PreinfusionControlTransport pi=piConnection;if(pi!=null)pi.close();foreground=false;waterHandler.removeCallbacks(waterRefresh);renderWater();if(retryPending)disconnect();dismissCupReminder();dashboardHandler.removeCallbacks(dashboardTick);if(replay!=null)replay.pause();super.onPause();}
    void startRecording(){RecordScreen.startRecording(this);}
    void startRecordingAttempt(){RecordScreen.startRecordingAttempt(this);}

    
    void saveDetectedBackflush(String reason) {RecordJournal.saveDetectedBackflush(this, reason);}

    void openPhoneSetup(){if(pairingAllowed())startActivityForResult(new Intent(this,PhoneSetupActivity.class).putExtra("scenario",BuildConfig.DEBUG?getIntent().getStringExtra("scenario"):""),7812);}
    MachineMaintenance machineMaintenance;
    MachineMaintenance machineMaintenance(){if(machineMaintenance==null)machineMaintenance=new MachineMaintenance(this);return machineMaintenance;}
    void machineConnectionSettings(){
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
    void phonePairingChooser(){
        ToolsSheet sheet=new ToolsSheet(this,"Pair this phone",this::machineConnectionSettings,false);
        sheet.row("Pair with this machine","Verify and replace saved pairing",false,()->startActivityForResult(new Intent(this,PhoneSetupActivity.class).putExtra("pair_only",true),7812));
        sheet.row("Scan code","",false,()->qrPairing().scan());
        sheet.row("Import pairing file","",false,()->qrPairing().importFile());
        sheet.show();
    }
    void connectionAction(Runnable action){
        if(pairingAllowed())action.run();
        else toast("Disconnect recording and finish the current update before changing machine connection");
    }
    void confirmMachineReset(boolean detected){
        String title=detected?"This looks like a different Meraki. Start counts fresh?":"Start counts for a new machine?";
        ToolsSheet sheet=new ToolsSheet(this,title,null,false);
        sheet.footer("Shot and grind counts start at 0 from today. Your journal, shots and recipes are kept. The old totals are saved as 'Previous machine'.",FG,null);
        sheet.actions("Cancel",()->{}, "Start fresh",()->changeMachinePeriod(false));
        sheet.show();
    }
    void changeMachinePeriod(boolean undo){
        try{
            usage.changePeriod(undo);
            if(currentPage==0 || currentPage==1 || currentPage==4)showPage(currentPage);
            toast(undo?"Previous machine counts restored":"New machine counts started");
        }catch(Exception e){toast("Could not change machine counts: "+e.getMessage());}
    }

    void rememberPairedMachine(boolean prompt){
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
    void machineAddress(){EditText address=new EditText(this);address.setSingleLine();address.setText(getPreferences(0).getString("host",""));address.setInputType(android.text.InputType.TYPE_CLASS_PHONE);AlertDialog dialog=LightDialogs.builder(this).setTitle("Machine address").setView(address).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{try{String host=MachineAddress.privateIpv4(address.getText().toString().trim());getPreferences(0).edit().putString("host",host).apply();dialog.dismiss();show(false);}catch(Exception e){address.setError(e.getMessage());}}));dialog.show();}
    void securePairingDialog(){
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

    void dismissCupReminder(){RecordDashboardScreen.dismissCupReminder(this);}
    void renderRecordAnimation(boolean fresh){RecordDashboardScreen.renderRecordAnimation(this, fresh);}
    void showCupReminder(CupReminderState.Prompt prompt){RecordDashboardScreen.showCupReminder(this, prompt);}

    void safeDiagnostic(String event,String reason){RecordScreen.safeDiagnostic(this, event, reason);}
    void scheduleCapture(String id) {RecordJournal.scheduleCapture(this, id);}
    synchronized void attachCapture(String id,JSONObject capture)throws Exception{ShotsScreen.attachCapture(this, id, capture);}
    void editNotes(String id){ShotsScreen.editNotes(this, id);}
    synchronized void saveNotes(String id,String note)throws Exception{ShotsScreen.saveNotes(this, id, note);}
    void showCapture(JSONObject capture){ShotsScreen.showCapture(this, capture);}

    void showConnectionError(String message){RecordScreen.showConnectionError(this, message);}
    void forumControls(){SettingsScreen.forumControls(this);}
    void openForum(String base){SettingsScreen.openForum(this, base);}
    void forumSettings(){SettingsScreen.forumSettings(this);}
    void confirmSync(){SettingsScreen.confirmSync(this);}
    void syncForum(ForumCredentials credentials){SettingsScreen.syncForum(this, credentials);}

    void sendToSupport(){BackupExportScreen.sendToSupport(this);}
    void confirmDelete(String id){ShotsScreen.confirmDelete(this, id);}
    synchronized void deleteShot(String id)throws Exception{ShotsScreen.deleteShot(this, id);}

    void disconnect(){RecordScreen.disconnect(this);}
    void diagnostic(String event,String reason)throws Exception{RecordJournal.diagnostic(this, event, reason);}
    synchronized void addShot(JSONObject o)throws Exception{RecordJournal.addShot(this, o);}
    void loadDemo(){RecordJournal.loadDemo(this);}
    protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==7812){if(result==RESULT_OK&&new SecureLinkCredentials(this).configured()){show(false);setupReconnectPending=true;new Handler(Looper.getMainLooper()).post(this::reconnectAfterSetup);}return;}if(request==MachineMaintenance.PICK_PACKAGE){if(result==RESULT_OK&&data!=null&&data.getData()!=null)machineMaintenance().selected(data.getData());return;}if(request==8259){if(result==RESULT_OK&&data!=null){try{JSONObject c=ThingJournal.pair(data.getStringExtra(PairingScanActivity.RESULT));getPreferences(0).edit().putString("thing_pair",c.toString()).apply();syncThing();}catch(Exception e){toast("Could not pair: "+e.getMessage());}}return;}if(qrPairing().result(request,result,data))return;if(visualizer().fileResult(request,result,data))return;if(request==8043){recordPhotoResult(result,data);return;}fileOperationResult(request,result,data);}
    void fileOperationResult(int request,int result,Intent data){BackupExportScreen.fileOperationResult(this, request, result, data);}

    JSONObject fullBackup() throws Exception {return BackupExportScreen.fullBackup(this);}
    void restoreOptions(JSONObject backup) throws Exception {BackupExportScreen.restoreOptions(this, backup);}
    void importShots(android.net.Uri source) throws Exception {BackupExportScreen.importShots(this, source);}

    synchronized int saveImportedShots(JSONArray validated) throws Exception {return BackupExportScreen.saveImportedShots(this, validated);}

    static byte[] readBounded(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>max)throw new IOException("File exceeds size limit");out.write(buffer,0,n);}return out.toByteArray();}
    @Override public void onBackPressed(){if(currentPage==3){show(true);return;}if(currentPage==4){show(false);return;}if(currentPage==1||currentPage==2){show(false);return;}super.onBackPressed();}
    static java.lang.ref.WeakReference<MainActivity> mqttOwner=new java.lang.ref.WeakReference<>(null);
    static void sharingStopped(){
        MainActivity a=mqttOwner.get();
        if(a!=null)a.runOnUiThread(()->{if(!a.foreground&&!a.isDestroyed())a.disconnect();});
    }
    protected void onStop(){super.onStop();if(!new MqttSettings(this).enabled())disconnect();}
    protected void onDestroy(){if(mqttOwner.get()==this)mqttOwner.clear();if(qrPairing!=null)qrPairing.destroy();if(visualizer!=null)visualizer.destroy();closeDetailPage();if(replay!=null)replay.dismiss();cancelSync=true;disconnect();worker.shutdown();annotations.shutdown();dashboardHandler.removeCallbacks(dashboardTick);electricalWorker.shutdownNow();temperatureWorker.shutdownNow();TemperatureControlTransport control=temperatureConnection;if(control!=null)control.close();YieldControlTransport yield=yieldConnection;if(yield!=null)yield.close();DoseControlTransport dose=doseConnection;if(dose!=null)dose.close();HomeControlTransport home=homeConnection;if(home!=null)home.close();PreinfusionControlTransport pi=piConnection;if(pi!=null)pi.close();super.onDestroy();}
}
