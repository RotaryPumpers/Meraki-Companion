package com.rotarypumpers.meraki;

/** First match wins. The six thresholds and the order live here. */
final class RecapPersona {
 static final int DAWN_HOUR=6,DAWN_SHOTS=10,BAG_COUNT=10;
 static final double METRONOME_SECONDS=2,METRONOME_SHARE=.75,LOYAL_SHARE=.50,CHANGE_DAY_SHARE=.25,WEEKEND_SHARE=.50;
 record Result(String title,String line){}
 static final int UNBROKEN_DAYS=30;
 static Result choose(int shots,int dawn,int timed,int nearAverage,int topBean,int bags,int days,int changedDays,int weekend){return choose(shots,dawn,timed,nearAverage,topBean,bags,days,changedDays,weekend,0);}
 static Result choose(int shots,int dawn,int timed,int nearAverage,int topBean,int bags,int days,int changedDays,int weekend,int streak){
  if(streak>=UNBROKEN_DAYS)return new Result("The Unbroken",streak+" days in a row. Your longest run without missing a day.");
  if(dawn>=DAWN_SHOTS)return new Result("The Dawn Patrol","First shot before 6 AM, "+dawn+" times.");
  if(shots>0&&timed>0&&nearAverage/(double)shots>=METRONOME_SHARE)return new Result("The Metronome","A remarkably steady brewing rhythm.");
  if(shots>0&&topBean/(double)shots>=LOYAL_SHARE)return new Result("The Loyalist","You found a coffee worth coming back to.");
  if(bags>=BAG_COUNT)return new Result("The Bean Hopper",bags+" different bags, one coffee adventure.");
  if(days>0&&changedDays/(double)days>=CHANGE_DAY_SHARE)return new Result("The Tinkerer","Always exploring the next grind setting.");
  if(shots>0&&weekend/(double)shots>=WEEKEND_SHARE)return new Result("Weekend Warrior","Weekends are made for espresso.");
  return new Result("The Daily Ritual","Every shot, a little moment for yourself.");
 }
 private RecapPersona(){}
}
