package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.Instant;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;import com.rotarypumpers.meraki.sync.ForumSync;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class RecipesScreen {
    private RecipesScreen() {}
    static void recipeLibraryOptions(MainActivity __activity) {
        LightDialogs.builder(__activity).setTitle("Recipe library").setItems(new String[]{"Search recipes","Import recipes","Export recipes","How recipes work","Home appearance"},(d,w)->{if(w==0)__activity.recipeSearch();else if(w==1)__activity.recipeFile(false);else if(w==2)__activity.recipeFile(true);else if(w==4)__activity.homeAppearanceDialog();else __activity.quickStart();}).show();
    }

    static void updateDoseDisplay(MainActivity __activity) {if(__activity.doseLabel==null||__activity.doseWarning==null)return;int raw=__activity.getPreferences(0).getInt("dose_last_verified",-1);__activity.doseLabel.setText(raw>=10&&raw<=309?String.format(Locale.US,"%.1f g",raw/10.0):"— g");String note=__activity.getPreferences(0).getString("dose_note","");__activity.doseLabel.setContentDescription(note.isEmpty()?"No dose update recorded":note);boolean warn=__activity.pendingDose()||(!note.isEmpty()&&!note.startsWith("Last dose update:"));__activity.doseWarning.setVisibility(warn?View.VISIBLE:View.GONE);__activity.doseWarning.setText(warn?note+" · Tap to check dose result":"");}

    static void showRecipes(MainActivity __activity) {
        if(__activity.quickBase!=null){__activity.toast("Reset next-shot changes before changing recipes");return;}
        if(__activity.blockDuringRecipe())return;
        if(__activity.busy.get()){__activity.toast("Disconnect before managing recipes");return;}__activity.showPage(2);
    }

    static void recipeSearch(MainActivity __activity) {
        EditText input=new EditText(__activity);input.setSingleLine();input.setHint("Search recipes");input.setText(__activity.recipeQuery);
        LightDialogs.builder(__activity).setTitle("Search recipes").setView(input).setNegativeButton("Cancel",null).setNeutralButton("Clear",(d,w)->{__activity.recipeQuery="";__activity.showRecipes();}).setPositiveButton("Search",(d,w)->{__activity.recipeQuery=input.getText().toString().trim();__activity.showRecipes();}).show();
    }

    static void applyRecipe(MainActivity __activity, JSONObject r) {__activity.selectedRecipe=r;__activity.getPreferences(0).edit().putString("selected_recipe",r.optString("id")).apply();__activity.show(false);__activity.requestRecipeControls(r);}

    static View recipeCover(MainActivity __activity, JSONObject r) {
        if(RecipeBackground.mode(r).equals("photo")){
            ImageView image=new ImageView(__activity);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            try{byte[] b=new RecipeMediaStore(__activity.getFilesDir()).read(r.optString("record_photo"));android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(b,0,b.length,o);if(o.outWidth>0&&o.outWidth<=1600&&o.outHeight<=1600){image.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(b,0,b.length));return new CropBagView(__activity,((android.graphics.drawable.BitmapDrawable)image.getDrawable()).getBitmap());}}catch(Exception|OutOfMemoryError ignored){}
        }
        return new RecipeCoverView(__activity,RecipeBackground.homeColor(r));
    }

    static View recipeThumbnail(MainActivity __activity, JSONObject r) {
        if(!RecipeBackground.mode(r).equals("photo"))return null;
        try{
            byte[] b=new RecipeMediaStore(__activity.getFilesDir()).read(r.optString("record_photo"));
            android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(b,0,b.length,o);
            if(o.outWidth<=0||o.outHeight<=0||o.outWidth>1600||o.outHeight>1600)return null;
            int sample=1;while(Math.max(o.outWidth,o.outHeight)/(sample*2)>=__activity.dp(88))sample*=2;
            o.inJustDecodeBounds=false;o.inSampleSize=sample;
            android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeByteArray(b,0,b.length,o);
            return image==null?null:new CropBagView(__activity,image);
        }catch(Exception|OutOfMemoryError ignored){return null;}
    }

    static void renderRecipes(MainActivity __activity, LinearLayout results) {results.removeAllViews();RedesignUi ui=new RedesignUi(__activity);
        try{JSONArray saved=__activity.recipes.load();List<JSONObject> list=new ArrayList<>();JSONObject featured=null;
            for(int i=0;i<saved.length();i++){JSONObject r=saved.getJSONObject(i);
                if(r.optString("id").equals(__activity.viewingRecipe))featured=r;
                if((r.optString("name")+" "+r.optString("notes")).toLowerCase(Locale.ROOT).contains(__activity.recipeQuery.toLowerCase(Locale.ROOT)))list.add(r);}
            if(featured==null&&__activity.selectedRecipe!=null)featured=__activity.selectedRecipe;
            if(featured!=null&&list.contains(featured)||featured!=null&&__activity.recipeQuery.isEmpty()){
                final JSONObject r=featured;boolean selected=__activity.selectedRecipe!=null&&__activity.selectedRecipe.optString("id").equals(r.optString("id"));
                LinearLayout outer=ui.column();outer.setBackground(ui.shape(CompanionPalette.CARD,CompanionPalette.CARD_BORDER,22));outer.setClipToOutline(true);ui.add(results,outer,10);FrameLayout photo=new FrameLayout(__activity);outer.addView(photo,-1,__activity.dp(230));photo.addView(__activity.recipeCover(r),-1,-1);
                TextView badge=ui.label(selected?"Your next shot":"Recipe preview",13,CompanionPalette.DARK_GREEN,true);badge.setPadding(__activity.dp(10),__activity.dp(5),__activity.dp(10),__activity.dp(5));badge.setBackground(ui.shape(CompanionPalette.SURFACE,0,14));FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);bp.setMargins(__activity.dp(10),__activity.dp(10),0,0);photo.addView(badge,bp);
                LinearLayout card=ui.column();card.setPadding(__activity.dp(14),__activity.dp(12),__activity.dp(14),__activity.dp(12));outer.addView(card);
                LinearLayout nameRow=ui.row();card.addView(nameRow);ui.weight(nameRow,ui.label(r.optString("name"),23,com.rotarypumpers.meraki.MainActivity.FG,true),0);
                Button options=ui.button("⋯",false,()->__activity.recipeOptions(r));options.setContentDescription("Recipe options");nameRow.addView(options,__activity.dp(48),__activity.dp(48));String bag=__activity.recipeBagLabel(r);if(!bag.isEmpty())card.addView(ui.label(bag,14,com.rotarypumpers.meraki.MainActivity.MUTED,false));
                String[] labels={"Dose","Yield","Time","Grind","Temp","Pre-infusion"};
                String[] values=RecipeCardLabels.tiles(r);
                int cols=ui.narrow()?1:3;LinearLayout row=null;for(int i=0;i<6;i++){if(i%cols==0){row=ui.row();ui.add(card,row,5);}LinearLayout tile=ui.tile(labels[i],values[i]);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,-1,1);tp.leftMargin=__activity.dp(i%cols==0?0:5);row.addView(tile,tp);}
                LinearLayout actions=ui.narrow()?ui.column():ui.row();ui.add(card,actions,8);
                if(ui.narrow()){
                    ui.add(actions,ui.button(selected?"Apply to machine":"Use recipe",true,()->{__activity.viewingRecipe="";__activity.applyRecipe(r);}),4);
                    ui.add(actions,ui.button("Edit",false,()->__activity.editRecipe(r)),4);
                }else{
                    ui.weight(actions,ui.button(selected?"Apply to machine":"Use recipe",true,()->{__activity.viewingRecipe="";__activity.applyRecipe(r);}),0);
                    ui.weight(actions,ui.button("Edit",false,()->__activity.editRecipe(r)),6);
                }
                
            }
            int cols=ui.narrow()?1:2;LinearLayout row=null;int count=0;
            for(JSONObject r:list){if(featured!=null&&r.optString("id").equals(featured.optString("id")))continue;
                if(count%cols==0){row=ui.row();ui.add(results,row,8);}count++;
                LinearLayout card=ui.column();card.setBackground(ui.shape(CompanionPalette.CARD,CompanionPalette.CARD_BORDER,22));card.setClipToOutline(true);
                LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(0,-1,1);cardParams.leftMargin=__activity.dp(count%cols==1?0:8);row.addView(card,cardParams);card.addView(__activity.recipeCover(r),-1,__activity.dp(94));
                LinearLayout cardText=ui.column();cardText.setPadding(__activity.dp(10),__activity.dp(8),__activity.dp(10),__activity.dp(8));card.addView(cardText);
                cardText.addView(ui.label(r.optString("name"),17,com.rotarypumpers.meraki.MainActivity.FG,true));
                cardText.addView(ui.label(RecipeCardLabels.doseYield(r),15,com.rotarypumpers.meraki.MainActivity.MUTED,false));
                card.setOnClickListener(v->{__activity.viewingRecipe=r.optString("id");__activity.renderRecipes(results);});
                Button more=ui.button("Options",false,()->__activity.recipeOptions(r));cardText.addView(more);
            }
            if(list.isEmpty())results.addView(ui.label("No matching recipes. Create one or clear the search.",15,com.rotarypumpers.meraki.MainActivity.MUTED,false));
        }catch(Exception e){__activity.toast("Cannot read recipes: "+e.getMessage());}
    }

    static void saveRecordBackground(MainActivity __activity, String id, String mode, String photo) throws Exception {
        JSONArray all=__activity.recipes.load(),next=new JSONArray();JSONObject updated=null;
        for(int i=0;i<all.length();i++){JSONObject r=all.getJSONObject(i);if(id.equals(r.optString("id"))){r.put("record_background",mode);if(photo!=null)r.put("record_photo",photo);r=RecipeStore.validate(r);updated=r;}next.put(r);}
        if(updated==null)throw new IOException("Recipe no longer exists");__activity.recipes.save(next);if(__activity.selectedRecipe!=null&&id.equals(__activity.selectedRecipe.optString("id")))__activity.selectedRecipe=updated;__activity.showRecipes();__activity.toast("Record background saved");
    }

    static void recordPhotoResult(MainActivity __activity, int result, Intent data) {
        String id=__activity.getPreferences(0).getString("pending_recipe_photo","");__activity.getPreferences(0).edit().remove("pending_recipe_photo").apply();
        if(result!=android.app.Activity.RESULT_OK||data==null||data.getData()==null||id.isEmpty())return;
        if(!__activity.pairingAllowed()){__activity.toast("Background unchanged. Disconnect recording before choosing a photo");return;}
        final android.net.Uri uri=data.getData();__activity.worker.execute(()->{try{byte[] bytes=RecordCardAppearance.photo(__activity,uri);String photo=new RecipeMediaStore(__activity.getFilesDir()).put(bytes);__activity.runOnUiThread(()->{try{if(!__activity.pairingAllowed())throw new IOException("Finish the current task first");__activity.saveRecordBackground(id,"photo",photo);}catch(Exception e){__activity.toast("Background unchanged: "+e.getMessage());}});}catch(Exception|OutOfMemoryError e){__activity.toast("Photo could not be used; previous background kept");}});
    }

    static void recipeOptions(MainActivity __activity, JSONObject r) {LightDialogs.builder(__activity).setTitle(r.optString("name")).setItems(new String[]{"Edit","Duplicate","Deselect","Delete…","Compare recent shots for this recipe"},(d,w)->{if(w==0)__activity.editRecipe(r);else if(w==1)__activity.duplicateRecipe(r);else if(w==4)__activity.compareRecentShots(r);else if(w==2){if(__activity.selectedRecipe!=null&&__activity.selectedRecipe.optString("id").equals(r.optString("id"))){__activity.selectedRecipe=null;__activity.getPreferences(0).edit().remove("selected_recipe").apply();__activity.showRecipes();__activity.toast("Recipe deselected; machine settings unchanged");}}else LightDialogs.builder(__activity).setTitle("Delete recipe?").setMessage("Saved shots keep their attached recipe. Remove this library recipe?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(x,y)->{try{JSONArray next=new JSONArray(),all=__activity.recipes.load();for(int i=0;i<all.length();i++)if(!r.optString("id").equals(all.getJSONObject(i).optString("id")))next.put(all.getJSONObject(i));__activity.recipes.save(next);if(__activity.selectedRecipe!=null&&__activity.selectedRecipe.optString("id").equals(r.optString("id"))){__activity.selectedRecipe=null;__activity.getPreferences(0).edit().remove("selected_recipe").apply();}__activity.showRecipes();}catch(Exception e){__activity.toast("Recipe could not be removed");}}).show();}).show();}

    static void duplicateRecipe(MainActivity __activity, JSONObject recipe) {try{JSONObject copy=new JSONObject(recipe.toString());copy.put("id",UUID.randomUUID().toString());String name=copy.optString("name");copy.put("name",name.substring(0,Math.min(name.length(),73))+" (copy)");__activity.editRecipe(copy);}catch(Exception e){__activity.toast("Could not duplicate recipe");}}

    static void recipeFile(MainActivity __activity, boolean export) {Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);if(export)intent.putExtra(Intent.EXTRA_TITLE,"RP-Companion-Recipes-"+java.time.LocalDate.now()+".json");__activity.startActivityForResult(intent,export?5:4);}

    static void recipeFromShot(MainActivity __activity, JSONObject shot) {try{__activity.editRecipe(new JSONObject().put("id",UUID.randomUUID().toString()).put("name","Recipe from shot").put("dose_g",shot.optDouble("dose_target_g",18)).put("yield_g",shot.optDouble("yield_target_g",shot.optDouble("settled_yield_g",36))).put("brew_c",shot.optDouble("brew_target_c",93)).put("grind",shot.optDouble("grind_setting",13)).put("time_s",shot.has("duration_estimate_s")?shot.getDouble("duration_estimate_s"):null).put("notes",""));}catch(Exception e){__activity.toast(e.getMessage());}}

    static void editRecipe(MainActivity __activity, JSONObject original) {
        if(!__activity.pairingAllowed()){__activity.toast("Disconnect recording and finish the current task before editing recipes");return;}
        try{new RecipeEditor(__activity,original,(r,bag,photo)->{
            if(!__activity.pairingAllowed())throw new IOException("Finish the current task before saving");
            if(bag!=null)new BagStore(__activity.getFilesDir()).put(bag);
            JSONArray all=__activity.recipes.load(),next=new JSONArray();boolean found=false;for(int i=0;i<all.length();i++){JSONObject old=all.getJSONObject(i);if(old.getString("id").equals(r.getString("id"))){next.put(r);found=true;}else next.put(old);}if(!found)next.put(r);__activity.recipes.save(next);if(__activity.selectedRecipe!=null&&__activity.selectedRecipe.optString("id").equals(r.getString("id")))__activity.selectedRecipe=r;__activity.showRecipes();if(photo){__activity.getPreferences(0).edit().putString("pending_recipe_photo",r.getString("id")).apply();__activity.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),8043);}
        }).show();}catch(Exception e){__activity.toast("Recipe editor unavailable: "+e.getMessage());}
    }

    static String bagAge(MainActivity __activity, JSONObject r) {if(r==null)return "";String label=__activity.recipeBagLabel(r);int split=label.indexOf(" · ");return split<0?"":label.substring(split+3);}

    static String recipeBagLabel(MainActivity __activity, JSONObject r) {try{JSONObject bag=new BagStore(__activity.getFilesDir()).find(r.optString("bag_id"));return bag==null?"":BagTracking.current(bag);}catch(Exception e){return "Bag unavailable";}}

}
