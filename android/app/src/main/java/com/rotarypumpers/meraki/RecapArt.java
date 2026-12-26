package com.rotarypumpers.meraki;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.*;
import com.rotarypumpers.meraki.RecapStats.Card;

/** Responsive story illustrations, based on the owner's v2 drawing. The share image uses the same renderer. */
final class RecapArt {
 private static final int DARK=0xff113c30,DEEP=0xff0d2e23,GREEN=0xff11604b,CREAM=0xfff5f0e5,ORANGE=0xffb45613,PEACH=0xfff7e2d4,PALE=0xffeef2ef,INK=0xff172c24,GOLD=0xfff3a66c,WHITE=0xfffdfdfa,MUTED=0xffabc7bb,LIGHT=0xff80b39d,BROWN=0xff492619;
 private static final int[] DOT={LIGHT,GREEN,ORANGE},SHADES={0xffedcdb8,0xffe8aa83,0xffcf782e,0xffa34d17};
 private final RecapStats s;private final Paint p=new Paint(3);private final TextPaint tp=new TextPaint(3);private final Path path=new Path();private final RectF rect=new RectF();private final DashPathEffect dash=new DashPathEffect(new float[]{12,9},0);private final Typeface regular,bold;
 private Canvas c;private float h,a,phase;private Bitmap signatureBitmap;private int signatureHeight,signatureDrawn;private float[] signatureScale;private final Map<YearMonth,Integer> monthColors=new HashMap<>();
 RecapArt(Context ctx,RecapStats stats){s=stats;regular=ctx.getResources().getFont(R.font.space_grotesk);bold=Typeface.create(regular,Typeface.BOLD);for(int i=0;i<s.monthData.size();i++)monthColors.put(s.monthData.get(i).month(),DOT[i%DOT.length]);}
 private void color(int v){p.setColor(v);p.setStyle(Paint.Style.FILL);p.setPathEffect(null);}
 private void box(float x,float y,float w,float hh,float r,int col){if(w<=0||hh<=0)return;color(col);rect.set(x,y,x+w,y+hh);c.drawRoundRect(rect,r,r,p);}
 private void line(float x,float y,float xx,float yy,int col,float width){color(col);p.setStrokeWidth(width);p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(x,y,xx,yy,p);}
 private void circle(float x,float y,float r,int col){color(col);c.drawCircle(x,y,Math.max(0,r),p);}
 private void outline(float x,float y,float w,float hh,float r,int col,float stroke){color(col);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(stroke);rect.set(x,y,x+w,y+hh);c.drawRoundRect(rect,r,r,p);p.setStyle(Paint.Style.FILL);}
 private void oval(float x,float y,float w,float hh,int col){color(col);rect.set(x,y,x+w,y+hh);c.drawOval(rect,p);}
 private float text(String t,float x,float y,float size,int col,boolean strong,float width){if(t==null||t.isEmpty())return y;tp.setColor(col);tp.setTypeface(strong?bold:regular);tp.setTextSize(size);
  StaticLayout layout=balancedLayout(t,width,false);c.save();c.translate(x,y);layout.draw(c);c.restore();return y+layout.getHeight();}
 /** Keep the last two words together when a natural wrap strands the final word. */
 static StaticLayout balancedLayout(String t,TextPaint paint,float width,boolean center){
  Layout.Alignment alignment=center?Layout.Alignment.ALIGN_CENTER:Layout.Alignment.ALIGN_NORMAL;
  int w=Math.max(1,(int)width);
  StaticLayout l=StaticLayout.Builder.obtain(t,0,t.length(),paint,w).setIncludePad(false).setAlignment(alignment).build();
  if(l.getLineCount()>1){
   int last=l.getLineStart(l.getLineCount()-1);
   String tail=t.substring(last).trim();
   int space=t.lastIndexOf(' ');
   if(!tail.isEmpty()&&!tail.contains(" ")&&space>=0&&space<last&&last>0&&t.charAt(last-1)!='\n'){
    String joined=t.substring(0,space)+'\u00a0'+t.substring(space+1);
    StaticLayout candidate=StaticLayout.Builder.obtain(joined,0,joined.length(),paint,w).setIncludePad(false).setAlignment(alignment).build();
    if(candidate.getLineCount()<=l.getLineCount()&&paint.measureText(joined.substring(joined.lastIndexOf(' ',space-1)+1))<=w)l=candidate;
   }
  }
  return l;
 }
 private StaticLayout balancedLayout(String t,float width,boolean center){return balancedLayout(t,tp,width,center);}
 // Explicit line breaks and one-word labels are intentional; natural one-word
 // lines in multiword copy should instead use a slightly smaller fit size.
 private static boolean strandedWord(StaticLayout layout){
  String t=layout.getText().toString();if(layout.getLineCount()<2||t.indexOf('\n')>=0)return false;
  for(int i=0;i<layout.getLineCount();i++){
   String line=t.substring(layout.getLineStart(i),layout.getLineEnd(i)).trim().replace('\u00a0',' ');
   if(!line.isEmpty()&&!line.contains(" "))return true;
  }
  return false;
 }
 private float fit(String t,float x,float y,float size,float min,int col,boolean strong,float width,int lines,boolean center){if(t==null||t.isEmpty())return y;tp.setColor(col);tp.setTypeface(strong?bold:regular);StaticLayout l;float sz=size;
  do{tp.setTextSize(sz);l=balancedLayout(t,width,center);if((l.getLineCount()<=lines&&!strandedWord(l))||sz<=min)break;sz-=3;}while(true);
  if(l.getLineCount()>lines)l=StaticLayout.Builder.obtain(t,0,t.length(),tp,Math.max(1,(int)width)).setIncludePad(false).setAlignment(center?Layout.Alignment.ALIGN_CENTER:Layout.Alignment.ALIGN_NORMAL).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build();
  c.save();c.translate(x,y);l.draw(c);c.restore();return y+l.getHeight();}
 private void label(String t,int col){fit(t,76,104,34,25,col,true,930,1,false);}
 private static String f(double x){return RecapComparisons.number(x);}
 private static String grind(double x){return com.rotarypumpers.meraki.core.GrindSteps.format(x);}
 private void tile(float x,float y,float w,float hh,String val,String caption,int bg,int fg){box(x,y,w,hh,39,bg);float end=fit(val,x+25,y+22,w<330?55:65,32,fg,true,w-50,2,false);fit(caption,x+25,Math.max(end+4,y+hh*.47f),30,21,fg,false,w-50,2,false);}
 private int bg(Card k){switch(k){case TOTALS:return CREAM;case COFFEE:return ORANGE;case SWEET_SPOT:return PALE;case CARE:return PEACH;case SHARE:return DEEP;default:return DARK;}}
 void draw(Canvas canvas,int width,int height,Card k,float anim,float progress,boolean interactive){draw(canvas,width,height,k,anim,progress,interactive,0);}
 void draw(Canvas canvas,int width,int height,Card k,float anim,float progress,boolean interactive,float loop){if(width<=0||height<=0)return;c=canvas;float scale=Math.min(width/1080f,height/1750f);h=height/scale;a=Math.max(0,Math.min(1,anim));phase=loop;c.drawColor(bg(k));c.save();c.translate((width-1080*scale)/2,0);c.scale(scale,scale);c.save();if(interactive&&a<1)c.translate((1-a)*38,0);
  switch(k){case INTRO:intro();break;case TOTALS:totals();break;case COFFEE:coffee();break;case SWEET_SPOT:dial();break;case SHOT:shot();break;case CARE:calendar();break;case SHARE:share(interactive);break;}
  c.restore();if(interactive){int ix=s.cards.indexOf(k),count=s.cards.size();float w=(880-(count-1)*12f)/count;int fg=k==Card.TOTALS||k==Card.SWEET_SPOT||k==Card.CARE?GREEN:CREAM;for(int i=0;i<count;i++){float x=76+i*(w+12);box(x,48,w,9,4,0x33888888);if(i<=ix)box(x,48,w*(i<ix?1:Math.max(.03f,progress)),9,4,fg);}line(996,36,1020,60,fg,5);line(1020,36,996,60,fg,5);}
  c.restore();}
 private void intro(){
  label("SINCE YOU FIRED UP YOUR MERAKI",GOLD);text(s.dateLine(),76,158,54,CREAM,true,930);
  float bottom=h-495,top=260,available=bottom-top,sc=Math.min(1.32f,available/680);c.save();c.translate(540-350*sc,top+(available-680*sc)/2);c.scale(sc,sc);
  // Original generic espresso appliance: abstract appliance, cup, steam and falling drops.
  box(32,20,636,402,51,0xff205a48);box(32,20,636,92,51,0xff286b56);box(420,151,182,110,22,DEEP);line(443,181,521,181,GOLD,11);line(443,211,574,211,MUTED,9);line(443,232,500,232,MUTED,7);
  box(155,273,180,51,18,DEEP);line(124,332,501,332,ORANGE,34);circle(548,332,48,LIGHT);circle(548,332,35,DARK);box(214,350,31,22,7,0xff8a5129);
  for(int i=0;i<3;i++){float droplet=(phase+i*.34f)%1;float y=378+droplet*95;oval(221,y,17,25,0xffc47b40);}
  for(int i=0;i<3;i++){float rise=phase*30;path.reset();float x=191+i*48;path.moveTo(x,504-rise);path.cubicTo(x-26,485-rise,x+28,469-rise,x,449-rise);color(0x99abc7bb);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(10);p.setStrokeCap(Paint.Cap.ROUND);c.drawPath(path,p);}
  color(CREAM);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(13);rect.set(289,513,371,586);c.drawOval(rect,p);p.setStyle(Paint.Style.FILL);path.reset();path.moveTo(151,500);path.lineTo(323,500);path.lineTo(302,610);path.lineTo(170,610);path.close();color(CREAM);c.drawPath(path,p);box(0,617,700,43,18,0xff286b56);box(48,660,604,38,12,0xff205a48);c.restore();
  fit("Your year\nto date",76,h-451,127,85,CREAM,true,930,2,false);text(s.shots+" shots. One machine. Let's see what you\u00a0made.",76,h-132,40,CREAM,false,930);}
 private void totals(){
  label("YOU PULLED",ORANGE);String count=Integer.toString(Math.round(s.shots*a));fit(count,76,156,230,120,GREEN,true,720,1,false);float afterCount=Math.min(740,76+tp.measureText(count)+35);text("shots",afterCount,290,70,INK,true,260);
  String sub=RecapV2.shotsPerDot(s.shots)==1?"Every dot is one shot.":"Each dot = 2 shots"+(s.shots%2==1?" (last dot = 1).":".");text(sub,76,405,40,INK,false,928);
  float tilesY=h-440,top=485,legendY=tilesY-45;int months=s.monthData.size(),legendCols=months>12?5:4,legendRows=(months+legendCols-1)/legendCols;legendY-=legendRows*46;float gridH=Math.max(100,legendY-top-25);
  int dots=s.dotMonths.size();int cols=Math.max(1,(int)Math.ceil(Math.sqrt(dots*928/gridH)));int rows=Math.max(1,(dots+cols-1)/cols);float step=Math.min(928f/cols,gridH/rows);float startX=76+(928-cols*step)/2+step/2,startY=top+(gridH-rows*step)/2+step/2;
  int visible=Math.min(dots,(int)Math.ceil(dots*a));for(int i=0;i<visible;i++){float bounce=Math.min(1,Math.max(.12f,(dots*a-i)*.8f));circle(startX+(i%cols)*step,startY+(i/cols)*step,step*.40f*bounce,monthColors.getOrDefault(s.dotMonths.get(i),LIGHT));}
  for(int i=0;i<months;i++){float x=76+(i%legendCols)*(928f/legendCols),y=legendY+(i/legendCols)*46;circle(x+10,y+16,10,DOT[i%3]);fit(RecapV2.monthName(s.monthData.get(i).month(),months>12),x+27,y,31,21,INK,false,928f/legendCols-30,1,false);}
  tile(76,tilesY,454,180,Double.isFinite(s.ground)?(s.groundEstimated||s.doseCount<s.shots?"≈ ":"")+f(s.ground*a/1000)+" kg":"—","coffee ground · "+RecapComparisons.ground(s.ground/1000),WHITE,ORANGE);
  tile(550,tilesY,454,180,f(s.yield*a/1000)+" L","espresso · "+RecapComparisons.espresso(s.yield/1000),WHITE,ORANGE);
  tile(76,tilesY+200,454,180,RecapComparisons.duration(s.seconds*a),"brewing · "+RecapComparisons.brewing(s.seconds),WHITE,ORANGE);
  tile(550,tilesY+200,454,180,Math.round(s.streak*a)+" days","longest streak",WHITE,ORANGE);
 }
 private void coffee(){
  label("YOUR #1 COFFEE",CREAM);RecapStats.Bean top=s.beans.get(0),second=s.beans.get(1);float by=235,bottom=h-490,space=bottom-by,sc=Math.min(1.54f,space/745);float drawY=by+(space-745*sc)/2;
  c.save();c.translate(540,drawY+370*sc);c.rotate((float)(Math.sin(phase*Math.PI*2)*2.3));c.scale(sc,sc);c.translate(-300,-370);
  path.reset();path.moveTo(95,40);path.lineTo(505,40);path.lineTo(554,690);path.quadTo(300,750,46,690);path.close();color(0xff342117);c.drawPath(path,p);box(90,40,420,74,7,0xff493022);for(int i=0;i<3;i++)line(100,55+i*20,500,55+i*20,0xff5e3b29,4);box(124,215,352,356,22,CREAM);
  String name=top.name();String brand=s.topBrand;if(!brand.isEmpty()&&!name.toLowerCase(Locale.US).contains(brand.toLowerCase(Locale.US)))name=brand+"\n"+name;
  float labelEnd=fit(name.toUpperCase(Locale.US),145,255,64,35,BROWN,true,310,3,true);line(165,Math.min(labelEnd+20,480),435,Math.min(labelEnd+20,480),ORANGE,5);
  if(!s.topRoast.isEmpty())fit(s.topRoast.toUpperCase(Locale.US),142,493,33,23,ORANGE,true,316,1,true);for(int i=0;i<3;i++)oval(240+45*i,545,30,16,BROWN);c.restore();
  c.save();c.translate(875,270);c.rotate(14);float stamp=Math.max(.15f,Math.min(1,a*1.6f));c.scale(stamp,stamp);circle(0,0,143,CREAM);fit(""+top.count(),-125,-77,93,70,ORANGE,true,250,1,true);fit("SHOTS",-115,27,38,32,ORANGE,true,230,1,true);c.restore();
  String full=top.name();if(!s.topBrand.isEmpty()&&!full.toLowerCase(Locale.US).contains(s.topBrand.toLowerCase(Locale.US)))full=s.topBrand+" "+full;
  float end=fit(full,76,h-465,93,42,CREAM,true,928,2,false);text(Math.round(100.0*top.count()/s.shots)+"% of your shots",76,Math.min(end+12,h-207),44,CREAM,false,928);
  box(76,h-147,928,88,28,0xffc16b2a);fit("#2  "+second.name(),104,h-125,37,26,CREAM,true,720,1,false);fit(""+second.count(),850,h-127,43,34,CREAM,true,120,1,true);
 }
 private int barColor(double time){double distance=RecapV2.targetDistance(time,s.dialTarget);if(!Double.isFinite(distance))return 0xffd18d56;if(distance==0)return GREEN;float t=(float)Math.min(1,distance/7);return blend(0xffd77b3c,0xffedb991,t);}
 private static int blend(int x,int y,float f){return Color.rgb(Math.round(Color.red(x)+(Color.red(y)-Color.red(x))*f),Math.round(Color.green(x)+(Color.green(y)-Color.green(x))*f),Math.round(Color.blue(x)+(Color.blue(y)-Color.blue(x))*f));}
 private void dial(){
  label("GETTING DIALED IN",ORANGE);float end=fit(s.dialHeadline,76,170,110,74,INK,true,930,3,false);text("Average shot time, month by month."+(s.dialTarget==null?"":" Green band is your recipe target."),76,end+15,40,INK,false,928);
  float y=Math.max(end+160,490),bottom=h-300;box(76,y,928,bottom-y,52,WHITE);float lx=208,rx=950,ty=y+130,by=bottom-110,chartH=by-ty;RecapV2.DialScale scale=RecapV2.dialScale(s.recentMonths,s.dialTarget);line(lx,by,rx,by,0xffc4d5cc,3);fit(scale.label(),91,by-21,32,23,GREEN,false,110,1,false);
  int count=s.recentMonths.size();float slot=(rx-lx)/Math.max(1,count),bw=slot*.73f;
  for(int i=0;i<count;i++){RecapV2.Month m=s.recentMonths.get(i);float x=lx+i*slot+(slot-bw)/2,barH=(float)scale.fraction(m.average())*chartH*a;box(x,by-barH,bw,barH,27,barColor(m.average()));fit(f(m.average())+" s",x-10,by-barH-65,42,31,barColor(m.average()),true,bw+20,1,true);fit(RecapV2.monthName(m.month(),false),x,by+30,36,28,INK,false,bw,1,true);}
  // Target band deliberately drawn after the bars.
  if(s.dialTarget!=null){float hi=by-(float)scale.fraction(s.dialTarget.timeHi())*chartH,lo=by-(float)scale.fraction(s.dialTarget.timeLo())*chartH;box(lx,hi,rx-lx,Math.max(2,lo-hi),0,0x447bb29a);color(GREEN);p.setStrokeWidth(4);p.setPathEffect(dash);c.drawLine(lx,hi,rx,hi,p);c.drawLine(lx,lo,rx,lo,p);p.setPathEffect(null);fit("– – target "+grind(s.dialTarget.timeLo())+"–"+grind(s.dialTarget.timeHi())+" s",130,y+35,37,28,GREEN,true,820,1,false);}
  box(76,h-248,928,187,45,GREEN);fit(f(s.avgDose)+" g → "+f(s.avgYield)+" g",105,h-224,60,42,CREAM,true,655,1,false);fit("your usual shot · ratio 1 : "+(Double.isFinite(s.ratio)?String.format(Locale.US,"%.2f",s.ratio):"—"),105,h-139,35,26,CREAM,false,655,2,false);fit(grind(s.mostGrind),770,h-224,59,38,CREAM,true,195,1,true);fit("go-to grind",770,h-139,32,25,CREAM,false,195,1,true);
 }
 private float[] extent(List<RecapStats.Trace> traces,RecapStats.Trace extra){float mx=1,my=1;for(RecapStats.Trace t:traces)for(int i=0;i<t.xy().length;i+=2){mx=Math.max(mx,t.xy()[i]);my=Math.max(my,t.xy()[i+1]);}if(extra!=null)for(int i=0;i<extra.xy().length;i+=2){mx=Math.max(mx,extra.xy()[i]);my=Math.max(my,extra.xy()[i+1]);}return new float[]{mx,my};}
 private void curve(RecapStats.Trace t,float x,float y,float w,float hh,float[] ext,int col,float stroke,boolean dashed,boolean fill,float reveal){if(t==null||!t.present())return;float[] xy=t.xy();path.reset();for(int i=0;i<xy.length;i+=2){float px=x+xy[i]/ext[0]*w,py=y+hh-xy[i+1]/ext[1]*hh;if(i==0)path.moveTo(px,py);else path.lineTo(px,py);}c.save();c.clipRect(x-5,y-8,x+w*reveal+5,y+hh+8);
  if(fill){path.lineTo(x+xy[xy.length-2]/ext[0]*w,y+hh);path.lineTo(x+xy[0]/ext[0]*w,y+hh);path.close();color(0x33f3a66c);c.drawPath(path,p);path.reset();for(int i=0;i<xy.length;i+=2){float px=x+xy[i]/ext[0]*w,py=y+hh-xy[i+1]/ext[1]*hh;if(i==0)path.moveTo(px,py);else path.lineTo(px,py);}}
  color(col);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(stroke);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);p.setPathEffect(dashed?dash:null);c.drawPath(path,p);p.setPathEffect(null);p.setStyle(Paint.Style.FILL);c.restore();}
 private void star(float x,float y,float radius){c.save();c.translate(x,y);c.scale(Math.min(1,a*1.65f),Math.min(1,a*1.65f));circle(0,0,radius,GOLD);color(BROWN);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);p.setPathEffect(dash);c.drawCircle(0,0,radius-15,p);p.setPathEffect(null);path.reset();for(int i=0;i<10;i++){double theta=-Math.PI/2+i*Math.PI/5;float r=i%2==0?radius*.62f:radius*.25f;float xx=(float)Math.cos(theta)*r,yy=(float)Math.sin(theta)*r;if(i==0)path.moveTo(xx,yy);else path.lineTo(xx,yy);}path.close();color(DARK);c.drawPath(path,p);c.restore();}
 private void shot(){
  RecapStats.Highlight best=s.highlight;label("SHOT OF THE YEAR",GOLD);float end=fit(best.date().format(DateTimeFormatter.ofPattern("MMM d\nh:mm a",Locale.US)),76,160,108,80,CREAM,true,710,2,false);star(886,250,115);
  String info=(best.bean().isEmpty()?"":best.bean()+" · ")+(Double.isFinite(best.grind())?"grind "+grind(best.grind())+" · ":"")+(best.starred()?"you starred\u00a0it":"closest to recipe\u00a0targets");float infoEnd=fit(info,76,end+20,42,31,MUTED,false,930,3,false);
  float y=Math.max(infoEnd+90,480),bottom=h-325,hh=bottom-y-100,x=88,w=904;
  if(best.curve().present()){float[] ext=extent(Collections.singletonList(best.curve()),s.averageCurve);for(int i=0;i<=4;i++)line(x,y+i*hh/4,x+w,y+i*hh/4,0xff315a4b,3);curve(s.averageCurve,x,y,w,hh,ext,MUTED,5,true,false,a);curve(best.curve(),x,y,w,hh,ext,GOLD,9,false,true,a);
   float[] xy=best.curve().xy();if(a>=1){float ex=x+xy[xy.length-2]/ext[0]*w,ey=y+hh-xy[xy.length-1]/ext[1]*hh;circle(ex,ey,16,CREAM);circle(ex,ey,10,GOLD);fit(f(xy[xy.length-1])+" g in "+f(s.highlightTime)+" s",Math.max(x,ex-330),Math.max(y-55,ey-55),38,28,CREAM,true,330,1,false);
   if(Double.isFinite(s.firstDrops)){float dx=x+(float)s.firstDrops/ext[0]*w;float dy=y+hh-(float)RecapV2.weightAt(best.curve(),(float)s.firstDrops)/ext[1]*hh;if(Float.isFinite(dy)){line(dx,dy,dx,dy-110,MUTED,3);text("first drops",Math.min(dx+12,780),dy-111,31,MUTED,false,200);}}}
   text("— this shot      – – your average shot",x,bottom-67,33,MUTED,false,904);
  }else{box(192,y+hh*.30f,696,hh*.47f,76,0xff205a48);fit("No recorded weight curve",220,y+hh*.45f,57,39,CREAM,true,640,2,true);}
  float ty=h-242;tile(76,ty,294,184,f(best.flow()),"g/s flow",0xff194b3c,CREAM);tile(393,ty,294,184,f(best.boiler())+"°","boiler at start",0xff194b3c,CREAM);tile(710,ty,294,184,RecapV2.delta(s.highlightTime,s.avgTime),"vs your average",0xff194b3c,CREAM);
 }
 private void calendar(){
  label("YOUR COFFEE CALENDAR",ORANGE);float end=fit(s.calendarHeadline,76,170,110,72,BROWN,true,930,3,false);
  RecapV2.CalendarStrip strip=RecapV2.calendarStrip(s.first,s.today);
  if(strip.truncated())end=text("Last 26 weeks",76,end+16,43,BROWN,true,928);
  float descEnd=text("Darker = more shots that day. Rings = backflush\u00a0days.",76,end+22,40,BROWN,false,928);
  float y=Math.max(descEnd+60,430),bottom=h-325;
  float startX=76,slot=928f/strip.columns(),labelHeight=78,gridY=y+labelHeight,gridBottom=bottom-112,row=(gridBottom-gridY)/7;
  // The partial first month and the next month can start in the same week.
  // In that case use two label rows without changing either week's column.
  List<RecapV2.CalendarMonth> labels=strip.labels();
  for(int i=0;i<labels.size();i++){
   RecapV2.CalendarMonth m=labels.get(i);int col=m.column();
   boolean sharedPrevious=i>0&&labels.get(i-1).column()==col;
   int next=strip.columns();for(int j=i+1;j<labels.size();j++)if(labels.get(j).column()>col){next=labels.get(j).column();break;}
   float width=(next-col)*slot-3;fit(RecapV2.monthName(m.month(),false),startX+col*slot,y+(sharedPrevious?36:0),34,15,BROWN,false,width,1,false);
  }
  int offset=(int)java.time.temporal.ChronoUnit.DAYS.between(s.first,strip.first()),count=s.calendar.size()-offset,visible=(int)Math.ceil(count*a);
  for(int i=0;i<visible;i++){
   RecapV2.Day day=s.calendar.get(offset+i);int column=strip.column(day.date());
   float gx=slot*.08f,gy=Math.min(row*.08f,slot*.12f),xx=startX+column*slot+gx,yy=gridY+(day.date().getDayOfWeek().getValue()-1)*row+gy;
   float cw=slot-2*gx,ch=row-2*gy,r=Math.min(18,cw*.17f);box(xx,yy,cw,ch,r,SHADES[day.shade()]);
   if(day.backflush())outline(xx,yy,cw,ch,r,GREEN,Math.min(6,Math.max(1,slot*.075f)));
  }
  float ly=bottom-81;text("less",76,ly,36,BROWN,false,100);for(int i=0;i<4;i++)box(165+48*i,ly+3,38,38,8,SHADES[i]);text("more",365,ly,36,BROWN,false,150);outline(560,ly+2,42,42,9,GREEN,5);text("backflush",620,ly,36,BROWN,false,350);
  float ty=h-242;tile(76,ty,294,184,s.backflushes<0?"—":""+s.backflushes,"backflushes",WHITE,ORANGE);tile(393,ty,294,184,s.earliest==null?"—":s.earliest.format(DateTimeFormatter.ofPattern("h:mm a",Locale.US)),"earliest shot",WHITE,ORANGE);tile(710,ty,294,184,s.favouriteDay==null?"—":s.favouriteDay.getDisplayName(TextStyle.FULL,Locale.US),"busiest day",WHITE,ORANGE);
 }
 private void signature(float x,float y,float w,float bottom,RecapStats.Trace best){
  int height=Math.max(1,Math.round(bottom-y));int visible=Math.min(s.signature.size(),(int)Math.ceil(a*s.signature.size()));if(signatureBitmap==null||signatureHeight!=height||visible<signatureDrawn){release();signatureHeight=height;signatureBitmap=Bitmap.createBitmap(Math.round(w)+16,height+16,Bitmap.Config.ARGB_8888);signatureScale=extent(s.signature,best);signatureDrawn=0;}
  Canvas original=c;c=new Canvas(signatureBitmap);for(int i=signatureDrawn;i<visible;i++){RecapStats.Trace tr=s.signature.get(i);curve(tr,8,8,w,height,signatureScale,0x32f3a66c,2.8f,false,false,1);float[] xy=tr.xy();circle(8+xy[xy.length-2]/signatureScale[0]*w,8+height-xy[xy.length-1]/signatureScale[1]*height,4,0x9bf3a66c);}signatureDrawn=visible;c=original;color(WHITE);c.drawBitmap(signatureBitmap,x-8,y-8,p);
  if(a>=.8f&&best!=null&&best.present()){curve(best,x,y,w,height,signatureScale,WHITE,8,false,false,Math.min(1,(a-.8f)*5));if(a>=1){float[] xy=best.xy();float ex=x+xy[xy.length-2]/signatureScale[0]*w,ey=bottom-xy[xy.length-1]/signatureScale[1]*height;circle(ex,ey,12,WHITE);fit("shot of the year",Math.max(x,Math.min(ex-130,780)),Math.max(y-45,ey-45),32,27,WHITE,false,230,1,false);}}
 }
 void release(){if(signatureBitmap!=null){signatureBitmap.recycle();signatureBitmap=null;}signatureDrawn=0;}
 private void share(boolean interactive){
  RecapStats.ShareText t=s.shareText();label(("SINCE I FIRED UP MY MERAKI · "+s.dateLine()).toUpperCase(Locale.US),GOLD);text("I am",76,165,38,MUTED,false,930);float end=fit(t.title(),76,225,126,78,GOLD,true,930,2,false);end=fit(t.subline(),76,end+12,43,33,CREAM,false,930,3,false);
  float buttonY=interactive?h-239:h-78,row=buttonY-260,captionY=row-174,graphTop=Math.max(end+100,440),graphBottom=captionY-65;float gx=116,gw=868;line(gx,graphBottom,gx+gw,graphBottom,0xff476b59,3);text("↑ coffee in the cup",76,graphTop-55,34,MUTED,false,900);fit("time →",866,graphBottom+14,31,26,MUTED,false,140,1,false);
  if(!s.signature.isEmpty())signature(gx,graphTop,gw,graphBottom,s.signatureHighlight);else fit("No recorded weight curves yet.",100,graphTop+(graphBottom-graphTop)/2,50,36,MUTED,false,880,2,true);
  fit("Each line is one shot, from first drop to last. Where they pile up is where you live.",76,captionY,39,30,CREAM,false,928,3,false);
  line(76,row-24,1004,row-24,0xff41634f,3);String[] vals={t.shots(),t.ground(),t.topCoffee().isEmpty()?"—":t.topCoffee()},labels={"shots","coffee ground","top coffee"};for(int i=0;i<3;i++){float xx=76+i*317;float valEnd=fit(vals[i],xx,row,i==2?64:76,40,CREAM,true,295,2,false);fit(labels[i],xx,Math.max(row+102,valEnd+9),33,28,MUTED,false,295,1,false);}
  if(interactive){box(76,buttonY,928,120,60,GOLD);fit("Share my year",76,buttonY+35,46,41,DEEP,true,928,1,true);}fit(RecapShare.FOOTER,76,h-70,30,25,MUTED,false,928,1,true);
 }
}
