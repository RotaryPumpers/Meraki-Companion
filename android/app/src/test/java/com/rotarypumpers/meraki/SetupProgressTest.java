package com.rotarypumpers.meraki;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class SetupProgressTest {
 @Test public void successfulInstallEmitsEveryMilestoneInOrder() throws Exception {
  List<SetupProgress> steps=new ArrayList<>();
  PhoneSetupEngineTest.Machine machine=new PhoneSetupEngineTest.Machine("ok");
  PhoneSetupEngineTest.Services services=new PhoneSetupEngineTest.Services("ok"){
   @Override public void progress(String message){
    SetupProgress step=SetupProgress.fromMessage(message);
    if(step==null){assertEquals("Checking that the machine is idle",message);return;}
    steps.add(step);
   }
  };
  PhoneSetupEngine.install(machine,services,"192.168.1.79",PhoneSetupEngine.check(machine)
   .withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),PhoneSetupEngineTest.NONCE);
  assertArrayEquals(SetupProgress.values(),steps.toArray(new SetupProgress[0]));
 }
 @Test public void backupFailureDoesNotShowLaterSteps() throws Exception {
  List<SetupProgress> steps=new ArrayList<>();
  PhoneSetupEngineTest.Machine machine=new PhoneSetupEngineTest.Machine("ok");
  PhoneSetupEngineTest.Services services=new PhoneSetupEngineTest.Services("backup"){
   @Override public void progress(String message){steps.add(SetupProgress.fromMessage(message));}
  };
  try{
   PhoneSetupEngine.install(machine,services,"192.168.1.79",PhoneSetupEngine.check(machine)
    .withElectrical(new PhoneSetupEngine.Electrical("V5.1.4",120,122,60)),PhoneSetupEngineTest.NONCE);
   fail("Backup should fail");
  }catch(java.io.IOException expected){}
  assertEquals(java.util.Arrays.asList(SetupProgress.CHECK,SetupProgress.BACKUP),steps);
 }
}
