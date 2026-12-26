package com.rotarypumpers.meraki.core;
import org.json.*;
import java.util.*;

/** Advice only. Lower Meraki grind numbers are finer; no control calls are made here. */
public final class DialHints {
 private DialHints(){}
 /** One timing recommendation for the dial-in card, using the stepless thresholds. */
 public static String timingAdvice(double grind,double time,double lo,double hi){
  if(GrindSteps.step(time,lo,hi)==0)return String.format(Locale.US,"Shot took %.1f s; target %.0f–%.0f s. Close enough — no change needed.",time,lo,hi);
  double next=GrindSteps.next(grind,time,lo,hi);
  if(Double.isFinite(next))return String.format(Locale.US,"Shot took %.1f s; target %.0f–%.0f s. Set grinder from %s to %s.",time,lo,hi,GrindSteps.format(grind),GrindSteps.format(next));
  return String.format(Locale.US,"Shot took %.1f s; target %.0f–%.0f s. Check grind and taste.",time,lo,hi);
 }
 /** Compatibility entry point for the very same advice shown by the card. */
 public static String suggest(JSONObject s,JSONArray all){return DialIn.assess(s,all).text;}
}
