package com.rotarypumpers.meraki.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Display and advice only; grind register readings are whole marks. */
public final class GrindSteps {
 private GrindSteps(){}
 public static double step(double time,double lo,double hi){
  double outside=Math.max(lo-time,time-hi);
  return outside<=1?0:outside<=3?.25:outside<=6?.5:1;
 }
 public static boolean valid(double v){return Double.isFinite(v)&&v>=1&&v<=30;}
 public static double next(double grind,double time,double lo,double hi){
  double n=grind+(time<lo?-1:1)*step(time,lo,hi);
  return valid(grind)&&valid(n)?n:Double.NaN;
 }
 public static String format(double v){return Double.isFinite(v)?BigDecimal.valueOf(v).setScale(2,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString():"—";}
 public static double preferDecimal(double entered,double observed){
  return Double.isFinite(entered)&&entered!=Math.floor(entered)?entered:observed;
 }
}
