package com.rotarypumpers.meraki;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class MerakiPlusFeedSettingsTest {
 @Test public void offByDefaultAndIndependentOfPublisher(){
  android.content.Context c=RuntimeEnvironment.getApplication();
  MerakiPlusFeedSettings s=new MerakiPlusFeedSettings(c);
  assertFalse(s.enabled());s.enabled(true);assertFalse(new MqttSettings(c).enabled());s.enabled(false);assertFalse(s.enabled());
 }
}
