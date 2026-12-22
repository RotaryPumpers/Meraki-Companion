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
    @Test public void completeSupportZipUsesAllowlistForEveryFile() throws Exception {
        Path dir=Files.createTempDirectory("support-bundle");
        JSONObject sample=new JSONObject().put("weight_g",36).put("host","network-secret");
        JSONObject shot=new JSONObject().put("settled_yield_g",36).put("notes","owner-secret")
            .put("recipe",new JSONObject().put("record_photo","photo-secret"))
            .put("samples",new JSONArray().put(sample));
        JSONArray shots=new JSONArray();
        for(int i=0;i<12;i++)shots.put(shot);
        JSONArray care=new JSONArray().put(new JSONObject().put("kind","group_flush").put("id","care-secret"));
        Files.write(dir.resolve("session-123.jsonl"),sample.toString().getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        LogArchive.writeSupport(dir.toFile(),bytes,shots,care,"0.4.72-beta.6.4-cleanup-lab",153,"1.1.1-70");
        Set<String> names=new HashSet<>();
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                names.add(e.getName());
                String text=new String(zip.readAllBytes(),StandardCharsets.UTF_8);
                assertFalse(text.contains("-secret"));
                if(e.getName().equals("shots.json")){
                    JSONArray result=new JSONArray(text);
                    assertEquals(10,result.length());
                    assertEquals(36,result.getJSONObject(0).getJSONArray("samples").getJSONObject(0).getInt("weight_g"));
                }
                if(e.getName().equals("versions.json")){
                    JSONObject versions=new JSONObject(text);assertEquals("1.1.1-70",versions.getString("display"));
                    assertEquals(153,versions.getInt("companion_build"));assertEquals("0.4.72-beta.6.4-cleanup-lab",versions.getString("companion"));
                }
                if(e.getName().equals("care-events.json"))assertEquals("group_flush",new JSONArray(text).getJSONObject(0).getString("kind"));
            }
        }
        assertEquals(Set.of("shots.json","care-events.json","README.txt","versions.json","session-123.jsonl"),names);
    }
    @Test public void sanitizedArchivePreservesTimesAndMeasurements() throws Exception {
        Path dir = Files.createTempDirectory("support-export");
        String time = "2000-01-01T00:00:12.345Z";
        JSONObject secrets = new JSONObject().put("pid",99).put("start_ticks",456).put("app_pointer",789)
            .put("host","machine.local").put("ip","192.0.2.1").put("mac","00:00:5E:00:53:01")
            .put("pairing",new JSONObject().put("token","pair-secret")).put("reason","socket at [2001:db8::7]")
            .put("source","machine.local").put("utc",time);
        int[] registers = new int[112];
        Arrays.fill(registers,19191);
        Arrays.fill(registers,80,112,28765);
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
                    "00:00:5E:00:53:01","pair-secret","pairing","flow_fault_machine","2001:db8::7","28765"})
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
                        for(int i=0;i<112;i++) assertEquals(i>=80 && i<=111 ? 0 : 19191,output.getInt(i));
                    }
                }
            }
        }
        assertEquals(files.keySet(),entries);
        assertEquals(files.get("session-123.jsonl"),new String(Files.readAllBytes(dir.resolve("session-123.jsonl")),StandardCharsets.UTF_8));
    }
}
