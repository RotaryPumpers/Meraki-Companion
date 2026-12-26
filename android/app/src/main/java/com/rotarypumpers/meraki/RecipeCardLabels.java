package com.rotarypumpers.meraki;
import org.json.JSONObject;
import com.rotarypumpers.meraki.core.ShotTargets;
import java.math.BigDecimal;
/** Display formatting only. Does not alter recipe targets. */
final class RecipeCardLabels {
 private static String number(double v){return Double.isFinite(v)?BigDecimal.valueOf(v).stripTrailingZeros().toPlainString():"—";}
 private static String range(JSONObject r,String lo,String hi){double a=r.optDouble(lo,Double.NaN),b=r.optDouble(hi,Double.NaN);return number(a)+(Double.isFinite(b)&&b>a?"–"+number(b):"");}
 static String doseYield(JSONObject r){return number(r.optDouble("dose_g",Double.NaN))+" → "+range(r,"yield_g","yield_max_g")+" g";}
 static String[] tiles(JSONObject r){String mode=r.optString("preinfusion_mode","keep");return new String[]{
  number(r.optDouble("dose_g",Double.NaN))+" g",range(r,"yield_g","yield_max_g")+" g",
  ShotTargets.window(r)?range(r,"time_s","time_max_s")+" s":"—",
  com.rotarypumpers.meraki.core.GrindSteps.format(r.optDouble("grind",Double.NaN)),number(r.optDouble("brew_c",Double.NaN))+" °C",
  "on".equalsIgnoreCase(mode)?"On":"off".equalsIgnoreCase(mode)?"Off":"Keep"};}
}
