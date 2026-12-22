package com.rotarypumpers.meraki;

import android.content.Context;
import android.graphics.*;
import android.util.TypedValue;
import android.view.View;

final class HeatGraph extends View {
 private final Path drawPath=new Path();

    private static final int MIN_C=20, MAX_C=130;
    private static final int[] TICKS={20,40,60,80,100,120,130};
    HeatTrace trace;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final String[] NAMES={"Brew boiler","Group head","Steam boiler"};
    private static final int[] COLORS={0xffaa4315,0xff00688b,0xff72439b};
    private final PathEffect[] styles;

    HeatGraph(Context context){
        super(context);
        styles=new PathEffect[]{null,new DashPathEffect(new float[]{dp(8),dp(4)},0),
                new DashPathEffect(new float[]{dp(2),dp(4)},0)};
        setContentDescription("Brew boiler, group head and steam boiler temperatures from power-on to Ready");
    }
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    private void labels(){
        pen.setPathEffect(null);pen.setStyle(Paint.Style.FILL);pen.setColor(0xff394a40);
        pen.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,12,getResources().getDisplayMetrics()));
    }
    private float line(){return pen.getFontSpacing()+dp(3);}
    @Override protected void onMeasure(int width,int height){
        labels();
        int desired=(int)Math.ceil(line()*6+Math.max(dp(146),line()*11)+dp(12));
        setMeasuredDimension(resolveSize((int)dp(280),width),resolveSize(desired,height));
    }
    private float temperatureY(double temperature,float top,float bottom){
        return bottom-(float)((temperature-MIN_C)/(MAX_C-MIN_C))*(bottom-top);
    }
    private void stroke(int n){
        pen.setColor(COLORS[n]);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(2));
        pen.setStrokeCap(Paint.Cap.ROUND);pen.setPathEffect(styles[n]);
    }
    @Override protected void onDraw(Canvas c){
        if(trace==null||trace.points.isEmpty())return;
        labels();
        float h=line(),y=-pen.ascent()+dp(2);
        for(int n=0;n<3;n++){
            stroke(n);c.drawLine(dp(2),y+pen.ascent()/3,dp(18),y+pen.ascent()/3,pen);
            labels();c.drawText(NAMES[n],dp(24),y,pen);y+=h;
        }
        float left=pen.measureText("130°")+dp(8),right=getWidth()-dp(5);
        float top=y+h/2,bottom=getHeight()-h-dp(5);
        if(right<=left || bottom<=top)return;
        for(int tick:TICKS){
            float at=temperatureY(tick,top,bottom);
            pen.setColor(0xffd6ded9);pen.setStrokeWidth(dp(1));c.drawLine(left,at,right,at,pen);
            labels();c.drawText(tick+"°",0,at-(pen.ascent()+pen.descent())/2,pen);
        }
        double end=Math.max(1,trace.elapsed()),first=trace.points.get(0)[0];
        if(Math.round(first)>0){
            float x=left+(float)(first/end)*(right-left);
            pen.setColor(0xffaebbb2);c.drawLine(x,top,x,bottom,pen);labels();
            String marker="Connected at "+Math.round(first)+" s";
            c.drawText(marker,Math.max(0,Math.min(x,right-pen.measureText(marker))),top-dp(5),pen);
        }
        c.save();c.clipRect(left,top,right+dp(2),bottom+dp(1));
        for(int n=0;n<3;n++){
            Path path=drawPath;path.rewind();boolean start=true;stroke(n);
            for(double[] p:trace.points){
                float x=left+(float)(p[0]/end)*(right-left);
                float at=temperatureY(p[n+1],top,bottom);
                if(start||p[4]!=0){path.moveTo(x,at);c.drawPoint(x,at,pen);}else path.lineTo(x,at);
                start=false;
            }
            c.drawPath(path,pen);
        }
        c.restore();labels();
        float baseline=getHeight()-pen.descent()-dp(2);
        String elapsed=Math.round(trace.elapsed())+" s";
        c.drawText("0 s",left,baseline,pen);
        c.drawText(elapsed,right-pen.measureText(elapsed),baseline,pen);
    }
}
