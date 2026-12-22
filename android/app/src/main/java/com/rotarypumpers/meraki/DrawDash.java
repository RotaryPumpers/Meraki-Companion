package com.rotarypumpers.meraki;
import android.graphics.DashPathEffect;
/** Per-view dash effect, recreated only if its density changes. */
final class DrawDash {
 private final float on,off;private float density=Float.NaN;private DashPathEffect effect;
 DrawDash(float on,float off){this.on=on;this.off=off;}
 DashPathEffect at(float d){if(effect==null||density!=d){density=d;effect=new DashPathEffect(new float[]{on*d,off*d},0);}return effect;}
}
