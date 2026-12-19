package com.rotarypumpers.meraki;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class VoltageCompatibilityScreenTest {
 private View find(View v,Class<?> type,String label){
  if(type.isInstance(v) && (label==null || ((android.widget.TextView)v).getText().toString().equals(label)))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),type,label);if(x!=null)return x;}}
  return null;
 }
 @Test public void highVoltageRequiresAcknowledgment() {
  PhoneSetupActivity a=Robolectric.buildActivity(PhoneSetupActivity.class).setup().get();
  ReflectionHelpers.setField(a,"host","192.168.1.79");
  ReflectionHelpers.setField(a,"checked",new PhoneSetupEngine.Check(PhoneSetupEngine.DISPLAY,PhoneSetupEngine.STOCK,"773",new PhoneSetupEngine.Electrical("V5.1.4",220,230,50)));
  ReflectionHelpers.callInstanceMethod(a,"compatibility");
  View root=a.findViewById(android.R.id.content);
  CheckBox consent=(CheckBox)find(root,CheckBox.class,null);
  Button next=(Button)find(root,Button.class,"Continue");
  assertNotNull(consent);assertNotNull(next);assertFalse(next.isEnabled());
  consent.setChecked(true);assertTrue(next.isEnabled());
  consent.setChecked(false);assertFalse(next.isEnabled());
  ReflectionHelpers.setField(a,"checked",new PhoneSetupEngine.Check(PhoneSetupEngine.DISPLAY,PhoneSetupEngine.STOCK,"773",new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)));
  ReflectionHelpers.callInstanceMethod(a,"compatibility");
  assertNull(find(a.findViewById(android.R.id.content),CheckBox.class,null));
  assertTrue(((Button)find(a.findViewById(android.R.id.content),Button.class,"Continue")).isEnabled());
  a.finish();
 }
}
