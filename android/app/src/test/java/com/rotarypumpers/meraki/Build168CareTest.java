package com.rotarypumpers.meraki;

import org.json.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.time.Instant;
import static org.junit.Assert.*;

public class Build168CareTest {
 @Rule public TemporaryFolder folder=new TemporaryFolder();
 @Test public void moveRecalculatesBothJobsAndRetainsOriginalTime()throws Exception{
  MaintenanceStore s=new MaintenanceStore(folder.newFolder());
  String id=s.addGrinderClean();Instant at=Instant.now().minusSeconds(8*86400L);s.changeManualDate(id,at);
  assertEquals(at,CareDue.grinder(s.events(),Instant.now()).last());
  assertNull(CareDue.steam(s.events(),Instant.now()).last());
  s.moveManual(id,"steam_wand_soak",0,0,null,null);
  assertNull(CareDue.grinder(s.events(),Instant.now()).last());
  assertTrue(CareDue.steam(s.events(),Instant.now()).due());
  assertEquals(at,CareDue.steam(s.events(),Instant.now()).last());
  assertEquals(id,s.events().getJSONObject(0).getString("id"));
  s.changeManualDate(id,Instant.now());
  assertFalse(CareDue.steam(s.events(),Instant.now()).due());
  s.removeManual(id);assertNull(CareDue.steam(s.events(),Instant.now()).last());
 }
 @Test public void exactUndoDoesNotRemoveAnotherLog()throws Exception{
  MaintenanceStore s=new MaintenanceStore(folder.newFolder());
  String first=s.addGrinderClean(),second=s.addGrinderClean();
  s.removeManual(first);
  assertEquals(1,s.events().length());assertEquals(second,s.events().getJSONObject(0).getString("id"));
 }
 @Test public void backupsKeepEditsAndDeletionsEvenWhenMergedWithOlderCopy()throws Exception{
  java.io.File dir=folder.newFolder();MaintenanceStore s=new MaintenanceStore(dir);
  String id=s.addGrinderClean(),deleted=s.addDescale();JSONObject before=s.portable();
  Instant at=Instant.now().minusSeconds(86400);s.moveManual(id,"water",0,3.785,"distilled_minerals","Minerals");s.changeManualDate(id,at);s.removeManual(deleted);
  JSONObject backup=JournalBackup.export(dir,new JSONArray(),new UsageTotals(dir),s,new JSONObject(),null);
  JournalBackup.validate(backup);
  java.io.File dst=folder.newFolder();MaintenanceStore restored=new MaintenanceStore(dst);
  restored.restorePortable(before);JournalBackup.restoreLibrary(dst,restored,backup);restored.restorePortable(before);
  assertEquals(1,restored.events().length());
  JSONObject row=restored.events().getJSONObject(0);assertEquals("water",row.getString("kind"));assertEquals(at.toString(),row.getString("utc"));assertEquals(id,row.getString("id"));
  assertEquals(at,CareDue.water(restored.events(),Instant.now()).last());
  assertNull(CareDue.grinder(restored.events(),Instant.now()).last());
  assertEquals(1,new MaintenanceStore(dst).events().length());
 }
 @Test public void machineEventsCannotBeEditedOrDeleted()throws Exception{
  MaintenanceStore s=new MaintenanceStore(folder.newFolder());s.logSession("steam",2,0,Instant.now());s.logDetectedBackflush(2);
  for(int i=0;i<s.events().length();i++){
   JSONObject event=s.events().getJSONObject(i);assertFalse(MaintenanceStore.editable(event));String id=event.getString("id");
   assertThrows(java.io.IOException.class,()->s.removeManual(id));
   assertThrows(java.io.IOException.class,()->s.moveManual(id,"descale",0,0,null,null));
   assertThrows(java.io.IOException.class,()->s.changeManualDate(id,Instant.now()));
  }
  assertEquals(2,s.events().length());
 }
 @Test public void movingRequiresValidJobSpecificDetails()throws Exception{
  MaintenanceStore s=new MaintenanceStore(folder.newFolder());String id=s.addDescale();
  assertThrows(java.io.IOException.class,()->s.moveManual(id,"backflush",0,0,null,null));
  assertThrows(java.io.IOException.class,()->s.moveManual(id,"water",0,0,"tap",""));
  assertEquals("descale",s.events().getJSONObject(0).getString("kind"));
  s.moveManual(id,"backflush",2,0,null,null);assertEquals(2,s.events().getJSONObject(0).getInt("cycles"));
 }
}
