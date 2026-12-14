package com.rotarypumpers.meraki.core;

import org.junit.Test;
import org.json.JSONObject;

public final class NextShotRecipeTest {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static Sample sample(int status) {
        int[] regs = new int[112]; regs[33] = status;
        return new Sample(10, regs, new int[13], "");
    }
    @Test public void temporaryTargetsAndAvailability() throws Exception {
        JSONObject saved = new JSONObject().put("dose_g",18.0).put("yield_g",36).put("brew_c",88)
                .put("preinfusion_mode","keep").put("name","Ruta Maya Dark Roast").put("id","test");
        JSONObject base=NextShotRecipe.baseline(saved,0);
        int[] live={180,36,88,0};
        JSONObject next=NextShotRecipe.target(base,live,1,40);
        check(next.getInt("yield_g")==40 && saved.getInt("yield_g")==36 && live[1]==36);
        live[1]=40;
        check(NextShotRecipe.target(base,live,0,185).getDouble("dose_g")==18.5);
        check(NextShotRecipe.target(base,live,2,90).getDouble("brew_c")==90);
        check(NextShotRecipe.target(base,live,3,1).getString("preinfusion_mode").equals("on"));
        JSONObject restored=NextShotRecipe.target(new JSONObject(base.toString()),live,-1,0);
        check(restored.getInt("yield_g")==36 && restored.getString("preinfusion_mode").equals("off"));
        check(saved.getString("preinfusion_mode").equals("keep"));
        try {NextShotRecipe.target(base,live,2,100);throw new AssertionError();} catch(IllegalArgumentException expected){}
        check(NextShotRecipe.allow(true,false,true,sample(0),Recorder.State.READY));
        check(!NextShotRecipe.allow(false,false,true,sample(0),Recorder.State.READY));
        check(!NextShotRecipe.allow(true,false,false,sample(0),Recorder.State.READY));
        check(!NextShotRecipe.allow(true,true,true,sample(0),Recorder.State.READY));
        check(!NextShotRecipe.allow(true,false,true,sample(0x40),Recorder.State.READY));
        check(!NextShotRecipe.allow(true,false,true,sample(0x1000),Recorder.State.RECORDING));
        check(!NextShotRecipe.allow(true,false,true,sample(0),Recorder.State.SETTLING));

    }

    @Test public void waitsForThirtySecondsOfIdleAfterBrew() {
        NextShotRecipe.RestoreWindow window=new NextShotRecipe.RestoreWindow();
        window.connected(false);
        check(!window.sample(0,false,false,true));
        check(!window.sample(5_000,true,false,false));
        check(!window.sample(10_000,false,false,false));
        check(!window.sample(11_000,false,false,true));
        check(!window.sample(40_999,false,false,true));
        check(window.sample(41_000,false,false,true));
    }

    @Test public void steamingRestartsTheIdleWaitOnTheSameConnection() {
        NextShotRecipe.RestoreWindow window=new NextShotRecipe.RestoreWindow();
        window.sample(0,true,false,false);
        window.sample(1_000,false,false,true);
        check(!window.sample(30_999,false,true,false));
        check(!window.sample(79_999,false,true,true));
        check(!window.sample(80_000,false,false,true));
        check(!window.sample(109_999,false,false,true));
        check(window.sample(110_000,false,false,true));
    }

    @Test public void anotherBrewShowsTheWarningAndRestartsTheWait() {
        NextShotRecipe.RestoreWindow window=new NextShotRecipe.RestoreWindow();
        window.sample(0,true,false,false);
        window.sample(500,true,false,false);
        check(!window.repeatedBrew());
        window.sample(1_000,false,false,true);
        check(!window.sample(30_000,true,false,false));
        check(window.repeatedBrew());
        check(!window.sample(50_000,false,false,true));
        check(!window.sample(79_999,false,false,true));
        check(window.sample(80_000,false,false,true));
        window.connected(false);
        check(!window.repeatedBrew());
    }

    @Test public void reconnectCanRestoreWhenIdle() {
        NextShotRecipe.RestoreWindow window=new NextShotRecipe.RestoreWindow();
        window.connected(true);
        check(!window.sample(90_000,false,true,false));
        check(!window.sample(95_000,false,false,true));
        check(window.sample(125_000,false,false,true));
        window.connected(true);
        check(!window.sample(100_000,false,false,false));
        check(window.sample(101_000,false,false,true));
    }

    @Test public void bridgeMetadataCannotGrantSettingsAccess() throws Exception {
        JSONObject stock=new JSONObject().put("type","metadata").put("source","display_cache")
                .put("format","rp-display-cache-v1").put("stream_protocol",2)
                .put("display_sha256","434068e7deb042ec6d6b98d004ce83f8dc2a1a178c4df927335c662369346281");
        check(SecureArmStream.isStockRecorder(stock));
        check(!SecureArmStream.isStockRecorder(new JSONObject().put("type","plus_mode")));
        check(!SecureArmStream.isStockRecorder(new JSONObject().put("type","plus_feed").put("record",stock)));
        check(!SecureArmStream.isStockRecorder(stock.put("source","Meraki+")));
    }
}
