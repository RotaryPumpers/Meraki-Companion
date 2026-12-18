package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.ShotPrivacy;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ShotPrivacyTest {
 @Test public void allNestedExportsAreRedactedWithoutChangingJournal()throws Exception{
  JSONArray registers=new JSONArray();
  for(int i=0;i<112;i++)registers.put(1000+i);
  JSONObject shot=new JSONObject().put("samples",new JSONArray().put(new JSONObject().put("registers",registers)))
    .put("nested",new JSONObject().put("registers",new JSONArray().put(42)));
  JSONArray exported=ShotPrivacy.exportShots(new JSONArray().put(shot));
  JSONArray safe=exported.getJSONObject(0).getJSONArray("samples").getJSONObject(0).getJSONArray("registers");
  for(int i=0;i<112;i++)assertEquals(i>=80&&i<=111?0:1000+i,safe.getInt(i));
  assertEquals(1080,registers.getInt(80));
  assertEquals(42,shot.getJSONObject("nested").getJSONArray("registers").getInt(0));
  assertEquals(42,exported.getJSONObject(0).getJSONObject("nested").getJSONArray("registers").getInt(0));
  assertEquals(42,ShotPrivacy.exportShot(shot).getJSONObject("nested").getJSONArray("registers").getInt(0));
 }
}
