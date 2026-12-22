package com.rotarypumpers.meraki;

import android.app.Notification;
import android.content.Intent;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class MqttForegroundTest {
    @Test public void sharingIsOptInAndStopDisablesIt(){
        android.content.Context c=RuntimeEnvironment.getApplication();
        MqttSettings settings=new MqttSettings(c);
        assertFalse(settings.enabled());
        settings.enabled(true);
        ServiceController<MqttPublisher> controller=Robolectric.buildService(MqttPublisher.class).create();
        MqttPublisher service=controller.get();
        assertEquals(android.app.Service.START_NOT_STICKY,service.onStartCommand(new Intent(c,MqttPublisher.class),0,1));
        Notification n=Shadows.shadowOf(service).getLastForegroundNotification();
        assertNotNull(n);assertNotNull(n.actions);assertEquals("Stop",n.actions[0].title.toString());
        service.onStartCommand(new Intent(c,MqttPublisher.class).setAction("com.rotarypumpers.meraki.STOP_MQTT"),0,2);
        assertFalse(settings.enabled());controller.destroy();
    }
}
