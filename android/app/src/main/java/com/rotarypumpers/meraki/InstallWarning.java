package com.rotarypumpers.meraki;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shown every time before machine software is installed. Install stays off until the owner ticks the box. */
final class InstallWarning {
 static final String TITLE="Before you install";
 static final String TEXT=
  "Companion is independent community software. It is not made, approved or supported by MerakiTech.\n\n"
  +"Installing changes how your machine's display starts. It does not change the controller firmware.\n\n"
  +"• Something can go wrong. The display may not start, and in the worst case the machine may not work until it is repaired (\"bricked\").\n"
  +"• It may affect your warranty or service from the seller or manufacturer.\n"
  +"• It requires display 1.1.1-70 and controller 5.1.4, with matching 120 V or 220 V mains readings. Setup checks these before installing.\n"
  +"• Keep the machine on and idle, and keep Companion open, until setup finishes.\n\n"
  +"A backup of the original startup is saved before anything changes, and Remove Companion puts it back. Recovery is not guaranteed.\n\n"
  +"You install at your own risk.";
 static final String ACCEPT="I understand the risks and want to install";
 private InstallWarning(){}
 static AlertDialog show(Activity a,Runnable install){
  float d=a.getResources().getDisplayMetrics().density;
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(Math.round(20*d),Math.round(4*d),Math.round(20*d),Math.round(4*d));
  TextView text=new TextView(a);text.setText(TEXT);text.setTextSize(15);text.setTextColor(CompanionPalette.TEXT);text.setTypeface(a.getResources().getFont(R.font.space_grotesk));box.addView(text);
  CheckBox accept=new CheckBox(a);accept.setText(ACCEPT);accept.setTextSize(15);accept.setTextColor(CompanionPalette.TEXT);accept.setTag("install_accept");
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=Math.round(10*d);box.addView(accept,lp);
  ScrollView scroll=new ScrollView(a);scroll.addView(box);
  AlertDialog dialog=LightDialogs.builder(a).setTitle(TITLE).setView(scroll).setNegativeButton("Cancel",null)
   .setPositiveButton("Install",(x,w)->{if(accept.isChecked())install.run();}).create();
  dialog.show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
  accept.setOnCheckedChangeListener((x,on)->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(on));
  return dialog;
 }
}
