package com.rotarypumpers.meraki;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Duration;
import java.time.Instant;

/** Phone-only reminder calculation. Existing maintenance entries retain their format. */
final class CareDue {
    static final int GRINDER_DAYS=14, STEAM_DAYS=7, STEAM_USES=15, WATER_DAYS=30;
    record Job(Instant last,int days,int uses,boolean due) {
        String status(int interval) {
            if(due)return "Due now";
            if(last==null)return "Not logged yet";
            return "Due in "+Math.max(0,interval-days)+" days";
        }
    }
    static Instant latest(JSONArray events,String kind) throws Exception {
        Instant last=null;
        for(int i=0;i<events.length();i++){
            JSONObject e=events.getJSONObject(i);
            if(!kind.equals(e.optString("kind")))continue;
            Instant t=Instant.parse(e.getString("utc"));
            if(last==null||t.isAfter(last))last=t;
        }
        return last;
    }
    static Job grinder(JSONArray events,Instant now)throws Exception {
        Instant last=latest(events,"grinder_clean");
        int days=days(last,now);
        return new Job(last,days,0,last!=null&&days>=GRINDER_DAYS);
    }
    static Job steam(JSONArray events,Instant now)throws Exception {
        Instant last=latest(events,"steam_wand_soak");
        int days=days(last,now),uses=0;
        for(int i=0;i<events.length();i++){
            JSONObject e=events.getJSONObject(i);
            if(!"steam_use".equals(e.optString("kind")))continue;
            Instant t=Instant.parse(e.getString("utc"));
            if(!t.isAfter(now)&&(last==null||t.isAfter(last)))uses++;
        }
        return new Job(last,days,uses,(last!=null&&days>=STEAM_DAYS)||uses>=STEAM_USES);
    }
    static Job water(JSONArray events,Instant now)throws Exception {
        Instant last=latest(events,"water");
        int days=days(last,now);
        return new Job(last,days,0,last!=null&&days>=WATER_DAYS);
    }
    private static int days(Instant last,Instant now){
        return last==null?0:(int)Math.max(0,Duration.between(last,now).toDays());
    }
    static boolean backflush(JSONArray events,JSONObject reminder,JSONObject brews,Instant now)throws Exception {
        Instant last=latest(events,"backflush");
        if(last==null)return false;
        int shots=0;
        java.util.Iterator<String> keys=brews.keys();
        while(keys.hasNext())if(Instant.parse(keys.next()).isAfter(last))shots++;
        return days(last,now)>=reminder.optInt("days",30)||shots>=reminder.optInt("shots",60);
    }
    static int count(MaintenanceStore store,UsageTotals usage,Instant now)throws Exception {
        JSONArray events=store.events();
        return (backflush(events,store.backflushReminder(),usage.currentBrews(),now)?1:0)
            +(grinder(events,now).due()?1:0)+(steam(events,now).due()?1:0)+(water(events,now).due()?1:0);
    }
    private CareDue(){}
}
