package com.rotarypumpers.meraki;

import android.app.Application;
import android.content.Intent;
import android.graphics.*;
import android.view.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import com.rotarypumpers.meraki.core.DialIn;
import java.io.*;
import java.lang.reflect.*;
import java.time.Instant;
import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class CleanupParityTest {
    private Object call(MainActivity a,String name,Class<?>[] types,Object... arguments)throws Exception {
        Method method=MainActivity.class.getDeclaredMethod(name,types);method.setAccessible(true);
        return method.invoke(a,arguments);
    }
    private Object field(MainActivity a,String name)throws Exception {
        Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(a);
    }
    private void screen(MainActivity a,String name)throws Exception {
        View root=((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
        root.setPadding(0,0,0,0);
        root.measure(View.MeasureSpec.makeMeasureSpec(790,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1628,View.MeasureSpec.EXACTLY));
        root.layout(0,0,790,1628);
        Bitmap bitmap=Bitmap.createBitmap(790,1628,Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        File dir=new File(System.getProperty("companion.screenshot.dir"),"cleanup");
        Assert.assertTrue(dir.isDirectory()||dir.mkdirs());
        try(OutputStream out=new FileOutputStream(new File(dir,name+".png"))){Assert.assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}bitmap.recycle();
    }
    @Test public void mainScreensAndJournalActions()throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class)).setup().visible();
        MainActivity a=c.get();
        try {
            JSONObject recipe=ShotInsightsScreensTest.recipe();
            JSONObject first=ShotInsightsScreensTest.shot(recipe,"2026-12-17T12:00:00Z",28,true);
            JSONObject second=ShotInsightsScreensTest.shot(recipe,"2026-12-18T12:00:00Z",28,false).put("taste","Sour");
            a.previewSeed(recipe,new JSONArray().put(first).put(second));
            a.previewFrame("ready",0,second);a.previewPage("ready",second);screen(a,"01-record");
            Assert.assertEquals(0,field(a,"currentPage"));
            a.previewFrame("brew",.65,second);a.previewPage("brew",second);screen(a,"02-brew");
            a.previewFrame("saved",1,second);a.previewPage("saved",second);screen(a,"03-saved-dial");
            call(a,"showPage",new Class<?>[]{int.class},1);screen(a,"04-shots");Assert.assertEquals(1,field(a,"currentPage"));
            call(a,"showPage",new Class<?>[]{int.class},2);screen(a,"05-recipes");Assert.assertEquals(2,field(a,"currentPage"));
            Assert.assertEquals("Morning espresso",((JSONObject)field(a,"selectedRecipe")).getString("name"));
            call(a,"showShotDetails",new Class<?>[]{JSONObject.class},second);screen(a,"06-details");
            Assert.assertEquals(3,field(a,"currentPage"));
            DialIn.Advice advice=(DialIn.Advice)call(a,"dialAdvice",new Class<?>[]{JSONObject.class},second);
            Assert.assertTrue(advice.actionable());Assert.assertEquals(DialIn.Field.YIELD,advice.field);
            String id=second.getString("start_utc");
            call(a,"saveTaste",new Class<?>[]{String.class,String.class,String.class},id,"Regression note","Sour");
            call(a,"saveFavourite",new Class<?>[]{String.class},id);
            JSONArray saved=new JsonStore(a.getFilesDir()).load();
            Assert.assertEquals(2,saved.length());Assert.assertEquals("Regression note",saved.getJSONObject(1).getString("notes"));
            Assert.assertTrue(saved.getJSONObject(1).getBoolean("favourite"));
            String journal=saved.toString(), library=new RecipeStore(a.getFilesDir()).load().toString();
            // Hint advice is read-only; the old send/Undo entry points no longer exist.
            for(java.lang.reflect.Method method:MainActivity.class.getDeclaredMethods())Assert.assertFalse(method.getName().equals("dialApply")||method.getName().equals("dialUndo"));
            Assert.assertEquals(journal,new JsonStore(a.getFilesDir()).load().toString());
            Assert.assertEquals(library,new RecipeStore(a.getFilesDir()).load().toString());
        } finally {c.pause().stop().destroy();}
    }
    @Test public void oneThousandShotJournalReuse()throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        JSONObject recipe=ShotInsightsScreensTest.recipe();
        JSONObject template=ShotInsightsScreensTest.shot(recipe,"2026-12-01T12:00:00Z",28,false);
        JSONArray fixture=new JSONArray();
        for(int i=0;i<1000;i++){
            JSONObject s=new JSONObject(template.toString());
            s.put("start_utc",Instant.parse("2026-11-01T12:00:00Z").plusSeconds(i*1800L).toString());fixture.put(s);
        }
        JsonStore store=new JsonStore(app.getFilesDir());
        store.save(fixture);store.load(); // backfill before timing
        File file=new File(app.getFilesDir(),"journal-v2.json.gz");
        long size=file.length();
        long start=System.nanoTime();ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class)).setup().visible();
        long startup=System.nanoTime()-start;
        MainActivity a=c.get();
        try {
            JSONArray loaded=(JSONArray)field(a,"shots");Assert.assertEquals(1000,loaded.length());
            long originalModified=file.lastModified();
            long[] times=new long[5];
            for(int i=0;i<times.length;i++){
                long t=System.nanoTime();
                call(a,"showPage",new Class<?>[]{int.class},1);
                call(a,"showPage",new Class<?>[]{int.class},0);
                times[i]=System.nanoTime()-t;
                Assert.assertSame("Reuse exact loaded journal",loaded,field(a,"shots"));
            }
            Assert.assertEquals(originalModified,file.lastModified());Assert.assertEquals(size,file.length());
            Arrays.sort(times);
            System.out.printf(java.util.Locale.US,"JOURNAL1000 bytes=%d startup_ms=%.2f median_record_shots_roundtrip_ms=%.2f iterations=%d%n",size,startup/1e6,times[2]/1e6,times.length);
        }finally{c.pause().stop().destroy();}
    }
}
