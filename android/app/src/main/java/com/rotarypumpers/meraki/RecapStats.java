package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.*;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/** Pure read-only aggregation. The result deliberately contains no machine metadata or raw registers. */
final class RecapStats {
 enum Card { INTRO,TOTALS,COFFEE,SWEET_SPOT,SHOT,CARE,SHARE }
 record Bean(String name,int count){}
 record Point(double time,double yield){}
 record Target(double timeLo,double timeHi,double yieldLo,double yieldHi){}
 record Trace(float[] xy) {boolean present(){return xy.length>=4;}}
 record Highlight(ZonedDateTime date,String bean,double grind,double flow,double boiler,boolean starred,Trace curve,Trace ghost){}
 record ShareText(String since,String title,String subline,String shots,String ground,String streak,String topCoffee){}
 private record Row(JSONObject s,Instant instant,ZonedDateTime local,String bean,String bagId,double dose,boolean estimated,double yield,double time,double grind){}
 final LocalDate first,today;final int shots,streak,dawn,weekend,grindChanges,changedDays,backflushes,descales,bagsFinished,distinctBags;
 final double ground,yield,seconds,avgDose,avgYield,avgTime,ratio,mostGrind;final boolean groundEstimated,bagsEstimate,grindKnown;
 final int doseCount,yieldCount,timeCount;final List<Bean> beans;final List<Point> points;
 final Target target,dialTarget;final YearMonth tightestMonth;final LocalTime earliest;final DayOfWeek favouriteDay;
 final List<RecapV2.Month> monthData,recentMonths;final List<YearMonth> dotMonths;final List<RecapV2.Day> calendar;final int coffeeDays;final String dialHeadline,calendarHeadline,topRoast,topBrand;final Trace averageCurve,signatureHighlight;final double firstDrops,highlightTime;
 final Highlight highlight;final List<Trace> signature;final int curves;final RecapPersona.Result persona;final List<Card> cards;

 static boolean eligible(JSONObject s,LocalDate today,ZoneId zone){
  if(s==null||s.optBoolean("demo")||!ShotStatus.complete(s)||ShotInsights.shortEvent(s)||!"brew".equals(s.optString("event_type","brew")))return false;
  try{return !Instant.parse(s.getString("start_utc")).atZone(zone).toLocalDate().isAfter(today);}catch(Exception e){return false;}
 }
 static int eligibility(JSONArray shots,LocalDate today,ZoneId zone){int n=0;for(int i=0;i<shots.length()&&n<RecapSeason.MIN_SHOTS;i++)if(eligible(shots.optJSONObject(i),today,zone))n++;return n;}
 static double positive(double x){return Double.isFinite(x)&&x>0?x:Double.NaN;}
 private static double nonnegative(double x){return Double.isFinite(x)&&x>=0?x:Double.NaN;}
 private static double available(double sum,int n){return n==0?Double.NaN:sum/n;}
 private static Map<String,JSONObject> index(JSONArray rows){Map<String,JSONObject> m=new HashMap<>();if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r!=null&&!r.optString("id").isEmpty())m.put(r.optString("id"),r);}return m;}
 private static String name(JSONObject b){return b==null?"":b.optString("name").trim();}
 private static String bagId(JSONObject shot){JSONObject b=shot.optJSONObject("bag"),r=shot.optJSONObject("recipe");String id=b==null?"":b.optString("id");return id.isEmpty()&&r!=null?r.optString("bag_id"):id;}
 private static double dose(JSONObject s){double d=ShotDose.actual(s);if(ShotDose.valid(d))return d;d=s.optDouble("dose_target_g");JSONObject r=s.optJSONObject("recipe");if(!ShotDose.valid(d)&&r!=null)d=r.optDouble("dose_g");return ShotDose.valid(d)?d:Double.NaN;}
 static RecapStats compute(JSONArray journal,JSONArray bags,JSONArray recipes,JSONArray care,LocalDate today,ZoneId zone){return new RecapStats(journal,bags,recipes,care,today,zone);}
 private RecapStats(JSONArray journal,JSONArray bags,JSONArray recipes,JSONArray care,LocalDate today,ZoneId zone){
  this.today=today;Map<String,JSONObject> bagIndex=index(bags),recipeIndex=index(recipes);List<Row> rows=new ArrayList<>();LocalDate firstDate=null;
  for(int i=0;i<journal.length();i++){
   JSONObject s=journal.optJSONObject(i);if(s==null||s.optBoolean("demo"))continue;
   Instant at;try{at=Instant.parse(s.optString("start_utc"));}catch(Exception e){continue;}
   ZonedDateTime local=at.atZone(zone);if(local.toLocalDate().isAfter(today))continue;
   if(firstDate==null||local.toLocalDate().isBefore(firstDate))firstDate=local.toLocalDate();
   if(!eligible(s,today,zone))continue;
   String id=bagId(s);JSONObject snapshot=s.optJSONObject("bag"),bag=snapshot==null?bagIndex.get(id):snapshot;
   String bean=name(bag);if(bean.isEmpty())bean=name(bagIndex.get(id));
   double d=dose(s);rows.add(new Row(s,at,local,bean,id,d,Double.isFinite(d)&&!ShotDose.valid(ShotDose.actual(s)),nonnegative(s.optDouble("settled_yield_g")),positive(s.optDouble("duration_estimate_s")),GrindSteps.valid(s.optDouble("grind_setting"))?s.optDouble("grind_setting"):Double.NaN));
  }
  rows.sort(Comparator.comparing(Row::instant));first=firstDate==null?today:firstDate;shots=rows.size();
  Map<String,Integer> names=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);Map<String,String> roasts=new TreeMap<>(String.CASE_INSENSITIVE_ORDER),brands=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);Map<LocalDate,Integer> dayCounts=new TreeMap<>();Map<YearMonth,Integer> monthCounts=new TreeMap<>();Set<LocalDate> backflushDays=new HashSet<>();Set<String> bagKeys=new HashSet<>();Set<LocalDate> days=new TreeSet<>(),changeDays=new HashSet<>();
  Map<Double,Integer> grindCounts=new TreeMap<>();Map<YearMonth,List<Double>> months=new TreeMap<>();Map<String,Integer> recipeCounts=new LinkedHashMap<>();Map<String,JSONObject> snapshots=new HashMap<>();
  Map<DayOfWeek,Integer> weekdays=new EnumMap<>(DayOfWeek.class);Map<String,Double> consumed=new HashMap<>();Map<String,Boolean> bagKnown=new HashMap<>();
  List<Point> plot=new ArrayList<>();List<Trace> traces=new ArrayList<>(),signatureTraces=new ArrayList<>();double dSum=0,ySum=0,tSum=0,pairedD=0,pairedY=0,lastGrind=Double.NaN;int nd=0,ny=0,nt=0,early=0,week=0,changes=0;boolean estimate=false,bagEstimate=false;LocalTime earliestTime=null;
  Row starred=null,closest=null;double bestDistance=Double.POSITIVE_INFINITY;
  for(Row row:rows){
   LocalDate day=row.local.toLocalDate();days.add(day);dayCounts.merge(day,1,Integer::sum);monthCounts.merge(YearMonth.from(day),1,Integer::sum);LocalTime time=row.local.toLocalTime();
   if(time.getHour()<RecapPersona.DAWN_HOUR)early++;if(earliestTime==null||time.isBefore(earliestTime))earliestTime=time;
   DayOfWeek dow=day.getDayOfWeek();weekdays.merge(dow,1,Integer::sum);if(dow==DayOfWeek.SATURDAY||dow==DayOfWeek.SUNDAY)week++;
   if(!row.bean.isEmpty()){JSONObject b=row.s.optJSONObject("bag");if(b==null)b=bagIndex.get(row.bagId);if(b!=null){String brand=b.optString("brand").trim(),roast=b.optString("roast_level").trim();if(!brand.isEmpty())brands.put(row.bean,brand);if(!roast.isEmpty())roasts.put(row.bean,roast);}names.merge(row.bean,1,Integer::sum);bagKeys.add(row.bagId.isEmpty()?"name:"+row.bean.toLowerCase(Locale.ROOT):row.bagId);}
   if(Double.isFinite(row.dose)){dSum+=row.dose;nd++;estimate|=row.estimated;}
   if(Double.isFinite(row.yield)){ySum+=row.yield;ny++;}
   if(Double.isFinite(row.time)){tSum+=row.time;nt++;months.computeIfAbsent(YearMonth.from(day),k->new ArrayList<>()).add(row.time);}
   if(Double.isFinite(row.dose)&&Double.isFinite(row.yield)){pairedD+=row.dose;pairedY+=row.yield;}
   if(Double.isFinite(row.time)&&Double.isFinite(row.yield))plot.add(new Point(row.time,row.yield));
   if(Double.isFinite(row.grind)){grindCounts.merge(row.grind,1,Integer::sum);if(Double.isFinite(lastGrind)&&Math.abs(lastGrind-row.grind)>1e-6){changes++;changeDays.add(day);}}
   lastGrind=row.grind;
   JSONObject r=row.s.optJSONObject("recipe");
   if(r!=null&&!r.optString("id").isEmpty()&&ShotTargets.window(r)){recipeCounts.merge(r.optString("id"),1,Integer::sum);snapshots.put(r.optString("id"),r);}
   if(row.s.optBoolean("favourite"))starred=row;
   Target box=target(r);if(box!=null&&Double.isFinite(row.time)&&Double.isFinite(row.yield)){
    double tm=(box.timeLo+box.timeHi)/2,ym=(box.yieldLo+box.yieldHi)/2;
    double distance=Math.hypot((row.time-tm)/tm,(row.yield-ym)/ym);
    if(distance<=bestDistance){bestDistance=distance;closest=row;}
   }
   Trace trace=trace(row.s);if(trace.present()){traces.add(trace);signatureTraces.add(RecapV2.signature(trace,firstDrip(row.s)));}
   JSONObject bag=bagIndex.get(row.bagId);if(bag==null)bag=row.s.optJSONObject("bag");
   if(bag!=null&&!row.bagId.isEmpty()&&Double.isFinite(positive(bag.optDouble("start_weight_g")))){
    try{LocalDate opened=LocalDate.parse(bag.optString("opened_date"));if(!day.isBefore(opened)&&Double.isFinite(row.dose)){consumed.merge(row.bagId,row.dose,Double::sum);bagKnown.put(row.bagId,true);bagEstimate|=row.estimated;bagIndex.putIfAbsent(row.bagId,bag);}}catch(Exception ignored){}
   }
  }
  int longest=0,run=0;LocalDate prev=null;for(LocalDate day:days){run=prev!=null&&day.equals(prev.plusDays(1))?run+1:1;longest=Math.max(run,longest);prev=day;}
  streak=longest;dawn=early;weekend=week;earliest=earliestTime;grindChanges=changes;changedDays=changeDays.size();grindKnown=!grindCounts.isEmpty();
  ground=nd==0?Double.NaN:dSum;yield=ny==0?Double.NaN:ySum;seconds=nt==0?Double.NaN:tSum;doseCount=nd;yieldCount=ny;timeCount=nt;groundEstimated=estimate;
  avgDose=available(dSum,nd);avgYield=available(ySum,ny);avgTime=available(tSum,nt);ratio=pairedD>0?pairedY/pairedD:Double.NaN;
  List<Bean> top=new ArrayList<>();names.forEach((n,c)->top.add(new Bean(n,c)));top.sort(Comparator.comparingInt(Bean::count).reversed().thenComparing(Bean::name,String.CASE_INSENSITIVE_ORDER));beans=Collections.unmodifiableList(top);distinctBags=bagKeys.size();topRoast=beans.isEmpty()?"":roasts.getOrDefault(beans.get(0).name(),"");topBrand=beans.isEmpty()?"":brands.getOrDefault(beans.get(0).name(),"");
  mostGrind=grindCounts.entrySet().stream().max(Comparator.<Map.Entry<Double,Integer>>comparingInt(Map.Entry::getValue).thenComparing(e->-e.getKey())).map(Map.Entry::getKey).orElse(Double.NaN);
  YearMonth tight=null;double spread=Double.POSITIVE_INFINITY;for(Map.Entry<YearMonth,List<Double>> entry:months.entrySet()){List<Double> values=entry.getValue();if(values.size()<2)continue;double mean=values.stream().mapToDouble(Double::doubleValue).average().orElse(0),sd=Math.sqrt(values.stream().mapToDouble(v->(v-mean)*(v-mean)).average().orElse(0));if(sd<spread){spread=sd;tight=entry.getKey();}}tightestMonth=tight;
  favouriteDay=weekdays.entrySet().stream().max(Comparator.<Map.Entry<DayOfWeek,Integer>>comparingInt(Map.Entry::getValue).thenComparing(e->-e.getKey().getValue())).map(Map.Entry::getKey).orElse(null);
  String typical=recipeCounts.entrySet().stream().max(Comparator.comparingInt(Map.Entry::getValue)).map(Map.Entry::getKey).orElse("");target=target(snapshots.get(typical));JSONObject typicalRecipe=snapshots.get(typical);dialTarget=target!=null?target:ShotTargets.window(typicalRecipe)?new Target(typicalRecipe.optDouble("time_s"),typicalRecipe.optDouble("time_max_s"),Double.NaN,Double.NaN):null;points=Collections.unmodifiableList(plot);
  int bf=0,ds=0;boolean careKnown=care!=null;Set<String> events=new HashSet<>();
  if(careKnown)for(int i=0;i<care.length();i++){JSONObject e=care.optJSONObject(i);if(e==null)continue;LocalDate date;try{date=Instant.parse(e.optString("utc")).atZone(zone).toLocalDate();if(date.isBefore(first)||date.isAfter(today))continue;}catch(Exception ignored){continue;}if(!e.optString("id").isEmpty()&&!events.add(e.optString("id")))continue;if("backflush".equals(e.optString("kind"))){bf++;backflushDays.add(date);}if("descale".equals(e.optString("kind")))ds++;}
  backflushes=careKnown?bf:-1;descales=careKnown?ds:-1;
  int finished=0;for(String id:bagKnown.keySet()){JSONObject b=bagIndex.get(id);if(b!=null&&consumed.getOrDefault(id,0.0)>=b.optDouble("start_weight_g",Double.POSITIVE_INFINITY))finished++;}
  bagsFinished=bagKnown.isEmpty()?-1:finished;bagsEstimate=bagEstimate;
  Row best=starred!=null?starred:closest;
  if(best==null)highlight=null;else{
   JSONObject recipe=best.s.optJSONObject("recipe"),current=recipe==null?null:recipeIndex.get(recipe.optString("id"));
   GhostShot.Reference ghost=GhostShot.forShot(best.s,journal,true,current);
   double flow=ShotInsights.average(best.s);if(!Double.isFinite(flow)&&Double.isFinite(best.yield)&&Double.isFinite(best.time))flow=best.yield/best.time;
   highlight=new Highlight(best.local,best.bean,best.grind,flow,positive(best.s.optDouble("boiler_start_c",best.s.optDouble("boiler_first_c"))),starred!=null,trace(best.s),ghost==null?new Trace(new float[0]):trace(ghost.shot));
  }
  averageCurve=RecapV2.average(traces);firstDrops=best==null?Double.NaN:firstDrip(best.s);highlightTime=best==null?Double.NaN:best.time;
  signatureHighlight=highlight==null?new Trace(new float[0]):RecapV2.signature(highlight.curve,firstDrops);
  signature=Collections.unmodifiableList(signatureTraces);curves=signature.size();
  List<RecapV2.Month> monthList=new ArrayList<>();monthCounts.forEach((month,count)->{List<Double> times=months.get(month);monthList.add(new RecapV2.Month(month,count,times==null?Double.NaN:times.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN)));});
  monthData=Collections.unmodifiableList(monthList);recentMonths=RecapV2.recent(monthData);dotMonths=RecapV2.dotMonths(monthData,shots);calendar=RecapV2.calendar(first,today,dayCounts,backflushDays);coffeeDays=days.size();dialHeadline=RecapV2.headline(recentMonths,dialTarget);calendarHeadline=RecapV2.calendarHeadline(coffeeDays,streak);
  int near=0;for(Row row:rows)if(Double.isFinite(row.time)&&Math.abs(row.time-avgTime)<=RecapPersona.METRONOME_SECONDS)near++;
  persona=RecapPersona.choose(shots,dawn,nt,near,beans.isEmpty()?0:beans.get(0).count,distinctBags,days.size(),changedDays,weekend,streak);
  List<Card> list=new ArrayList<>();list.add(Card.INTRO);list.add(Card.TOTALS);if(distinctBags>=2&&beans.size()>=2)list.add(Card.COFFEE);if(nt>0)list.add(Card.SWEET_SPOT);if(highlight!=null)list.add(Card.SHOT);if(shots>0)list.add(Card.CARE);list.add(Card.SHARE);cards=Collections.unmodifiableList(list);
 }
 private static double firstDrip(JSONObject shot){double saved=shot.optDouble("first_drip_s");return Double.isFinite(saved)&&saved>=0?saved:CupFlow.firstDetectedDrip(shot);}
 static Target target(JSONObject r){
  if(!ShotTargets.window(r))return null;double y=r.optDouble("yield_g"),hi=r.optDouble("yield_max_g",Double.NaN);
  if(!Double.isFinite(y)||y<=0)return null;return new Target(r.optDouble("time_s"),r.optDouble("time_max_s"),Double.isFinite(hi)&&hi>=y?y:Math.max(0,y-1),Double.isFinite(hi)&&hi>=y?hi:y+1);
 }
 /** Read observed cup weight only, no extrapolated curve for missing data. Limit points per curve, not number of shots. */
 static Trace trace(JSONObject s){
  if(!GhostShot.drawable(s))return new Trace(new float[0]);JSONArray a=s.optJSONArray("samples");double start=ShotInsights.bound(s,"start_bounds"),stop=ShotInsights.bound(s,"stop_bounds");
  if(!Double.isFinite(stop)||stop<start)return new Trace(new float[0]);ArrayList<Float> values=new ArrayList<>();
  int step=Math.max(1,a.length()/240);double last=Double.NEGATIVE_INFINITY;
  for(int i=0;i<a.length();i+=step){JSONObject r=a.optJSONObject(i);if(r==null)continue;double t=r.optDouble("uptime"),w=r.optDouble("weight_g");if(!Double.isFinite(t)||!Double.isFinite(w)||t<start||t>stop||t<=last)continue;values.add((float)(t-start));values.add((float)Math.max(0,w));last=t;}
  double end=ShotInsights.weightAt(s,stop);if(Double.isFinite(end)&&stop>last){values.add((float)(stop-start));values.add((float)Math.max(0,end));}
  float[] out=new float[values.size()];for(int i=0;i<out.length;i++)out[i]=values.get(i);return new Trace(out);
 }
 String range(){return first.format(DateTimeFormatter.ofPattern("MMM d"+(first.getYear()!=today.getYear()?", uuuu":""),Locale.US))+" to today";}
 String dateLine(){return first.format(DateTimeFormatter.ofPattern("MMM d"+(first.getYear()!=today.getYear()?", uuuu":""),Locale.US))+" → today";}
 String groundLabel(){return !Double.isFinite(ground)?"—":(groundEstimated||doseCount<shots?"≈ ":"")+String.format(Locale.US,"%.1f kg",ground/1000);}
 String topCoffee(){return beans.isEmpty()?"":beans.get(0).name;}
 // User-entered bag labels are the only free text on the share card. Reject identifier-like text.
 private static final Pattern SAFE_COFFEE=Pattern.compile("[\\p{L}\\p{M}][\\p{L}\\p{M} '\\u2019-]{0,79}");
 static String shareCoffee(String name){if(name==null||name.trim().isEmpty())return "";if(!SAFE_COFFEE.matcher(name).matches()||name.matches("(?i).*(serial|pairing|fingerprint|machine[ -]?id|password|token|mac address|ip address|private key).*"))return "Name withheld";for(String word:name.split("[ -]+"))if(word.length()>24||word.matches("[A-Z]{8,}"))return "Name withheld";return name;}
 static String shortCoffee(String name){if(name.length()<=26)return name;int split=name.lastIndexOf(' ',26);return (split>0?name.substring(0,split):name.substring(0,25))+"…";}
 ShareText shareText(){return new ShareText("Since I fired up my Meraki · "+range(),persona.title(),persona.line(),Integer.toString(shots),groundLabel(),Integer.toString(streak),shortCoffee(shareCoffee(topCoffee())));}
}
