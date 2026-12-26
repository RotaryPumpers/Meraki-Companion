package com.rotarypumpers.meraki;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.os.Looper;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

/** No connection, pairing, or transport. Exercise existing UI entry points with synthetic results. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@LooperMode(LooperMode.Mode.PAUSED)
public class RecipeControlParity151Test {
    private static final String[] KEY={"temperature","yield","dose"};
    private static final String[] LABEL={"Temperature","Yield","Dose"};
    private static final String[] RESULT={"celsius","grams","dose_raw"};
    private static final int[] TARGET={93,36,180};
    private static final String[] FORMATTED={"93°C","36 g","18.0 g"};
    private static final String[] PRESERVED={"dose and yield","temperature and dose","temperature and yield"};
    private static final String[] ORDER={"temperature, dose and yield","yield, dose and temperature","dose, yield and temperature"};
    private boolean hasText(View v,String text){
        if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return true;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int j=0;j<g.getChildCount();j++)if(hasText(g.getChildAt(j),text))return true;}
        return false;
    }
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private SharedPreferences prefs(MainActivity a){return a.getPreferences(0);}
    private void seed(MainActivity a,int i){
        String key=KEY[i];prefs(a).edit().clear().putString(key+"_request_id","fixture")
            .putString(key+"_epoch","fixture-epoch").putString(key+"_host","fixture-host")
            .putString(key+"_pin","fixture-pin").putInt(key+"_target",TARGET[i]).commit();
    }
    private void finish(MainActivity a,int i,String status,int target)throws Exception {
        JSONObject result=new JSONObject().put("status",status).put(RESULT[i],target);
        if(i==0)a.finishTemperature(result,TARGET[i]);else if(i==1)a.finishYield(result,TARGET[i]);else a.finishDose(result,TARGET[i]);
    }
    private void check(MainActivity a,int i){
        if(i==0)a.checkTemperatureResult();else if(i==1)a.checkYieldResult();else a.checkDoseResult();
    }
    private void request(MainActivity a,int i,double n){
        if(i==0)a.requestTemperature(n);else if(i==1)a.requestYield(n);else a.requestDose(n);
    }
    private void assertPending(MainActivity a,int i,boolean expected){
        for(String suffix:new String[]{"request_id","epoch","host","pin","target"})
            assertEquals(KEY[i]+"_"+suffix,expected,prefs(a).contains(KEY[i]+"_"+suffix));
    }
    private void assertNote(MainActivity a,int i,String expected){assertEquals(expected,prefs(a).getString(KEY[i]+"_note",""));}
    @Test public void verifiedUnchangedBusyRejectedAndMismatchedTargets()throws Exception{
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();
            for(int i=0;i<3;i++){
                for(String status:new String[]{"verified","unchanged"}){
                    seed(a,i);finish(a,i,status,TARGET[i]);assertPending(a,i,false);
                    assertEquals(TARGET[i],prefs(a).getInt(KEY[i]+"_last_verified",-1));
                    assertNote(a,i,"Last "+KEY[i]+" update: "+FORMATTED[i]+" · "+(status.equals("verified")?"verified":"already set")+" · "+PRESERVED[i]+" unchanged");
                    AlertDialog notice=ShadowAlertDialog.getLatestAlertDialog();assertEquals(LABEL[i]+" "+FORMATTED[i]+" · "+status,Shadows.shadowOf(notice).getMessage().toString());notice.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle();
                }
                seed(a,i);finish(a,i,"busy",TARGET[i]);assertPending(a,i,false);assertNote(a,i,LABEL[i]+" not applied · another update is running");
                seed(a,i);finish(a,i,"rejected",TARGET[i]);assertPending(a,i,false);assertNote(a,i,LABEL[i]+" request declined · machine settings unchanged");
                seed(a,i);
                try{finish(a,i,"verified",TARGET[i]+1);fail("Mismatched target accepted");}catch(java.io.IOException expected){assertEquals(LABEL[i]+" result differs from pending target",expected.getMessage());}
                assertPending(a,i,true);
            }
        }
    }
    @Test public void pendingAndUnknownResultConfirmationDoesNotResend()throws Exception{
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();a.temperatureAllowed=true;
            for(int i=0;i<3;i++){
                seed(a,i);finish(a,i,"pending",TARGET[i]);assertPending(a,i,true);assertNote(a,i,LABEL[i]+" update still running · check again shortly");
                finish(a,i,"unknown",TARGET[i]);assertPending(a,i,true);
                assertNote(a,i,LABEL[i]+" result not verified · check the machine before another update");
                AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
                assertTrue(hasText(dialog.getWindow().getDecorView(),"Check machine settings"));
                assertEquals("The last update was not fully verified. Check the displayed "+ORDER[i]+" before starting another update. The command will not be retried automatically.",Shadows.shadowOf(dialog).getMessage().toString());
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();idle();assertPending(a,i,true);
                finish(a,i,"unknown",TARGET[i]);dialog=ShadowAlertDialog.getLatestAlertDialog();
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle();assertPending(a,i,false);assertNote(a,i,"Previous result dismissed after machine check");
                check(a,i);dialog=ShadowAlertDialog.getLatestAlertDialog();
                assertTrue(hasText(dialog.getWindow().getDecorView(),LABEL[i]+" result"));
                assertEquals("This checks the previous request; it never resends a "+KEY[i]+" command.\n\nPrevious result dismissed after machine check",Shadows.shadowOf(dialog).getMessage().toString());
                dialog.dismiss();
            }
        }
    }
    @Test public void unpairedAndPausedGuardsKeepOriginalNotesAndNoRequest()throws Exception{
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();a.temperatureAllowed=false;
            for(int i=0;i<3;i++){
                prefs(a).edit().clear().commit();request(a,i,i==2?18:TARGET[i]);assertPending(a,i,false);
                assertNote(a,i,LABEL[i]+" not applied · pair Secure Link and start the "+KEY[i]+" service");
                assertFalse(a.temperatureBusy.get());
            }
        }
    }
}
