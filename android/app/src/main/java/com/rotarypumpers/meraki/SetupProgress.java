package com.rotarypumpers.meraki;

/** Display milestones emitted immediately before their corresponding work. */
enum SetupProgress {
 CHECK("Check", "Checking the machine"),
 BACKUP("Backup", "Saving and checking your private backup"),
 COPY("Copy", "Copying and checking setup tools"),
 INSTALL("Install", "Installing and checking Companion's service"),
 START("Start", "Starting Companion services"),
 PAIR("Pair", "Verifying and saving phone pairing"),
 CONFIRM("Confirm", "Confirming startup and pairing");
 final String label, message;
 SetupProgress(String label,String message){this.label=label;this.message=message;}
 static SetupProgress fromMessage(String message){
  for(SetupProgress step:values())if(step.message.equals(message))return step;
  return null;
 }
}
