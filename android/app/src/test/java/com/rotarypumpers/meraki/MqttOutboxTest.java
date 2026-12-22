package com.rotarypumpers.meraki;
import android.content.Context;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class MqttOutboxTest {
    @Test public void queuesOnlySafeSummariesAndKeepsIdenticalShotsSeparate()throws Exception{
        Context c=RuntimeEnvironment.getApplication();MqttSettings settings=new MqttSettings(c);
        MqttOutbox q=new MqttOutbox(c);q.clear();settings.enabled(false);
        JSONObject shot=new JSONObject("{\"settled_yield_g\":36.4,\"duration_estimate_s\":24,\"serial\":\"secret\",\"samples\":[{\"registers\":[123]}]}");
        q.enqueue(c,shot);assertNull(q.peek());settings.enabled(true);
        q.enqueue(c,shot);q.enqueue(c,shot);
        JSONObject first=q.peek();assertNotNull(first);assertFalse(first.toString().contains("secret"));
        assertFalse(first.toString().contains("registers"));
        q.acknowledge("wrong");assertEquals(first.optString("id"),q.peek().optString("id"));
        q.acknowledge(first.getString("id"));JSONObject second=q.peek();
        assertNotNull(second);assertNotEquals(first.optString("id"),second.optString("id"));
        q.acknowledge(second.getString("id"));assertNull(q.peek());settings.enabled(false);q.clear();
    }
}
