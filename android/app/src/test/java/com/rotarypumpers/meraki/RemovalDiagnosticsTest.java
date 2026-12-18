package com.rotarypumpers.meraki;
import org.junit.Test;
import static org.junit.Assert.*;
public class RemovalDiagnosticsTest {
 @Test public void requiresRootBeforeStaging()throws Exception{
  RemovalMachine.requireRoot("0");
  for(String uid:new String[]{"1000","unavailable",""}){
   try{RemovalMachine.requireRoot(uid);fail();}catch(java.io.IOException e){assertTrue(e.getMessage().contains("No files were staged"));}
  }
 }
 @Test public void preservesDisplayDiagnosticWithoutExposingOtherOutput(){
  String s=RemovalMachine.safeStop("RP_DISPLAY_DIAG {\"euid\":0,\"count\":0,\"processes\":[{\"pid\":\"773\",\"error\":\"readlink exe: permission denied\"}]}\nRP_SERVICE_RETURN_STOP exactly one supported display process required; counted 0");
  assertTrue(s.contains("773"));assertTrue(s.contains("permission denied"));assertTrue(s.contains("counted 0"));
 }
}
