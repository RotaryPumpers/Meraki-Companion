package com.rotarypumpers.meraki;

import android.app.AlertDialog;
import android.app.Application;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class InstallWarningScreenTest {
 @Test public void captureWarningAtLargeFont() throws Exception {
  Application app=RuntimeEnvironment.getApplication();
  Configuration config=new Configuration(app.getResources().getConfiguration());
  config.fontScale=1.5f;
  app.getResources().updateConfiguration(config,app.getResources().getDisplayMetrics());
  PhoneSetupActivity activity=Robolectric.buildActivity(PhoneSetupActivity.class).setup().visible().get();
  java.lang.reflect.Method confirm=PhoneSetupActivity.class.getDeclaredMethod("confirm");
  confirm.setAccessible(true);confirm.invoke(activity);
  View root=activity.findViewById(android.R.id.content);
  Button install=findButton(root,"Save backup and install");
  Assert.assertNotNull(install);install.performClick();
  Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
  Assert.assertNotNull(dialog);
  Assert.assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
  float d=app.getResources().getDisplayMetrics().density;
  int w=Math.round(355*d),h=Math.round(690*d);
  View decor=dialog.getWindow().getDecorView();
  decor.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
  decor.layout(0,0,w,h);
  Assert.assertTrue("Warning must scroll at 150% text",hasScrollableContent(decor));
  Bitmap bitmap=Bitmap.createBitmap(Math.round(395*d),Math.round(880*d),Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(bitmap);canvas.drawColor(0xffdddddd);
  canvas.save();canvas.translate(Math.round(20*d),Math.round(85*d));decor.draw(canvas);canvas.restore();
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(CompanionPalette.TEXT);
  paint.setTextSize(16*d);canvas.drawText("11:40",22*d,27*d,paint);
  File dir=new File(System.getProperty("companion.screenshot.dir"),"145");Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
  try(FileOutputStream out=new FileOutputStream(new File(dir,"15-install-warning.png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
  bitmap.recycle();dialog.dismiss();activity.finish();
 }
 private Button findButton(View v,String label){
  if(v instanceof Button && label.contentEquals(((Button)v).getText()))return (Button)v;
  if(v instanceof android.view.ViewGroup){
   android.view.ViewGroup g=(android.view.ViewGroup)v;
   for(int i=0;i<g.getChildCount();i++){Button b=findButton(g.getChildAt(i),label);if(b!=null)return b;}
  }return null;
 }
 private boolean hasScrollableContent(View v){
  if(v instanceof ScrollView && v.canScrollVertically(1))return true;
  if(v instanceof android.view.ViewGroup){
   android.view.ViewGroup g=(android.view.ViewGroup)v;
   for(int i=0;i<g.getChildCount();i++)if(hasScrollableContent(g.getChildAt(i)))return true;
  }return false;
 }
 @Test public void modifiedStartupRefusedAndStockAfterRemovalAccepted() throws Exception {
  PhoneSetupEngineTest.Machine modified=new PhoneSetupEngineTest.Machine("ok"){
   @Override public String command(String c)throws Exception{
    if(c.equals("sha256sum /customer/demo.sh"))return "b".repeat(64)+"  /customer/demo.sh";
    return super.command(c);
   }
  };
  try{PhoneSetupEngine.check(modified);Assert.fail("Modified startup accepted");}
  catch(PhoneSetupEngine.SetupFailure e){Assert.assertEquals("Stock startup",e.check);}
  PhoneSetupEngineTest.Machine stock=new PhoneSetupEngineTest.Machine("ok");
  PhoneSetupEngineTest.Services services=new PhoneSetupEngineTest.Services("ok");
  PhoneSetupEngine.install(stock,services,"192.168.1.79",PhoneSetupEngine.check(stock).withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),"0123456789abcdef01234567");
  Assert.assertTrue(stock.activated && services.paired);
 }
}
