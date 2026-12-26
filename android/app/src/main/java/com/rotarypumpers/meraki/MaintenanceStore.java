package com.rotarypumpers.meraki;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Phone-only maintenance ledger. It never sends commands to the machine. */
final class MaintenanceStore {
    private final File file;
    private JSONObject state;
    private boolean failed;

    MaintenanceStore(File directory) { file = new File(directory, "maintenance-v1.json"); }

    private JSONObject defaults() throws JSONException {
        JSONObject profile = new JSONObject().put("water", "distilled_plain")
                .put("product", "").put("hardness_ppm", JSONObject.NULL).put("hardness_dh", JSONObject.NULL);
        JSONObject reminders = new JSONObject()
                .put("backflush", new JSONObject().put("days", 30).put("shots", 60).put("enabled", true).put("snoozed_until", JSONObject.NULL))
                .put("descale", new JSONObject().put("enabled", true).put("snoozed_until", JSONObject.NULL));
        return new JSONObject().put("version", 1).put("events", new JSONArray())
                .put("profile", profile).put("reminders", reminders).put("health", new JSONArray());
    }

    private synchronized void load() throws Exception {
        if (failed) throw new IOException("Maintenance history could not be read; writes are blocked to protect it");
        if (state != null) return;
        try {
            state = file.exists() ? new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)) : defaults();
            validate(state);
        } catch (Exception e) { failed = true; state = null; throw e; }
    }

    static void validate(JSONObject value) throws Exception {
        if (value.getInt("version") != 1) throw new IOException("Unsupported maintenance data version");
        JSONArray events = value.getJSONArray("events");
        if (events.length() > 100000) throw new IOException("Maintenance history is too large");
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < events.length(); i++) {
            JSONObject event = events.getJSONObject(i);
            String id = event.getString("id"), kind = event.getString("kind");
            Instant.parse(event.getString("utc"));
            if(event.has("edited_at"))Instant.parse(event.getString("edited_at"));
            if (!ids.add(id) || id.length() > 100) throw new IOException("Invalid maintenance event ID");
            if (!kind.equals("backflush") && !kind.equals("descale") && !kind.equals("water") && !kind.equals("tank_refill") && !kind.equals("no_water_flow") && !kind.equals("tank_removed") && !kind.equals("group_flush") && !kind.equals("steam") && !kind.equals("hot_water") && !kind.equals("grinder_clean") && !kind.equals("steam_wand_soak") && !kind.equals("steam_use"))
                throw new IOException("Unknown maintenance event type");
            if (event.optString("source", "manual").length() > 24) throw new IOException("Invalid event source");
            if (kind.equals("backflush")) {
                int cycles = event.getInt("cycles");
                if (cycles < 1 || (cycles > 2 && !event.optString("source").equals("auto")))
                    throw new IOException("Invalid backflush cycle count");
            }
            if (kind.equals("water")) {
                double amount = event.getDouble("amount_l");
                if (!Double.isFinite(amount) || amount <= 0 || amount > 100) throw new IOException("Water amount is outside the supported range");
                if (event.getString("water").length() > 32 || event.optString("product", "").length() > 80) throw new IOException("Water profile value is too long");
            }
        }
        deletionIds(value); // optional, backwards compatible
        JSONObject profile = value.getJSONObject("profile");
        if (!waterTypes().contains(profile.getString("water")) || profile.optString("product", "").length() > 80)
            throw new IOException("Invalid water profile");
        JSONObject reminders = value.getJSONObject("reminders").getJSONObject("backflush");
        if (reminders.getInt("days") < 1 || reminders.getInt("days") > 365 || reminders.getInt("shots") < 1 || reminders.getInt("shots") > 10000)
            throw new IOException("Invalid backflush reminder interval");
        value.getJSONArray("health");
    }

    static Set<String> waterTypes() {
        Set<String> values = new HashSet<>();
        values.add("tap"); values.add("filtered");
        values.add("ro_minerals"); values.add("ro_plain");
        values.add("distilled_minerals"); values.add("distilled_plain");
        // Keep legacy identifiers valid so existing 0.4.64 profiles and history remain readable.
        values.add("ro"); values.add("distilled");
        values.add("softened_tap"); values.add("bottled_spring");
        return values;
    }

    private void save(JSONObject next) throws Exception {
        validate(next);
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temp)) {
            output.write(next.toString().getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        state = next;
    }

    private static Set<String> deletionIds(JSONObject value)throws Exception{
        Set<String> ids=new LinkedHashSet<>();
        if(!value.has("deleted_manual_ids"))return ids;
        JSONArray deleted=value.getJSONArray("deleted_manual_ids");
        if(deleted.length()>100000)throw new IOException("Too many deleted maintenance entries");
        for(int i=0;i<deleted.length();i++){
            String id=deleted.getString(i);
            if(id.isEmpty()||id.length()>100||!ids.add(id))throw new IOException("Invalid deleted maintenance event ID");
        }
        return ids;
    }
    static boolean manualJob(String kind){
        return "backflush".equals(kind)||"descale".equals(kind)||"water".equals(kind)||"grinder_clean".equals(kind)||"steam_wand_soak".equals(kind);
    }
    static boolean editable(JSONObject event){
        return "manual".equals(event.optString("source"))&&(manualJob(event.optString("kind"))||"tank_refill".equals(event.optString("kind")));
    }
    private static Instant edited(JSONObject e){
        return e.has("edited_at")?Instant.parse(e.optString("edited_at")):Instant.MIN;
    }
    private static JSONArray deletedArray(Set<String> ids){return new JSONArray(ids);}
    synchronized JSONObject portable() throws Exception {
        load();
        JSONObject copy=new JSONObject(state,new String[]{"version","profile","reminders","health"}).put("events",backup());
        if(state.has("deleted_manual_ids"))copy.put("deleted_manual_ids",deletedArray(deletionIds(state)));
        return copy;
    }
    synchronized void restorePortable(JSONObject incoming) throws Exception {
        validate(incoming);
        load();
        JSONObject next=new JSONObject(state.toString());
        for(String key:new String[]{"profile","reminders","health"})next.put(key,incoming.get(key));
        Set<String> deleted=deletionIds(next);deleted.addAll(deletionIds(incoming));
        Map<String,JSONObject> merged=new LinkedHashMap<>();
        for(JSONArray array:new JSONArray[]{next.getJSONArray("events"),incoming.getJSONArray("events")}){
            for(int i=0;i<array.length();i++){
                JSONObject event=array.getJSONObject(i);String id=event.getString("id");
                if(editable(event)&&deleted.contains(id))continue;
                JSONObject old=merged.get(id);
                // Never overwrite machine-recorded events; only a newer manual edit wins.
                if(old==null||editable(old)&&editable(event)&&edited(event).isAfter(edited(old)))merged.put(id,new JSONObject(event.toString()));
            }
        }
        next.put("events",new JSONArray(merged.values()));
        if(!deleted.isEmpty()||next.has("deleted_manual_ids"))next.put("deleted_manual_ids",deletedArray(deleted));
        save(next);
    }

    synchronized JSONObject profile() throws Exception { load(); return new JSONObject(state.getJSONObject("profile").toString()); }
    synchronized JSONArray events() throws Exception { load(); return new JSONArray(state.getJSONArray("events").toString()); }
    static boolean waterBatch(JSONObject event) {
        return "water".equals(event.optString("kind")) ||
                "tank_refill".equals(event.optString("kind")) && "manual".equals(event.optString("source","manual"));
    }
    synchronized JSONArray backup() throws Exception {
        JSONArray copy=events();
        for(int i=0;i<copy.length();i++){JSONObject e=copy.getJSONObject(i);if(waterBatch(e))e.put("label","New water batch");}
        return copy;
    }
    synchronized JSONObject backflushReminder() throws Exception { load(); return new JSONObject(state.getJSONObject("reminders").getJSONObject("backflush").toString()); }

    synchronized void updateProfile(String water, String product, Double ppm, Double dH) throws Exception {
        load();
        if (!waterTypes().contains(water)) throw new IOException("Choose a water type");
        String name = product == null ? "" : product.trim();
        if (name.length() > 80) throw new IOException("Product name must be 80 characters or fewer");
        if (ppm != null && (!Double.isFinite(ppm) || ppm < 0 || ppm > 5000)) throw new IOException("Hardness ppm must be between 0 and 5000");
        if (dH != null && (!Double.isFinite(dH) || dH < 0 || dH > 280)) throw new IOException("Hardness °dH must be between 0 and 280");
        JSONObject next = new JSONObject(state.toString());
        next.put("profile", new JSONObject().put("water", water).put("product", name)
                .put("hardness_ppm", ppm == null ? JSONObject.NULL : ppm)
                .put("hardness_dh", dH == null ? JSONObject.NULL : dH));
        save(next);
    }

    synchronized void markBackflush(int cycles) throws Exception { addBackflush(cycles); }
    synchronized String addBackflush(int cycles) throws Exception {
        if (cycles < 1 || cycles > 2) throw new IOException("Choose one or two cycles");
        return append(new JSONObject().put("kind", "backflush").put("source", "manual").put("cycles", cycles));
    }

    synchronized void logDetectedBackflush(int cycles) throws Exception {
        if (cycles < 1) throw new IOException("Missing backflush cycles");
        append(new JSONObject().put("kind", "backflush").put("source", "auto").put("cycles", cycles));
    }

    synchronized void observeFlowFault(com.rotarypumpers.meraki.core.Sample sample,String machine) throws Exception {
        load();
        boolean active=sample.noWaterFlow();
        if(active==state.optBoolean("flow_fault_active") && (!active || machine.equals(state.optString("flow_fault_machine"))))return;
        JSONObject next=new JSONObject(state.toString());
        next.put("flow_fault_active",active).put("flow_fault_machine",machine);
        if(active) next.getJSONArray("events").put(new JSONObject().put("id",java.util.UUID.randomUUID().toString())
            .put("utc",sample.utc).put("kind","no_water_flow").put("source","auto"));
        save(next);
    }

    synchronized void logSession(String kind,double duration,double volume,Instant at) throws Exception {
        JSONObject event=new JSONObject().put("kind",kind).put("source","auto").put("duration_s",duration);
        if(kind.equals("hot_water")||kind.equals("group_flush"))event.put("ml",volume);
        append(event,at);
    }

    synchronized void finishPour(String kind,double duration,double volume,Instant start,JSONObject fault) throws Exception {
        if(fault==null){if(!kind.equals("shot"))logSession(kind,duration,volume,start);return;}
        load();
        JSONObject next=new JSONObject(state.toString());
        JSONArray events=next.getJSONArray("events");
        if(kind.equals("hot_water"))events.put(new JSONObject().put("id",UUID.randomUUID().toString())
            .put("utc",start.toString()).put("source","auto").put("kind",kind)
            .put("duration_s",duration).put("ml",volume).put("interrupted",true));
        events.put(fault);
        save(next);
    }

    synchronized void markGrinderClean() throws Exception { addGrinderClean(); }
    synchronized String addGrinderClean() throws Exception {
        return append(new JSONObject().put("kind","grinder_clean").put("source","manual"));
    }
    synchronized void markSteamWandSoak() throws Exception { addSteamWandSoak(); }
    synchronized String addSteamWandSoak() throws Exception {
        return append(new JSONObject().put("kind","steam_wand_soak").put("source","manual"));
    }
    synchronized void logSteamUse(Instant at) throws Exception {
        append(new JSONObject().put("kind","steam_use").put("source","auto"),at);
    }

    synchronized void markDescale() throws Exception { addDescale(); }
    synchronized String addDescale() throws Exception {
        return append(new JSONObject().put("kind", "descale").put("source", "manual"));
    }

    synchronized void logWater(double amountLiters, String water, String product) throws Exception {
        addWater(amountLiters, water, product, Instant.now());
    }

    synchronized void logWater(double amountLiters, String water, String product, Instant at) throws Exception { addWater(amountLiters, water, product, at); }
    synchronized String addWater(double amountLiters, String water, String product, Instant at) throws Exception {
        if (!waterTypes().contains(water)) throw new IOException("Choose a water type");
        if (at == null || at.isAfter(Instant.now().plusSeconds(60)) || at.isBefore(Instant.now().minusSeconds(10L*365*24*3600)))
            throw new IOException("Choose a date within the last ten years and not in the future");
        String name = product == null ? "" : product.trim();
        if (name.length() > 80) throw new IOException("Product name must be 80 characters or fewer");
        return append(new JSONObject().put("kind", "water").put("source", "manual").put("amount_l", amountLiters)
                .put("water", water).put("product", name), at);
    }

    private synchronized String append(JSONObject fields) throws Exception { return append(fields, Instant.now()); }

    private synchronized String append(JSONObject fields, Instant at) throws Exception {
        load();
        JSONObject event = new JSONObject(fields.toString());
        String utc = at.toString();
        event.put("utc", utc).put("id", utc + "#" + UUID.randomUUID().toString().substring(0, 8));
        JSONObject next = new JSONObject(state.toString());
        next.getJSONArray("events").put(event);
        save(next);
        return event.getString("id");
    }

    private JSONObject requireManual(JSONArray events,String id)throws Exception{
        for(int i=0;i<events.length();i++){
            JSONObject event=events.getJSONObject(i);
            if(id.equals(event.optString("id"))&&editable(event))return event;
        }
        throw new IOException("Only a manual Care entry can be changed, and it may already be gone");
    }
    private static void markEdited(JSONObject event)throws Exception{
        Instant now=Instant.now(),previous=edited(event);
        event.put("edited_at",(now.isAfter(previous)?now:previous.plusNanos(1)).toString());
    }
    synchronized void moveManual(String id,String kind,int cycles,double amount,String water,String product)throws Exception{
        if(!manualJob(kind))throw new IOException("Choose a Care job");
        load();JSONObject next=new JSONObject(state.toString());
        JSONObject old=requireManual(next.getJSONArray("events"),id);
        if(kind.equals(old.optString("kind")))return;
        // Keep ID, timestamp and source. Remove old job-only details.
        for(String key:new String[]{"cycles","amount_l","water","product","label"})old.remove(key);
        old.put("kind",kind);
        if("backflush".equals(kind))old.put("cycles",cycles);
        if("water".equals(kind)){
            if(!waterTypes().contains(water))throw new IOException("Choose a water type");
            old.put("amount_l",amount).put("water",water).put("product",product==null?"":product.trim());
        }
        markEdited(old);save(next);
    }
    synchronized void changeManualDate(String id,Instant at)throws Exception{
        if(at==null||at.isAfter(Instant.now().plusSeconds(60))||at.isBefore(Instant.now().minusSeconds(10L*365*24*3600)))throw new IOException("Choose a date within the last ten years and not in the future");
        load();JSONObject next=new JSONObject(state.toString());JSONObject event=requireManual(next.getJSONArray("events"),id);
        event.put("utc",at.toString());markEdited(event);save(next);
    }
    synchronized void removeManual(String id) throws Exception {
        load();JSONObject next=new JSONObject(state.toString());JSONArray source=next.getJSONArray("events"),kept=new JSONArray();
        requireManual(source,id);
        for(int i=0;i<source.length();i++){JSONObject event=source.getJSONObject(i);if(!id.equals(event.optString("id")))kept.put(event);}
        Set<String> deleted=deletionIds(next);deleted.add(id);
        next.put("events",kept).put("deleted_manual_ids",deletedArray(deleted));save(next);
    }
}
