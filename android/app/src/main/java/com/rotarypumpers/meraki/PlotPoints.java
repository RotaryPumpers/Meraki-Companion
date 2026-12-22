package com.rotarypumpers.meraki;
import java.util.ArrayList;
/** Reusable point storage grows only when a trace exceeds its previous maximum. */
final class PlotPoints {
 final ArrayList<double[]> points=new ArrayList<>();
 private final ArrayList<double[]> pool=new ArrayList<>();
 void clear(){points.clear();}
 void add(double x,double y){int i=points.size();if(i==pool.size())pool.add(new double[2]);double[] p=pool.get(i);p[0]=x;p[1]=y;points.add(p);}
}
