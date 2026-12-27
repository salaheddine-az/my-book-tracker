package com.family.booktracker;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Buttons on the session notification, and the "still reading?" check. */
public class SessionReceiver extends BroadcastReceiver {
    static final String PAUSE = "bt.ses.PAUSE", PAGE = "bt.ses.PAGE", END = "bt.ses.END", IDLE = "bt.ses.IDLE",
        STILL = "bt.ses.STILL", STOP_AT = "bt.ses.STOP_AT", END_AT = "bt.ses.END_AT";

    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction(); if (a == null) return;
        SesState s = Session.load(c); if (s == null || s.ended != 0) { c.getSystemService(NotificationManager.class).cancel(Session.ID_IDLE); return; }
        long now = System.currentTimeMillis();
        switch (a) {
            case PAUSE: s.pause(now); break;
            case PAGE: s.nextPage(now); break;
            case END: s.end(now); break;
            case STILL: s.stillReading(now); break;
            case STOP_AT: s.stopAtLastActivity(); break;
            case END_AT: s.endAtLastActivity(); break;
            case IDLE: if (s.idle(now)) Session.showIdle(c, s); return;
            default: return;
        }
        c.getSystemService(NotificationManager.class).cancel(Session.ID_IDLE);
        Session.save(c, s);
        if (s.ended != 0) Session.showEnded(c, s); else { Session.show(c, s); Session.scheduleIdle(c, s); }
        Session.ping();
    }
}
