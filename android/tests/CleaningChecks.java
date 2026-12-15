package com.rotarypumpers.meraki.core;

/** Replays a backflush pattern through Recorder and CleaningState. */
public final class CleaningChecks {
    private static int count;
    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        count++;
    }
    // Representative display 1.1.1-69 idle and cleaning-cycle registers.
    private static final int[] IDLE = {1,0,1,0,180,60,0,0,0,0,0,830,0,60,2,60,0,2500,0,0,0,0,0,360,0,640,0,0,0,0,0,0,0,2305,0,0,0,13,0,64660,957,957,668,0,20,0,0,1248,198,122,3319,3326,0,874,3190,857,1320,1,5,729,1072,60,100,100,2433,2785,0,120,871,1612,775,320,305,0,427,3327,0,0,0,0,13654,12590,13358,0,0,0,0,0,13654,12590,13358,0,0,0,0,0,0,0,0,0,0,0,0,14387,50,0,0,0,0,0,0,0};
    private static final int[] CLEAN_PUMP = {1,0,1,0,180,60,0,0,0,0,0,830,0,60,2,60,0,2500,0,0,1,0,0,360,0,640,0,0,0,0,0,0,0,4871,0,0,0,13,0,64661,959,959,672,0,20,0,0,1252,200,123,985,685,0,874,3190,857,1320,1,5,729,1072,60,100,100,2433,2785,0,120,872,1611,771,325,305,0,427,3327,0,0,0,0,13654,12590,13358,0,0,0,0,0,13654,12590,13358,0,0,0,0,0,0,0,0,0,0,0,0,14387,50,0,0,0,0,0,0,0};
    private static final int[] PREFS = {0,3,0,0,0,8,0,0,0,5,0,0,0};
    private static int[] cleanIdle() { int[] r = IDLE.clone(); r[20] = 1; return r; }
    private static int[] brewAt(int weightTenths) { int[] r = IDLE.clone(); r[33] = 4871; r[39] = weightTenths & 0xffff; return r; }

    public static void main(String[] args) {
        final int[] starts = {0}, ends = {0}, saved = {0};
        Recorder recorder = new Recorder(new Recorder.Listener() {
            public void saved(Recorder.Shot s) { saved[0]++; }
            public void cleaning(boolean active, Sample at) { if (active) starts[0]++; else ends[0]++; }
        });
        CleaningState cleaning = new CleaningState();
        double t = 100;
        int done = 0;
        // Two pump pulses in one program, with 10 seconds of idle between pulses.
        java.util.List<int[]> rows = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) rows.add(IDLE);
        for (int cycle = 0; cycle < 2; cycle++) {
            for (int i = 0; i < 9; i++) rows.add(cleanIdle());
            for (int i = 0; i < 40; i++) rows.add(CLEAN_PUMP);
            for (int i = 0; i < 20; i++) rows.add(IDLE);
        }
        for (int i = 0; i < 200; i++) rows.add(IDLE); // 100 s settle
        int n = 0;
        for (int[] row : rows) {
            int[] r = row.clone();
            r[48] += n++ % 3; // real rows carry sensor noise; identical rows trip the freshness guard
            Sample s = new Sample(t, r, PREFS, "2026-12-02T15:24:00Z");
            recorder.accept(s); // before the fix this threw "Invalid scale reading at brew start"
            if (cleaning.accept(r, t)) done++;
            t += 0.5;
        }
        check(saved[0] == 0, "a cleaning cycle is never saved as a shot");
        check(starts[0] == 2 && ends[0] == 2, "recorder reports both cleaning cycles");
        check(done == 2, "two programs separated by ten idle seconds each count once");
        check(recorder.state == Recorder.State.READY, "recorder ready for a normal shot after cleaning");
        // A normal brew right after still starts recording.
        int[] brew = brewAt(0); brew[48] += 7;
        recorder.accept(new Sample(t, brew, PREFS, "2026-12-02T15:30:00Z"));
        check(recorder.state == Recorder.State.RECORDING, "normal brew still records after a backflush");
        // Tank removed is its own bit, separate from water low.
        int[] noTank = IDLE.clone(); noTank[36] = 0x8000;
        check(WaterLowState.tankMissing(noTank) && !WaterLowState.low(noTank), "tank removed is bit 0x8000, not water low");
        TankMissingState tank = new TankMissingState();
        check(tank.accept(IDLE) == 0 && tank.accept(noTank) == 1 && tank.accept(IDLE) == -1, "tank removed and replaced edges");
        System.out.println(count + " cleaning and water-tank checks passed");
    }
}
