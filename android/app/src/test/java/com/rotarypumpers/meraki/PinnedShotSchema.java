package com.rotarypumpers.meraki;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
/** Test-only validator for the keywords used by the pinned draft 2020-12 schema. */
final class PinnedShotSchema {
 static void validate(JSONObject record)throws Exception{
  try(InputStream in=PinnedShotSchema.class.getResourceAsStream("/merakiplus/merakiplus-shot-v1.schema.json")){
   if(in==null)throw new AssertionError("Schema missing");JSONObject schema=new JSONObject(new String(in.readAllBytes(),StandardCharsets.UTF_8));check(schema,schema,record,"$");
  }
 }
 static void require(boolean ok,String path){if(!ok)throw new AssertionError("Schema mismatch at "+path);}
 static boolean type(String t,Object v){switch(t){
  case "object":return v instanceof JSONObject;case "array":return v instanceof JSONArray;case "string":return v instanceof String;case "boolean":return v instanceof Boolean;case "null":return v==JSONObject.NULL;
  case "number":return v instanceof Number&&Double.isFinite(((Number)v).doubleValue());case "integer":return type("number",v)&&Math.floor(((Number)v).doubleValue())==((Number)v).doubleValue();default:throw new AssertionError("Unsupported type "+t);
 }}
 static List<String> keys(JSONObject o){List<String> keys=new ArrayList<>();o.keys().forEachRemaining(keys::add);return keys;}
 static boolean equal(Object a,Object b){return a instanceof Number&&b instanceof Number?((Number)a).doubleValue()==((Number)b).doubleValue():Objects.equals(a,b);}
 static void check(JSONObject root,JSONObject schema,Object v,String path)throws Exception{
  if(schema.has("$ref"))check(root,root.getJSONObject("$defs").getJSONObject(schema.getString("$ref").substring("#/$defs/".length())),v,path);
  Object t=schema.opt("type");if(t instanceof String)require(type((String)t,v),path);else if(t instanceof JSONArray){boolean ok=false;JSONArray a=(JSONArray)t;for(int i=0;i<a.length();i++)ok|=type(a.getString(i),v);require(ok,path);}
  if(schema.has("const"))require(equal(schema.get("const"),v),path);JSONArray e=schema.optJSONArray("enum");if(e!=null){boolean ok=false;for(int i=0;i<e.length();i++)ok|=equal(e.get(i),v);require(ok,path);}
  JSONArray one=schema.optJSONArray("oneOf");if(one!=null){int count=0;for(int i=0;i<one.length();i++)try{check(root,one.getJSONObject(i),v,path);count++;}catch(AssertionError ignored){}require(count==1,path);}
  if(v instanceof Number){double n=((Number)v).doubleValue();if(schema.has("minimum"))require(n>=schema.getDouble("minimum"),path);if(schema.has("maximum"))require(n<=schema.getDouble("maximum"),path);if(schema.has("exclusiveMinimum"))require(n>schema.getDouble("exclusiveMinimum"),path);}
  if(v instanceof String){String s=(String)v;if(schema.has("minLength"))require(s.length()>=schema.getInt("minLength"),path);if(schema.has("pattern"))require(java.util.regex.Pattern.compile(schema.getString("pattern")).matcher(s).find(),path);
   switch(schema.optString("format")){case "uuid":require(UUID.fromString(s).toString().equalsIgnoreCase(s),path);break;case "date-time":OffsetDateTime.parse(s);break;case "date":LocalDate.parse(s);break;default:break;}}
  if(v instanceof JSONArray){JSONArray a=(JSONArray)v;if(schema.has("minItems"))require(a.length()>=schema.getInt("minItems"),path);JSONObject items=schema.optJSONObject("items");if(items!=null)for(int i=0;i<a.length();i++)check(root,items,a.get(i),path+"["+i+"]");}
  if(v instanceof JSONObject){JSONObject o=(JSONObject)v;JSONArray r=schema.optJSONArray("required");if(r!=null)for(int i=0;i<r.length();i++)require(o.has(r.getString(i)),path+"."+r.getString(i));JSONObject dep=schema.optJSONObject("dependentRequired");if(dep!=null)for(String key:keys(dep))if(o.has(key)){JSONArray needed=dep.getJSONArray(key);for(int i=0;i<needed.length();i++)require(o.has(needed.getString(i)),path+"."+needed.getString(i));}
   JSONObject props=schema.optJSONObject("properties");if(props!=null)for(String key:keys(props))if(o.has(key))check(root,props.getJSONObject(key),o.get(key),path+"."+key);
  }
 }
}
