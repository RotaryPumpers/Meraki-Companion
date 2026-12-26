package com.rotarypumpers.meraki;

import android.app.*;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class MachineUpdateDialogProofTest {
 @Test public void confirmationShowsServiceScopeWithoutSendingAnything()throws Exception{
  Application app=RuntimeEnvironment.getApplication();
  Configuration config=new Configuration(app.getResources().getConfiguration());config.fontScale=1.5f;
  app.getResources().updateConfiguration(config,app.getResources().getDisplayMetrics());
  ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class)
    .putExtra("preview","ready").putExtra("freeze",true)).setup().visible();
  MainActivity activity=controller.get();float d=app.getResources().getDisplayMetrics().density;
  ViewGroup root=(ViewGroup)((ViewGroup)activity.findViewById(android.R.id.content)).getChildAt(0);
  root.setPadding(0,0,0,0);int w=Math.round(395*d),h=Math.round(814*d);
  root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);
  boolean baseline=Boolean.getBoolean("companion.proof.baseline");
  // Invoke only the already-verified-package confirmation UI with a local empty test fixture.
  // Never press Update or run a network call.
  File fixture=File.createTempFile("companion-dialog-proof",".zip",activity.getCacheDir());
  java.lang.reflect.Method confirm=MachineMaintenance.class.getDeclaredMethod("confirmUpdate",File.class,String.class);
  confirm.setAccessible(true);confirm.invoke(activity.machineMaintenance(),fixture,"beta-0.3.0");
  Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();Assert.assertNotNull(dialog);
  View decor=dialog.getWindow().getDecorView();
  String title=baseline?"Update machine software?":"Update Companion on the machine?";
  Assert.assertTrue(contains(decor,title));
  TextView message=decor.findViewById(android.R.id.message);Assert.assertNotNull(message);
  String prior="Verified beta-0.3.0. Keep the machine idle. Companion will reconnect after the update and check the result.";
  String scope="This updates only Companion's own service on your Meraki. It never changes Meraki's firmware. Removing Companion restores the original startup files.";
  Assert.assertEquals(baseline?prior:scope+"\n\n"+prior,message.getText().toString());
  Assert.assertEquals("Update",dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
  Assert.assertEquals("Cancel",dialog.getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());
  int dw=Math.round(355*d);
  decor.measure(View.MeasureSpec.makeMeasureSpec(dw,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.round(740*d),View.MeasureSpec.AT_MOST));
  int dh=decor.getMeasuredHeight();Assert.assertTrue(dh>0);decor.layout(0,0,dw,dh);
  Assert.assertNotNull(message.getLayout());
  Assert.assertTrue("full confirmation message visible",message.getLayout().getHeight()<=message.getHeight()+2);
  Bitmap bitmap=Bitmap.createBitmap(w,Math.round(880*d),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);
  canvas.drawColor(CompanionPalette.BACKGROUND);
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(CompanionPalette.TEXT);paint.setTextSize(16*d);canvas.drawText("11:40",22*d,27*d,paint);
  canvas.save();canvas.translate(0,40*d);root.draw(canvas);canvas.restore();
  canvas.drawColor(0x66000000);canvas.save();canvas.translate((w-dw)/2f,(bitmap.getHeight()-dh)/2f);decor.draw(canvas);canvas.restore();
  File dir=new File(System.getProperty("companion.screenshot.dir"),baseline?"155":"156");Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
  try(FileOutputStream out=new FileOutputStream(new File(dir,"update-confirmation.png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
  dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();Assert.assertFalse(fixture.exists());
  controller.pause().stop().destroy();
 }
 private boolean contains(View v,String text){
  if(v instanceof TextView t&&text.contentEquals(t.getText()))return true;
  if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),text))return true;
  return false;
 }
}
