package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.Instant;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;import com.rotarypumpers.meraki.sync.ForumSync;



final class RecordJournal {
    private RecordJournal() {}
    static void saveDetectedBackflush(MainActivity __activity, String reason) {
        try {
            __activity.maintenance.logDetectedBackflush(1);
        } catch (Exception error) {
            __activity.safeDiagnostic("backflush_log_failed", error.toString());
            return;
        }
        __activity.safeDiagnostic("backflush_detected", reason);
    }

    static void scheduleCapture(MainActivity __activity, String id) {
        try {
            __activity.attachCapture(id, new JSONObject().put("status", "unavailable")
                    .put("reason", "Machine screenshots are not yet supported over Secure Link."));
        } catch (Exception error) {
            __activity.safeDiagnostic("screen_save_failed", error.toString());
        }
    }

    static void diagnostic(MainActivity __activity, String event, String reason) throws Exception {__activity.store.append("diagnostics.jsonl",new JSONObject().put("utc",Instant.now().toString()).put("event",event).put("companion_build",BuildConfig.VERSION_CODE).put("reason",reason));}

    static void addShot(MainActivity __activity, JSONObject o) throws Exception {CaptureColors.upgradeCapture(o.optJSONObject("screen_capture"));__activity.usage.shot(o);String id=o.getString("start_utc");JSONObject cap=__activity.captures.remove(id);if(cap!=null)o.put("screen_capture",cap);for(int i=0;i<__activity.shots.length();i++)if(id.equals(__activity.shots.getJSONObject(i).optString("start_utc")))return;JSONArray next=new JSONArray(__activity.shots.toString());next.put(o);List<JSONObject> ordered=new ArrayList<>();for(int i=0;i<next.length();i++)ordered.add(next.getJSONObject(i));ordered.sort(Comparator.comparing(x->x.optString("start_utc")));JSONArray sorted=new JSONArray();for(JSONObject x:ordered)sorted.put(x);__activity.store.save(sorted);__activity.shots=sorted;}

    static void loadDemo(MainActivity __activity) {if(__activity.busy.get()){__activity.toast("Disconnect before loading saved recordings");return;}__activity.worker.execute(()->{try(InputStream in=__activity.getAssets().open("recordings.json")){JSONArray data=new JSONArray(new String(com.rotarypumpers.meraki.MainActivity.readBounded(in,64*1024*1024),StandardCharsets.UTF_8));for(int i=0;i<data.length();i++)__activity.addShot(JsonStore.validateImported(data.getJSONObject(i)).put("demo",true));__activity.runOnUiThread(()->__activity.show(true));}catch(Exception e){__activity.toast("Import failed: "+e.getMessage());}});}

}
