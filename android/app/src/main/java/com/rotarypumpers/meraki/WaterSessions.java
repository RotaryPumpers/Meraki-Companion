package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.Sample;
import java.time.Instant;

/** Record only sessions whose start and stop are both observed without a sampling gap. */
final class WaterSessions {
    private String previous;
    private double last, start, rate, volume;
    private Instant started;
    private boolean missing;
    private org.json.JSONObject interruption;

    void accept(Sample s, MaintenanceStore store) throws Exception {
        int state=s.registers[33];
        String kind=s.active?"shot":state==779 ? "hot_water" : (state & 0x4020)==0x4020 ? "steam" : "";
        double dt=s.uptime-last;
        boolean continuous=previous!=null && dt>0 && dt<=0.75;
        if(!continuous){started=null;interruption=null;}
        boolean tankOut=(s.registers[36]&0x8000)!=0;
        if(started!=null && tankOut && !missing && interruption==null && ("shot".equals(previous)||"hot_water".equals(previous))){
            interruption=new org.json.JSONObject().put("kind","tank_removed").put("activity",previous)
                .put("id",java.util.UUID.randomUUID().toString()).put("utc",s.utc).put("source","auto")
                .put("duration_s",s.uptime-start).put("amount_g",s.weight);
        }
        missing=tankOut;
        if(started!=null) volume+=dt*rate;
        String ended=previous;
        Instant from=started;
        double duration=s.uptime-start, ml=volume;
        boolean changed=!kind.equals(previous);
        if(changed){
            started=continuous && !kind.isEmpty()?Instant.parse(s.utc):null;
            start=s.uptime;
            volume=0;
        }
        previous=kind;
        last=s.uptime;
        rate=s.registers[52]/100.0;
        if(changed && from!=null) store.finishPour(ended,duration,ml,from,interruption);
        if(changed)interruption=null;
    }
}
