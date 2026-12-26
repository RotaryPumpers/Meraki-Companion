package com.rotarypumpers.meraki;

import org.json.*;
import org.junit.Test;
import java.io.File;
import java.nio.file.Files;
import java.time.Instant;
import com.rotarypumpers.meraki.core.SteamReminderState;
import static org.junit.Assert.*;

public class CareDueTest {
    private static final Instant NOW=Instant.parse("2026-12-23T12:00:00Z");
    private static JSONObject event(String kind,Instant at)throws Exception{
        return new JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("kind",kind).put("source","manual").put("utc",at.toString());
    }
    @Test public void updateWordingExplicitlyExcludesMerakiFirmware(){
        assertEquals("Update Companion on the machine",MachineMaintenance.UPDATE_TITLE);
        assertEquals("Downloading Companion for the machine",MachineMaintenance.UPDATE_DOWNLOAD);
        assertEquals("This updates only Companion's own service on your Meraki. It never changes Meraki's firmware. Removing Companion restores the original startup files.",MachineMaintenance.UPDATE_SCOPE);
    }
    @Test public void waterDueAtThirtyDaysAndNewLogResets()throws Exception {
        JSONArray events=new JSONArray();
        assertFalse(CareDue.water(events,NOW).due());
        events.put(event("water",NOW.minusSeconds(30*86400L)));
        assertFalse(CareDue.water(events,NOW.minusSeconds(1)).due());
        assertTrue(CareDue.water(events,NOW).due());
        events.put(event("water",NOW));
        assertFalse(CareDue.water(events,NOW).due());
        File dir=Files.createTempDirectory("care-water-dot").toFile();
        MaintenanceStore store=new MaintenanceStore(dir);UsageTotals usage=new UsageTotals(dir);
        JSONObject portable=store.portable();
        portable.getJSONArray("events").put(event("water",NOW.minusSeconds(30*86400L)).put("amount_l",3.8).put("water","filtered"));
        store.restorePortable(portable);assertEquals(1,CareDue.count(store,usage,NOW));
        portable.getJSONArray("events").put(event("water",NOW).put("amount_l",3.8).put("water","filtered"));
        store.restorePortable(portable);assertEquals(0,CareDue.count(store,usage,NOW));
    }
    @Test public void grinderDueAtFourteenDays()throws Exception{
        JSONArray events=new JSONArray();
        assertFalse(CareDue.grinder(events,NOW).due());
        events.put(event("grinder_clean",NOW.minusSeconds(14*86400L)));
        assertFalse(CareDue.grinder(events,NOW.minusSeconds(1)).due());
        assertTrue(CareDue.grinder(events,NOW).due());
        events.put(event("grinder_clean",NOW));
        assertFalse(CareDue.grinder(events,NOW).due());
    }
    @Test public void steamDueAtSevenDaysOrFifteenQualifiedUses()throws Exception{
        JSONArray events=new JSONArray().put(event("steam_wand_soak",NOW.minusSeconds(7*86400L)));
        assertFalse(CareDue.steam(events,NOW.minusSeconds(1)).due());
        assertTrue(CareDue.steam(events,NOW).due());
        events.put(event("steam_wand_soak",NOW.minusSeconds(3600)));
        SteamReminderState state=new SteamReminderState();
        for(int n=0;n<15;n++){
            double start=n*140; // continuous samples; real use, not a purge
            boolean accepted=false;
            for(int sec=0;sec<140;sec++){
                if(state.accept(start+sec,sec<10,false)){
                    assertFalse(accepted);accepted=true;
                    events.put(event("steam_use",NOW.minusSeconds(3500-n*140)));
                }
            }
            assertTrue(accepted);
            assertEquals(n+1,CareDue.steam(events,NOW).uses());
            assertEquals(n==14,CareDue.steam(events,NOW).due());
        }
        events.put(event("steam_wand_soak",NOW));
        assertFalse(CareDue.steam(events,NOW).due());
        assertEquals(0,CareDue.steam(events,NOW).uses());
    }
    @Test public void legacyBackupImportAndNewEventsRoundTrip()throws Exception{
        File source=Files.createTempDirectory("care156-source").toFile(),dest=Files.createTempDirectory("care156-dest").toFile();
        MaintenanceStore care=new MaintenanceStore(source),restored=new MaintenanceStore(dest);
        UsageTotals usage=new UsageTotals(source);
        JSONObject old=JournalBackup.export(source,new JSONArray(),usage,care,new JSONObject(),null);
        JournalBackup.validate(old);JournalBackup.restoreLibrary(dest,restored,old);
        assertEquals(0,restored.events().length());
        restored.markGrinderClean();restored.markSteamWandSoak();
        for(int i=0;i<15;i++)restored.logSteamUse(Instant.now().plusSeconds(i+1));
        Instant later=Instant.now().plusSeconds(20);
        assertTrue(CareDue.steam(restored.events(),later).due());
        // Reset using a deterministic manual event after the prior uses, not machine data.
        JSONObject portable=restored.portable();
        portable.getJSONArray("events").put(event("steam_wand_soak",later));
        restored.restorePortable(portable);
        assertFalse(CareDue.steam(restored.events(),later).due());
        assertFalse(CareDue.grinder(restored.events(),later).due());
        JSONObject backup=JournalBackup.export(dest,new JSONArray(),new UsageTotals(dest),restored,new JSONObject(),null);
        JournalBackup.validate(backup);
        MaintenanceStore copy=new MaintenanceStore(source);JournalBackup.restoreLibrary(source,copy,backup);
        assertEquals(restored.events().length(),copy.events().length());
        assertEquals(0,CareDue.count(copy,usage,later));
    }
    @Test public void existingBackflushRuleUnchanged()throws Exception{
        JSONObject e=event("backflush",NOW.minusSeconds(86400)).put("cycles",2);
        JSONArray events=new JSONArray().put(e);
        JSONObject rule=new JSONObject().put("days",30).put("shots",60);
        JSONObject brews=new JSONObject();
        for(int i=0;i<59;i++)brews.put(NOW.minusSeconds(i).toString(),1);
        assertFalse(CareDue.backflush(events,rule,brews,NOW));
        brews.put(NOW.minusSeconds(59).toString(),1);
        assertTrue(CareDue.backflush(events,rule,brews,NOW));
        assertTrue(CareDue.backflush(events,rule,new JSONObject(),NOW.plusSeconds(29*86400L)));
    }
}
