package com.rotarypumpers.meraki.core;

/** Display-only settled dose. Never controls the machine or locks navigation. */
public final class GrindHold {
    public static final long MAX_AGE_MS=5*60*1000L;
    private double weight=Double.NaN, seconds=Double.NaN;
    private long observed;
    public void observe(double weight,double seconds,long now){
        if(Double.isFinite(weight)){this.weight=weight;this.seconds=seconds;observed=now;}
    }
    public boolean valid(long now){return Double.isFinite(weight)&&now>=observed&&now-observed<MAX_AGE_MS;}
    public double weight(){return weight;}
    public double seconds(){return seconds;}
    public void clear(){weight=seconds=Double.NaN;observed=0;}
}
