package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.io.*;import com.rotarypumpers.meraki.core.*;



final class RecipeApply {
    private RecipeApply() {}
    static boolean pendingRecipe(MainActivity __activity) {return __activity.getPreferences(0).getBoolean("recipe_pending",false);}

    static boolean blockDuringRecipe(MainActivity __activity) {if(!__activity.recipeOperation.active())return false;if(__activity.recipeOperation.permits(__activity.temperatureAllowed)&&__activity.foreground)__activity.showRecipeProgress();else __activity.toast("Recipe is stopping · wait for its result");return true;}

    static void showRecipeProgress(MainActivity __activity) {if(!__activity.foreground||!__activity.recipeOperation.permits(__activity.temperatureAllowed)||__activity.isFinishing()||__activity.isDestroyed())return;if(__activity.recipeProgress==null)__activity.recipeProgress=new RecipeProgressDialog(__activity);__activity.recipeProgress.show(__activity.getPreferences(0).getString("recipe_control_note","Checking machine settings…"));}

    static void recipeControlNote(MainActivity __activity, String note) {__activity.getPreferences(0).edit().putString("recipe_control_note",note).apply();__activity.runOnUiThread(()->{__activity.updateRecipeControlDisplay();if(__activity.recipeOperation.active())__activity.showRecipeProgress();});}

    static void updateRecipeControlDisplay(MainActivity __activity) {if(__activity.recipeControlWarning==null)return;String note=__activity.getPreferences(0).getString("recipe_control_note","");if(__activity.pendingRecipe()&&(note.startsWith("Recipe stopped")||note.startsWith("Recipe result uncertain")))note=RecipeResultText.stopped(__activity.getPreferences(0).getInt("recipe_completed",0),__activity.getPreferences(0).getInt("recipe_total",3),__activity.getPreferences(0).getString("recipe_step","setting"),__activity.getPreferences(0).getString("recipe_last_step_result",note));__activity.recipeControlWarning.setVisibility(__activity.pendingRecipe()?View.VISIBLE:View.GONE);__activity.recipeControlWarning.setTextColor(0xff966b2b);__activity.recipeControlWarning.setText((note.isEmpty()?"Recipe result needs checking":note)+(__activity.pendingRecipe()?" · Tap to check":""));}

    static RecipePreinfusion.Transport recipePITransport(MainActivity __activity, SecurePairing pairing, String epoch) {return new RecipePreinfusion.Transport(){
        public boolean allowed(){return __activity.recipeOperation.permits(__activity.temperatureAllowed)&&!__activity.running.get()&&!__activity.retryPending;}
        private JSONObject exchange(JSONObject request)throws Exception{if(!allowed())throw new IOException("App paused or recording connected");try(PreinfusionControlTransport t=new PreinfusionControlTransport(pairing.pin)){__activity.piConnection=t;t.connect(pairing.host,9444,pairing.token);JSONObject caps=t.capabilities();if(!caps.optBoolean("preinfusion_navigation_home")||!epoch.equals(caps.getString("epoch"))||!allowed())throw new IOException("Pre-infusion service changed or app paused");return t.exchange(request);}finally{__activity.piConnection=null;}}
        public JSONObject read()throws Exception{
            // Only retry read-only queries while the display and saved settings settle.
            for(int attempt=0;attempt<4;attempt++){
                try{
                    JSONObject r=exchange(PreinfusionState.query(UUID.randomUUID().toString(),epoch));
                    String status=r.optString("status");
                    if(status.equals("verified"))return r.getJSONObject("preinfusion");
                    if(!status.equals("incomplete")&&!status.equals("busy"))break;
                }catch(PreinfusionControlTransport.SavedSettingsUnconfirmed retryable){
                    // The response was authenticated but its saved settings are still unconfirmed.
                }
                if(attempt<3&&allowed())Thread.sleep(900);
                else break;
            }
            throw new IOException("Pre-infusion unavailable");
        }
        public JSONObject set(String id,boolean enabled,JSONObject expected)throws Exception{return exchange(PreinfusionState.set(id,epoch,enabled,expected));}
    };}

    static void finishRecipePIJournal(MainActivity __activity) throws IOException {if(!__activity.getPreferences(0).edit().remove("recipe_pending").remove("recipe_step").remove("recipe_request_id").remove("pi_request_id").remove("pi_epoch").remove("pi_host").remove("pi_pin").remove("pi_target").remove("pi_expected").putInt("recipe_completed",4).commit())throw new IOException("Cannot save recipe completion");}

    static void requestRecipeControls(MainActivity __activity, JSONObject recipe) {__activity.requestRecipeControls(recipe,"",false);}

    static void requestRecipeControls(MainActivity __activity, JSONObject recipe, String quickPin, boolean returning) {__activity.requestRecipeControls(recipe,quickPin,returning,null);}

    static void requestRecipeControls(MainActivity __activity, JSONObject recipe, String quickPin, boolean returning, Runnable verified) {
        if(__activity.blockDuringRecipe())return;
        if(__activity.busy.get()||__activity.running.get()||__activity.retryPending){__activity.toast("Disconnect recording before applying a recipe");return;}
        if(__activity.pendingRecipe()){__activity.checkRecipeResult();return;}
        final String recipePIMode;try{recipePIMode=RecipePreinfusion.mode(recipe);}catch(Exception e){__activity.recipeControlNote("Recipe not applied · "+e.getMessage());return;}
        final int recipeTotal=recipePIMode.equals("keep")?3:4;
        if(__activity.getPreferences(0).contains("pi_request_id")){__activity.toast("Check the pending pre-infusion result first");__activity.readPreinfusion();return;}
        final JSONObject recipeHome;try{recipeHome=HomeAppearance.recipe(recipe);}catch(Exception e){__activity.recipeControlNote("Recipe not applied · "+e.getMessage());return;}
        final RecipeControls.Plan plan;try{plan=new RecipeControls.Plan(recipe.getDouble("brew_c"),recipe.getDouble("yield_g"),recipe.getDouble("dose_g"),Double.NaN);}catch(Exception e){__activity.recipeControlNote("Recipe settings not applied: "+e.getMessage());return;}
        if(__activity.getPreferences(0).contains("home_request_id")){__activity.checkHomeAppearance();return;}
        if(__activity.pendingRecipe()){__activity.checkRecipeResult();return;}
        if(__activity.pendingTemperature()){__activity.checkTemperatureResult();return;}if(__activity.pendingYield()){__activity.checkYieldResult();return;}if(__activity.pendingDose()){__activity.checkDoseResult();return;}
        if(!new SecureLinkCredentials(__activity).configured()){__activity.recipeControlNote("Recipe settings not applied · pair Secure Link first");return;}
        if(!__activity.temperatureAllowed||!__activity.temperatureBusy.compareAndSet(false,true)){__activity.toast("Wait for the current settings operation to finish");return;}
        if(!__activity.recipeOperation.begin()){__activity.temperatureBusy.set(false);return;}
        __activity.recipeControlNote("Checking machine settings…");
        __activity.temperatureWorker.execute(()->{
            final String[] epoch={""};final int[] done={0};final boolean[] homeAvailable={false};final JSONObject[] recipePIExpected={null};
            try{
                final SecurePairing pairing=new SecureLinkCredentials(__activity).load();
                if(!quickPin.isEmpty() && !quickPin.equals(pairing.pin))throw new IOException("Machine pairing changed");
                RecipeControls.Journal journal=new RecipeControls.Journal(){
                    public boolean hasPending(){return __activity.pendingRecipe();}
                    public void begin(RecipeControls.Plan p)throws IOException{if(!__activity.getPreferences(0).edit().putBoolean("recipe_pending",true).putString("recipe_pi_mode",recipePIMode).putInt("recipe_temperature",p.temperatureC).putInt("recipe_yield",p.yieldGrams).putInt("recipe_dose",p.doseRaw).putInt("recipe_completed",0).putInt("recipe_total",recipeTotal).putString("recipe_host",pairing.host).putString("recipe_pin",pairing.pin).putString("recipe_epoch",epoch[0]).remove("recipe_request_id").remove("recipe_step").commit())throw new IOException("Cannot save recipe progress");}
                    public void before(String kind,int target,String id)throws IOException{if(!__activity.getPreferences(0).edit().putString("recipe_step",kind).putString("recipe_request_id",id).putInt("recipe_target",target).commit())throw new IOException("Cannot save pending recipe step");__activity.recipeControlNote("Step "+(done[0]+1)+" of "+recipeTotal+" · "+(kind.equals("set_temperature")?"Temperature: "+target+"°C":kind.equals("set_yield")?"Yield: "+target+" g":"Dose: "+String.format(Locale.US,"%.1f g",target/10.0)));}
                    public void confirmed(String kind,int target,String id)throws IOException{done[0]++;String noteKey=kind.equals("set_temperature")?"temperature_note":kind.equals("set_yield")?"yield_note":"dose_note";String note=kind.equals("set_temperature")?"Last temperature update: "+target+"°C · verified via recipe":kind.equals("set_yield")?"Last yield update: "+target+" g · verified via recipe":"Last dose update: "+String.format(Locale.US,"%.1f",target/10.0)+" g · verified via recipe";String key=kind.equals("set_temperature")?"temperature_last_verified":kind.equals("set_yield")?"yield_last_verified":"dose_last_verified";if(!__activity.getPreferences(0).edit().putInt(key,target).putString(noteKey,note).putInt("recipe_completed",done[0]).remove("recipe_request_id").commit())throw new IOException("Cannot save verified recipe step");}
                    public void complete()throws IOException{if(recipePIMode.equals("keep")){if(!__activity.getPreferences(0).edit().remove("recipe_pending").remove("recipe_step").remove("recipe_request_id").commit())throw new IOException("Cannot retain recipe completion");}else if(!__activity.getPreferences(0).edit().putString("recipe_step","preinfusion_ready").remove("recipe_request_id").commit())throw new IOException("Cannot retain recipe progress");}
                };
                RecipeControls.Transport transport=new RecipeControls.Transport(){
                    public boolean allowed(){return __activity.recipeOperation.permits(__activity.temperatureAllowed)&&!__activity.running.get()&&!__activity.retryPending;}
                    public boolean allThreeAvailable()throws IOException{
                        TemperatureControlTransport t=null;try{if(!__activity.recipeOperation.permits(__activity.temperatureAllowed))return false;t=new TemperatureControlTransport(pairing.pin);__activity.temperatureConnection=t;t.connect(pairing.host,9444,pairing.token);JSONObject c=t.capabilities();epoch[0]=c.getString("epoch");homeAvailable[0]=c.optBoolean("home_appearance");HomeAppearance.requireService(recipeHome,homeAvailable[0]);if(!recipePIMode.equals("keep")){if(!c.optBoolean("preinfusion_navigation_home"))throw new IOException("Recipe pre-infusion needs the updated machine service");t.close();t=null;__activity.temperatureConnection=null;try{recipePIExpected[0]=RecipePreinfusion.prepare(recipePIMode,__activity.recipePITransport(pairing,epoch[0]));}catch(Exception piError){throw new IOException(piError);}}if(!c.optBoolean("recipe_return_home"))throw new IOException("Recipe Home return needs the updated machine service");if(!c.optBoolean("navigation_ready_guard"))throw new IOException("Recipe stability needs the updated machine service");return __activity.recipeOperation.permits(__activity.temperatureAllowed)&&c.optBoolean("yield")&&c.optBoolean("dose");}catch(Exception e){throw new IOException(e);}finally{if(t!=null)t.close();__activity.temperatureConnection=null;}
                    }
                    public RecipeControls.Outcome set(String kind,int target,String id)throws IOException{
                        JSONObject r;try{
                            if(!__activity.recipeOperation.permits(__activity.temperatureAllowed))throw new IOException("Recipe interrupted");
                            if(kind.equals("set_temperature")){try(TemperatureControlTransport t=new TemperatureControlTransport(pairing.pin)){__activity.temperatureConnection=t;t.connect(pairing.host,9444,pairing.token);if(!epoch[0].equals(t.capabilities().getString("epoch"))||!__activity.recipeOperation.permits(__activity.temperatureAllowed))throw new IOException("Control session changed or app paused");r=t.setTemperature(id,epoch[0],target);}}
                            else if(kind.equals("set_yield")){try(YieldControlTransport t=new YieldControlTransport(pairing.pin)){__activity.yieldConnection=t;t.connect(pairing.host,9444,pairing.token);if(!epoch[0].equals(t.capabilities().getString("epoch"))||!__activity.recipeOperation.permits(__activity.temperatureAllowed))throw new IOException("Control session changed or app paused");r=t.setYield(id,epoch[0],target);}}
                            else{try(DoseControlTransport t=new DoseControlTransport(pairing.pin)){__activity.doseConnection=t;t.connect(pairing.host,9444,pairing.token);if(!epoch[0].equals(t.capabilities().getString("epoch"))||!__activity.recipeOperation.permits(__activity.temperatureAllowed))throw new IOException("Control session changed or app paused");r=t.setDoseForRecipe(id,epoch[0],target);}}
                            String status=r.getString("status");__activity.getPreferences(0).edit().putString("recipe_last_step_result",r.optString("message",status)).commit();__activity.safeDiagnostic("recipe_step_result",kind+" status="+status+" detail="+r.optString("message",""));String key=kind.equals("set_temperature")?"celsius":kind.equals("set_yield")?"grams":"dose_raw";
                            return new RecipeControls.Outcome(status,r.optInt(key,-1),status.equals("verified")||status.equals("unchanged"),status.equals("verified"),r.optInt("celsius",-1),r.optInt("yield_raw",-1)/10,r.optInt("dose_raw",-1));
                        }catch(Exception e){throw new IOException(e);}finally{__activity.temperatureConnection=null;__activity.yieldConnection=null;__activity.doseConnection=null;}
                    }
                };
                RecipeControls.Progress progress=RecipeControls.apply(plan,journal,transport);
                if(progress.complete&&!recipePIMode.equals("keep")){
                    __activity.recipeControlNote("Step 4 of 4 · Pre-infusion: "+(recipePIMode.equals("on")?"On":"Off"));
                    RecipePreinfusion.apply(progress,recipePIMode,recipePIExpected[0],__activity.recipePITransport(pairing,epoch[0]),new RecipePreinfusion.Journal(){
                        public void before(String id,boolean target,JSONObject expected)throws Exception{if(!__activity.getPreferences(0).edit().putString("recipe_step","set_preinfusion").putString("recipe_request_id",id).putString("pi_request_id",id).putString("pi_epoch",epoch[0]).putString("pi_host",pairing.host).putString("pi_pin",pairing.pin).putBoolean("pi_target",target).putString("pi_expected",expected.toString()).commit())throw new IOException("Cannot save recipe pre-infusion progress");}
                        public void confirmed(String id)throws Exception{/* Completion is committed together below. */}
                    });
                    __activity.finishRecipePIJournal();
                    __activity.runOnUiThread(()->{if(__activity.preInfusionLabel!=null)__activity.preInfusionLabel.setText("Pre-infusion "+recipePIMode+" · verified via recipe");});
                }
                try{RecipeHomeCompletion.apply(progress,()->{if(homeAvailable[0]){__activity.recipeControlNote("Finishing · Home appearance");__activity.applyHomeAppearance(recipeHome);}else __activity.homeNote("Home appearance unavailable on this service");});}catch(Exception appearanceError){__activity.homeNote("Home appearance not confirmed · check Home appearance");__activity.safeDiagnostic("home_appearance",appearanceError.getMessage());}
                if(progress.complete && !quickPin.isEmpty()){
                    if(returning && !__activity.getPreferences(0).edit().remove("quick_base_"+quickPin).commit())
                        throw new IOException("Could not finish Reset");
                    __activity.runOnUiThread(()->{__activity.quickRetryRequired=false;__activity.quickRestore.connected(false);
                        if(returning)__activity.quickBase=null;
                        if(verified!=null)verified.run();});
                }
                __activity.recipeControlNote(progress.complete?(recipeTotal==4?"Recipe verified · temperature, yield, dose and pre-infusion · Home screen":"Recipe verified · temperature, yield and dose · pre-infusion left unchanged · Home screen"):RecipeResultText.stopped(progress.completed,recipeTotal,progress.stoppedAt,__activity.getPreferences(0).getString("recipe_last_step_result","Check the machine before continuing")));
            }catch(Exception e){__activity.safeDiagnostic("recipe_apply",e.getMessage());__activity.recipeControlNote(__activity.pendingRecipe()?(done[0]==3&&!recipePIMode.equals("keep")?"Temperature, yield and dose applied · pre-infusion needs checking": "Recipe stopped · "+__activity.getPreferences(0).getInt("recipe_completed",0)+" of"+recipeTotal+" verified · "+e.getMessage()):"Recipe settings not applied · "+e.getMessage());}
            finally{__activity.temperatureBusy.set(false);__activity.runOnUiThread(()->{__activity.recipeOperation.finish();if(__activity.recipeProgress!=null)__activity.recipeProgress.dismiss();__activity.updateTemperatureDisplay();__activity.updateYieldDisplay();__activity.updateDoseDisplay();boolean resume=__activity.recordAction.complete(!__activity.pendingRecipe()&&__activity.getPreferences(0).getString("recipe_control_note","").startsWith("Recipe verified"),__activity.foreground);__activity.refreshCompact();if(resume){__activity.quickReconnectPin=returning?"":quickPin;__activity.toast("Recipe settings verified · reconnecting recording");__activity.startRecording();}});}
        });
    }

}
