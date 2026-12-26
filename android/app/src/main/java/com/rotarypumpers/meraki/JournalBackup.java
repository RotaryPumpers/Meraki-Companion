package com.rotarypumpers.meraki;

import java.io.File;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;

/** Portable journal data. Machine identities and recorder credentials have no fields here. */
final class JournalBackup {
    static final String FORMAT="meraki-companion-backup-v2";
    static JSONObject export(File dir, JSONArray shots, UsageTotals usage, MaintenanceStore care,
                             JSONObject settings, String trace) throws Exception {
        JSONObject library=new JSONObject(new RecipeStore(dir).exportText());
        JSONObject totals=usage.backup();
        if(!totals.has("machine_periods"))totals.put("machine_periods",new JSONArray());
        JSONObject options=new JSONObject(settings.toString());
        if(!options.has(DialHintSettings.KEY))options.put(DialHintSettings.KEY,true);
        boolean animations=false;
        for(String kind:new String[]{"dose","brew","steam"}){
            String key="record_animation_"+kind;
            boolean enabled=options.optBoolean(key,false);
            options.put(key,enabled);
            animations|=enabled;
        }
        options.put("record_animation_enabled",settings.optBoolean("record_animation_enabled",animations || !settings.has("record_animation_enabled") && !settings.has("record_animation_dose") && !settings.has("record_animation_brew") && !settings.has("record_animation_steam")));
        JSONObject result=new JSONObject().put("format",FORMAT).put("shots",com.rotarypumpers.meraki.core.ShotPrivacy.exportShots(shots))
            .put("bags",library.remove("bags")).put("recipes",library)
            .put("usage_totals",totals).put("care",care.portable()).put("settings",options);
        if(trace!=null)result.put("last_heat_up",new JSONObject(trace));
        return result;
    }

    static void validate(JSONObject data) throws Exception {
        if(!FORMAT.equals(data.getString("format")))throw new IOException("Unsupported backup version");
        BagStore.validate(data.getJSONArray("bags"));
        RecipeStore.decode(data.getJSONObject("recipes").toString());
        UsageTotals.validateBackup(data.getJSONObject("usage_totals"));
        MaintenanceStore.validate(data.getJSONObject("care"));
        JSONObject settings=data.getJSONObject("settings");
        if(settings.has("forum_base"))com.rotarypumpers.meraki.sync.ForumSync.normalizeBase(settings.getString("forum_base"));
        String thing=settings.optString("thing_host");
        if(!thing.isEmpty())com.rotarypumpers.meraki.core.MachineAddress.privateIpv4(thing);
        for(java.util.Iterator<String> it=settings.keys();it.hasNext();){
            String key=it.next();
            if(key.startsWith("record_animation_")||key.equals("steam_reminder")||key.equals("notices")||key.equals(DialHintSettings.KEY)){
                if(!(settings.get(key) instanceof Boolean))throw new IOException("Invalid backup switch");
            }else if(!(settings.get(key) instanceof String))throw new IOException("Invalid backup preference");
        }
        if(data.has("last_heat_up"))HeatTrace.decode(data.getJSONObject("last_heat_up").toString());
    }

    static void restoreLibrary(File dir, MaintenanceStore care, JSONObject data) throws Exception {
        JSONObject recipes=new JSONObject(data.getJSONObject("recipes").toString()).put("bags",data.getJSONArray("bags"));
        new RecipeStore(dir).importText(recipes.toString());
        care.restorePortable(data.getJSONObject("care"));
    }
}
