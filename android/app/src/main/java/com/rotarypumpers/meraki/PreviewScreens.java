package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.time.Instant;import java.io.*;import com.rotarypumpers.meraki.core.*;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class PreviewScreens {
    private PreviewScreens() {}
    static void previewSeed(MainActivity __activity, JSONObject recipe, JSONArray entries) throws Exception {
        if(!BuildConfig.DEBUG||!"demo".equals(BuildConfig.BUILD_TYPE))throw new IllegalStateException();
        __activity.previewMode=true;
        if(entries.length()>0){
            __activity.previewReference=new JSONObject(entries.getJSONObject(0).toString());
            JSONArray samples=__activity.previewReference.getJSONArray("samples");
            for(int i=0;i<samples.length();i++){JSONObject row=samples.getJSONObject(i);row.put("uptime",100+(row.getDouble("uptime")-100)*32/28.5);}
        }
        new BagStore(__activity.getFilesDir()).put(new JSONObject().put("id","12345678-1234-1234-1234-123456789099").put("name","Mayorga Winter Blend").put("roast_date",java.time.LocalDate.now().minusDays(37).toString()));
        recipe.put("bag_id","12345678-1234-1234-1234-123456789099");
        JSONArray library=new JSONArray().put(RecipeStore.validate(recipe));
        JSONObject second=new JSONObject(recipe.toString()).put("id","12345678-1234-1234-1234-123456789013").put("name","Bright single origin").put("dose_g",18.5).put("yield_g",37).put("grind",11);
        JSONObject third=new JSONObject(recipe.toString()).put("id","12345678-1234-1234-1234-123456789014").put("name","Evening decaf").put("dose_g",19).put("yield_g",38).put("grind",14);
        for(JSONObject other:new JSONObject[]{second,third}){other.remove("bag_id");other.remove("record_photo");other.put("record_background","home_color").put("home_color",other==second?"steel_blue":"dark_purple");}
        library.put(RecipeStore.validate(second)).put(RecipeStore.validate(third));
        JSONObject house=new JSONObject(recipe.toString()).put("id","12345678-1234-1234-1234-123456789015").put("name","House blend").put("grind",12).put("record_background","home_color").put("home_color","standard");
        house.remove("bag_id");house.remove("record_photo");library.put(RecipeStore.validate(house));
        JSONObject ledger=new JSONObject().put("version",1);JSONObject brews=new JSONObject(),grinds=new JSONObject();
        java.time.Instant now=java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS);
        for(int i=0;i<132;i++){String t=now.minusSeconds(i<12?3600L*(i+1):86400L*(i+1)).toString();brews.put(t,1);grinds.put(t,2300.0/132);}
        ledger.put("brews",brews).put("grinds",grinds);__activity.usage.merge(ledger);
        JSONObject care=__activity.maintenance.portable();JSONArray events=new JSONArray();JSONArray oldEvents=care.getJSONArray("events");
        for(int i=0;i<oldEvents.length();i++)if(!oldEvents.getJSONObject(i).optString("id").startsWith("preview-"))events.put(oldEvents.getJSONObject(i));
        care.put("events",events);
        for(int i=0;i<4;i++)events.put(new JSONObject().put("id","preview-back-"+i).put("kind","backflush").put("cycles",1).put("source","manual").put("utc",now.minusSeconds((5+i*7)*86400L).toString()));
        events.put(new JSONObject().put("id","preview-water").put("kind","water").put("amount_l",3.8).put("water","filtered").put("source","manual").put("utc",now.minusSeconds(15*86400L).toString()));
        __activity.maintenance.restorePortable(care);
        __activity.getPreferences(0).edit().putString("last_completed_heat_seconds_"+__activity.heatMachine,"226").putBoolean("record_animation_enabled",false).apply();
        __activity.recipes.save(library);__activity.selectedRecipe=library.getJSONObject(0);__activity.store.save(entries);__activity.shots=entries;
        __activity.getPreferences(0).edit().putString("selected_recipe",__activity.selectedRecipe.optString("id")).apply();
    }

    static void previewFrame(MainActivity __activity, String scene, double fraction, JSONObject shot) throws Exception {
        if(!__activity.previewMode)throw new IllegalStateException();
        if(scene.equals("offline")){__activity.running.set(false);__activity.recordSampleAt=0;__activity.refreshCompact();return;}
        int[] r=new int[112],pref=new int[13];r[4]=180;r[23]=360;r[11]=850;r[37]=13;pref[0]=1;r[41]=959;r[42]=882;r[47]=1261;r[62]=100;r[63]=100;r[52]=170;
        double uptime=100+fraction*30;
        if(scene.equals("brew")||scene.equals("drips"))r[41]=953;
        if(scene.equals("heat")){r[62]=60;r[63]=56;r[41]=667;r[42]=673;r[47]=682;}
        if(scene.equals("grind")){r[33]=0x40;r[38]=(int)Math.round(180*fraction);uptime=100+fraction*8.69;}
        if(scene.equals("brew")||scene.equals("drips")){r[22]=scene.equals("brew")?1:0;r[39]=(int)(360*fraction);uptime=100+fraction*31.91;}
        __activity.recordSample=new Sample(uptime,r,pref,java.time.Instant.now().toString());__activity.recordSampleAt=SystemClock.elapsedRealtime();__activity.running.set(true);
        __activity.recordState=scene.equals("brew")?Recorder.State.RECORDING:scene.equals("drips")?Recorder.State.SETTLING:Recorder.State.READY;
        __activity.recordDisplayWeight=scene.equals("grind")?GrindWorkflow.dose(__activity.recordSample):__activity.recordSample.weight;
        __activity.recordGrindElapsed=scene.equals("grind")?fraction*8.69:Double.NaN;__activity.recordStart=scene.equals("brew")||scene.equals("drips")?100:Double.NaN;
        if(scene.equals("heat")&&__activity.heatTrace.points.isEmpty()){
            for(int i=0;i<=12;i++){double f=i/12.;__activity.heatTrace.points.add(new double[]{134*(.08+.92*f),26+40.7*f,32+38*Math.min(1,f/.55)-2*Math.max(0,(f-.55)/.45),22+46.2*f,0});}
        }
        if(scene.equals("care")&&__activity.heatTrace.points.isEmpty()){
            for(int i=0;i<=16;i++){double f=i/16.;__activity.heatTrace.points.add(new double[]{226*(.08+.92*f),26+40.7*f,32+38*Math.min(1,f/.55)-2*Math.max(0,(f-.55)/.45),22+95*Math.pow(f,1.5),0});}
            __activity.heatTrace.ready=true;__activity.heatTrace.completedUtc=java.time.Instant.now().toString();
        }
        if(scene.startsWith("saved")){__activity.dashboardSaved=shot;__activity.recordSample=new Sample(140,r,pref,java.time.Instant.now().toString());}
        else if(!scene.equals("drips")&&!scene.equals("brew"))__activity.dashboardSaved=null;
        __activity.live=new JSONArray();JSONArray samples=shot.optJSONArray("samples");
        if(scene.equals("grind")){__activity.grindPlot=new JSONArray();for(int i=0;i<=20;i++){double f=fraction*i/20.;__activity.grindPlot.put(new JSONObject().put("uptime",100+f*8.69).put("weight_g",18*f));}}
        if(samples!=null&&(scene.equals("brew")||scene.equals("drips")))for(int i=0;i<samples.length();i++){
            JSONObject old=samples.getJSONObject(i);double t=old.optDouble("uptime")-100;
            if(t>uptime-100)break;__activity.live.put(old);
        }
        __activity.refreshCompact();
    }

    static void previewLibrary(MainActivity __activity, JSONArray entries, JSONArray library, JSONObject selected, String viewing, int page) throws Exception {
        if(!__activity.previewMode)throw new IllegalStateException();
        __activity.recipes.save(library);__activity.store.save(entries);__activity.shots=entries;__activity.selectedRecipe=selected;__activity.viewingRecipe=viewing;__activity.showPage(page);
    }

    static void previewPage(MainActivity __activity, String scene, JSONObject shot) {
        if(!__activity.previewMode)throw new IllegalStateException();
        if(scene.equals("shots"))__activity.show(true);
        else if(scene.equals("details"))__activity.showShotDetails(shot);
        else if(scene.equals("recipes"))__activity.showRecipes();
        else if(scene.equals("care"))__activity.showMaintenance();
        else if(scene.equals("replay"))__activity.openReplay(shot);
        else __activity.show(false);
    }

}
