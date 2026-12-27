package com.family.booktracker;

/** The running reading session as the notification sees it. Plain Java so it can be tested on its own. */
final class SesState {
    static final long IDLE_MS = 60L * 60_000L;
    String book = "", title = "", lang = "en";
    int page, from;
    long acc, t0, lastAct, ended;
    boolean run, changed;

    long elapsed(long now) { return run ? acc + Math.max(0, now - t0) : acc; }
    /** chronometer base: the moment the clock would have read 0:00 */
    long base(long now) { return now - elapsed(now); }
    boolean idle(long now) { return run && ended == 0 && now - Math.max(lastAct, t0) >= IDLE_MS - 60_000L; }

    void pause(long now) {
        if (ended != 0) return;
        if (run) { acc += Math.max(0, now - t0); run = false; } else { t0 = now; run = true; }
        lastAct = now; changed = true;
    }
    void nextPage(long now) { if (ended != 0) return; page++; lastAct = now; changed = true; }
    void end(long now) { if (ended != 0) return; if (run) { acc += Math.max(0, now - t0); run = false; } ended = now; changed = true; }
    void stillReading(long now) { if (ended != 0) return; lastAct = now; changed = true; }
    /** stop the clock at the last time a page was turned (or the clock was started/resumed) */
    void stopAtLastActivity() {
        if (ended != 0 || !run) return; long at = Math.max(lastAct, t0);
        acc += Math.max(0, at - t0); run = false; changed = true;
    }
    void endAtLastActivity() {
        if (ended != 0) return; long at = run ? Math.max(lastAct, t0) : Math.max(lastAct, 1);
        stopAtLastActivity(); ended = at; changed = true;
    }
    int minutes(long now) { return (int) Math.max(1, Math.round(elapsed(now) / 60000.0)); }
}
