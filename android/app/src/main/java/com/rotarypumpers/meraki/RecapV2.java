package com.rotarypumpers.meraki;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.time.format.TextStyle;

/** Read-only story calculations, with no device dependencies. */
final class RecapV2 {
 record Month(YearMonth month,int count,double average){}
 record Day(LocalDate date,int count,boolean backflush){int shade(){return Math.min(3,count);}}
 record DialScale(double min,double max){
  double fraction(double seconds){return (seconds-min)/(max-min);}
  String label(){return java.math.BigDecimal.valueOf(min).setScale(1,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()+" s";}
 }
 /** A single shared, deliberately non-zero axis for both bars and the target band. */
 static DialScale dialScale(List<Month> months,RecapStats.Target target){
  double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
  for(Month m:months)if(Double.isFinite(m.average)){min=Math.min(min,m.average);max=Math.max(max,m.average);}
  if(target!=null){min=Math.min(min,target.timeLo());max=Math.max(max,target.timeHi());}
  if(!Double.isFinite(min)||!Double.isFinite(max))return new DialScale(0,5);
  return new DialScale(min-3,max+2);
 }
 record CalendarMonth(YearMonth month,int column){}
 record CalendarStrip(LocalDate first, int columns, boolean truncated,List<CalendarMonth> labels){
  int column(LocalDate date){return week(first,date);}
 }
 /** At most 26 Monday-based week columns; never wraps. */
 static CalendarStrip calendarStrip(LocalDate first,LocalDate today){
  int total=weeks(first,today),columns=Math.min(total,26);
  LocalDate start=total>26?first.minusDays(first.getDayOfWeek().getValue()-1).plusWeeks(total-26):first;
  List<CalendarMonth> labels=new ArrayList<>();
  for(LocalDate d=start;!d.isAfter(today);d=d.withDayOfMonth(1).plusMonths(1))
   labels.add(new CalendarMonth(YearMonth.from(d),week(start,d)));
  return new CalendarStrip(start,columns,total>26,Collections.unmodifiableList(labels));
 }

 static int shotsPerDot(int shots){return shots>400?2:1;}
 static int dotCount(int shots){int step=shotsPerDot(shots);return (shots+step-1)/step;}
 static List<YearMonth> dotMonths(List<Month> months,int shots){
  int step=shotsPerDot(shots),index=0;List<YearMonth> out=new ArrayList<>();
  for(Month month:months)for(int i=0;i<month.count;i++,index++)if(index%step==0)out.add(month.month);
  return Collections.unmodifiableList(out);
 }
 static List<Month> recent(List<Month> months){List<Month> valid=new ArrayList<>();for(Month m:months)if(Double.isFinite(m.average))valid.add(m);return Collections.unmodifiableList(valid.subList(Math.max(0,valid.size()-4),valid.size()));}
 static double targetDistance(double time,RecapStats.Target target){if(target==null)return Double.NaN;return Math.max(0,Math.max(target.timeLo()-time,time-target.timeHi()));}
 static String headline(List<Month> recent,RecapStats.Target target){
  if(recent.isEmpty())return "Your brewing rhythm";
  double last=recent.get(recent.size()-1).average,first=recent.get(0).average;
  if(recent.size()==1)return "Your shots average "+RecapComparisons.number(last)+" s.";
  if(last<first&&target!=null&&targetDistance(last,target)<targetDistance(first,target))return "You shaved off "+RecapComparisons.number(first-last)+" seconds.";
  return "Steady at "+RecapComparisons.number(last)+" s.";
 }
 static List<Day> calendar(LocalDate first,LocalDate today,Map<LocalDate,Integer> counts,Set<LocalDate> backflush){
  List<Day> out=new ArrayList<>();for(LocalDate d=first;!d.isAfter(today);d=d.plusDays(1))out.add(new Day(d,counts.getOrDefault(d,0),backflush.contains(d)));
  return Collections.unmodifiableList(out);
 }
 static int weeks(LocalDate first,LocalDate today){return 1+(int)((ChronoUnit.DAYS.between(first,today)+first.getDayOfWeek().getValue()-1)/7);}
 static int week(LocalDate first,LocalDate d){return (int)((ChronoUnit.DAYS.between(first,d)+first.getDayOfWeek().getValue()-1)/7);}
 static String calendarHeadline(int days,int streak){return streak>=7?streak+" days straight. Your longest run.":days+" coffee days.";}
 static String monthName(YearMonth ym,boolean year){return ym.getMonth().getDisplayName(TextStyle.SHORT,Locale.US)+(year?" "+String.format(Locale.US,"%02d",ym.getYear()%100):"");}
 static String delta(double shot,double average){if(!Double.isFinite(shot)||!Double.isFinite(average))return "—";double d=shot-average;if(Math.abs(d)<.05)return "0.0 s";return (d<0?"−":"+")+RecapComparisons.number(Math.abs(d))+" s";}
 /** Average on a common elapsed-time axis. An ended shot contributes its measured final cup weight;
     before its first sample it contributes nothing (we never synthesize a baseline). */
 static RecapStats.Trace average(List<RecapStats.Trace> curves){
  float end=0;for(RecapStats.Trace trace:curves)if(trace.present())end=Math.max(end,trace.xy()[trace.xy().length-2]);
  if(end<=0)return new RecapStats.Trace(new float[0]);
  ArrayList<Float> values=new ArrayList<>();for(int i=0;i<=100;i++){float t=end*i/100f;double sum=0;int count=0;for(RecapStats.Trace trace:curves){double v=weightAt(trace,t);if(Double.isFinite(v)){sum+=v;count++;}}if(count>0){values.add(t);values.add((float)(sum/count));}}
  float[] xy=new float[values.size()];for(int i=0;i<xy.length;i++)xy[i]=values.get(i);return new RecapStats.Trace(xy);
 }
 static double weightAt(RecapStats.Trace trace,float time){
  float[] xy=trace.xy();if(!trace.present()||time<xy[0])return Double.NaN;
  for(int i=2;i<xy.length;i+=2)if(time<=xy[i]){float span=xy[i]-xy[i-2];return span<=0?xy[i+1]:xy[i-1]+(xy[i+1]-xy[i-1])*(time-xy[i-2])/span;}
  return xy[xy.length-1];
 }
 /** First observed sustained cup rise if available; otherwise preserve existing observed trace. */
 static RecapStats.Trace signature(RecapStats.Trace raw,double firstDrip){
  if(!raw.present()||!Double.isFinite(firstDrip))return raw;float[] xy=raw.xy();int start=0;
  while(start+4<xy.length&&xy[start]<firstDrip)start+=2;
  float[] out=Arrays.copyOfRange(xy,start,xy.length);float t=out[0];for(int i=0;i<out.length;i+=2)out[i]-=t;return new RecapStats.Trace(out);
 }
 private RecapV2(){}
}
