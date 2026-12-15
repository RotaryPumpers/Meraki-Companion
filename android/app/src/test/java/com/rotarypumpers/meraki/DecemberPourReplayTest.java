package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.*;
import org.json.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.time.Instant;
import static org.junit.Assert.*;

/** Half-second synthetic fixtures from the Dec 15 field report, with no owner data. */
public class DecemberPourReplayTest {
    @Rule public TemporaryFolder tmp=new TemporaryFolder();
    private JsonStore journal;
    private MaintenanceStore care;
    private Recorder recorder;
    private double t;
    private int seq;

    @Before public void start(){
        File dir=tmp.getRoot();
        journal=new JsonStore(dir);care=new MaintenanceStore(dir);
        recorder=new Recorder(new Recorder.Listener(){
            public void saved(Recorder.Shot shot){
                try{journal.save(journal.load().put(JsonStore.shot(shot)));}catch(Exception e){throw new AssertionError(e);}
            }
            public void backflush(){try{care.logDetectedBackflush(1);}catch(Exception e){throw new AssertionError(e);}}
            public void groupFlush(Sample start,double seconds,double ml){
                try{care.logSession("group_flush",seconds,ml,Instant.parse(start.utc));}catch(Exception e){throw new AssertionError(e);}
            }
        },0.75);
    }
    private void sample(int state,int rate,int power,double grams){
        int[] r=new int[112];r[33]=state;r[52]=rate;r[51]=power*10;r[39]=(int)Math.round(grams*10);r[48]=seq++%3;
        recorder.accept(new Sample(t,r,new int[13],Instant.parse("2026-12-15T00:00:00Z").plusMillis((long)(1000*t)).toString()));
        t+=0.5;
    }
    private void idleUntil(double end,double grams){while(t<end)sample(0x101,0,0,grams);}
    private void program(int start,int seconds){
        idleUntil(start,0);
        for(int i=0;i<seconds*2;i++){
            boolean pump=i%10<5;
            sample(pump?0x1307:i%20<10?0x1101:0x3101,pump?900+(i%12)*100:0,pump?113:0,0);
        }
    }
    @Test public void fourBackflushPrograms()throws Exception{
        t=16*3600+10*60+28;
        program(58232,21);program(58274,20);program(58413,20);program(58441,20);
        idleUntil(t+3,0);assertEquals(3,care.events().length());
        sample(0x101,0,0,0);
        JSONArray events=care.events();assertEquals(4,events.length());
        for(int i=0;i<4;i++)assertEquals("backflush",events.getJSONObject(i).getString("kind"));
        assertEquals(0,journal.load().length());
        System.out.println("16:10:32–16:10:53, 16:11:14–16:11:34, 16:13:33–16:13:53, 16:14:01–16:14:21 UTC => Care: 4 backflush programs; Shots: 0");
    }
    private void pour(int seconds,int rate,double grams){
        for(int i=0;i<seconds*2;i++)sample(0x1307,rate,110,grams*i/(seconds*2-1));
        idleUntil(t+8,grams);
    }
    @Test public void twoFlushesAndTwoShots()throws Exception{
        t=15*3600+35*60-2;idleUntil(t+4,0);pour(3,770,7);
        idleUntil(t+5,0);pour(26,150,36);idleUntil(t+5,0);pour(30,200,38);
        idleUntil(16*3600+16*60+31,0);pour(7,770,48);
        JSONArray events=care.events();assertEquals(2,events.length());
        for(int i=0;i<2;i++)assertEquals("group_flush",events.getJSONObject(i).getString("kind"));
        assertEquals(2,journal.load().length());
        System.out.println("15:35:02Z 3 s / 7 g and 16:16:31Z 7 s / 48 g at 7.7 ml/s => Care: 2 Group flushes; 26 s and 30 s at 1.5 and 2 ml/s => Shots: 2");
    }
    @Test public void recentGrindKeepsFastShot()throws Exception{
        idleUntil(2,0);sample(0x141,0,0,0);idleUntil(t+5,0);pour(26,710,38);
        assertEquals(0,care.events().length());assertEquals(1,journal.load().length());
    }
}
