package com.rotarypumpers.meraki.core;

import org.json.JSONException;
import org.json.JSONObject;

/** A one-shot target and its restore point. Never edits the saved recipe. */
public final class NextShotRecipe {
    private NextShotRecipe() {}

    public static JSONObject baseline(JSONObject recipe, int observedPreinfusion) throws JSONException {
        JSONObject base = new JSONObject();
        for (String key : new String[]{"id","name","dose_g","yield_g","brew_c","preinfusion_mode","home_name","home_color"}) {
            if (recipe.has(key)) base.put(key, recipe.get(key));
        }
        if ("keep".equals(base.optString("preinfusion_mode","keep")))
            base.put("preinfusion_mode", observedPreinfusion == 1 ? "on" : "off");
        return base;
    }

    public static JSONObject target(JSONObject base, int[] observed, int field, int value) throws JSONException {
        JSONObject result = new JSONObject(base.toString());
        if (field >= 0) {
            int[] next = observed.clone();
            next[field] = value;
            result.put("dose_g", next[0] / 10.0);
            result.put("yield_g", next[1]);
            result.put("brew_c", next[2]);
            result.put("preinfusion_mode", next[3] == 1 ? "on" : "off");
        }
        new RecipeControls.Plan(result.getDouble("brew_c"),result.getDouble("yield_g"),result.getDouble("dose_g"),Double.NaN);
        return result;
    }

    /** Driven only by incoming recorder samples. Each busy period interrupts the continuous idle wait. */
    public static final class RestoreWindow {
        private static final long WAIT_MS = 30_000L;
        private boolean consumed, brewing, repeatedBrew, restoreOnConnect;
        private long idleSince = -1;

        public void connected(boolean restorePending) {
            consumed = restorePending;
            restoreOnConnect = restorePending;
            brewing = false;
            repeatedBrew = false;
            idleSince = -1;
        }

        public boolean consumed() { return consumed; }

        public boolean repeatedBrew() { return repeatedBrew; }

        public boolean sample(long now, boolean brew, boolean steaming, boolean ready) {
            if (brew && !brewing && consumed) repeatedBrew = true;
            brewing = brew;
            if (brew) {
                consumed = true;
                restoreOnConnect = false;
            }
            if (!consumed) return false;
            if (steaming) restoreOnConnect = false;
            if (!ready || brew || steaming) {
                idleSince = -1;
                return false;
            }
            if (idleSince < 0) idleSince = now;
            return restoreOnConnect || now - idleSince >= WAIT_MS;
        }
    }

    public static boolean allow(boolean stockStream, boolean pending, boolean fresh, Sample sample, Recorder.State state) {
        return stockStream && !pending && RecordPresentation.canAdjust(fresh, sample, state);
    }
}
