package com.rotarypumpers.meraki;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;

public final class MachinePeriodsTest {
    private final Instant reset=Instant.parse("2026-12-13T12:00:00Z");

    private JSONObject ledger() throws Exception {
        return new JSONObject().put("version",1)
                .put("brews",new JSONObject().put(reset.minusSeconds(60).toString(),1))
                .put("grinds",new JSONObject().put(reset.minusSeconds(90).toString(),18.0));
    }

    @Test public void boundaryKeepsHistoryAndAttributesNewEventsToNewMachine() throws Exception {
        JSONObject s=ledger();
        MachinePeriods.reset(s,reset);
        assertEquals(0,MachinePeriods.events(s,"brews").length());
        s.getJSONObject("brews").put(reset.toString(),1);
        assertEquals(1,MachinePeriods.events(s,"brews").length());
        assertEquals(0,MachinePeriods.events(s,"grinds").length());
        assertEquals(2,s.getJSONObject("brews").length());
        JSONObject old=s.getJSONArray("machine_periods").getJSONObject(0);
        assertEquals(reset.minusSeconds(90).toString(),old.getString("start_utc"));
        assertEquals(1,old.getInt("shots"));
        assertEquals(1,old.getInt("grinds"));
        assertEquals(reset.toString(),old.getString("end_utc"));
        assertTrue(MachinePeriods.canUndo(s,reset.plus(Duration.ofHours(24)).minusMillis(1)));
        assertFalse(MachinePeriods.canUndo(s,reset.plus(Duration.ofHours(24))));
    }

    @Test public void backupRoundTripUndoAndStaleReimport() throws Exception {
        JSONObject s=ledger();
        MachinePeriods.reset(s,reset);
        JSONObject older=new JSONObject(s.toString());
        UsageTotals dest=new UsageTotals(Files.createTempDirectory("period-test").toFile());
        dest.merge(older);
        dest.merge(older);
        assertEquals("0",dest.summary().shotCount);
        assertEquals(1,dest.previousMachines().size());
        s.getJSONObject("grinds").put(reset.plusSeconds(3).toString(),18);
        MachinePeriods.undo(s,reset.plusSeconds(6));
        dest.merge(s);
        dest.merge(older);
        assertEquals("1",dest.summary().shotCount);
        assertEquals("2",dest.summary().grindCount);
        assertTrue(dest.previousMachines().isEmpty());
        dest.merge(ledger());
        assertEquals("2",dest.summary().grindCount);
    }

    @Test public void importingAnotherTimelineKeepsBothReplacementDates() throws Exception {
        JSONObject first=ledger(),second=ledger();
        MachinePeriods.reset(first,reset);
        MachinePeriods.reset(second,reset.plusSeconds(80));
        MachinePeriods.merge(first,second);
        MachinePeriods.validate(first);
        assertEquals(2,MachinePeriods.labels(first).size());
        assertEquals(0,first.getJSONArray("machine_periods").getJSONObject(1).getInt("shots"));
    }

    @Test public void consecutiveReplacementsHaveContiguousPeriods() throws Exception {
        JSONObject s=ledger();
        MachinePeriods.reset(s,reset);
        s.getJSONObject("brews").put(reset.plusSeconds(1).toString(),1);
        MachinePeriods.reset(s,reset.plusSeconds(100));
        MachinePeriods.validate(s);
        assertEquals(2,MachinePeriods.labels(s).size());
        assertEquals(reset.toString(),s.getJSONArray("machine_periods").getJSONObject(1).getString("start_utc"));
        MachinePeriods.undo(s,reset.plusSeconds(101));
        assertEquals(1,MachinePeriods.events(s,"brews").length());
    }
}
