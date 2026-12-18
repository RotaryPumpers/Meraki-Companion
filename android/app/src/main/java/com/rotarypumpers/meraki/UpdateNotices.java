package com.rotarypumpers.meraki;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import com.rotarypumpers.meraki.core.UpdateNotice;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Once-a-day check of https://rotarypumpers.com/companion/meraki-latest.json.
 * Shows a notification for a new Meraki update, a Companion support change for it,
 * or a new Companion app release. Only rotarypumpers.com is contacted.
 */
final class UpdateNotices {
    static final int JOB_ID = 4711;
    private static final String PREFS = "update_notices", CHANNEL = "updates";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences(PREFS, 0); }
    static boolean enabled(Context c) { return prefs(c).getBoolean("enabled", false); }

    /** Called from MainActivity.onResume: keeps the daily job scheduled, checks if it's been a while, asks once for permission. */
    static void onAppOpen(Activity a) {
        if (!enabled(a)) {
            JobScheduler jobs = a.getSystemService(JobScheduler.class);
            if (jobs != null) jobs.cancel(JOB_ID);
            return;
        }
        schedule(a);
        if (System.currentTimeMillis() - prefs(a).getLong("last_check_ms", 0) > DAY_MS / 2)
            new Thread(() -> { try { check(a); } catch (Exception ignored) { } }, "update-check").start();
        askPermissionOnce(a);
    }

    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(JOB_ID) != null) return;
        try {
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, UpdateCheckJob.class))
                .setPeriodic(DAY_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build());
        } catch (SecurityException error) {
            // Background update notices are optional. Keep startup and manual checks available.
            android.util.Log.w("CompanionUpdates", "Could not schedule the daily update check", error);
        }
    }

    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean("enabled", on).apply();
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (on) schedule(c); else if (js != null) js.cancel(JOB_ID);
    }

    /** The display version the paired machine reported (from the recorder's first message). */
    static void machineBuild(Context c, String build) {
        if (build != null && !build.isEmpty()) prefs(c).edit().putString("machine_build", build).apply();
    }

    static String installedVersion(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return ""; }
    }

    /** Last good status file, for the Updates screen. Null if none yet. */
    static UpdateNotice.Status cached(Context c) {
        try { String j = prefs(c).getString("status_json", ""); return j.isEmpty() ? null : UpdateNotice.parse(j); }
        catch (Exception e) { return null; }
    }

    /** Fetches, decides, notifies. Runs on a background thread. */
    static synchronized UpdateNotice.Status check(Context c) throws Exception {
        String json = fetch();
        UpdateNotice.Status status = UpdateNotice.parse(json);
        SharedPreferences p = prefs(c);
        UpdateNotice.Seen seen = new UpdateNotice.Seen(p.getString("seen_md5", ""), p.getString("seen_status", ""), p.getString("notified_app", ""));
        UpdateNotice.Decision d = UpdateNotice.decide(status, seen, installedVersion(c), p.getString("machine_build", ""));
        p.edit().putString("status_json", json).putLong("last_check_ms", System.currentTimeMillis())
            .putString("seen_md5", d.seen.md5).putString("seen_status", d.seen.companionStatus)
            .putString("notified_app", d.seen.notifiedApp).apply();
        if (enabled(c)) for (UpdateNotice.Notice n : d.notices) post(c, n);
        return status;
    }

    private static String fetch() throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(UpdateNotice.STATUS_URL).openConnection();
        try {
            h.setConnectTimeout(15000); h.setReadTimeout(15000); h.setInstanceFollowRedirects(false);
            h.setRequestProperty("Cache-Control", "no-cache");
            if (h.getResponseCode() != 200) throw new java.io.IOException("Status file unavailable: " + h.getResponseCode());
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[4096]; int n;
                while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); if (out.size() > 65536) throw new java.io.IOException("Status file too large"); }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally { h.disconnect(); }
    }

    private static void post(Context c, UpdateNotice.Notice n) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Meraki and Companion updates", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = n.url.isEmpty()
            ? new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
            : new Intent(Intent.ACTION_VIEW, Uri.parse(n.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent tap = PendingIntent.getActivity(c, n.kind.ordinal(), open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification note = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(n.title)
            .setContentText(n.text)
            .setStyle(new Notification.BigTextStyle().bigText(n.text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build();
        nm.notify(1000 + n.kind.ordinal(), note);
    }

    private static void askPermissionOnce(Activity a) {
        if (Build.VERSION.SDK_INT < 33 || prefs(a).getBoolean("asked_permission", false)) return;
        if (a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        prefs(a).edit().putBoolean("asked_permission", true).apply();
        LightDialogs.builder(a).setTitle("Update notices")
            .setMessage("Companion can let you know when Meraki releases a machine update, whether Companion works with it yet, and when a new Companion version is ready.\n\nIt only checks rotarypumpers.com, once a day.")
            .setPositiveButton("Allow", (d, w) -> a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4712))
            .setNegativeButton("Not now", null).show();
    }

    private UpdateNotices() { }
}
