package com.rotarypumpers.meraki;

import org.junit.*;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.Assert.*;

public class RemovalToolStagerTest {
 private Path dir,tool;private Shell shell;private String oldHash,newHash;
 private final byte[] old="legacy tool".getBytes(), fresh=("#!/bin/sh\necho 'RP_SERVICE_RETURN_SELF_TEST_OK version="+RemovalWorkflow.VERSION+" device_access=no catalog_paths=157'\n").getBytes();
 static String sha(byte[] b)throws Exception{return LocalBundle.hex(MessageDigest.getInstance("SHA-256").digest(b));}
 static class Shell implements PhoneSetupEngine.Shell {
  final Path bin;Shell(Path b){bin=b;}
  public String command(String c)throws Exception{
   ProcessBuilder p=new ProcessBuilder("/bin/sh","-c",c).redirectErrorStream(true);
   p.environment().put("PATH",bin+":"+System.getenv("PATH"));
   Process proc=p.start();String out=new String(proc.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
   proc.waitFor();return out.trim();
  }
  public void close(){}
 }
 @Before public void setup()throws Exception{
  Assume.assumeTrue(new File("/usr/bin/shasum").isFile());
  dir=Files.createTempDirectory(Paths.get("/tmp"),"rp-tool-test-");tool=dir.resolve("tool");
  Path bin=Files.createDirectory(dir.resolve("bin")),sum=bin.resolve("sha256sum");
  Files.write(sum,"#!/bin/sh\nexec /usr/bin/shasum -a 256 \"$@\"\n".getBytes());sum.toFile().setExecutable(true);
  shell=new Shell(bin);oldHash=sha(old);newHash=sha(fresh);
 }
 private RemovalToolStager stager(){return new RemovalToolStager(shell,tool.toString(),newHash,new HashSet<>(Arrays.asList(oldHash,newHash)));}
 private void download(String path)throws Exception{Files.write(Paths.get(path),fresh);}
 private void noStages()throws Exception{try(Stream<Path> s=Files.list(dir)){assertFalse(s.anyMatch(p->p.getFileName().toString().startsWith("tool-stage-")));}}
 @After public void cleanup()throws Exception{
  if(dir==null)return;try(Stream<Path> s=Files.walk(dir)){for(Path p:(Iterable<Path>)s.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}
 }
 @Test public void firstRunWithoutAnyTemporaryTool()throws Exception{
  assertFalse(Files.exists(tool));
  try(RemovalToolStager s=stager()){
   s.stage(this::download);assertArrayEquals(fresh,Files.readAllBytes(tool));noStages();
  }
  assertFalse(Files.exists(tool));
 }
 @Test public void danglingSymlinkIsNeverTreatedAsAbsent()throws Exception{
  Files.createSymbolicLink(tool,dir.resolve("missing"));
  try(RemovalToolStager s=stager()){
   try{s.stage(this::download);fail();}catch(IOException expected){}
  }
  assertTrue(Files.isSymbolicLink(tool));noStages();
 }
 @Test public void replacesLegacyAndCleansUp()throws Exception{
  Files.write(tool,old);
  try(RemovalToolStager s=stager()){s.stage(this::download);assertArrayEquals(fresh,Files.readAllBytes(tool));noStages();}
  assertFalse(Files.exists(tool));
 }
 @Test public void reusesCurrentWithoutDownload()throws Exception{
  Files.write(tool,fresh);tool.toFile().setExecutable(true);
  try(RemovalToolStager s=stager()){s.stage(p->{throw new AssertionError("unexpected download");});}
  assertFalse(Files.exists(tool));
 }
 @Test public void unknownAndSymlinkAreRetained()throws Exception{
  Files.write(tool,"unknown".getBytes());
  try(RemovalToolStager s=stager()){try{s.stage(this::download);fail();}catch(IOException expected){}}
  assertTrue(Files.exists(tool));Files.delete(tool);
  Path other=dir.resolve("other");Files.write(other,old);Files.createSymbolicLink(tool,other);
  try(RemovalToolStager s=stager()){try{s.stage(this::download);fail();}catch(IOException expected){}}
  assertTrue(Files.isSymbolicLink(tool));assertArrayEquals(old,Files.readAllBytes(other));
 }
 @Test public void failedDownloadCleansPartialAndRecognizedLegacy()throws Exception{
  Files.write(tool,old);
  try(RemovalToolStager s=stager()){
   try{s.stage(p->{Files.write(Paths.get(p),new byte[5]);throw new IOException("interrupted");});fail();}
   catch(IOException expected){}
  }
  assertFalse(Files.exists(tool));noStages();
 }
 @Test public void corruptDownloadNeverPromoted()throws Exception{
  try(RemovalToolStager s=stager()){
   try{s.stage(p->Files.write(Paths.get(p),old));fail();}catch(IOException expected){}
  }
  assertFalse(Files.exists(tool));noStages();
 }
 @Test public void cleanupDoesNotDeleteReplacement()throws Exception{
  try(RemovalToolStager s=stager()){
   s.stage(this::download);Files.delete(tool);Files.write(tool,"replacement".getBytes());
  }
  assertEquals("replacement",new String(Files.readAllBytes(tool)));noStages();
 }
}
