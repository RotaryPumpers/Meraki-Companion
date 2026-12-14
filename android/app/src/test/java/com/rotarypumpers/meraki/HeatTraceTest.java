package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.Sample;
import java.time.Instant;
import org.junit.Test;
import static org.junit.Assert.*;

public class HeatTraceTest {
    private Sample sample(int uptime,int wall,boolean hot){
        int[] r=new int[112];
        r[41]=hot?940:650;r[42]=720;r[47]=1250;r[62]=r[63]=hot?100:50;
        return new Sample(uptime,r,new int[13],Instant.ofEpochSecond(1700000000L+wall).toString());
    }
    @Test public void lateConnectFreezeRestartAndNewPowerOn()throws Exception{
        HeatTrace t=new HeatTrace();
        t.accept(sample(20,20,false));
        t=HeatTrace.decode(t.encode());
        t.accept(sample(80,80,false));t.accept(sample(90,90,true));
        assertEquals(20,t.points.get(0)[0],0);
        assertEquals(3,t.points.size());
        assertEquals(90,t.elapsed(),0);
        String frozen=t.encode();
        t=HeatTrace.decode(frozen);
        t.accept(sample(150,150,true));t.accept(sample(180,180,false));
        assertEquals(frozen,t.encode());
        t.accept(sample(30,500,false));
        assertEquals(1,t.points.size());assertFalse(t.ready);
    }
    @Test public void legacyCompletedAndFirstHotConnection()throws Exception{
        HeatTrace t=HeatTrace.decode("{\"utc\":\"2023-11-14T22:15:00Z\",\"points\":[[90,94,72,125,0]]}");
        assertTrue(t.ready);assertEquals(90,t.elapsed(),0);
        HeatTrace empty=new HeatTrace();empty.accept(sample(800,800,true));
        assertTrue(empty.ready);assertTrue(empty.points.isEmpty());
    }
}
