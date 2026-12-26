package com.rotarypumpers.meraki;
import java.time.LocalDate;

/** A December–January invitation has one identifier, including across New Year. */
final class RecapSeason {
 static final int MIN_SHOTS=20;
 static final String PREF="recap_dismissed_season";
 static LocalDate season(LocalDate today){
  if(today.getMonthValue()==12)return LocalDate.of(today.getYear(),12,1);
  if(today.getMonthValue()==1)return LocalDate.of(today.getYear()-1,12,1);
  return null;
 }
 static boolean tools(int complete){return complete>=MIN_SHOTS;}
 static boolean journal(int complete,LocalDate today,String dismissed){
  LocalDate season=season(today);return tools(complete)&&season!=null&&!season.toString().equals(dismissed);
 }
 private RecapSeason(){}
}
