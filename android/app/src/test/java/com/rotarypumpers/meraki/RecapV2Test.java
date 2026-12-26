package com.rotarypumpers.meraki;

import org.junit.Test;
import org.json.*;
import com.rotarypumpers.meraki.core.ManualShot;
import java.time.*;
import java.util.*;
import static org.junit.Assert.*;

public class RecapV2Test {
 @Test public void comparisonBoundaries(){assertEquals("a bag of sugar",RecapComparisons.ground(.999));assertEquals("a pineapple",RecapComparisons.ground(1));assertEquals("a pineapple",RecapComparisons.ground(2.499));assertEquals("about a house cat",RecapComparisons.ground(2.5));assertEquals("a bowling ball",RecapComparisons.ground(5));assertEquals("a bowling ball",RecapComparisons.ground(10));assertEquals("a car tyre",RecapComparisons.ground(10.001));assertEquals("12 pints",RecapComparisons.espresso(5.7));assertEquals("one short movie",RecapComparisons.brewing(5399));assertEquals("one movie",RecapComparisons.brewing(5400));assertEquals("one movie",RecapComparisons.brewing(10800));assertEquals("2 movies",RecapComparisons.brewing(10801));}
 private static RecapV2.Month month(int m,double avg){return new RecapV2.Month(YearMonth.of(2026,m),10,avg);}
 @Test public void dialHeadlinesAndRecentWindow(){RecapStats.Target t=new RecapStats.Target(24,27,35,37);assertEquals("You shaved off 4.8 seconds.",RecapV2.headline(Arrays.asList(month(10,31.8),month(12,27)),t));assertEquals("Steady at 21.0 s.",RecapV2.headline(Arrays.asList(month(10,24),month(12,21)),t));assertEquals("Steady at 31.0 s.",RecapV2.headline(Arrays.asList(month(10,27),month(12,31)),t));assertEquals("Your shots average 27.0 s.",RecapV2.headline(Collections.singletonList(month(12,27)),t));assertEquals("Steady at 27.0 s.",RecapV2.headline(Arrays.asList(month(10,31.8),month(12,27)),null));assertEquals(4,RecapV2.recent(Arrays.asList(month(8,32),month(9,31),month(10,30),month(11,29),month(12,28))).size());}
 @Test public void calendarShadesRingsAndBothHeadlines(){LocalDate first=LocalDate.of(2026,12,1),last=first.plusDays(8);Map<LocalDate,Integer> counts=new HashMap<>();counts.put(first,1);counts.put(first.plusDays(1),2);counts.put(first.plusDays(2),4);Set<LocalDate> rings=Collections.singleton(first.plusDays(3));List<RecapV2.Day> c=RecapV2.calendar(first,last,counts,rings);assertEquals(9,c.size());assertEquals(1,c.get(0).shade());assertEquals(2,c.get(1).shade());assertEquals(3,c.get(2).shade());assertEquals(0,c.get(3).shade());assertTrue(c.get(3).backflush());assertFalse(c.get(2).backflush());assertEquals(2,RecapV2.weeks(first,last));assertEquals(0,RecapV2.week(first,first));assertEquals(1,RecapV2.week(first,last));assertEquals("3 coffee days.",RecapV2.calendarHeadline(3,3));assertEquals("7 days straight. Your longest run.",RecapV2.calendarHeadline(8,7));}
 @Test public void dialScaleUsesJournalAndTargetEdges()throws Exception{
  RecapStats s=sample();RecapV2.DialScale axis=RecapV2.dialScale(s.recentMonths,s.dialTarget);
  double low=s.recentMonths.stream().mapToDouble(RecapV2.Month::average).min().orElseThrow();
  double high=s.recentMonths.stream().mapToDouble(RecapV2.Month::average).max().orElseThrow();
  assertEquals(Math.min(low,s.dialTarget.timeLo())-3,axis.min(),1e-8);
  assertEquals(Math.max(high,s.dialTarget.timeHi())+2,axis.max(),1e-8);
  assertEquals("21 s",axis.label());
  assertEquals(0,axis.fraction(axis.min()),1e-8);assertEquals(1,axis.fraction(axis.max()),1e-8);
  assertTrue(axis.fraction(s.dialTarget.timeHi())>axis.fraction(s.dialTarget.timeLo()));
  assertEquals((31.8-21)/(axis.max()-21),axis.fraction(31.8),1e-8);
  RecapV2.DialScale noTarget=RecapV2.dialScale(List.of(month(10,22),month(11,29)),null);
  assertEquals(19,noTarget.min(),0);assertEquals(31,noTarget.max(),0);assertEquals("19 s",noTarget.label());
  RecapV2.DialScale upperEdge=RecapV2.dialScale(List.of(month(10,22)),new RecapStats.Target(24,27,35,37));
  assertEquals(19,upperEdge.min(),0);assertEquals(29,upperEdge.max(),0);
 }
 @Test public void calendarOneStripAndUniqueMonthStarts()throws Exception{
  RecapStats s=sample();RecapV2.CalendarStrip strip=RecapV2.calendarStrip(s.first,s.today);
  assertFalse(strip.truncated());assertEquals(11,strip.columns());assertEquals(s.first,strip.first());
  assertEquals(List.of(YearMonth.of(2026,10),YearMonth.of(2026,11),YearMonth.of(2026,12)),strip.labels().stream().map(RecapV2.CalendarMonth::month).toList());
  assertEquals(List.of(0,2,7),strip.labels().stream().map(RecapV2.CalendarMonth::column).toList());
  for(RecapV2.Day d:s.calendar){assertTrue(strip.column(d.date())>=0);assertTrue(strip.column(d.date())<strip.columns());}
  LocalDate first=LocalDate.of(2026,11,30),last=first.plusWeeks(2);
  RecapV2.CalendarStrip shared=RecapV2.calendarStrip(first,last);
  assertEquals(2,shared.labels().size());assertEquals(0,shared.labels().get(0).column());assertEquals(0,shared.labels().get(1).column());
 }
 @Test public void calendar26WeekCutoffUsesLastMonday(){
  LocalDate monday=LocalDate.of(2026,6,1);LocalDate last=monday.plusWeeks(26).minusDays(1);
  RecapV2.CalendarStrip full=RecapV2.calendarStrip(monday,last);
  assertFalse(full.truncated());assertEquals(26,full.columns());assertEquals(monday,full.first());
  RecapV2.CalendarStrip clipped=RecapV2.calendarStrip(monday,last.plusDays(1));
  assertTrue(clipped.truncated());assertEquals(26,clipped.columns());assertEquals(monday.plusWeeks(1),clipped.first());
  assertEquals(25,clipped.column(last.plusDays(1)));assertEquals(clipped.labels().size(),clipped.labels().stream().map(RecapV2.CalendarMonth::month).distinct().count());
 }
 @Test public void unbrokenFirstInOrder(){assertEquals("The Unbroken",RecapPersona.choose(60,20,60,60,55,12,30,30,35,30).title());assertEquals("30 days in a row. Your longest run without missing a day.",RecapPersona.choose(60,20,60,60,55,12,30,30,35,30).line());assertEquals("The Dawn Patrol",RecapPersona.choose(60,20,60,60,55,12,30,30,35,29).title());}
 @Test public void averageCurveAndDeltaSigns(){RecapStats.Trace a=new RecapStats.Trace(new float[]{0,0,10,20}),b=new RecapStats.Trace(new float[]{0,0,20,40});RecapStats.Trace mean=RecapV2.average(Arrays.asList(a,b));assertTrue(mean.present());assertEquals(10,RecapV2.weightAt(mean,5),.01);assertEquals(20,RecapV2.weightAt(mean,10),.01);assertEquals(30,RecapV2.weightAt(mean,20),.01);assertEquals("−2.5 s",RecapV2.delta(25.5,28));assertEquals("+2.5 s",RecapV2.delta(30.5,28));assertEquals("0.0 s",RecapV2.delta(28,28));assertEquals("—",RecapV2.delta(Double.NaN,28));assertFalse(RecapV2.average(Collections.emptyList()).present());}
 @Test public void dotsAt400And401(){assertEquals(1,RecapV2.shotsPerDot(400));assertEquals(400,RecapV2.dotCount(400));assertEquals(2,RecapV2.shotsPerDot(401));assertEquals(201,RecapV2.dotCount(401));List<RecapV2.Month> months=Arrays.asList(new RecapV2.Month(YearMonth.of(2026,11),200,25),new RecapV2.Month(YearMonth.of(2026,12),201,25));List<YearMonth> dots=RecapV2.dotMonths(months,401);assertEquals(201,dots.size());assertEquals(YearMonth.of(2026,11),dots.get(99));assertEquals(YearMonth.of(2026,12),dots.get(100));}
 @Test public void integratedJournal()throws Exception{RecapStats s=sample();assertEquals(157,s.shots);assertEquals(3,s.monthData.size());assertEquals(157,s.dotMonths.size());assertEquals(42,s.streak);assertEquals("The Unbroken",s.persona.title());assertTrue(s.averageCurve.present());assertTrue(s.signatureHighlight.present());assertEquals(157,s.curves);assertEquals(6,s.backflushes);assertEquals(6,s.calendar.stream().filter(RecapV2.Day::backflush).count());assertEquals(7,s.cards.size());assertTrue(s.dialHeadline.startsWith("You shaved off"));assertEquals(75,s.calendar.size());}
 /** Entirely synthetic three-month journal, no private metadata. */
 static RecapStats sample()throws Exception{
  LocalDate first=LocalDate.of(2026,10,12),today=LocalDate.of(2026,12,25);JSONArray shots=new JSONArray(),care=new JSONArray();JSONObject recipe=RecapStatsTest.recipe().put("time_max_s",27);int i=0;
  List<LocalDate> dates=new ArrayList<>();for(int day=0;day<33;day++)if(day%3==0)dates.add(first.plusDays(day));for(int day=33;day<75;day++)dates.add(first.plusDays(day));
  for(int j=0;j<dates.size();j++){LocalDate date=dates.get(j);int per=j<dates.size()-2?3:2;for(int k=0;k<per;k++){
   double time=(date.getMonthValue()==10?31.8:date.getMonthValue()==11?28.9:27)+((i%7)-3)*.35,yield=35+(i%7)*.4;boolean primary=i<71||i>=100&&i<113;String bean=primary?"Ruta Maya Dark Roast":"Mayorga Winter Blend";Instant at=date.atTime(7,k*12+6).toInstant(ZoneOffset.UTC);
   JSONObject shot=ManualShot.create(at,recipe,17.9,yield,time,12,93,18,36,"Balanced","").put("bag",new JSONObject().put("id",primary?"bag-a":"bag-b").put("name",bean).put("roast_level",primary?"Dark roast":"")).put("boiler_start_c",97.4);
   shot.remove("source");JSONArray samples=new JSONArray();for(int n=0;n<=Math.floor(time*4);n++){double t=n/4.0,weight=yield*Math.pow(Math.max(0,(t-4)/(time-4)),1.1+(i%6)*.08);samples.put(new JSONObject().put("uptime",t).put("weight_g",weight));}samples.put(new JSONObject().put("uptime",time).put("weight_g",yield));shot.put("samples",samples).put("start_bounds",new JSONArray().put(0).put(0)).put("stop_bounds",new JSONArray().put(time).put(time)).put("first_drip_s",4.5);if(date.equals(LocalDate.of(2026,12,19))&&k==1)shot.put("favourite",true);shots.put(shot);i++;
  }}
  for(int n=0;n<6;n++)care.put(new JSONObject().put("id","care-"+n).put("kind","backflush").put("utc",first.plusDays(n*12).atTime(13,0).toInstant(ZoneOffset.UTC).toString()));
  return RecapStats.compute(shots,null,null,care,today,ZoneOffset.UTC);
 }
}
