package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.Sample;
import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class MqttProjectionTest {
    @Test public void liveIsAnAllowlistEvenWithIdentityRegisters(){
        int[] r=new int[112],p=new int[13];
        r[39]=364;r[41]=920;r[42]=910;r[47]=1300;r[52]=250;
        for(int i=80;i<112;i++)r[i]=0x4142;
        Sample s=new Sample(10,r,p,"SECRET-serial-192.0.2.1");
        JSONObject out=MqttProjection.live(s,"secret@example.com",12);
        Set<String> keys=new HashSet<>();out.keys().forEachRemaining(keys::add);
        assertEquals(new HashSet<>(Arrays.asList("state","weight_g","elapsed_s","water_flow_ml_s","brew_c","group_c","steam_c")),keys);
        assertEquals("waiting",out.optString("state"));assertEquals(36.4,out.optDouble("weight_g"),0.001);
        assertFalse(out.toString().contains("SECRET"));assertFalse(out.toString().contains("AB"));
    }
    @Test public void shotDoesNotCopyFreeTextOrRegisters()throws Exception{
        JSONObject shot=new JSONObject("{\"settled_yield_g\":36.4,\"duration_estimate_s\":25,\"serial\":\"secret\",\"host\":\"192.0.2.1\",\"samples\":[{\"registers\":[123]}],\"grind_workflow\":{\"settled_dose_g\":18,\"notes\":\"password\"}}");
        JSONObject out=MqttProjection.shot(shot);
        assertEquals(3,out.length());assertEquals(18,out.optDouble("shot_dose_g"),0);
        assertFalse(out.toString().contains("secret"));assertFalse(out.toString().contains("192.0.2.1"));
        assertFalse(out.toString().contains("password"));
    }
    @Test public void discoveryIsReadOnlyAndUsesRandomOpaqueId()throws Exception{
        String id="0123456789abcdef0123456789abcdef";
        Map<String,String> config=MqttProjection.discovery(id);
        assertEquals(10,config.size());
        for(Map.Entry<String,String> e:config.entrySet()){
            assertTrue(e.getKey().startsWith("homeassistant/sensor/"));
            JSONObject o=new JSONObject(e.getValue());
            assertFalse(o.has("command_topic"));assertFalse(o.has("serial"));assertFalse(o.has("connections"));
            assertTrue(o.getString("state_topic").startsWith(MqttProjection.base(id)));
        }
        try{MqttProjection.discovery("192.0.2.1");fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void invalidNumbersAreOmitted()throws Exception{
        JSONObject out=MqttProjection.shot(new JSONObject("{\"settled_yield_g\":-5,\"duration_estimate_s\":9999999}"));
        assertEquals(0,out.length());
    }
}
