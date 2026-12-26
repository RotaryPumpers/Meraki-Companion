package com.rotarypumpers.meraki;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.SystemClock;
import android.widget.TextView;
import com.rotarypumpers.meraki.core.Recorder;
import com.rotarypumpers.meraki.core.Sample;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import java.time.Duration;
import java.time.Instant;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class PendingApplyCheckTest {
    private MainActivity a;
    private ActivityController<MainActivity> ctl;
    private JSONObject base;
    private static final String TEST_PAIR="synthetic-test-pair";
    @Before public void setup()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Configuration cfg=new Configuration(app.getResources().getConfiguration());cfg.fontScale=1.5f;
        app.getResources().updateConfiguration(cfg,app.getResources().getDisplayMetrics());
        ctl=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("preview","ready").putExtra("freeze",true)).setup().visible();
        a=ctl.get();base=EdgeCases.recipe(0,"Test recipe").put("dose_g",18).put("yield_g",36).put("brew_c",93).put("preinfusion_mode","on");
        a.selectedRecipe=base;a.stockPin=TEST_PAIR;a.verifiedStockGeneration=a.connectionGeneration;
        a.running.set(true);a.foreground=true;a.temperatureAllowed=true;a.recordState=Recorder.State.READY;
        sample(180,360,93,1);
    }
    @After public void close(){a.running.set(false);ctl.pause().stop().destroy();}
    private void sample(int dose,int yield,int temp,int pi){
        int[] r=new int[72],p=new int[13];r[4]=dose;r[23]=yield;r[11]=(temp-5)*10;p[0]=pi;
        a.recordSample=new Sample(1,r,p,Instant.now().toString());a.recordSampleAt=Math.max(1,SystemClock.elapsedRealtime());
    }
    private void quick(boolean journal)throws Exception{
        a.quickBase=base;a.quickRetryRequired=true;a.quickRestore.connected(true);
        var edit=a.getPreferences(0).edit().putString("quick_base_"+TEST_PAIR,base.toString());
        if(journal)edit.putBoolean("recipe_pending",true).putString("recipe_pin",TEST_PAIR).putString("recipe_step","set_dose")
            .putString("recipe_request_id","synthetic-request").putInt("recipe_temperature",93).putInt("recipe_yield",36)
            .putInt("recipe_dose",182).putInt("recipe_total",4).putInt("recipe_completed",2);
        Assert.assertTrue(edit.commit());
    }
    @Test public void readOnlyCheckClearsOldRecipeAndQuickRestoreAfterFreshMatchingSample()throws Exception{
        quick(true);Assert.assertFalse(a.quickReady());Assert.assertTrue(a.dashboardWarning().contains("Check recipe change"));
        JSONObject shot=new JSONObject().put("start_utc",Instant.now().toString()).put("recipe",base);
        a.shots=new org.json.JSONArray().put(shot);
        PendingApplyCheck.show(a);
        AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();Assert.assertNotNull(dialog);
        TextView message=dialog.findViewById(android.R.id.message);Assert.assertTrue(message.getText().toString().contains("18.2 g"));
        Assert.assertTrue(message.getText().toString().contains("18.0 g"));Assert.assertNull(message.getEllipsize());
        Assert.assertEquals("Check with machine now",dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Assert.assertTrue("must wait for a new machine sample",a.pendingRecipe());
        Assert.assertTrue("read holds the settings lock",a.temperatureBusy.get());Assert.assertFalse(a.quickReady());
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50));
        sample(180,360,93,1);Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(120));
        Assert.assertFalse(a.pendingRecipe());Assert.assertFalse(a.quickRetryRequired);Assert.assertFalse(a.quickRestore.consumed());
        Assert.assertNull(a.quickBase);Assert.assertFalse(a.getPreferences(0).contains("quick_base_"+TEST_PAIR));
        Assert.assertTrue(a.quickReady());Assert.assertFalse(a.recipeOperation.active());Assert.assertFalse(a.temperatureBusy.get());
        Assert.assertTrue(a.running.get());Assert.assertEquals(180,a.recordSample.registers[4]);
    }
    @Test public void matchingDoseAloneCannotClearOtherSettings()throws Exception{
        quick(true);sample(180,370,93,1);
        Assert.assertTrue(PendingApplyCheck.reconcile(a).contains("does not match"));Assert.assertTrue(a.pendingRecipe());Assert.assertNotNull(a.quickBase);
        sample(180,360,93,0);Assert.assertTrue(PendingApplyCheck.reconcile(a).contains("does not match"));Assert.assertTrue(a.quickRetryRequired);
    }
    @Test public void restoredQuickWithoutRecipeJournalClearsOnlyIfMatches()throws Exception{
        quick(false);String result=PendingApplyCheck.reconcile(a);
        Assert.assertTrue(result.contains("cleared"));Assert.assertTrue(a.quickReady());Assert.assertFalse(a.quickRestore.consumed());
    }
    @Test public void cannotClearStaleBusyOrDifferentMachine()throws Exception{
        quick(true);a.recordSampleAt=0;Assert.assertTrue(PendingApplyCheck.reconcile(a).contains("not ready"));
        sample(180,360,93,1);a.temperatureBusy.set(true);Assert.assertTrue(PendingApplyCheck.reconcile(a).contains("not ready"));
        a.temperatureBusy.set(false);a.getPreferences(0).edit().putString("recipe_pin","different-synthetic-pair").commit();
        Assert.assertTrue(PendingApplyCheck.reconcile(a).contains("different connection"));Assert.assertTrue(a.pendingRecipe());
    }
    @Test public void neverClearsIndependentPendingControl()throws Exception{
        quick(true);a.getPreferences(0).edit().putString("dose_request_id","synthetic-other-request").commit();
        Assert.assertTrue(PendingApplyCheck.reconcile(a).contains("separate settings result"));Assert.assertTrue(a.pendingRecipe());
        Assert.assertTrue(a.getPreferences(0).contains("dose_request_id"));Assert.assertTrue(a.quickRetryRequired);
    }
    @Test public void automaticIdleSampleClearsWithoutDialogOrCommand()throws Exception{
        quick(true);a.quickSample(TEST_PAIR);
        Assert.assertFalse(a.pendingRecipe());Assert.assertNull(a.quickBase);Assert.assertTrue(a.quickReady());Assert.assertFalse(a.quickRestore.consumed());
        Assert.assertNull(ShadowAlertDialog.getLatestAlertDialog());Assert.assertFalse(a.recipeOperation.active());Assert.assertTrue(a.running.get());
    }
    @Test public void requestedMatchingOneShotKeepsRestorePointWithoutSending()throws Exception{
        quick(true);a.getPreferences(0).edit().putString("recipe_pi_mode","on").commit();
        sample(182,360,93,1);a.quickSample(TEST_PAIR);
        Assert.assertFalse(a.pendingRecipe());Assert.assertNotNull(a.quickBase);Assert.assertTrue(a.quickReady());Assert.assertFalse(a.quickRestore.consumed());
        Assert.assertFalse(a.recipeOperation.active());Assert.assertTrue(a.running.get());Assert.assertEquals(182,a.recordSample.registers[4]);
    }
    @Test public void migrationOnlyRetiresAttributableHintJournal()throws Exception{
        quick(true);var p=a.getPreferences(0);
        JSONObject h=new JSONObject().put("pin",TEST_PAIR).put("changes",new org.json.JSONArray().put(new JSONObject().put("field",0).put("before",180).put("after",182).put("recipe",base.getString("id"))));
        p.edit().remove("hint_apply_retired_161").putString("dial_history",h.toString()).commit();LegacyHintRecovery.run(p);
        Assert.assertFalse(p.contains("quick_base_"+TEST_PAIR));Assert.assertFalse(p.getBoolean("recipe_pending",false));Assert.assertEquals(h.toString(),p.getString("dial_history",""));
        quick(true);p.edit().putInt("recipe_dose",183).remove("hint_apply_retired_161").commit();LegacyHintRecovery.run(p);
        Assert.assertTrue(p.contains("quick_base_"+TEST_PAIR));Assert.assertTrue(p.getBoolean("recipe_pending",false));
    }
    @Test public void longMessageNotToastAndGrindRetained()throws Exception{
        a.toast("Reset next-shot changes before changing recipes");
        AlertDialog notice=ShadowAlertDialog.getLatestAlertDialog();Assert.assertEquals("Reset next-shot changes before changing recipes",Shadows.shadowOf(notice).getMessage().toString());notice.dismiss();
        base.put("grind",12);a.selectedRecipe=base;a.quickBase=com.rotarypumpers.meraki.core.NextShotRecipe.baseline(base,1);
        Assert.assertFalse(a.quickBase.has("grind"));a.dashboardRefresh();
        // The card uses a display-only merge and must not mutate the restore journal.
        Assert.assertEquals("12",RecipeCardLabels.tiles(a.previousDashboard.recipe)[3]);Assert.assertFalse(a.quickBase.has("grind"));
    }
}
