package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.ShotInsights;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class InletFlow {
    static final double MAX_UNMEASURED_FRACTION=0.25;
    static final String UNMEASURED_NOTE="couldn't measure";
    static double rate(JSONObject sample) {
        if (sample == null) return Double.NaN;
        JSONArray registers = sample.optJSONArray("registers");
        int state = registers == null ? -1 : registers.optInt(33, -1);
        int brew = sample.optInt("brew_active", -1);
        if (brew < 0 && registers != null && state >= 0)
            brew = registers.optInt(22) == 1 || (state & 0x1000) != 0 ? 1 : 0;
        double raw = registers == null ? Double.NaN : registers.optDouble(52);
        if (!Double.isFinite(raw)) raw = sample.optDouble("flow_raw");
        if (!Double.isFinite(raw) || raw < 0 || raw > 65535) return Double.NaN;
        if (brew == 1 || state == 779) return raw / 100.0;
        return state >= 0 ? 0 : Double.NaN;
    }

    static double filledRate(JSONArray rows, int i, double limit, double start, double stop) {
        JSONObject row = rows.optJSONObject(i);
        double current = rate(row);
        if (current != 0 || row.optInt("brew_active", -1) == 0) return current;
        JSONObject before = rows.optJSONObject(i - 1), after = rows.optJSONObject(i + 1);
        double left = rate(before), right = rate(after);
        if (!(left > 0 && right > 0)) return current;
        double a = before.optDouble("uptime"), b = row.optDouble("uptime"), c = after.optDouble("uptime");
        if (!(a >= start && c <= stop && b > a && c > b && b-a <= limit && c-b <= limit)) return current;
        return left + (right-left) * (b-a)/(c-a);
    }

    static void describe(JSONObject shot, JSONObject detail) throws JSONException {
        JSONArray rows = shot.optJSONArray("samples");
        JSONArray points = new JSONArray();
        double start = ShotInsights.bound(shot, "start_bounds");
        double stop = ShotInsights.bound(shot, "stop_bounds");
        double limit = ShotInsights.gapLimit(shot);
        double previousTime = Double.NaN, previousRate = Double.NaN, volume = 0;
        boolean covered = false, missing = false, previousBrew = false;
        double firstTime=Double.NaN,coveredUntil=Double.NaN,unmeasuredSeconds=0;
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) { missing = true; continue; }
            double time = row.optDouble("uptime");
            if (!Double.isFinite(time) || !Double.isFinite(start) || time < start) continue;
            JSONArray regs = row.optJSONArray("registers");
            boolean brew = row.optInt("brew_active", regs != null && (regs.optInt(22)==1 || (regs.optInt(33)&0x1000)!=0) ? 1 : 0)==1;
            double rate = filledRate(rows, i, limit, start, stop);
            if(!Double.isFinite(firstTime)&&(!Double.isFinite(stop)||time<=stop))firstTime=time;
            if (Double.isFinite(previousTime)) {
                double dt = time - previousTime;
                if (dt > 0 && dt <= limit && Double.isFinite(previousRate)) {
                    double interval=Double.isFinite(stop)?Math.min(time,stop)-previousTime:dt;
                    if(interval>0){
                        volume += previousRate*interval;
                        // Count elapsed active-brew intervals still reporting zero after the existing
                        // isolated-dropout fill. Cup-scale noise alone is no longer a partial verdict.
                        if(previousBrew&&previousRate==0)unmeasuredSeconds+=interval;
                        covered = true;coveredUntil=previousTime+interval;
                    }
                } else {
                    points.put(new JSONArray().put(previousTime-start).put(JSONObject.NULL));
                    missing = true;
                }
            }
            if (Double.isFinite(stop) && time > stop) break;
            points.put(new JSONArray().put(time-start).put(Double.isFinite(rate) ? rate : JSONObject.NULL));
            if (!Double.isFinite(rate)) missing = true;
            previousTime = time;
            previousRate = rate;
            previousBrew=brew;
        }
        double boiler = shot.optDouble("boiler_start_c", shot.optDouble("boiler_first_c"));
        boolean fault=shot.optBoolean("no_water_flow");
        JSONArray pump = new JSONArray();
        double last = Double.NaN;
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            JSONArray regs = row.optJSONArray("registers");
            if(regs!=null && row.optInt("brew_active")==1 && (regs.optInt(35)&0x8000)!=0) fault=true;
            if (!Double.isFinite(boiler) && regs != null && row.optInt("brew_active")==1)
                boiler = regs.optDouble(41) / 10;
            double t = row.optDouble("uptime") - start;
            if (!Double.isFinite(t) || t < 0) continue;
            double level = regs == null ? row.optDouble("p1_w") * 10 : regs.optDouble(51);
            if (t-last > limit) pump.put(new JSONArray().put(last).put(JSONObject.NULL));
            pump.put(new JSONArray().put(t).put(Double.isFinite(level) ? level : JSONObject.NULL));
            last = t;
        }
        detail.put("boilerStart", Double.isFinite(boiler) ? String.format(java.util.Locale.US, "%.1f °C", boiler) : "Unavailable");
        detail.put("pump", pump);
        detail.put("flowFault",fault);
        detail.put("tankInterrupted","tank_removed".equals(shot.optString("interruption_reason")));
        detail.put("machineError",MachineError.history(shot));
        detail.put("inletRates", points);
        double duration=stop-start;
        // Refuse a numeric total if the capture lacks meter data or meaningful coverage.
        // A small boundary gap (at most one sampling interval) is normal.
        boolean reliable=covered&&!missing&&Double.isFinite(duration)&&duration>0&&
                Double.isFinite(firstTime)&&firstTime-start<=limit&&Double.isFinite(coveredUntil)&&stop-coveredUntil<=limit
                &&shot.optInt("pre_tare_samples_omitted",0)==0&&volume>0;
        boolean couldnMeasure=reliable&&unmeasuredSeconds>duration*MAX_UNMEASURED_FRACTION+1e-8;
        detail.put("waterIn", reliable?(couldnMeasure?"—":Math.round(volume)+" ml"):"");
        detail.put("waterInNote",couldnMeasure?UNMEASURED_NOTE:"");
    }
}
