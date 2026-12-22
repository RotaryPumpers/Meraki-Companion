package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.io.*;import com.rotarypumpers.meraki.core.*;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class RecipeControlScreen {
    private RecipeControlScreen() {}
    static boolean pendingTemperature(MainActivity __activity) {return __activity.getPreferences(0).contains("temperature_request_id");}

    static void temperatureNote(MainActivity __activity, String note) {
        java.util.regex.Matcher previous=java.util.regex.Pattern.compile("Last temperature update: (\\d+)°C").matcher(__activity.getPreferences(0).getString("temperature_note",""));if(previous.find())__activity.getPreferences(0).edit().putInt("temperature_last_verified",Integer.parseInt(previous.group(1))).apply();
        __activity.getPreferences(0).edit().putString("temperature_note",note).apply();
        __activity.runOnUiThread(()->{__activity.updateTemperatureDisplay();});
    }

    static void temperaturePicker(MainActivity __activity) {
        if(__activity.blockDuringRecipe())return;
        NumberPicker picker=new NumberPicker(LightDialogs.context(__activity));picker.setMinValue(85);picker.setMaxValue(96);picker.setWrapSelectorWheel(false);int initial=93;
        if(__activity.selectedRecipe!=null)try{initial=TemperatureRequest.celsius(__activity.selectedRecipe.optDouble("brew_c",Double.NaN));}catch(Exception ignored){}
        picker.setValue(initial);
        LightDialogs.builder(__activity).setTitle("Brew temperature (°C)").setMessage("Dose and yield stay unchanged. Leave the machine idle and keep its touchscreen clear during the update.").setView(picker).setNegativeButton("Cancel",null).setPositiveButton("Set temperature",(d,w)->__activity.requestTemperature(picker.getValue())).show();
    }

    static void requestTemperature(MainActivity __activity, double requested) {requestControl(__activity,Control.TEMPERATURE,requested);}



    static boolean pendingYield(MainActivity __activity) {return __activity.getPreferences(0).contains("yield_request_id");}

    static void yieldNote(MainActivity __activity, String note) {
        java.util.regex.Matcher previous=java.util.regex.Pattern.compile("Last yield update: (\\d+) g").matcher(__activity.getPreferences(0).getString("yield_note",""));if(previous.find())__activity.getPreferences(0).edit().putInt("yield_last_verified",Integer.parseInt(previous.group(1))).apply();
        __activity.getPreferences(0).edit().putString("yield_note",note).apply();
        __activity.runOnUiThread(()->{__activity.updateYieldDisplay();});
    }

    static void yieldPicker(MainActivity __activity) {
        if(__activity.blockDuringRecipe())return;
        NumberPicker picker=new NumberPicker(LightDialogs.context(__activity));picker.setMinValue(10);picker.setMaxValue(99);picker.setWrapSelectorWheel(false);int initial=__activity.getPreferences(0).getInt("yield_last_verified",36);
        if(__activity.selectedRecipe!=null)try{initial=YieldRequest.grams(__activity.selectedRecipe.optDouble("yield_g",Double.NaN));}catch(Exception ignored){}
        picker.setValue(initial);
        LightDialogs.builder(__activity).setTitle("Brew yield (g)").setMessage("Temperature and dose stay unchanged. Leave the machine idle and keep its touchscreen clear during the update.").setView(picker).setNegativeButton("Cancel",null).setPositiveButton("Set yield",(d,w)->__activity.requestYield(picker.getValue())).show();
    }

    static void requestYield(MainActivity __activity, double requested) {requestControl(__activity,Control.YIELD,requested);}



    static boolean pendingDose(MainActivity __activity) {return __activity.getPreferences(0).contains("dose_request_id");}

    static void doseNote(MainActivity __activity, String note) {__activity.getPreferences(0).edit().putString("dose_note",note).apply();__activity.runOnUiThread(__activity::updateDoseDisplay);}

    static void dosePicker(MainActivity __activity) {
        if(__activity.blockDuringRecipe())return;
        NumberPicker picker=new NumberPicker(LightDialogs.context(__activity));picker.setMinValue(10);picker.setMaxValue(309);picker.setWrapSelectorWheel(false);String[] labels=new String[300];for(int i=0;i<300;i++)labels[i]=String.format(Locale.US,"%.1f g",(i+10)/10.0);picker.setDisplayedValues(labels);picker.setValue(__activity.getPreferences(0).getInt("dose_last_verified",180));
        LightDialogs.builder(__activity).setTitle("Target grind dose").setMessage("Temperature and brew yield stay unchanged. This sets the target; it does not start grinding.").setView(picker).setNegativeButton("Cancel",null).setPositiveButton("Set dose",(d,w)->__activity.requestDose(picker.getValue()/10.0)).show();
    }

    static void requestDose(MainActivity __activity, double requested) {requestControl(__activity,Control.DOSE,requested);}



    /** Only the screen-level request journal and result presentation are shared.
     * Each original pinned transport still owns its original protocol and validation. */
    enum Control {
        TEMPERATURE("temperature","Temperature","celsius","dose and yield","temperature, dose and yield"),
        YIELD("yield","Yield","grams","temperature and dose","yield, dose and temperature"),
        DOSE("dose","Dose","dose_raw","temperature and yield","dose, yield and temperature");
        final String key,label,resultKey,preserved,checkOrder;
        Control(String key,String label,String resultKey,String preserved,String checkOrder) {
            this.key=key;this.label=label;this.resultKey=resultKey;this.preserved=preserved;this.checkOrder=checkOrder;
        }
        String field(String suffix){return key+"_"+suffix;}
        int validate(double requested)throws Exception {
            switch(this){case TEMPERATURE:return TemperatureRequest.celsius(requested);case YIELD:return YieldRequest.grams(requested);default:return DoseRequest.raw(requested);}
        }
        String format(int target){
            switch(this){case TEMPERATURE:return target+"°C";case YIELD:return target+" g";default:return String.format(Locale.US,"%.1f",target/10.0)+" g";}
        }
        void note(MainActivity a,String note){
            switch(this){case TEMPERATURE:a.temperatureNote(note);break;case YIELD:a.yieldNote(note);break;default:a.doseNote(note);}
        }
        void check(MainActivity a){
            switch(this){case TEMPERATURE:a.checkTemperatureResult();break;case YIELD:a.checkYieldResult();break;default:a.checkDoseResult();}
        }
        boolean pending(MainActivity a){return a.getPreferences(0).contains(field("request_id"));}
        SharedPreferences.Editor clearPending(MainActivity a){
            return a.getPreferences(0).edit().remove(field("request_id")).remove(field("epoch"))
                    .remove(field("host")).remove(field("pin")).remove(field("target"));
        }
        void clearConnection(MainActivity a){
            switch(this){case TEMPERATURE:a.temperatureConnection=null;break;case YIELD:a.yieldConnection=null;break;default:a.doseConnection=null;}
        }
    }

    static final class ControlConnection {
        private final TemperatureControlTransport temperature;
        private final YieldControlTransport yield;
        private final DoseControlTransport dose;
        ControlConnection(MainActivity a,Control control,String pin) {
            temperature=control==Control.TEMPERATURE?new TemperatureControlTransport(pin):null;
            yield=control==Control.YIELD?new YieldControlTransport(pin):null;
            dose=control==Control.DOSE?new DoseControlTransport(pin):null;
            switch(control){case TEMPERATURE:a.temperatureConnection=temperature;break;case YIELD:a.yieldConnection=yield;break;default:a.doseConnection=dose;}
        }
        void connect(SecurePairing p)throws Exception {
            if(temperature!=null)temperature.connect(p.host,9444,p.token);
            else if(yield!=null)yield.connect(p.host,9444,p.token);else dose.connect(p.host,9444,p.token);
        }
        JSONObject capabilities()throws Exception {
            return temperature!=null?temperature.capabilities():yield!=null?yield.capabilities():dose.capabilities();
        }
        JSONObject send(String id,String epoch,int target)throws Exception {
            return temperature!=null?temperature.setTemperature(id,epoch,target):yield!=null?yield.setYield(id,epoch,target):dose.setDose(id,epoch,target);
        }
        JSONObject result(String id,String epoch)throws Exception {
            return temperature!=null?temperature.result(id,epoch):yield!=null?yield.result(id,epoch):dose.result(id,epoch);
        }
        void close(){if(temperature!=null)temperature.close();else if(yield!=null)yield.close();else dose.close();}
    }

    static boolean acquireControl(MainActivity a){
        if(!a.temperatureAllowed||!a.temperatureBusy.compareAndSet(false,true)){a.toast("Wait for the current settings operation to finish");return false;}
        return true;
    }
    private static void requestControl(MainActivity a,Control c,double requested){
        if(a.getPreferences(0).contains("pi_request_id")){a.toast("Check the pending pre-infusion result first");a.readPreinfusion();return;}
        if(a.pendingRecipe()){a.checkRecipeResult();return;}
        // Preserve the original asymmetric ordering, including validation between the two checks.
        Control early=c==Control.DOSE?Control.YIELD:Control.DOSE;
        if(early.pending(a)){early.check(a);return;}
        final int target;
        try{target=c.validate(requested);}catch(Exception e){
            c.note(a,(c==Control.TEMPERATURE?"Recipe selected; temperature not applied: ":c.label+" not applied: ")+e.getMessage());return;
        }
        Control late=c==Control.TEMPERATURE?Control.YIELD:Control.TEMPERATURE;
        if(late.pending(a)){a.toast("Check the pending "+late.key+" result first");late.check(a);return;}
        if(c.pending(a)){c.note(a,"Previous "+c.key+" result needs checking before another update");c.check(a);return;}
        if(!new SecureLinkCredentials(a).configured()){c.note(a,c.label+" not applied · pair Secure Link and start the "+c.key+" service");return;}
        if(!acquireControl(a))return;
        c.note(a,"Checking "+c.key+" control…");
        a.temperatureWorker.execute(()->{
            ControlConnection transport=null;boolean submitted=false;
            try{
                SecurePairing pairing=new SecureLinkCredentials(a).load();transport=new ControlConnection(a,c,pairing.pin);
                if(!a.temperatureAllowed)throw new IOException("App paused before update");
                transport.connect(pairing);JSONObject capabilities=transport.capabilities();
                if(!a.temperatureAllowed)throw new IOException("App paused before update");
                String id=UUID.randomUUID().toString(),epoch=capabilities.getString("epoch");
                if(!a.getPreferences(0).edit().putString(c.field("request_id"),id).putString(c.field("epoch"),epoch)
                    .putString(c.field("host"),pairing.host).putString(c.field("pin"),pairing.pin).putInt(c.field("target"),target).commit())
                    throw new IOException("Could not save pending "+c.key+" request");
                submitted=true;c.note(a,"Setting brew "+c.key+" to "+c.format(target)+"…");
                RecipePendingResults.finishControl(a,c,transport.send(id,epoch,target),target);
            }catch(Exception e){
                c.note(a,submitted?c.label+" result not confirmed · check "+c.key+" result before trying again":c.label+" not applied · control service unavailable or connection failed");
            }finally{if(transport!=null)transport.close();c.clearConnection(a);a.temperatureBusy.set(false);}
        });
    }

    static void readPreinfusion(MainActivity __activity) {
        if(__activity.blockDuringRecipe())return;
        if(!__activity.temperatureAllowed||!__activity.temperatureBusy.compareAndSet(false,true)){__activity.toast("Wait for the current update");return;}
        __activity.temperatureWorker.execute(()->{PreinfusionControlTransport t=null;try{
            SecurePairing p=new SecureLinkCredentials(__activity).load();t=new PreinfusionControlTransport(p.pin);__activity.piConnection=t;t.connect(p.host,9444,p.token);JSONObject caps=t.capabilities();if(!caps.optBoolean("preinfusion_navigation_home"))throw new IOException("Pre-infusion needs the updated machine service");String epoch=caps.getString("epoch");
            String pending=__activity.getPreferences(0).getString("pi_request_id","");
            if(!pending.isEmpty()){
                if(!p.host.equals(__activity.getPreferences(0).getString("pi_host",""))||!p.pin.equals(__activity.getPreferences(0).getString("pi_pin","")))throw new IOException("Pairing changed; check the machine");
                JSONObject r=t.exchange(PreinfusionState.result(pending,__activity.getPreferences(0).getString("pi_epoch","")));String status=r.optString("status");
                if(status.equals("verified")||status.equals("unchanged")){JSONObject got=r.getJSONObject("preinfusion");if(got.getBoolean("enabled")!=__activity.getPreferences(0).getBoolean("pi_target",!got.getBoolean("enabled"))||!PreinfusionState.sameSettings(got,new JSONObject(__activity.getPreferences(0).getString("pi_expected","{}"))))throw new IOException("Previous result differs from request");__activity.clearPI();__activity.toast("Previous pre-infusion update verified. Tap Pre-infusion to read again.");}
                else if(status.equals("pending")||status.equals("busy")){__activity.toast("Previous update is still running. No command resent.");}
                else __activity.runOnUiThread(()->{if(!__activity.temperatureAllowed||__activity.isFinishing()||__activity.isDestroyed())return;LightDialogs.builder(__activity).setTitle("Check pre-infusion on machine").setMessage("The previous change was not confirmed. Check On/Off, pressure and time on the machine before clearing this result. Nothing is resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->__activity.clearPI()).show();});
                return;
            }
            JSONObject r=t.exchange(PreinfusionState.query(UUID.randomUUID().toString(),epoch));if(!r.optString("status").equals("verified"))throw new IOException(r.optString("message","Settings unavailable"));
            JSONObject state=r.getJSONObject("preinfusion");String summary=PreinfusionState.summary(state);long readAt=SystemClock.elapsedRealtime();
            __activity.runOnUiThread(()->{if(!__activity.temperatureAllowed||__activity.isFinishing()||__activity.isDestroyed())return;
                LinearLayout panel=new LinearLayout(__activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(__activity.dp(18),__activity.dp(4),__activity.dp(18),__activity.dp(12));
                panel.addView(__activity.text("Read from machine just now",12,com.rotarypumpers.meraki.MainActivity.MUTED));
                __activity.preinfusionRow(panel,"State",state.optBoolean("enabled")?"On":"Off");
                __activity.preinfusionRow(panel,"Pressure",state.optInt("pressure_bar")+" bar");
                __activity.preinfusionRow(panel,"Duration",state.optInt("duration_s")+" seconds");
                Button toggle=__activity.button(state.optBoolean("enabled")?"Turn pre-infusion off":"Turn pre-infusion on",()->{});__activity.greenButton(toggle);LinearLayout.LayoutParams toggleLayout=new LinearLayout.LayoutParams(-1,-2);toggleLayout.topMargin=__activity.dp(12);panel.addView(toggle,toggleLayout);
                AlertDialog dialog=LightDialogs.builder(__activity).setTitle("Pre-infusion").setView(panel).setNegativeButton("Close",null).setNeutralButton("Refresh",(d,w)->__activity.readPreinfusion()).create();
                toggle.setOnClickListener(v->{
                    if(SystemClock.elapsedRealtime()-readAt>15000){__activity.toast("Refresh pre-infusion before changing it");return;}
                    if(__activity.running.get()){__activity.toast("Disconnect recording before changing pre-infusion");return;}
                    dialog.dismiss();
                    LightDialogs.builder(__activity).setTitle(state.optBoolean("enabled")?"Turn pre-infusion off?":"Turn pre-infusion on?").setMessage("Companion will open Pre-infusion, apply the change and return the machine to Home. Pressure, duration, temperature, dose and yield will stay unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Apply",(x,y)->__activity.setPreinfusion(state,!state.optBoolean("enabled"),epoch,p)).show();
                });dialog.show();
            });
        }catch(Exception e){if(__activity.getPreferences(0).contains("pi_request_id"))__activity.runOnUiThread(()->{if(!__activity.temperatureAllowed||__activity.isFinishing()||__activity.isDestroyed())return;LightDialogs.builder(__activity).setTitle("Check pre-infusion on machine").setMessage("The previous result is unavailable. Check the machine before clearing it. No command is resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked the machine",(d,w)->__activity.clearPI()).show();});else __activity.toast("Pre-infusion: "+e.getMessage());}finally{if(t!=null)t.close();__activity.piConnection=null;__activity.temperatureBusy.set(false);}});
    }

    static void preinfusionRow(MainActivity __activity, LinearLayout parent, String label, String value) {
        LinearLayout row=new LinearLayout(__activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,__activity.dp(5),0,__activity.dp(5));
        TextView name=__activity.text(label,14,com.rotarypumpers.meraki.MainActivity.MUTED);name.setPadding(0,__activity.dp(4),__activity.dp(12),__activity.dp(4));row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView reading=__activity.text(value,16,com.rotarypumpers.meraki.MainActivity.FG);reading.setGravity(Gravity.RIGHT);reading.setPadding(0,__activity.dp(4),0,__activity.dp(4));row.addView(reading,new LinearLayout.LayoutParams(-2,-2));parent.addView(row);
        View divider=new View(__activity);divider.setBackgroundColor(0xffe2e8e3);parent.addView(divider,new LinearLayout.LayoutParams(-1,__activity.dp(1)));
    }

    static void clearPI(MainActivity __activity) {__activity.getPreferences(0).edit().remove("pi_request_id").remove("pi_epoch").remove("pi_host").remove("pi_pin").remove("pi_target").remove("pi_expected").apply();}

    static void setPreinfusion(MainActivity __activity, JSONObject expected, boolean enabled, String readEpoch, SecurePairing pairing) {
        if(!__activity.temperatureAllowed||__activity.running.get()||!__activity.temperatureBusy.compareAndSet(false,true)){__activity.toast("Wait for recording or the current update to finish");return;}
        __activity.temperatureWorker.execute(()->{PreinfusionControlTransport t=null;boolean journaled=false;try{
            if(__activity.getPreferences(0).contains("pi_request_id")||__activity.pendingTemperature()||__activity.pendingYield()||__activity.pendingDose()||__activity.getPreferences(0).contains("home_request_id")||__activity.getPreferences(0).getBoolean("recipe_pending",false))throw new IOException("Check the previous settings result first");
            t=new PreinfusionControlTransport(pairing.pin);__activity.piConnection=t;t.connect(pairing.host,9444,pairing.token);JSONObject caps=t.capabilities();if(!__activity.temperatureAllowed)throw new IOException("App paused");if(!readEpoch.equals(caps.getString("epoch")))throw new IOException("Machine service changed; refresh settings");
            String id=UUID.randomUUID().toString();JSONObject request=PreinfusionState.set(id,readEpoch,enabled,expected);
            if(!__activity.getPreferences(0).edit().putString("pi_request_id",id).putString("pi_epoch",readEpoch).putString("pi_host",pairing.host).putString("pi_pin",pairing.pin).putBoolean("pi_target",enabled).putString("pi_expected",expected.toString()).commit())throw new IOException("Could not save update progress");journaled=true;
            JSONObject r=t.exchange(request);String status=r.optString("status");
            if(status.equals("verified")||status.equals("unchanged")){__activity.clearPI();String message="Pre-infusion "+(enabled?"on":"off")+" · verified";__activity.toast(message);__activity.runOnUiThread(()->{if(__activity.preInfusionLabel!=null){__activity.preInfusionLabel.setText(message+" · last update");__activity.recoveryHandler.postDelayed(()->{if(!__activity.running.get()&&__activity.preInfusionLabel!=null)__activity.preInfusionLabel.setText("Pre-infusion · tap to read machine settings");},15000);}});}
            else if(status.equals("rejected")||status.equals("busy")){__activity.clearPI();__activity.toast(r.optString("message","No update sent"));}
            else __activity.toast("Pre-infusion not confirmed. Tap Pre-infusion to check the result; no resend.");
        }catch(Exception e){__activity.toast(journaled?"Pre-infusion not confirmed. Tap Pre-infusion to check; no resend.":"Pre-infusion: "+e.getMessage());}finally{if(t!=null)t.close();__activity.piConnection=null;__activity.temperatureBusy.set(false);}});
    }

    static void homeNote(MainActivity __activity, String value) {__activity.getPreferences(0).edit().putString("home_note",value).apply();__activity.runOnUiThread(()->{if(__activity.homeAppearanceNote!=null){__activity.homeAppearanceNote.setText(value);__activity.homeAppearanceNote.setVisibility(View.VISIBLE);}});}

    static void homeAppearanceDialog(MainActivity __activity) {
        if(__activity.blockDuringRecipe())return;
        LightDialogs.builder(__activity).setTitle("Home appearance").setItems(new String[]{"Choose color and name","Restore standard Home","Check appearance"},(d,w)->{if(w==1){try{__activity.requestHome(HomeAppearance.value("standard",""));}catch(Exception e){__activity.toast(e.getMessage());}}else if(w==2)__activity.checkHomeAppearance();else{
            LinearLayout form=new LinearLayout(__activity);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(__activity.dp(18),__activity.dp(8),__activity.dp(18),__activity.dp(8));Spinner colors=new Spinner(LightDialogs.context(__activity));colors.setAdapter(new ArrayAdapter<String>(LightDialogs.context(__activity),android.R.layout.simple_spinner_dropdown_item,HomeAppearance.LABELS));colors.setSelection(1);form.addView(colors);EditText name=new EditText(__activity);name.setTextColor(com.rotarypumpers.meraki.MainActivity.FG);name.setSingleLine();name.setHint("Name on Home");name.setText(__activity.selectedRecipe==null?"House Espresso":HomeAppearance.suggest(__activity.selectedRecipe.optString("name")));name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});form.addView(name);
            LightDialogs.builder(__activity).setTitle("Home appearance").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Apply",(a,b)->{try{__activity.requestHome(HomeAppearance.value(HomeAppearance.COLORS[colors.getSelectedItemPosition()],name.getText().toString().trim()));}catch(Exception e){__activity.toast(e.getMessage());}}).show();}}).show();
    }

    static void requestHome(MainActivity __activity, JSONObject home) {
        if(__activity.blockDuringRecipe())return;
        if(__activity.getPreferences(0).contains("pi_request_id")){__activity.toast("Check the pending pre-infusion result first");__activity.readPreinfusion();return;}
        if(!new SecureLinkCredentials(__activity).configured()){__activity.homeNote("Pair Secure Link to change Home appearance");return;}
        if(__activity.getPreferences(0).contains("home_request_id")){__activity.checkHomeAppearance();return;}
        if(__activity.pendingRecipe()||__activity.pendingTemperature()||__activity.pendingYield()||__activity.pendingDose()){__activity.toast("Check the previous settings result first");return;}
        if(!__activity.temperatureAllowed||!__activity.temperatureBusy.compareAndSet(false,true)){__activity.toast("Wait for the current update");return;}
        __activity.temperatureWorker.execute(()->{try{__activity.applyHomeAppearance(home);}catch(Exception e){__activity.homeNote("Home appearance not confirmed · tap Check appearance");}finally{__activity.temperatureBusy.set(false);}});
    }

    static void applyHomeAppearance(MainActivity __activity, JSONObject home) throws Exception {
        if(__activity.getPreferences(0).contains("home_request_id"))throw new IOException("Previous Home result needs checking");
        if(!__activity.temperatureAllowed||(__activity.recipeOperation.active()&&!__activity.recipeOperation.permits(__activity.temperatureAllowed)))throw new IOException("App paused");SecurePairing pairing=new SecureLinkCredentials(__activity).load();HomeControlTransport t=new HomeControlTransport(pairing.pin);__activity.homeConnection=t;
        try{t.connect(pairing.host,9444,pairing.token);JSONObject capabilities=t.capabilities();if(!__activity.temperatureAllowed||(__activity.recipeOperation.active()&&!__activity.recipeOperation.permits(__activity.temperatureAllowed)))throw new IOException("App paused");String id=UUID.randomUUID().toString(),epoch=capabilities.getString("epoch");
            if(!__activity.getPreferences(0).edit().putString("home_request_id",id).putString("home_epoch",epoch).putString("home_host",pairing.host).putString("home_pin",pairing.pin).commit())throw new IOException("Could not save Home request");
            if(__activity.recipeOperation.active()&&!__activity.recipeOperation.permits(__activity.temperatureAllowed))throw new IOException("Recipe interrupted");__activity.finishHome(t.setHome(id,epoch,home));
        }finally{t.close();__activity.homeConnection=null;}
    }

    static void finishHome(MainActivity __activity, JSONObject r) throws Exception {
        String status=r.getString("status");if(Arrays.asList("applied","unchanged","deferred","busy","rejected","error").contains(status)){__activity.getPreferences(0).edit().remove("home_request_id").remove("home_epoch").remove("home_host").remove("home_pin").commit();}
        JSONObject home=r.optJSONObject("home");__activity.homeNote(status.equals("deferred")?"Home appearance saved · waiting for Home":status.equals("applied")||status.equals("unchanged")||status.equals("standard")?"Home · "+HomeAppearance.summary(home==null?new JSONObject():home):"Home appearance · "+r.optString("message","Check the machine"));
    }

    static void checkHomeAppearance(MainActivity __activity) {
        if(!new SecureLinkCredentials(__activity).configured()){__activity.homeNote("Pair Secure Link to check Home appearance");return;}
        if(!__activity.temperatureAllowed||!__activity.temperatureBusy.compareAndSet(false,true)){__activity.toast("Wait for the current update");return;}
        __activity.temperatureWorker.execute(()->{HomeControlTransport t=null;try{SecurePairing pairing=new SecureLinkCredentials(__activity).load();t=new HomeControlTransport(pairing.pin);__activity.homeConnection=t;t.connect(pairing.host,9444,pairing.token);JSONObject cap=t.capabilities();String pending=__activity.getPreferences(0).getString("home_request_id","");
            if(!pending.isEmpty()){if(!pairing.host.equals(__activity.getPreferences(0).getString("home_host",""))||!pairing.pin.equals(__activity.getPreferences(0).getString("home_pin","")))throw new IOException("Pairing changed");JSONObject res=t.result(pending,__activity.getPreferences(0).getString("home_epoch",""));if(res.optString("status").equals("unknown")){__activity.homeNote("Previous Home result unavailable · no command resent");__activity.runOnUiThread(()->LightDialogs.builder(__activity).setTitle("Check Home appearance").setMessage("Check the machine. Clearing this result does not resend anything.").setNegativeButton("Keep pending",null).setPositiveButton("I checked Home",(a,b)->__activity.getPreferences(0).edit().remove("home_request_id").remove("home_epoch").remove("home_host").remove("home_pin").apply()).show());}else __activity.finishHome(res);}
            else {__activity.finishHome(t.getHome(UUID.randomUUID().toString(),cap.getString("epoch")));__activity.toast("Home appearance checked · see the result on Record");}
        }catch(Exception e){__activity.homeNote("Home appearance unavailable · no command resent");if(__activity.getPreferences(0).contains("home_request_id"))__activity.runOnUiThread(()->{if(!__activity.temperatureAllowed||__activity.isFinishing()||__activity.isDestroyed())return;LightDialogs.builder(__activity).setTitle("Check Home appearance").setMessage("Check the machine before clearing the previous Home result. Nothing will be resent.").setNegativeButton("Keep pending",null).setPositiveButton("I checked Home",(a,b)->__activity.getPreferences(0).edit().remove("home_request_id").remove("home_epoch").remove("home_host").remove("home_pin").apply()).show();});}finally{if(t!=null)t.close();__activity.homeConnection=null;__activity.temperatureBusy.set(false);}});
    }

}
