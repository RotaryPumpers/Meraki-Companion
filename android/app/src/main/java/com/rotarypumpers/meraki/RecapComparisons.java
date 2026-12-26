package com.rotarypumpers.meraki;

import java.util.Locale;

/** Tuning table for the recap's playful, approximate comparisons. */
final class RecapComparisons {
 static String ground(double kg){
  if(!Double.isFinite(kg))return "coffee ground";
  if(kg<1)return "a bag of sugar";
  if(kg<2.5)return "a pineapple";
  if(kg<5)return "about a house cat";
  if(kg<=10)return "a bowling ball";
  return "a car tyre";
 }
 static String espresso(double litres){return Double.isFinite(litres)?Math.round(litres*2.11)+" pints":"espresso";}
 static String brewing(double seconds){
  if(!Double.isFinite(seconds))return "brewing time";
  double hours=seconds/3600;
  if(hours<1.5)return "one short movie";
  if(hours<=3)return "one movie";
  return Math.round(hours/2)+" movies";
 }
 static String duration(double seconds){
  if(!Double.isFinite(seconds))return "—";
  long m=Math.round(seconds/60);return m>=60?(m/60)+" h "+(m%60)+" m":m+" min";
 }
 static String number(double v){return Double.isFinite(v)?String.format(Locale.US,"%.1f",v):"—";}
 private RecapComparisons(){}
}
