package com.rotarypumpers.meraki;

import java.io.*;
import java.nio.file.*;
import org.junit.*;
import static org.junit.Assert.*;

public class RemovalArchiveTest {
 @Test public void verifyRealGoBackup()throws Exception{
  String path=System.getenv("RP_SIM_BACKUP");Assume.assumeNotNull(path);
  File file=new File(path);assertTrue(file.isFile());RemovalBackupReceiver.verifyArchive(file);
  byte[] bytes=Files.readAllBytes(file.toPath());bytes[bytes.length-5]^=0x40;
  Path corrupt=Files.createTempFile("rp-corrupt-",".gz");
  try{Files.write(corrupt,bytes);try{RemovalBackupReceiver.verifyArchive(corrupt.toFile());fail("Corrupt archive accepted");}catch(IOException expected){}}
  finally{Files.deleteIfExists(corrupt);}
 }
}
