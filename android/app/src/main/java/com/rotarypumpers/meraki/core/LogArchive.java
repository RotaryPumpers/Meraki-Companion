package com.rotarypumpers.meraki.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

/** App-owned files only. Journal backup remains a separate operation. */
public final class LogArchive {
    public static List<File> select(File directory) throws IOException {
        File[] files=directory.listFiles();
        if(files==null)throw new IOException("Recording folder unavailable");
        List<File> selected=new ArrayList<>();
        for(File f:files){
            String name=f.getName();
            if(f.isFile()&&!Files.isSymbolicLink(f.toPath())&&((name.equals("diagnostics.jsonl")||name.equals("grinder-events.jsonl")||name.equals("maintenance-v1.json"))||name.matches("session-[0-9]+\\.jsonl")))selected.add(f);
        }
        selected.sort(Comparator.comparing(File::getName));
        return selected;
    }
    public static void write(File directory,OutputStream output)throws IOException {
        List<File> selected=select(directory);
        if(selected.isEmpty())throw new IOException("No recording logs yet");
        try(ZipOutputStream zip=new ZipOutputStream(output)){writeLogs(selected,zip);}
    }

    public static void writeSupport(File directory,OutputStream output,JSONArray newest,JSONArray care,
                                    String appVersion,String displayVersion)throws IOException,JSONException {
        writeSupport(directory,output,newest,care,appVersion,0,displayVersion);
    }

    public static void writeSupport(File directory,OutputStream output,JSONArray newest,JSONArray care,
                                    String appVersion,int versionCode,String displayVersion)throws IOException,JSONException {
        try(ZipOutputStream zip=new ZipOutputStream(output)){
            writeLogs(select(directory),zip);
            JSONArray recent=new JSONArray();
            for(int i=0;i<Math.min(10,newest.length());i++)recent.put(project(newest.getJSONObject(i)));
            entry(zip,"shots.json",ShotPrivacy.exportShots(recent).toString());
            JSONArray events=new JSONArray();
            for(int i=0;i<care.length();i++)events.put(project(care.getJSONObject(i)));
            entry(zip,"care-events.json",events.toString());
            JSONObject versions=new JSONObject().put("companion",appVersion.matches("[0-9]+[.][0-9]+[.][0-9]+-beta[.][0-9]+[.][0-9]+(?:-cleanup-lab)?")?appVersion:"unknown")
                .put("companion_build",versionCode>0?versionCode:JSONObject.NULL)
                .put("display",SecureArmStream.recognizesBuild(displayVersion)?displayVersion:"unknown")
                .put("compatible_machine_payload","beta-0.2.5").put("installed_machine_payload","unknown").put("controller","unknown");
            entry(zip,"versions.json",versions.toString());
            entry(zip,"README.txt","Companion support report. Includes filtered recording logs, up to ten recent shots, Care events and version information. Times are retained for diagnosis. Unknown versions were not reported by the machine. Send this ZIP privately through the forum.");
        }
    }

    private static void entry(ZipOutputStream zip,String name,String value)throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void writeLogs(List<File> selected,ZipOutputStream zip)throws IOException {
            for (File file : selected) {
                zip.putNextEntry(new ZipEntry(file.getName()));
                try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                    if (file.getName().equals("maintenance-v1.json")) {
                        StringBuilder document = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) document.append(line).append('\n');
                        writeRecord(zip, document.toString());
                    } else {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (!line.trim().isEmpty()) writeRecord(zip, line);
                        }
                    }
                }
                zip.closeEntry();
            }
    }

    // Project only known telemetry. Unknown fields and free-form messages may contain
    // addresses, pairing material, or identifiers even when their field names look safe.
    private static final Set<String> MEASUREMENTS = words(
        "version uptime uptime_ns stream_protocol register_count period_ms sensor_synchronous " +
        "water_low tank_missing cleaning brew_active weight_g flow_raw p1_w grind_setting " +
        "dose_target_g yield_target_g brew_target_c native_seq native_read_duration_ns native_gap_ns " +
        "native_delivery_queue_ns previous_phone_delivery_ns previous_phone_processing_ns " +
        "phone_interarrival_ns previous_ack_wait_ns before_uptime after_uptime duration_s " +
        "native_read_duration_ms duration_estimate_s dose_setting_g cup_movement_detected settled_dose_g " +
        "settled_yield_g boiler_start_c complete finished enabled pressure_choice duration_setting_s cycles ml amount_g amount_l interrupted " +
        "hardness_dh hardness_ppm days shots flow_fault_active companion_build");
    private static final Set<String> TIMES = words("utc received_utc start_utc end_utc snoozed_until");
    private static final Set<String> GROUPS = words("profile reminders backflush descale preferences");
    private static final Set<String> CATEGORIES = words("type format source transport kind event association");
    private static final Set<String> VALUES = words(
        "metadata sample rp-display-cache-v1 paired_tls display_cache arm_display_cache auto manual " +
        "motor_command_and_grinder_scale preceding_grind_within_300_seconds water hot_water steam " +
        "group_flush tank_refill tank_removed tank_replaced water_low water_low_cleared sampling_gap no_water_flow backflush descale " +
        "secure_transport arm_stream_started shot_saved stopped backflush_detected backflush_log_failed " +
        "brew_start_skipped flow_fault_history_failed graph_stop home_appearance recipe_apply " +
        "recipe_step_result recording_connection_failure screen_save_failed water_session_failed");
    private static final Set<String> BOUNDS = words("start_bounds stop_bounds duration_bounds_s");

    private static Set<String> words(String names) {
        return new HashSet<>(Arrays.asList(names.split(" ")));
    }

    private static void writeRecord(ZipOutputStream zip, String text) throws IOException {
        try {
            JSONObject safe = project(new JSONObject(text));
            zip.write(safe.toString().getBytes(StandardCharsets.UTF_8));
            zip.write('\n');
        } catch (JSONException e) {
            throw new IOException("Invalid recording data");
        }
    }

    private static JSONObject project(JSONObject input) throws JSONException {
        JSONObject out = new JSONObject();
        Iterator<String> keys = input.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = input.get(key);
            if (MEASUREMENTS.contains(key) && (value instanceof Number || value instanceof Boolean)) {
                out.put(key, value);
            } else if (TIMES.contains(key) && value instanceof String) {
                try {
                    out.put(key, Instant.parse((String)value).toString());
                } catch (DateTimeParseException ignored) {
                    // An arbitrary string in a timestamp field is not support data.
                }
            } else if (CATEGORIES.contains(key) && VALUES.contains(value)) {
                out.put(key, value);
            } else if (GROUPS.contains(key) && value instanceof JSONObject) {
                out.put(key, project((JSONObject)value));
            } else if (value instanceof JSONArray) {
                JSONArray items = (JSONArray)value;
                if (key.equals("events") || key.equals("health") || key.equals("samples")) {
                    JSONArray safe = new JSONArray();
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject row = items.optJSONObject(i);
                        if (row != null) safe.put(project(row));
                    }
                    out.put(key, safe);
                } else if (key.equals("registers") || key.equals("raw_preferences") ||
                           key.equals("preferences") || BOUNDS.contains(key)) {
                    int limit = key.equals("registers") ? 112 : BOUNDS.contains(key) ? 2 : 13;
                    JSONArray safe = new JSONArray();
                    for (int i = 0; i < Math.min(items.length(), limit); i++) {
                        Object item = items.opt(i);
                        boolean hidden = key.equals("registers") && i >= 80 && i <= 111;
                        safe.put(hidden || !(item instanceof Number) ? 0 : item);
                    }
                    out.put(key, safe);
                }
            }
        }
        return out;
    }
}
