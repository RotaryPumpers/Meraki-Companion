package com.rotarypumpers.meraki;

import java.nio.file.Files;
import java.util.concurrent.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class JournalStreamIsolationTest {
 @Test public void rawSamplesDoNotWaitForJournalLock() throws Exception {
  JsonStore store=new JsonStore(Files.createTempDirectory("sample-isolation").toFile());
  ExecutorService pool=Executors.newSingleThreadExecutor();
  try {
   synchronized(store) {
    Future<?> sample=pool.submit(()->{try{store.appendSession("session-1.jsonl",new JSONObject().put("seq",1));}catch(Exception e){throw new RuntimeException(e);}});
    sample.get(5,TimeUnit.SECONDS);
   }
  } finally {pool.shutdownNow();}
 }
 @Test public void repeatedJournalWritesLeaveRawSamplesUnchanged() throws Exception {
  java.nio.file.Path dir=Files.createTempDirectory("sample-annotations");
  JsonStore store=new JsonStore(dir.toFile());
  ExecutorService pool=Executors.newSingleThreadExecutor();
  try {
   Future<?> edits=pool.submit(()->{try{
    for(int i=0;i<30;i++)store.save(new JSONArray().put(new JSONObject().put("taste",i%2==0?"Sour":"Balanced").put("favourite",i%2==0)));
   }catch(Exception e){throw new RuntimeException(e);}});
   StringBuilder expected=new StringBuilder();
   for(int i=0;i<100;i++){JSONObject row=new JSONObject().put("seq",i).put("weight_g",i*.2);store.appendSession("session-2.jsonl",row);expected.append(row).append('\n');}
   edits.get(10,TimeUnit.SECONDS);
   assertEquals(expected.toString(),new String(Files.readAllBytes(dir.resolve("session-2.jsonl")),java.nio.charset.StandardCharsets.UTF_8));
  } finally {pool.shutdownNow();}
 }
}
