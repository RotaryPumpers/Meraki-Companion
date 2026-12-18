package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.util.concurrent.*;
import static org.junit.Assert.*;

/** Closing the activity shuts down annotations while the recording worker is unwinding. */
public class RecordingCloseTest {
 @Rule public TemporaryFolder temp=new TemporaryFolder();
 private Sample sample(double t,boolean active,int weight){
  int[] r=new int[112];r[22]=active?1:0;r[39]=weight;r[48]=(int)(t*2)%3;
  return new Sample(t,r,new int[13],"2026-12-17T00:00:00Z");
 }
 @Test public void closingDuringBrewPersistsInterruptedShot()throws Exception{
  JsonStore journal=new JsonStore(temp.getRoot());
  ExecutorService recording=Executors.newSingleThreadExecutor(),annotations=Executors.newSingleThreadExecutor();
  CountDownLatch started=new CountDownLatch(1),closing=new CountDownLatch(1);
  Future<?> f=recording.submit(()->{
   Recorder r=new Recorder(new Recorder.Listener(){public void saved(Recorder.Shot shot){
    try{journal.save(journal.load().put(JsonStore.shot(shot)));}catch(Exception e){throw new AssertionError(e);}
   }},.75);
   try{
    for(int i=0;i<4;i++)r.accept(sample(i*.5,false,0));
    for(int i=4;i<10;i++)r.accept(sample(i*.5,true,(i-4)*20));
    started.countDown();if(!closing.await(5,TimeUnit.SECONDS))throw new AssertionError("close timed out");
    r.abort("Disconnected");
   }catch(Exception e){throw new RuntimeException(e);}
  });
  assertTrue(started.await(5,TimeUnit.SECONDS));annotations.shutdown();recording.shutdown();closing.countDown();
  f.get(5,TimeUnit.SECONDS);
  assertEquals(1,journal.load().length());assertFalse(journal.load().getJSONObject(0).optBoolean("complete"));
 }
 @Test public void settledDoseExpiresAndClears(){
  GrindHold hold=new GrindHold();assertFalse(hold.valid(0));hold.observe(18,12,1000);
  assertTrue(hold.valid(1000+GrindHold.MAX_AGE_MS-1));assertFalse(hold.valid(1000+GrindHold.MAX_AGE_MS));
  hold.clear();assertFalse(hold.valid(1001));
 }
}
