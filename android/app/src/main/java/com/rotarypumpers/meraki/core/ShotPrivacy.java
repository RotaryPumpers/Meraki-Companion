package com.rotarypumpers.meraki.core;

import org.json.*;

/** Redact machine identifier registers on copies only, at export boundaries. */
public final class ShotPrivacy {
 private ShotPrivacy(){}
 public static JSONArray exportShots(JSONArray shots)throws JSONException{
  JSONArray copy=new JSONArray(shots.toString());redact(copy);return copy;
 }
 public static JSONObject exportShot(JSONObject shot)throws JSONException{
  JSONObject copy=new JSONObject(shot.toString());redact(copy);return copy;
 }
 private static void redact(Object value)throws JSONException{
  if(value instanceof JSONObject){
   JSONObject obj=(JSONObject)value;
   if(obj.has("samples")&&obj.has("start_bounds"))ShotTemperatures.attach(obj);
   JSONArray registers=obj.optJSONArray("registers");
   if(registers!=null)for(int i=80;i<=111&&i<registers.length();i++)registers.put(i,0);
   java.util.Iterator<String> keys=obj.keys();
   while(keys.hasNext())redact(obj.opt(keys.next()));
  }else if(value instanceof JSONArray){
   JSONArray array=(JSONArray)value;
   for(int i=0;i<array.length();i++)redact(array.opt(i));
  }
 }
}
