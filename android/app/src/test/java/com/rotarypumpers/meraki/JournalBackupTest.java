package com.rotarypumpers.meraki;
import com.rotarypumpers.meraki.core.Sample;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class JournalBackupTest {
    private static int[] ints(JSONArray a)throws Exception {
        int[] values=new int[a.length()];
        for(int i=0;i<values.length;i++)values[i]=a.getInt(i);
        return values;
    }
    @Test public void interruptedShotAndIdleRemoval() throws Exception {
        MaintenanceStore care=new MaintenanceStore(Files.createTempDirectory("companion-shot").toFile());
        WaterSessions sessions=new WaterSessions();
        final com.rotarypumpers.meraki.core.Recorder.Shot[] stopped={null};
        com.rotarypumpers.meraki.core.Recorder recorder=new com.rotarypumpers.meraki.core.Recorder(
            new com.rotarypumpers.meraki.core.Recorder.Listener(){
                public void saved(com.rotarypumpers.meraki.core.Recorder.Shot shot){}
                public void stopped(com.rotarypumpers.meraki.core.Recorder.Shot shot){stopped[0]=shot;}
            },.75);
        for(int i=0;i<14;i++){
            int[] r=new int[112];
            if(i==1||i>=10)r[36]=0x8000;
            if(i>=5 && i<10){r[22]=1;r[39]=(i-5)*8;}
            if(i>=10)r[39]=40;
            r[41]=957;
            Sample sample=new Sample(i*.5,r,new int[13],Instant.ofEpochMilli(1700000000000L+i*500L).toString());
            recorder.accept(sample);sessions.accept(sample,care);
        }
        assertNotNull(stopped[0]);
        assertEquals("tank_removed",JsonStore.shot(stopped[0]).getString("interruption_reason"));
        assertEquals(1,care.events().length());
        assertEquals("shot",care.events().getJSONObject(0).getString("activity"));
        assertEquals(4,care.events().getJSONObject(0).getDouble("amount_g"),0);
    }
    @Test public void untouchedBackupIncludesExplicitDefaults() throws Exception {
        File dir=Files.createTempDirectory("companion-defaults").toFile();
        UsageTotals totals=new UsageTotals(dir);
        JSONObject backup=JournalBackup.export(dir,new JSONArray(),totals,new MaintenanceStore(dir),new JSONObject(),null);
        JournalBackup.validate(backup);
        JSONObject ledger=backup.getJSONObject("usage_totals");
        assertEquals(0,ledger.getJSONArray("machine_periods").length());
        assertFalse(ledger.has("periods_updated_utc"));
        JSONObject settings=backup.getJSONObject("settings");
        assertFalse(settings.getBoolean("record_animation_enabled"));
        for(String kind:new String[]{"dose","brew","steam"})assertFalse(settings.getBoolean("record_animation_"+kind));
        JSONObject existing=totals.backup();
        MachinePeriods.reset(existing,Instant.parse("2026-12-14T12:00:00Z"));
        totals.merge(existing);
        totals.merge(ledger);
        assertEquals(1,totals.backup().getJSONArray("machine_periods").length());
    }
    @Test public void replayTankRemovalAndRestoreFreshStores() throws Exception {
        File source=Files.createTempDirectory("companion-recording").toFile();
        MaintenanceStore care=new MaintenanceStore(source);
        WaterSessions sessions=new WaterSessions();
        try(BufferedReader lines=new BufferedReader(new InputStreamReader(getClass().getResourceAsStream("/tank-removal-hot-water.jsonl"),StandardCharsets.UTF_8))){
            String line;
            while((line=lines.readLine())!=null){
                JSONObject r=new JSONObject(line);
                Sample sample=new Sample(r.getDouble("uptime"),ints(r.getJSONArray("registers")),ints(r.getJSONArray("raw_preferences")),r.getString("received_utc"));
                assertFalse(sample.noWaterFlow());
                sessions.accept(sample,care);
                care.observeFlowFault(sample,"private-machine-identity");
            }
        }
        JSONArray events=care.events();
        assertEquals(2,events.length());
        assertTrue(events.getJSONObject(0).getBoolean("interrupted"));
        JSONObject removal=events.getJSONObject(1);
        assertEquals("tank_removed",removal.getString("kind"));
        assertEquals(42.8,removal.getDouble("amount_g"),0.001);
        assertEquals(5,removal.getDouble("duration_s"),0.6);
        care.markDescale();
        care.logSession("steam",9,0,Instant.parse("2026-12-14T18:00:00Z"));
        care.updateProfile("filtered","Filter",80.0,null);
        int[] faultRegisters=new int[112];faultRegisters[35]=0x8000;
        care.observeFlowFault(new Sample(1000,faultRegisters,new int[13],"2026-12-14T18:01:00Z"),"private-machine-identity");
        JSONObject bag=new JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("name","House");
        new BagStore(source).put(bag);
        UsageTotals usage=new UsageTotals(source);
        JSONObject ledger=usage.backup();
        MachinePeriods.reset(ledger,Instant.parse("2026-12-13T12:00:00Z"));
        usage.merge(ledger);
        JSONObject recipe=new JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("name","Latte")
            .put("bag_id",bag.getString("id")).put("dose_g",18).put("yield_g",36).put("grind",13).put("brew_c",88);
        new RecipeStore(source).importText(RecipeStore.encode(new JSONArray().put(recipe)));
        String heat="{\"utc\":\"2026-12-14T12:01:30Z\",\"points\":[[90,94,72,125,0]]}";
        JSONObject shot=new JSONObject().put("start_utc","2026-12-14T18:02:00Z").put("favourite",true)
            .put("boiler_start_c",95.7).put("samples",new JSONArray().put(new JSONObject().put("uptime",120).put("registers",new JSONArray(new int[112]))));
        JsonStore journal=new JsonStore(source);
        journal.save(new JSONArray().put(shot));
        JSONObject options=new JSONObject().put("notices",false).put("record_animation_brew",true)
            .put("bc_grinder_name","Meraki").put("thing_host","192.168.1.10")
            .put("visualizer_name","Owner").put("forum_base","https://rotarypumpers.com");
        JSONObject backup=JournalBackup.export(source,journal.load(),usage,care,options,heat);
        assertTrue(backup.getJSONObject("settings").getBoolean("record_animation_enabled"));
        assertFalse(backup.toString().contains("private-machine-identity"));
        File clean=Files.createTempDirectory("companion-new-phone").toFile();
        JSONObject imported=new JSONObject(backup.toString());
        JournalBackup.validate(imported);
        MaintenanceStore restored=new MaintenanceStore(clean);
        JournalBackup.restoreLibrary(clean,restored,imported);
        JournalBackup.restoreLibrary(clean,restored,imported);
        UsageTotals restoredUsage=new UsageTotals(clean);
        restoredUsage.merge(imported.getJSONObject("usage_totals"));
        JsonStore restoredJournal=new JsonStore(clean);
        restoredJournal.save(JsonStore.validImportedShots(imported.getJSONArray("shots")));
        assertTrue(restoredJournal.load().getJSONObject(0).getBoolean("favourite"));
        assertEquals(95.7,restoredJournal.load().getJSONObject(0).getDouble("boiler_start_c"),0);
        assertEquals("House",new BagStore(clean).load().getJSONObject(0).getString("name"));
        assertEquals("filtered",restored.profile().getString("water"));
        assertEquals(5,restored.events().length());
        assertEquals("Latte",new RecipeStore(clean).load().getJSONObject(0).getString("name"));
        assertEquals(1,restoredUsage.backup().getJSONArray("machine_periods").length());
        assertEquals(90,HeatTrace.decode(imported.getJSONObject("last_heat_up").toString()).elapsed(),0);
        assertFalse(imported.getJSONObject("settings").getBoolean("notices"));
    }
}
