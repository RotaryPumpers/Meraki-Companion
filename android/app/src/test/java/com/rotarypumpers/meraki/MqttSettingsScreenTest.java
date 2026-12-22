package com.rotarypumpers.meraki;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MqttSettingsScreenTest {
    private View find(View v,String text){
        if(v instanceof TextView&&((TextView)v).getText().toString().equals(text))return v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),text);if(x!=null)return x;}}
        return null;
    }
    @Test public void optInScreenAndRender()throws Exception{
        MqttSettingsActivity a=Robolectric.buildActivity(MqttSettingsActivity.class).setup().get();
        View root=a.findViewById(android.R.id.content);
        assertNotNull(find(root,"Home Assistant / MQTT"));
        assertNotNull(find(root,"Sharing is off."));
        assertNotNull(find(root,"Test connection"));assertNotNull(find(root,"Enable sharing"));
        assertFalse(find(root,"Stop sharing").isEnabled());
        ScrollView scroll=(ScrollView)((ViewGroup)root).getChildAt(0);
        View body=scroll.getChildAt(0);int w=790;
        body.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        body.layout(0,0,w,body.getMeasuredHeight());
        Bitmap b=Bitmap.createBitmap(w,body.getHeight(),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(b);canvas.drawColor(CompanionPalette.BACKGROUND);body.draw(canvas);
        File dir=new File(System.getProperty("companion.screenshot.dir"),"147");assertTrue(dir.isDirectory()||dir.mkdirs());
        try(FileOutputStream out=new FileOutputStream(new File(dir,"settings-mqtt-native.png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}
        b.recycle();a.finish();
    }
}
