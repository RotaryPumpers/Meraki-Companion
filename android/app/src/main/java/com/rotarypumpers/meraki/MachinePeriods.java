package com.rotarypumpers.meraki;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.TreeSet;

/** Period snapshots share the atomic usage ledger. Event IDs remain untouched. */
final class MachinePeriods {
    private static final String PERIODS = "machine_periods";
    private static final String UNDONE = "undone_period_ends";
    private static final String EDITED = "periods_updated_utc";

    private static JSONArray periods(JSONObject state) throws Exception {
        return state.has(PERIODS) ? state.getJSONArray(PERIODS) : new JSONArray();
    }

    static void validate(JSONObject state) throws Exception {
        JSONArray list = periods(state);
        Instant previous = null;
        for (int i=0; i<list.length(); i++) {
            JSONObject period = list.getJSONObject(i);
            Instant start = Instant.parse(period.getString("start_utc"));
            Instant end = Instant.parse(period.getString("end_utc"));
            if (end.isBefore(start) || (previous != null && (!start.equals(previous) || !end.isAfter(previous)))
                    || period.getInt("shots") < 0 || period.getInt("grinds") < 0 || period.length()!=4)
                throw new IOException("Invalid machine period");
            previous = end;
        }
        for (Instant end : undone(state)) {
            for (int i=0; i<list.length(); i++)
                if (end.equals(Instant.parse(list.getJSONObject(i).getString("end_utc"))))
                    throw new IOException("Machine period is both active and undone");
        }
        if (state.has(EDITED) || list.length()>0 || !undone(state).isEmpty()) {
            Instant edited = Instant.parse(state.getString(EDITED));
            if (previous != null && edited.isBefore(previous)) throw new IOException("Invalid machine period date");
        }
    }

    static Instant currentStart(JSONObject state) throws Exception {
        JSONArray list = periods(state);
        return list.length()==0 ? null : Instant.parse(list.getJSONObject(list.length()-1).getString("end_utc"));
    }

    static JSONObject events(JSONObject state, String kind) throws Exception {
        JSONObject all = state.getJSONObject(kind);
        Instant start = currentStart(state);
        if (start == null) return all;
        JSONObject current = new JSONObject();
        Iterator<String> ids = all.keys();
        while (ids.hasNext()) {
            String id = ids.next();
            if (!Instant.parse(id).isBefore(start)) current.put(id, all.get(id));
        }
        return current;
    }

    static void reset(JSONObject state, Instant now) throws Exception {
        Instant start = currentStart(state);
        if (start != null && !now.isAfter(start)) throw new IOException("Check the phone clock");
        Instant first = now;
        JSONObject period = new JSONObject();
        for (String kind : new String[]{"brews","grinds"}) {
            Iterator<String> ids = events(state,kind).keys();
            int count = 0;
            while (ids.hasNext()) {
                Instant time = Instant.parse(ids.next());
                if (!time.isBefore(now)) continue;
                if (time.isBefore(first)) first = time;
                count++;
            }
            period.put(kind.equals("brews")?"shots":"grinds", count);
        }
        period.put("start_utc",(start==null ? first : start).toString()).put("end_utc",now.toString());
        state.put(PERIODS,periods(state).put(period)).put(EDITED,now.toString());
    }

    static boolean canUndo(JSONObject state, Instant now) throws Exception {
        Instant start = currentStart(state);
        return start != null && !now.isBefore(start) && now.isBefore(start.plus(Duration.ofHours(24)));
    }

    static void undo(JSONObject state, Instant now) throws Exception {
        if (!canUndo(state,now)) throw new IOException("The 24-hour undo window has ended");
        JSONArray list = periods(state);
        String removed=list.getJSONObject(list.length()-1).getString("end_utc");
        JSONArray deletions=state.has(UNDONE)?state.getJSONArray(UNDONE):new JSONArray();
        state.put(UNDONE,deletions.put(removed));
        list.remove(list.length()-1);
        state.put(EDITED,now.toString());
    }

    private static TreeSet<Instant> undone(JSONObject state) throws Exception {
        TreeSet<Instant> ends=new TreeSet<>();
        if(state.has(UNDONE)){
            JSONArray list=state.getJSONArray(UNDONE);
            for(int i=0;i<list.length();i++)ends.add(Instant.parse(list.getString(i)));
        }
        return ends;
    }

    static void merge(JSONObject dest, JSONObject source) throws Exception {
        validate(source);
        if (!source.has(EDITED)) return;
        TreeSet<Instant> removed=undone(dest);
        removed.addAll(undone(source));
        TreeMap<Instant,JSONObject> ordered=new TreeMap<>();
        for(JSONObject ledger : new JSONObject[]{dest,source}){
            JSONArray list=periods(ledger);
            for(int i=0;i<list.length();i++){
                JSONObject period=list.getJSONObject(i);
                Instant end=Instant.parse(period.getString("end_utc"));
                if(!removed.contains(end))ordered.putIfAbsent(end,period);
            }
        }
        JSONArray merged=new JSONArray();
        dest.put(PERIODS,merged);
        // Preserve snapshots unless an independently imported boundary changes their interval.
        for(java.util.Map.Entry<Instant,JSONObject> entry:ordered.entrySet()){
            JSONObject snapshot=entry.getValue();
            Instant previous=currentStart(dest);
            Instant start=Instant.parse(snapshot.getString("start_utc"));
            if((previous==null && !removed.contains(start)) || start.equals(previous)){
                merged.put(new JSONObject(snapshot.toString()));
            }else{
                reset(dest,entry.getKey());
            }
        }
        JSONArray deletions=new JSONArray();
        for(Instant time:removed)deletions.put(time.toString());
        dest.put(UNDONE,deletions);
        Instant edited=Instant.parse(source.getString(EDITED));
        if(dest.has(EDITED)){
            Instant local=Instant.parse(dest.getString(EDITED));
            if(local.isAfter(edited))edited=local;
        }
        dest.put(EDITED,edited.toString());
    }

    static List<String> labels(JSONObject state) throws Exception {
        List<String> result = new ArrayList<>();
        JSONArray list = periods(state);
        DateTimeFormatter month = DateTimeFormatter.ofPattern("MMM uuuu",Locale.getDefault()).withZone(ZoneId.systemDefault());
        for (int i=list.length()-1; i>=0; i--) {
            JSONObject p = list.getJSONObject(i);
            result.add(String.format(Locale.getDefault(),"Previous machine: %,d shots · %,d grinds · until %s",
                    p.getInt("shots"),p.getInt("grinds"),month.format(Instant.parse(p.getString("end_utc")))));
        }
        return result;
    }
}
