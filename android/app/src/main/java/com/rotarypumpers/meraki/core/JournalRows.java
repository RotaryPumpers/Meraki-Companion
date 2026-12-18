package com.rotarypumpers.meraki.core;
import org.json.*;import java.time.*;import java.time.format.DateTimeFormatter;import java.util.*;
/** Positions of the Shots page rows: a heading wherever the day changes, and one card for each shot. */
public final class JournalRows {
 public static final int CARD=62,PITCH=69,HEADING=30;
 public static final class Row {
  public final JSONObject shot;public final String heading;public final int headingY,y;
  Row(JSONObject shot,String heading,int headingY,int y){this.shot=shot;this.heading=heading;this.headingY=headingY;this.y=y;}
 }
 public final List<Row> rows=new ArrayList<>();public final int end;
 public JournalRows(JSONArray visible,int limit,int top){this(visible,limit,top,ZoneId.systemDefault(),LocalDate.now());}
 public JournalRows(JSONArray visible,int limit,int top,ZoneId zone,LocalDate today){
  int y=top;String day=null;
  for(int i=0;i<visible.length()&&rows.size()<limit;i++){
   JSONObject s=visible.optJSONObject(i);if(s==null)continue;
   String next=day(s.optString("start_utc"),zone,today),heading=null;int headingY=y;
   if(!next.equals(day)){day=next;heading=next;y+=HEADING;}
   rows.add(new Row(s,heading,headingY,y));y+=PITCH;
  }
  end=y;
 }
 public static String day(String stamp,ZoneId zone,LocalDate today){
  try{LocalDate d=Instant.parse(stamp).atZone(zone).toLocalDate();
   return d.equals(today)?"Today":d.equals(today.minusDays(1))?"Yesterday":d.format(DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.getDefault()));
  }catch(Exception e){return "Date unavailable";}
 }
}
