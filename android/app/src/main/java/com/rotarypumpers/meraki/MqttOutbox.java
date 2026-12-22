package com.rotarypumpers.meraki;

import android.content.*;
import org.json.*;

/** Small private queue of projected summaries only. Never stores raw shots. */
final class MqttOutbox {
    private final SharedPreferences prefs;
    MqttOutbox(Context c){prefs=c.getSharedPreferences("mqtt_summary_outbox",Context.MODE_PRIVATE);}
    private JSONArray read(){
        try{return new JSONArray(prefs.getString("queue","[]"));}catch(JSONException e){return new JSONArray();}
    }
    private void write(JSONArray a){prefs.edit().putString("queue",a.toString()).commit();}
    void enqueue(Context c,JSONObject shot){
        synchronized(MqttOutbox.class){
            if(!new MqttSettings(c).enabled())return;
            JSONObject safe=MqttProjection.shot(shot);if(safe.length()==0)return;
            JSONArray a=read();if(a.length()>=100)a.remove(0);
            try{a.put(new JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("summary",safe));write(a);}
            catch(JSONException ignored){}
        }
    }
    JSONObject peek(){
        synchronized(MqttOutbox.class){
            JSONObject entry=read().optJSONObject(0);if(entry==null)return null;
            JSONObject value=entry.optJSONObject("summary");if(value==null)return null;
            try{return new JSONObject().put("id",entry.optString("id")).put("summary",MqttProjection.summary(value));}
            catch(JSONException ignored){return null;}
        }
    }
    void acknowledge(String id){
        synchronized(MqttOutbox.class){
            JSONArray a=read();JSONObject first=a.optJSONObject(0);
            if(first!=null&&id.equals(first.optString("id"))){a.remove(0);write(a);}
        }
    }
    void clear(){synchronized(MqttOutbox.class){write(new JSONArray());}}
}
