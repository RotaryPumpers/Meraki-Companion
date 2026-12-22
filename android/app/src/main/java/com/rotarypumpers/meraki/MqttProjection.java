package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.Sample;
import com.rotarypumpers.meraki.core.GrindWorkflow;
import org.json.*;
import java.time.Instant;
import java.util.*;

/** The only data allowed across the MQTT boundary. Never copy raw rows or free text. */
final class MqttProjection {
    static final class Sensor {
        final String key, label, unit, deviceClass;
        Sensor(String key,String label,String unit,String deviceClass){
            this.key=key;this.label=label;this.unit=unit;this.deviceClass=deviceClass;
        }
    }
    static final Sensor[] SENSORS={
        new Sensor("state","Brew state","",""),
        new Sensor("weight_g","Cup weight","g",""),
        new Sensor("elapsed_s","Brew time","s","duration"),
        new Sensor("water_flow_ml_s","Water flow","mL/s",""),
        new Sensor("brew_c","Brew boiler","°C","temperature"),
        new Sensor("group_c","Group","°C","temperature"),
        new Sensor("steam_c","Steam boiler","°C","temperature"),
        new Sensor("shot_yield_g","Last shot yield","g",""),
        new Sensor("shot_seconds","Last shot time","s","duration"),
        new Sensor("shot_dose_g","Last shot dose","g","")
    };
    static JSONObject live(Sample s,String state,double elapsed){
        JSONObject o=new JSONObject();
        if(s==null)return o;
        String safeState=Arrays.asList("ready","brewing","grinding","steaming","settling","waiting").contains(state)?state:"waiting";
        put(o,"state",safeState); number(o,"weight_g",s.weight,-1000,10000);
        number(o,"elapsed_s",elapsed,0,86400);number(o,"water_flow_ml_s",s.registers[52]/100.0,0,1000);
        number(o,"brew_c",s.registers[41]/10.0,0,180);
        number(o,"group_c",s.registers[42]/10.0,0,160);
        number(o,"steam_c",s.registers[47]/10.0,0,200);
        return o;
    }
    static JSONObject shot(JSONObject shot){
        JSONObject o=new JSONObject();
        if(shot==null)return o;
        number(o,"shot_yield_g",shot.optDouble("settled_yield_g",Double.NaN),0,10000);
        number(o,"shot_seconds",shot.optDouble("duration_estimate_s",Double.NaN),0,86400);
        JSONObject grind=shot.optJSONObject("grind_workflow");
        if(grind!=null)number(o,"shot_dose_g",grind.optDouble("settled_dose_g",Double.NaN),0,1000);
        return o;
    }
    static JSONObject summary(JSONObject input){
        JSONObject o=new JSONObject();
        number(o,"shot_yield_g",input.optDouble("shot_yield_g",Double.NaN),0,10000);
        number(o,"shot_seconds",input.optDouble("shot_seconds",Double.NaN),0,86400);
        number(o,"shot_dose_g",input.optDouble("shot_dose_g",Double.NaN),0,1000);
        return o;
    }
    private static void number(JSONObject o,String key,double n,double min,double max){
        if(Double.isFinite(n)&&n>=min&&n<=max)put(o,key,n);
    }
    private static void put(JSONObject o,String key,Object value){
        try{o.put(key,value);}catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    static String base(String id){
        if(id==null||!id.matches("[a-f0-9]{32}"))throw new IllegalArgumentException("Invalid sharing ID");
        return "rotarypumpers/companion/"+id;
    }
    static Map<String,String> discovery(String id)throws JSONException{
        String base=base(id);Map<String,String> result=new LinkedHashMap<>();
        for(Sensor s:SENSORS){
            JSONObject device=new JSONObject().put("identifiers",new JSONArray().put("companion_"+id))
                .put("name","Meraki Companion").put("manufacturer","RotaryPumpers");
            JSONObject config=new JSONObject().put("name",s.label).put("unique_id","companion_"+id+"_"+s.key)
                .put("device",device).put("state_topic",base+(s.key.startsWith("shot_")?"/shot":"/live"))
                .put("value_template","{{ value_json."+s.key+" | default('None') }}")
                .put("availability_topic",base+(s.key.startsWith("shot_")?"/availability":"/live_availability"));
            if(!s.unit.isEmpty())config.put("unit_of_measurement",s.unit);
            if(!s.deviceClass.isEmpty())config.put("device_class",s.deviceClass);
            result.put("homeassistant/sensor/companion_"+id+"/"+s.key+"/config",config.toString());
        }
        return result;
    }
}
