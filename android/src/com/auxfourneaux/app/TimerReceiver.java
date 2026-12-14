package com.auxfourneaux.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Reçoit la fin d'un minuteur, l'arrêt de la sonnerie ou l'annulation. */
public class TimerReceiver extends BroadcastReceiver {
    static final String FIRE = "com.auxfourneaux.app.TIMER_FIRE",
            STOP = "com.auxfourneaux.app.TIMER_STOP",
            CANCEL = "com.auxfourneaux.app.TIMER_CANCEL",
            PAUSE = "com.auxfourneaux.app.TIMER_PAUSE",
            RESUME = "com.auxfourneaux.app.TIMER_RESUME",
            STIR = "com.auxfourneaux.app.TIMER_STIR",
            POLL = "com.auxfourneaux.app.TIMER_POLL";

    @Override
    public void onReceive(final Context c, Intent i) {
        if (POLL.equals(i.getAction())) {
            // minuteurs partagés avec le casque : un tour d'échange avec le site, hors du fil principal
            final PendingResult pr = goAsync();
            new Thread(new Runnable() {
                public void run() {
                    try { SharedTimers.tick(c.getApplicationContext()); } finally { pr.finish(); }
                }
            }).start();
            return;
        }
        long id = i.getLongExtra("id", -1);
        if (id < 0) return;
        if (FIRE.equals(i.getAction())) Timers.fire(c, id);
        else if (STOP.equals(i.getAction())) Timers.stop(c, id);
        else if (CANCEL.equals(i.getAction())) Timers.cancel(c, id);
        else if (PAUSE.equals(i.getAction())) Timers.pause(c, id);
        else if (RESUME.equals(i.getAction())) Timers.resume(c, id);
        else if (STIR.equals(i.getAction())) Timers.stir(c, id);
    }
}
