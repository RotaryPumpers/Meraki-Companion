package com.rotarypumpers.meraki.core;
import org.json.*;
import java.util.Locale;

/** Hand-entered values are never represented as measured grinder samples. */
public final class ShotDose {
 private ShotDose(){}
 public static boolean manual(JSONObject s){return s!=null&&"manual".equals(s.optString("source"));}
 public static boolean valid(double d){return Double.isFinite(d)&&d>0&&d<=500;}
 public static double measured(JSONObject s){
  JSONObject g=s.optJSONObject("grind_workflow");
  double d=g==null||g.optBoolean("cup_movement_detected")?Double.NaN:g.optDouble("settled_dose_g",Double.NaN);
  return valid(d)?d:Double.NaN;
 }
 public static double entered(JSONObject s){double d=s.optDouble("entered_dose_g",Double.NaN);return valid(d)?d:Double.NaN;}
 public static double actual(JSONObject s){double d=measured(s);return Double.isFinite(d)?d:entered(s);}
 public static boolean isEntered(JSONObject s){return !Double.isFinite(measured(s))&&Double.isFinite(entered(s));}
 public static double forRatio(JSONObject s){double d=actual(s);return Double.isFinite(d)?d:s.optDouble("dose_target_g",Double.NaN);}
 public static String label(JSONObject s){double d=forRatio(s);return valid(d)?String.format(Locale.US,"%.1f g%s",d,isEntered(s)?" (entered)":""):"—";}
}
