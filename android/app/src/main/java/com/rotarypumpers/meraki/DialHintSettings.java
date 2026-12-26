package com.rotarypumpers.meraki;

import android.app.Activity;
import org.json.JSONObject;
import org.json.JSONException;

/** Phone-only display preference; never changes advice calculations or machine controls. */
final class DialHintSettings {
 static final String KEY="show_dial_in_hints";
 static boolean enabled(Activity a){return a.getPreferences(0).getBoolean(KEY,true);}
 static void set(Activity a,boolean enabled){a.getPreferences(0).edit().putBoolean(KEY,enabled).apply();}
 static void backup(Activity a,JSONObject options)throws JSONException{options.put(KEY,enabled(a));}
 static void restore(Activity a,JSONObject options)throws JSONException{if(options.has(KEY))set(a,options.getBoolean(KEY));}
}
