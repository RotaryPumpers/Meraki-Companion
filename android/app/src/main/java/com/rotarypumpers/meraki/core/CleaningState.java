package com.rotarypumpers.meraki.core;

/** Distinguishes pump pauses inside a program from idle time between programs. */
public final class CleaningState {
    private boolean program, pulse, pause;
    private int pulses;
    private double idleSince = Double.NaN;
    private double last = Double.NaN;

    public static boolean active(int[] registers) { return registers[20] != 0; }
    public boolean inProgram() { return program; }

    public boolean accept(int[] r, double time) {
        if (time <= last || time-last > 3) reset();
        last = time;
        boolean brew = r[22]==1 || (r[33]&0x1000)!=0;
        boolean ended=program && !Double.isNaN(idleSince) && time-idleSince>=3;
        if(ended)reset();
        if (!brew && !active(r)) {
            if (Double.isNaN(idleSince)) idleSince=time;
            if (time-idleSince < 3) return ended;
            boolean completed=program;
            reset();
            return ended || completed;
        }
        idleSince=Double.NaN;
        boolean pumping=r[33]==0x1307 && r[52]>=900;
        if (pumping && !pulse && (pulses==0 || pause)) {
            pulses++;
            pause=false;
        }
        if (r[33]==0x1101 || r[33]==0x3101) pause=true;
        pulse=pumping;
        program |= active(r) || pulses>=4;
        return ended;
    }

    private void reset() {
        program=false; pulse=false; pause=false; pulses=0; idleSince=Double.NaN;
    }
}
