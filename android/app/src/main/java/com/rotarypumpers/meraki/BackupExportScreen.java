package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.time.Instant;import java.time.ZoneId;import java.time.LocalDate;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class BackupExportScreen {
    private static final int EXPORT_RECENT_SHOTS = 6;
    private static final int EXPORT_CHOSEN_SHOTS = 7;
    private static final int RECENT_EXPORT_LIMIT = 10;
    private BackupExportScreen() {}
    static void sendBeanconqueror(MainActivity __activity, JSONObject shot) {
        if (__activity.beanconqueror == null) __activity.beanconqueror = new BeanconquerorController(__activity, __activity::pairingAllowed);
        __activity.beanconqueror.share(shot, __activity.appVersion());
    }

    static VisualizerController visualizer(MainActivity __activity) {if(__activity.visualizer==null)__activity.visualizer=new VisualizerController(__activity,()->!__activity.busy.get()&&!__activity.running.get()&&!__activity.retryPending&&!__activity.temperatureBusy.get()&&!__activity.recipeOperation.active());return __activity.visualizer;}

    static void importJournal(MainActivity __activity) {if(__activity.busy.get()){__activity.toast("Disconnect before importing");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);__activity.startActivityForResult(i,1);}

    static void shareShots(MainActivity __activity) {
        if (__activity.busy.get()) {
            __activity.toast("Disconnect before exporting");
            return;
        }
        ToolsSheet sheet=new ToolsSheet(__activity,"Share shots…",()->__activity.show(true),false);
        sheet.row("Last 10 shots","",false,()->__activity.exportSelection(true));
        sheet.row("Choose shots…","",false,__activity::chooseShotsToExport);
        sheet.footer("Cancel",com.rotarypumpers.meraki.MainActivity.GOLD,()->{});
        sheet.show();
    }

    static void exportSelection(MainActivity __activity, boolean recent) {
                String filename = "meraki-journal-backup.json";
                if (recent) {
                    JSONArray selected = recentShots(__activity.shots);
                    if (selected.length() == 0) {
                        __activity.toast("No saved shots to export");
                        return;
                    }
                    filename = shotExportFilename(shotIds(selected), ZoneId.systemDefault(), "meraki-last-10-shots.json");
                }
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, filename);
                __activity.startActivityForResult(intent, recent ? EXPORT_RECENT_SHOTS : 2);

    }

    static void writeRecentShots(MainActivity __activity, android.net.Uri destination) throws Exception {
        __activity.writeShotExport(destination, recentShots(__activity.shots));
    }

    static JSONArray recentShots(JSONArray shots) {
        JSONArray ordered = JournalBrowse.select(shots, "", 0, false);
        JSONArray recent = new JSONArray();
        int count = Math.min(ordered.length(), RECENT_EXPORT_LIMIT);
        for (int index = 0; index < count; index++) {
            recent.put(ordered.optJSONObject(index));
        }
        return recent;
    }

    private static List<String> shotIds(JSONArray selected) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < selected.length(); i++) {
            ids.add(selected.optJSONObject(i).optString("start_utc"));
        }
        return ids;
    }

    static String shotExportFilename(List<String> ids, ZoneId zone, String fallback) {
        if (ids == null || ids.isEmpty()) return fallback;
        try {
            if (ids.size() == 1) {
                return "meraki-shot-" + Instant.parse(ids.get(0)).atZone(zone)
                    .format(DateTimeFormatter.ofPattern("uuuu-MM-dd-HHmm", Locale.ROOT)) + ".json";
            }
            LocalDate first = null, last = null;
            for (String id : ids) {
                LocalDate date = Instant.parse(id).atZone(zone).toLocalDate();
                if (first == null || date.isBefore(first)) first = date;
                if (last == null || date.isAfter(last)) last = date;
            }
            return "meraki-shots-" + first + "-to-" + last + ".json";
        } catch (java.time.DateTimeException | NullPointerException e) {
            // Preserve the existing export route when legacy timestamps are unavailable.
            return fallback;
        }
    }

    static void chooseShotsToExport(MainActivity __activity) {
        List<JSONObject> ordered = new ArrayList<>();
        JSONArray current = __activity.shots;
        for (int i = 0; i < current.length(); i++) {
            JSONObject shot = current.optJSONObject(i);
            if (shot != null) ordered.add(shot);
        }
        if (ordered.isEmpty()) {
            __activity.toast("No saved shots to export");
            return;
        }
        ordered.sort(Comparator.comparing((JSONObject shot) -> Instant.parse(shot.optString("start_utc"))).reversed());
        String[] labels = new String[ordered.size()];
        boolean[] checked = new boolean[ordered.size()];
        for (int i = 0; i < ordered.size(); i++) {
            JSONObject shot = ordered.get(i);
            labels[i] = JournalBrowse.name(shot) + "\n" + JournalBrowse.localTime(shot.optString("start_utc"));
        }
        AlertDialog dialog = LightDialogs.builder(__activity).setTitle("Choose shots…")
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
                __activity.requestShotExport(ids, "meraki-chosen-shots.json");
            }).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    }

    static void requestShotExport(MainActivity __activity, ArrayList<String> ids, String filename) {
        if (__activity.busy.get()) { __activity.toast("Disconnect before exporting"); return; }
        __activity.pendingShotExport = ids;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, shotExportFilename(ids, ZoneId.systemDefault(), filename));
        __activity.startActivityForResult(intent, EXPORT_CHOSEN_SHOTS);
    }

    static void writeChosenShots(MainActivity __activity, android.net.Uri destination, List<String> ids) throws Exception {
        if (ids == null || ids.isEmpty()) throw new IOException("Choose shots again");
        Map<String, JSONObject> saved = new HashMap<>();
        JSONArray current = __activity.shots;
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
        __activity.writeShotExport(destination, chosen);
    }

    static void writeShotExport(MainActivity __activity, android.net.Uri destination, JSONArray selected) throws Exception {
        try (OutputStream out = __activity.getContentResolver().openOutputStream(destination)) {
            if (out == null) throw new IOException("Cannot open destination");
            out.write(com.rotarypumpers.meraki.core.ShotPrivacy.exportShots(selected).toString(2).getBytes(StandardCharsets.UTF_8));
        }
        int count = selected.length();
        __activity.toast(count == 1 ? "1 shot exported" : count + " shots exported");
    }

    static void shareMenu(MainActivity __activity) {
        ToolsSheet sheet=new ToolsSheet(__activity,"Share & sync",__activity::toolsMenu,false);
        sheet.row("Visualizer","",false,()->__activity.visualizer().settings());
        sheet.row("Beanconqueror","Also on each shot",false,()->{
            if(__activity.beanconqueror==null)__activity.beanconqueror=new BeanconquerorController(__activity,__activity::pairingAllowed);
            __activity.beanconqueror.settings();
        });
        sheet.row("MerakiThing","",false,__activity::thingMenu);
        sheet.row("Forum","rotarypumpers.com",false,__activity::forumSettings);
        String forum=__activity.getPreferences(0).getString("last_forum_sync","");
        String thing=__activity.getPreferences(0).getString("last_thing_sync","");
        Instant forumTime=null;
        try{forumTime=Instant.parse(forum.substring(forum.lastIndexOf('\n')+1));}catch(RuntimeException ignored){}
        Instant thingTime=thing.isEmpty()?null:Instant.parse(thing);
        boolean latestThing=thingTime!=null && (forumTime==null || thingTime.isAfter(forumTime));
        Instant at=latestThing?thingTime:forumTime;
        String when=at==null?"No sync yet":java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(Date.from(at));
        String summary=at==null?when:when+", "+(latestThing?"MerakiThing":"forum");
        sheet.footer("Last sync: "+summary+" · Details",com.rotarypumpers.meraki.MainActivity.MUTED,()->LightDialogs.builder(__activity)
                .setTitle("Last sync details").setMessage(latestThing?"Shots and recipes synced with MerakiThing\n"+when:
                        forum.isEmpty()?"No sync yet.":forum).setPositiveButton("Close",null).show());
        sheet.show();
    }

    static void backupMenu(MainActivity __activity) {
        ToolsSheet sheet=new ToolsSheet(__activity,"Backup & restore",__activity::toolsMenu,false);
        sheet.row("Back up everything","",false,()->{if(__activity.busy.get())__activity.toast("Disconnect before backing up");else __activity.exportSelection(false);});
        sheet.row("Import Meraki+ shots","JSON or JSONL",false,()->MerakiPlusFeedUi.pick(__activity));
        sheet.row("Restore from backup","From a Companion backup (JSON)",false,__activity::importJournal);
        sheet.show();
    }

    static void sendToSupport(MainActivity __activity) {if(__activity.busy.get()){__activity.toast("Disconnect before creating a support ZIP");return;}Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"meraki-support-"+System.currentTimeMillis()+".zip");__activity.startActivityForResult(intent,3);}

    static JSONObject fullBackup(MainActivity __activity) throws Exception {
        SharedPreferences prefs=__activity.getPreferences(0);
        JSONObject options=new JSONObject().put("notices",UpdateNotices.enabled(__activity));
        DialHintSettings.backup(__activity,options);
        for(String key:prefs.getAll().keySet()){
            if(portableString(key))options.put(key,prefs.getString(key,""));
            if(key.matches("record_animation_(dose|brew|steam|enabled)")||key.equals("steam_reminder"))options.put(key,prefs.getBoolean(key,false));
        }
        // Animations are on until the switch is used. Without this line the backup says off.
        options.put("record_animation_enabled",prefs.getBoolean("record_animation_enabled",true));
        ForumCredentials forum=new ForumCredentials(__activity);
        options.put("forum_base",forum.base()).put("forum_username",forum.username());
        JSONObject thing=new JSONObject(prefs.getString("thing_pair","{}"));
        options.put("thing_host",thing.optString("host",prefs.getString("restored_thing_host","")));
        JSONObject visualizerAccount=new VisualizerVault(__activity).read("tokens");
        options.put("visualizer_name",visualizerAccount==null?prefs.getString("restored_visualizer_name",""):visualizerAccount.optString("account_name"));
        return JournalBackup.export(__activity.getFilesDir(),__activity.shots,__activity.usage,__activity.maintenance,options,prefs.getString("completed_heat_"+__activity.heatMachine,null));
    }

    static void restoreOptions(MainActivity __activity, JSONObject backup) throws Exception {
        JSONObject options=backup.getJSONObject("settings");
        SharedPreferences.Editor edit=__activity.getPreferences(0).edit();
        for(java.util.Iterator<String> it=options.keys();it.hasNext();){
            String key=it.next();
            if(portableString(key))edit.putString(key,options.getString(key));
            if(key.matches("record_animation_(dose|brew|steam|enabled)")||key.equals("steam_reminder"))edit.putBoolean(key,options.getBoolean(key));
        }
        if(!new ForumCredentials(__activity).configured())__activity.getSharedPreferences("forum_connection",0).edit()
            .putString("base",options.optString("forum_base","https://www.rotarypumpers.com"))
            .putString("username",options.optString("forum_username")).apply();
        edit.putString("restored_thing_host",options.optString("thing_host"));
        edit.putString("restored_visualizer_name",options.optString("visualizer_name"));
        String encoded=backup.has("last_heat_up")?backup.getJSONObject("last_heat_up").toString():null;
        if(encoded!=null)edit.putString("completed_heat_"+__activity.heatMachine,encoded);
        if(!edit.commit())throw new IOException("Could not restore app preferences");
        UpdateNotices.setEnabled(__activity,options.optBoolean("notices",true));
        DialHintSettings.restore(__activity,options);
        JSONArray list=__activity.recipes.load();
        __activity.runOnUiThread(()->{
            if(encoded!=null)try{__activity.heatTrace=HeatTrace.decode(encoded);}catch(Exception e){__activity.toast("Could not load restored heat-up");}
            for(int i=0;i<list.length();i++){JSONObject r=list.optJSONObject(i);if(r.optString("id").equals(options.optString("selected_recipe")))__activity.selectedRecipe=r;}
        });
    }

    static void importShots(MainActivity __activity, android.net.Uri source) throws Exception {
        String raw;
        try (InputStream in = __activity.getContentResolver().openInputStream(source)) {
            if (in == null) throw new IOException("Cannot open source");
            raw = new String(com.rotarypumpers.meraki.MainActivity.readBounded(in, 192*1024*1024), StandardCharsets.UTF_8).trim();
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
        if(full)JournalBackup.restoreLibrary(__activity.getFilesDir(),__activity.maintenance,backup);
        int imported = __activity.saveImportedShots(validated);
        if (backup != null && backup.has("usage_totals")) __activity.usage.merge(backup.getJSONObject("usage_totals"));
        if (bags != null && !full) new BagStore(__activity.getFilesDir()).merge(bags);
        if(full)__activity.restoreOptions(backup);
        __activity.runOnUiThread(() -> __activity.show(true));
        __activity.toast("Imported " + imported + ", skipped " + (candidates.length() - imported));
    }

    static int saveImportedShots(MainActivity __activity, JSONArray validated) throws Exception {
        Set<String> ids = new HashSet<>();
        List<JSONObject> merged = new ArrayList<>();
        for (int i = 0; i < __activity.shots.length(); i++) {
            JSONObject shot = __activity.shots.getJSONObject(i);
            ids.add(shot.getString("start_utc"));
            merged.add(shot);
        }
        List<JSONObject> added = new ArrayList<>();
        JSONArray plus = new JSONArray();
        for (int i = 0; i < validated.length(); i++) {
            JSONObject shot = validated.getJSONObject(i);
            if(MerakiPlusImport.isPlus(shot)){plus.put(shot);continue;}
            if (!ids.add(shot.getString("start_utc"))) continue;
            CaptureColors.upgradeCapture(shot.optJSONObject("screen_capture"));
            added.add(shot);
        }
        if (added.isEmpty() && plus.length()==0) return 0;
        merged.addAll(added);
        merged.sort(Comparator.comparing(shot -> shot.optString("start_utc")));
        JSONArray next = new JSONArray(merged);
        if(plus.length()>0){MerakiPlusImport.Merge result=new MerakiPlusImport.Merge(next,plus);next=result.shots;added.addAll(result.added);}
        __activity.usage.importedShots(added);
        __activity.store.save(next);
        __activity.shots = next;
        return added.size();
    }

    static void fileOperationResult(MainActivity __activity, int request, int result, Intent data) {if(request==EXPORT_CHOSEN_SHOTS){
        ArrayList<String> ids=__activity.pendingShotExport;
        __activity.pendingShotExport=null;
        if(result==android.app.Activity.RESULT_OK&&data!=null&&data.getData()!=null){
            __activity.worker.execute(()->{try{__activity.writeChosenShots(data.getData(),ids);}catch(Exception e){__activity.toast("Export failed: "+e.getMessage());}});
        }
        return;
    }if(result!=android.app.Activity.RESULT_OK||data==null||data.getData()==null)return;__activity.worker.execute(()->{try{if(request==4){try(InputStream in=__activity.getContentResolver().openInputStream(data.getData())){__activity.recipes.importText(new String(com.rotarypumpers.meraki.MainActivity.readBounded(in,RecipeMediaStore.MAX_BACKUP_BYTES),StandardCharsets.UTF_8));}__activity.runOnUiThread(__activity::showRecipes);__activity.toast("Recipes imported; existing recipes retained");}else if(request==5){try(OutputStream out=__activity.getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot open destination");out.write(__activity.recipes.exportText().getBytes(StandardCharsets.UTF_8));}__activity.toast("Recipe backup saved");}else if(request==3){try(OutputStream out=__activity.getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot open destination");LogArchive.writeSupport(__activity.getFilesDir(),out,JournalBrowse.select(__activity.shots,"",0,false),__activity.maintenance.events(),BuildConfig.VERSION_NAME,BuildConfig.VERSION_CODE,UpdateNotices.prefs(__activity).getString("machine_build",""));}__activity.toast("Support ZIP saved");}else if(request==EXPORT_RECENT_SHOTS){__activity.writeRecentShots(data.getData());}else if(request==2){byte[] backupBytes=__activity.fullBackup().toString().getBytes(StandardCharsets.UTF_8);if(backupBytes.length>192*1024*1024)throw new IOException("Full backup exceeds supported import size");try(OutputStream out=__activity.getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot open backup destination");out.write(backupBytes);}__activity.toast("Backup saved");}else if(request==1){__activity.importShots(data.getData());}}catch(Exception e){__activity.toast("File operation failed: "+e.getMessage());}});}

    static boolean portableString(String key){
        return key.equals(RecordGrindEntry.UNASSIGNED)||key.equals("selected_recipe")||key.equals("bc_grinder_name")||key.equals("bc_method_name")
            ||key.matches("bc_bean_name_[0-9a-fA-F-]{36}")||key.equals("last_thing_sync");
    }
}
