package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.Sample;
import java.time.Instant;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class HeatTrace {
    final ArrayList<double[]> points=new ArrayList<>();
    boolean ready, asleep;
    String completedUtc;
    private double last=-1, origin;
    private long bootMillis=Long.MIN_VALUE;

    String encode() throws JSONException {
        JSONArray rows=new JSONArray();
        for(double[] point:points) rows.put(new JSONArray(point));
        return new JSONObject().put("utc",completedUtc).put("points",rows)
                .put("ready",ready).put("origin",origin).put("boot_ms",bootMillis).put("asleep",asleep).toString();
    }

    static HeatTrace decode(String json) throws JSONException {
        JSONObject saved=new JSONObject(json);
        HeatTrace trace=new HeatTrace();
        trace.completedUtc=saved.has("utc")?saved.getString("utc"):null;
        if(trace.completedUtc!=null)Instant.parse(trace.completedUtc);
        JSONArray rows=saved.getJSONArray("points");
        if(rows.length()==0)throw new JSONException("Missing heat-up samples");
        for(int i=0;i<rows.length();i++){
            JSONArray row=rows.getJSONArray(i);
            double[] point=new double[5];
            for(int j=0;j<5;j++)point[j]=row.getDouble(j);
            trace.points.add(point);
        }
        trace.origin=saved.optDouble("origin",0);
        trace.last=trace.origin+trace.elapsed();
        trace.ready=trace.completedUtc!=null || saved.optBoolean("ready",false);
        trace.asleep=saved.optBoolean("asleep",false);
        trace.bootMillis=saved.optLong("boot_ms",Long.MIN_VALUE);
        // Older completed traces recorded completion UTC and seconds since power-on.
        if(!saved.has("boot_ms") && trace.ready)
            trace.bootMillis=Instant.parse(trace.completedUtc).toEpochMilli()-Math.round(trace.last*1000);
        return trace;
    }

    double elapsed(){return points.get(points.size()-1)[0];}

    /** Returns true when the persisted graph changes. Samples after Ready cannot extend it. */
    boolean accept(Sample s){
        long boot=Instant.parse(s.utc).toEpochMilli()-Math.round(s.uptime*1000);
        boolean reboot=s.uptime<last || (bootMillis!=Long.MIN_VALUE && boot>bootMillis+10_000);
        boolean sleeping=s.registers[1]==1;
        boolean hot=s.registers[62]>=100 && s.registers[63]>=100;
        boolean waking=asleep && !sleeping;
        boolean gap=last>=0 && s.uptime-last>3;
        last=s.uptime;
        bootMillis=boot;
        boolean interrupted=reboot && hot && !points.isEmpty() && completedUtc==null;
        if(interrupted){
            // No Ready transition was observed for the previous boot.
            ready=true;
        }
        if(sleeping){
            if(asleep)return false;
            asleep=true;
            return !points.isEmpty();
        }
        asleep=false;
        if((reboot||waking) && !hot){
            points.clear();ready=false;completedUtc=null;
            origin=waking && !reboot?s.uptime:0;
            gap=false;
        }
        if(ready)return interrupted;
        if(points.isEmpty() && hot){ready=true;return false;}
        if(!points.isEmpty() && !gap && !hot && last-origin-elapsed()<2)return false;
        points.add(new double[]{last-origin,s.registers[41]/10.,s.registers[42]/10.,s.registers[47]/10.,gap?1:0});
        if(hot){ready=true;completedUtc=s.utc;}
        return true;
    }
}
