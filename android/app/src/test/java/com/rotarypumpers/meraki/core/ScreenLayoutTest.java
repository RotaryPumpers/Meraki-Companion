package com.rotarypumpers.meraki.core;
import org.json.*;import org.junit.Test;import java.time.*;import static org.junit.Assert.*;
public class ScreenLayoutTest {
 private static final ZoneId ZONE=ZoneId.of("America/New_York");private static final LocalDate TODAY=LocalDate.of(2026,12,17);
 private JSONArray shots(String... stamps)throws Exception{JSONArray a=new JSONArray();for(String s:stamps)a.put(new JSONObject().put("start_utc",s));return a;}
 @Test public void headingOnlyWhereTheDayChanges()throws Exception{
  JournalRows r=new JournalRows(shots("2026-12-17T12:00:00Z","2026-12-17T04:30:00Z","2026-12-16T15:00:00Z","2026-12-12T15:00:00Z","bad"),30,315,ZONE,TODAY);
  assertEquals("Today",r.rows.get(0).heading);assertEquals("local day, not UTC day","Yesterday",r.rows.get(1).heading);assertNull(r.rows.get(2).heading);
  assertNotNull(r.rows.get(3).heading);assertEquals("Date unavailable",r.rows.get(4).heading);
  assertEquals(315,r.rows.get(0).headingY);assertEquals(345,r.rows.get(0).y);assertEquals(414,r.rows.get(1).headingY);assertEquals(444,r.rows.get(1).y);assertEquals(513,r.rows.get(2).y);
 }
 @Test public void limitAndEmpty()throws Exception{
  assertEquals(2,new JournalRows(shots("2026-12-17T12:00:00Z","2026-12-17T11:00:00Z","2026-12-17T10:00:00Z"),2,146,ZONE,TODAY).rows.size());
  JournalRows none=new JournalRows(new JSONArray(),30,146,ZONE,TODAY);assertTrue(none.rows.isEmpty());assertEquals(146,none.end);
 }
 @Test public void axesFollowTheData(){
  assertEquals(10,GraphScale.grindTime(0),0);assertEquals(10,GraphScale.grindTime(10),0);assertEquals(15,GraphScale.grindTime(10.2),0);assertEquals(20,GraphScale.grindTime(16.5),0);
  assertEquals(35,GraphScale.brewTime(30),0);assertEquals(40,GraphScale.brewTime(31.2),0);
  assertEquals(2,GraphScale.flow(Double.NaN),0);assertEquals(2,GraphScale.flow(2.05),0);assertEquals(4,GraphScale.flow(3.1),0);assertEquals(6,GraphScale.flow(5.2),0);
  assertEquals(10,GraphScale.step(50,300,40,10),0);assertEquals(20,GraphScale.step(100,300,40,10),0);assertEquals(5,GraphScale.step(20,300,40,5),0);
 }
}
