package com.rotarypumpers.meraki;

import org.junit.Test;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertEquals;

public class ShotExport155Test {
    private static final ZoneId LOCAL = ZoneId.of("America/Los_Angeles");

    @Test public void singleShotUsesLocalDateAnd24HourTime() {
        assertEquals("meraki-shot-2026-12-22-0722.json",
            BackupExportScreen.shotExportFilename(Collections.singletonList("2026-12-22T15:22:59Z"), LOCAL, "fallback.json"));
        assertEquals("meraki-shot-2026-12-21-2305.json",
            BackupExportScreen.shotExportFilename(Collections.singletonList("2026-12-22T07:05:00Z"), LOCAL, "fallback.json"));
    }

    @Test public void chosenShotsUseLocalDateRangeRegardlessOfSelectionOrder() {
        assertEquals("meraki-shots-2026-12-19-to-2026-12-22.json",
            BackupExportScreen.shotExportFilename(Arrays.asList("2026-12-22T15:22:00Z",
                "2026-12-20T07:59:00Z", "2026-12-21T17:00:00Z"), LOCAL, "fallback.json"));
    }

    @Test public void sameDayRangeAndLegacyFallback() {
        assertEquals("meraki-shots-2026-12-22-to-2026-12-22.json",
            BackupExportScreen.shotExportFilename(Arrays.asList("2026-12-22T15:22:00Z",
                "2026-12-22T16:30:00Z"), LOCAL, "fallback.json"));
        assertEquals("fallback.json", BackupExportScreen.shotExportFilename(Collections.singletonList("invalid"), LOCAL, "fallback.json"));
        assertEquals("fallback.json", BackupExportScreen.shotExportFilename(Collections.emptyList(), LOCAL, "fallback.json"));
    }

    @Test public void lastTenUseSameJournalSelectionAsBefore() throws Exception {
        JSONArray journal = new JSONArray();
        for (int day = 1; day <= 12; day++) {
            journal.put(new JSONObject().put("start_utc", String.format(java.util.Locale.ROOT,
                "2026-12-%02dT16:00:00Z", day)).put("duration_estimate_s", 28));
        }
        journal.put(new JSONObject().put("start_utc", "2026-12-13T16:00:00Z").put("duration_estimate_s", 5));
        JSONArray recent = BackupExportScreen.recentShots(journal);
        assertEquals(10, recent.length());
        assertEquals("2026-12-12T16:00:00Z", recent.getJSONObject(0).getString("start_utc"));
        assertEquals("2026-12-03T16:00:00Z", recent.getJSONObject(9).getString("start_utc"));
    }

    @Test public void aboutShowsReleaseVersionAndBuild() {
        assertEquals("About Companion · 0.4.72-beta.6.2 · Build 155", AppNotes.title("0.4.72-beta.6.2", 155));
    }
}
