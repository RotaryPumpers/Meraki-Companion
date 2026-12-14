package com.rotarypumpers.meraki.core;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class UpdateMenuTest {
    private static final String VERSION="0.4.71-beta.5.4";
    private UpdateNotice.Status notice(String release,String status){
        return new UpdateNotice.Status("1.1.1-70","","",status,"Old copy mentions Beta 5.3","",
                release,"","","","");
    }
    @Test public void subtitleComparesNumericBetaReleases(){
        assertEquals("Beta 5.4 · up to date",UpdateNotice.appStatus(notice("5.3","supported"),VERSION,true));
        assertEquals("Up to date",UpdateNotice.appStatus(notice("5.4","supported"),VERSION,false));
        assertEquals("Beta 5.5 available",UpdateNotice.appStatus(notice("5.5","supported"),VERSION,true));
        assertEquals("Beta 5.10 available",UpdateNotice.appStatus(notice("5.10","supported"),VERSION,true));
        assertEquals("Beta 5.4 · update status unknown",UpdateNotice.appStatus(null,VERSION,true));
    }
    @Test public void compatibilityUsesInstalledVersionAndMatchingDisplay(){
        assertEquals("Meraki display 1.1.1-70 · Works with Companion 5.4",
                UpdateNotice.displayStatus(notice("5.3","supported"),"1.1.1-70",VERSION,true));
        assertEquals("Meraki display 1.1.1-71 · Compatibility not checked",
                UpdateNotice.displayStatus(notice("5.4","supported"),"1.1.1-71",VERSION,false));
        assertEquals("Meraki display 1.1.1-70 · Being tested with Companion 5.5",
                UpdateNotice.displayStatus(notice("5.4","testing"),"1.1.1-70","0.4.72-beta.5.5",true));
    }
}
