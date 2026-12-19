package com.rotarypumpers.meraki;
import android.app.Activity;
import android.app.AlertDialog;
import android.widget.CheckBox;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class InstallWarningTest {
 @Test public void namesTheRisksAndTheOnlySupportedMachine(){
  for(String s:new String[]{"bricked","warranty","1.1.1-70","5.1.4","120 V","220 V","own risk","not made, approved or supported by MerakiTech","not guaranteed"})
   Assert.assertTrue(s,InstallWarning.TEXT.contains(s));
 }
 @Test public void installOnlyAfterTheBoxIsTicked(){
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();a.setTheme(R.style.CompanionLightDialog);
  AtomicInteger installs=new AtomicInteger();AlertDialog d=InstallWarning.show(a,installs::incrementAndGet);
  Assert.assertFalse(d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
  android.view.View disabled=d.getButton(AlertDialog.BUTTON_POSITIVE);
  long now=android.os.SystemClock.uptimeMillis();
  for(int action:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}){
   android.view.MotionEvent event=android.view.MotionEvent.obtain(now,now,action,1,1,0);
   disabled.dispatchTouchEvent(event);event.recycle();
  }
  org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  Assert.assertEquals(0,installs.get());
  CheckBox box=d.getWindow().getDecorView().findViewWithTag("install_accept");box.setChecked(true);
  Assert.assertTrue(d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
  d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  Assert.assertEquals(1,installs.get());
 }
}
