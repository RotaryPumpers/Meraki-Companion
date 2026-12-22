package com.rotarypumpers.meraki;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.text.Html;

/** Journal & app tools → App notes. Short, plain-language notes; full details live on the wiki. */
final class AppNotes {
    static final String MORE_URL = "https://rotarypumpers.com/wiki/companion-app-notes/";

    private static final String NOTES =
        "<b>What it does</b><br>"
        + "Companion records every shot from your Meraki to this phone. It also applies recipes (dose, yield, temperature, "
        + "pre-infusion, Home color and name) and keeps track of machine care. It never starts grinding or brewing."
        + "<br><br><b>Recording</b><br>"
        + "• Keep the app open while you brew.<br>"
        + "• Companion retries temporary connection failures while you keep the app open. Data missed during a drop isn't filled in.<br>"
        + "• Recordings are saved on this phone, never on the machine."
        + "<br><br><b>Reading your shots</b><br>"
        + "• <b>Weight</b> comes from the machine's scale.<br>"
        + "• <b>Cup flow</b> is how fast the weight in the cup rises, not the pump's flow.<br>"
        + "• <b>Pressure</b> shows the machine's setting, not a measurement.<br>"
        + "• Brews under 15 seconds are saved as <b>short events</b> (Shots → Filter) and don't count toward totals."
        + "<br><br><b>Recipes</b><br>"
        + "Each setting is applied one at a time and confirmed on the machine. If one can't be confirmed, the recipe "
        + "stops and tells you. Keep the app open until it finishes."
        + "<br><br><b>Your data</b><br>"
        + "• Your journal lives on this phone. Forum sync only happens when you choose.<br>"
        + "• Deleting a shot here doesn't delete the forum copy.<br>"
        + "• Usage totals count what Companion has seen, not the machine's lifetime."
        + "<br><br><b>Security</b><br>"
        + "Your phone and machine connect over an encrypted, paired link. Pairing keys are protected on this phone and "
        + "never exported."
        + "<br><br><b>Notices</b><br>"
        + "Eclipse Paho Java MQTT v3 client 1.2.5 — Copyright Eclipse contributors. "
        + "Dual licensed under Eclipse Public License 2.0 (EPL-2.0) and Eclipse Distribution License 1.0 (EDL-1.0).<br>"
        + "EPL: https://www.eclipse.org/legal/epl-2.0/<br>"
        + "EDL: https://www.eclipse.org/org/documents/edl-v10.php";

    static void show(Activity a, String version) {
        LightDialogs.builder(a).setTitle(title(version,BuildConfig.VERSION_CODE))
            .setMessage(Html.fromHtml(NOTES, Html.FROM_HTML_MODE_LEGACY))
            .setNeutralButton("More details", (d, w) -> {
                try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(MORE_URL))); } catch (Exception ignored) { }
            })
            .setPositiveButton("Close", null).show();
    }

    static String title(String version,int build){return "About Companion · "+version.replace("-cleanup-lab","")+" · Build "+build;}

    private AppNotes() { }
}
