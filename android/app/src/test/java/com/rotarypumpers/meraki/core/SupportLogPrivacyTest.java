package com.rotarypumpers.meraki.core;

import org.json.*;
import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.Assert.*;

public class SupportLogPrivacyTest {
    @Test public void sanitizedArchivePreservesTimesAndMeasurements() throws Exception {
        Path dir = Files.createTempDirectory("support-export");
        String time = "2000-01-01T00:00:12.345Z";
        JSONObject secrets = new JSONObject().put("pid",99).put("start_ticks",456).put("app_pointer",789)
            .put("host","machine.local").put("ip","192.0.2.1").put("mac","02:00:00:00:00:01")
            .put("pairing",new JSONObject().put("token","pair-secret")).put("reason","socket at [2001:db8::7]")
            .put("source","machine.local").put("utc",time);
        int[] registers = new int[112];
        Arrays.fill(registers,19191);
        Arrays.fill(registers,80,104,28765);
        JSONObject sample = new JSONObject(secrets.toString()).put("received_utc",time)
            .put("registers",new JSONArray(registers)).put("weight_g",42.8);
        String metadata = new JSONObject(secrets.toString()).put("type","metadata").toString();
        Map<String,String> files = new LinkedHashMap<>();
        files.put("session-123.jsonl",metadata+"\n"+sample+"\n"+sample);
        files.put("diagnostics.jsonl",secrets.toString());
        files.put("grinder-events.jsonl",secrets.toString());
        files.put("maintenance-v1.json",new JSONObject().put("flow_fault_machine","pair-secret")
            .put("events",new JSONArray().put(secrets)).toString());
        for (Map.Entry<String,String> f : files.entrySet())
            Files.write(dir.resolve(f.getKey()),f.getValue().getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        LogArchive.write(dir.toFile(), bytes);
        Set<String> entries = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries.add(entry.getName());
                String content = new String(zip.readAllBytes(),StandardCharsets.UTF_8);
                assertTrue(content.contains(time));
                for (String secret : new String[]{"pid","start_ticks","app_pointer","machine.local","192.0.2.1",
                    "02:00:00:00:00:01","pair-secret","pairing","flow_fault_machine","2001:db8::7","28765"})
                    assertFalse(entry.getName()+" leaked "+secret,content.contains(secret));
                if (entry.getName().startsWith("session-")) {
                    String[] lines = content.split("\n");
                    assertEquals(3,lines.length);
                    assertEquals("metadata",new JSONObject(lines[0]).getString("type"));
                    for (int n=1;n<lines.length;n++) {
                        JSONObject row=new JSONObject(lines[n]);
                        assertEquals(42.8,row.getDouble("weight_g"),0);
                        JSONArray output=row.getJSONArray("registers");
                        assertEquals(112,output.length());
                        for(int i=0;i<112;i++) assertEquals(i>=80 && i<=103 ? 0 : 19191,output.getInt(i));
                    }
                }
            }
        }
        assertEquals(files.keySet(),entries);
        assertEquals(files.get("session-123.jsonl"),new String(Files.readAllBytes(dir.resolve("session-123.jsonl")),StandardCharsets.UTF_8));
    }
}
