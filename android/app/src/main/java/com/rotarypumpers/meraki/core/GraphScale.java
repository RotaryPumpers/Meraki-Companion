package com.rotarypumpers.meraki.core;
/** Axis limits for the native graphs. Limits follow the recorded data. */
public final class GraphScale {
 private GraphScale(){}
 /** Grind axis: ten seconds to begin with, then five seconds more each time the data passes the edge. */
 public static double grindTime(double last){return Math.max(10,up(last,5));}
 /** Brew axis: the recipe time or the last reading, whichever is later, plus room at the right. */
 public static double brewTime(double last){return up(last,5)+5;}
 /** Shared axis for cup flow and water. The top of the axis is an even number and is its label. */
 public static double flow(double highest){return Math.max(2,up(highest-.1,2));}
 /** Seconds between time labels, so that neighbouring labels cannot touch. */
 public static int step(double maxTime,double width,double labelWidth,int smallest){
  for(int s:new int[]{5,10,20,30,60,120,300,600})if(s>=smallest&&width*s/Math.max(1,maxTime)>=labelWidth)return s;
  return 1200;
 }
 private static double up(double value,double unit){return Double.isFinite(value)&&value>0?Math.ceil(value/unit-1e-9)*unit:0;}
}
