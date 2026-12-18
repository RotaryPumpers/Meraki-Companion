package com.rotarypumpers.meraki.core;
import org.junit.Test;import static org.junit.Assert.*;import java.util.*;
/** The numbers shown right after grinding and brewing are the numbers that are saved. */
public class LiveValuesTest {
 private static Sample sample(double t,boolean grinding,boolean active,double dose,double cup){
  int[] r=new int[112];r[2]=1;r[4]=180;r[23]=360;r[37]=12;r[33]=grinding?0x40:active?4871:257;r[38]=(int)Math.round(dose*10);r[39]=(int)Math.round(cup*10);r[22]=active?1:0;r[41]=950+(int)(t*2)%5;r[49]=(int)(t*2)%7;
  return new Sample(t,r,new int[13],"2026-12-17T22:10:00Z");
 }
 @Test public void settledDoseAndStoppedClock(){
  List<Recorder.Shot> saved=new ArrayList<>();Recorder recorder=new Recorder(new Recorder.Listener(){public void saved(Recorder.Shot s){saved.add(s);}},.75);double t=0;
  for(int i=0;i<6;i++,t+=.5)recorder.accept(sample(t,false,false,0,0));
  for(int i=0;i<29;i++,t+=.5)recorder.accept(sample(t,true,false,17.2*i/28,0));
  assertTrue(Double.isNaN(recorder.settledDose()));
  for(int i=0;i<10;i++,t+=.5)recorder.accept(sample(t,false,false,17.5,0));
  assertEquals(17.5,recorder.settledDose(),1e-9);assertEquals(14.5,recorder.grindElapsed(),1e-9);
  for(int i=0;i<57;i++,t+=.5){recorder.accept(sample(t,false,true,17.5,36.0*i/56));assertTrue(Double.isNaN(recorder.stoppedSeconds()));}
  double clock=Double.NaN;
  for(int i=0;i<30&&saved.isEmpty();i++,t+=.5){recorder.accept(sample(t,false,false,17.5,36.4));if(saved.isEmpty()){if(i>0)assertEquals("the clock must stand still",clock,recorder.stoppedSeconds(),0);clock=recorder.stoppedSeconds();}}
  assertEquals(1,saved.size());assertEquals(saved.get(0).duration(),clock,1e-9);assertEquals(28.5,clock,1e-9);assertEquals(17.5,saved.get(0).grind.settledDose,1e-9);
 }
}
