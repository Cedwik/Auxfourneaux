package com.auxfourneaux.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/** Minuteurs de cuisine : plusieurs en même temps, sonnerie jusqu'à l'arrêt. */
final class Timers {
    static final class T {
        long id; String label; long end;
        long left; // > 0 : en pause, avec ce temps restant (ms) ; end n'a alors plus de sens
        long dur; int stirs, stirDone; // durée totale (ms), remuages prévus, remuages déjà rappelés
        // partage avec le casque par le site (voir SharedTimers)
        String sid = "", sig = ""; long maj; boolean known;
        // recette d'où vient le minuteur (0 = aucune) : toucher le minuteur ou sa notification y ramène
        long rid; int step, serv;
        boolean paused() { return left > 0; }
        /** Ce qui compte pour le partage : s'il change, le minuteur est renvoyé au site. */
        String signature() { return label + "|" + dur / 1000 + "|" + (paused() ? "pause|" + left / 1000 : "tourne|" + end / 1000); }
        /** Heure du prochain remuage (les remuages sont répartis à intervalles égaux), 0 s'il n'y en a plus. */
        long nextStir() {
            if (stirDone >= stirs || dur <= 0) return 0;
            return end - dur + (stirDone + 1) * dur / (stirs + 1);
        }
    }

    private static final String CH_RUN = "minuteur_cours_ecran", CH_END = "minuteur_fin", CH_STIR = "minuteur_remuer";

    static synchronized ArrayList<T> list(Context c) {
        ArrayList<T> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences("timers", 0).getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                T t = new T();
                t.id = o.getLong("id");
                t.label = o.optString("label");
                t.end = o.getLong("end");
                t.left = o.optLong("left", 0);
                t.dur = o.optLong("dur", 0);
                t.stirs = o.optInt("stirs", 0);
                t.stirDone = o.optInt("stirDone", 0);
                t.sid = o.optString("sid", "");
                t.sig = o.optString("sig", "");
                t.maj = o.optLong("maj", 0);
                t.known = o.optBoolean("known", false);
                t.rid = o.optLong("rid", 0);
                t.step = o.optInt("step", 0);
                t.serv = o.optInt("serv", 0);
                out.add(t);
            }
        } catch (Exception ignored) { }
        return out;
    }

    static void save(Context c, ArrayList<T> list) {
        try {
            JSONArray a = new JSONArray();
            for (T t : list) a.put(new JSONObject().put("id", t.id).put("label", t.label).put("end", t.end).put("left", t.left)
                    .put("dur", t.dur).put("stirs", t.stirs).put("stirDone", t.stirDone)
                    .put("sid", t.sid).put("sig", t.sig).put("maj", t.maj).put("known", t.known)
                    .put("rid", t.rid).put("step", t.step).put("serv", t.serv));
            c.getSharedPreferences("timers", 0).edit().putString("list", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    static void start(Context c, String label, int secs) { start(c, label, secs, 0); }

    static void start(Context c, String label, int secs, int stirs) { start(c, label, secs, stirs, 0, 0, 0); }

    /** stirs : nombre de rappels « remuer » répartis pendant la cuisson ; rid, step, serv : recette, étape et parts d'origine. */
    static synchronized void start(Context c, String label, int secs, int stirs, long rid, int step, int serv) {
        T t = new T();
        t.rid = rid;
        t.step = step;
        t.serv = serv;
        t.id = Store.nextId();
        t.label = label;
        t.dur = secs * 1000L;
        t.end = System.currentTimeMillis() + t.dur;
        t.stirs = Math.max(0, stirs);
        t.sid = SharedTimers.newId();
        ArrayList<T> list = list(c);
        list.add(t);
        save(c, list);
        schedule(c, t);
        showRunning(c, t);
        SharedTimers.soon(c);
    }

    /** Minuteur venu du casque (ou du site) : créé ici tel qu'il est là-bas, sans être renvoyé. */
    static synchronized long addShared(Context c, String sid, String label, long durMs, long end, long left, long maj) {
        T t = new T();
        t.id = Store.nextId();
        t.label = label;
        t.dur = durMs;
        t.end = end;
        t.left = left;
        t.sid = sid;
        t.maj = maj;
        t.known = true;
        t.sig = t.signature();
        ArrayList<T> list = list(c);
        list.add(t);
        save(c, list);
        if (t.paused()) showPaused(c, t);
        else { schedule(c, t); showRunning(c, t); }
        return t.id;
    }

    /** Changement venu du casque pour un minuteur déjà ici : nouvelle fin, pause ou reprise. */
    static synchronized void applyShared(Context c, String sid, String label, long durMs, long end, long left, long maj) {
        ArrayList<T> list = list(c);
        for (T t : list) if (sid.equals(t.sid)) {
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(firePi(c, t.id));
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(stirPi(c, t.id));
            t.label = label;
            t.dur = durMs;
            t.end = end;
            t.left = left;
            t.maj = maj;
            t.known = true;
            t.sig = t.signature();
            save(c, list);
            if (t.paused()) showPaused(c, t);
            else { schedule(c, t); showRunning(c, t); }
            return;
        }
    }

    static void cancel(Context c, long id) { cancel(c, id, false); }

    /** fromSite : arrêté sur le casque, rien à retirer du site. */
    static synchronized void cancel(Context c, long id, boolean fromSite) {
        ArrayList<T> list = list(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == id) {
            T t = list.remove(i);
            // toujours noté, même pas encore envoyé : son premier envoi peut être en route
            if (!fromSite && !t.sid.isEmpty()) SharedTimers.closed(c, t.sid);
        }
        save(c, list);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(firePi(c, id));
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(stirPi(c, id));
        nm(c).cancel(notifId(id));
        nm(c).cancel(notifId(id) + 1);
    }

    /** Met en pause : on garde le temps restant, l'alarme est annulée. */
    static synchronized void pause(Context c, long id) {
        ArrayList<T> list = list(c);
        for (T t : list) if (t.id == id && !t.paused()) {
            t.left = Math.max(1000, t.end - System.currentTimeMillis());
            save(c, list);
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(firePi(c, id));
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(stirPi(c, id));
            showPaused(c, t);
            SharedTimers.soon(c);
            return;
        }
    }

    /** Reprend : la fin est recalculée à partir du temps restant. */
    static synchronized void resume(Context c, long id) {
        ArrayList<T> list = list(c);
        for (T t : list) if (t.id == id && t.paused()) {
            t.end = System.currentTimeMillis() + t.left;
            t.left = 0;
            save(c, list);
            schedule(c, t);
            showRunning(c, t);
            SharedTimers.soon(c);
            return;
        }
    }

    private static void schedule(Context c, T t) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = firePi(c, t.id);
        if (exactAllowed(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.end, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.end, pi);
        scheduleStir(c, t);
    }

    /** Programme seulement le prochain rappel « remuer » ; le suivant est programmé quand celui-ci sonne. */
    private static void scheduleStir(Context c, T t) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        long at = t.nextStir();
        if (at <= 0 || at >= t.end) { am.cancel(stirPi(c, t.id)); return; }
        PendingIntent pi = stirPi(c, t.id);
        if (exactAllowed(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    /** Rappel « remuer » : une courte sonnerie, puis on programme le suivant. */
    static synchronized void stir(Context c, long id) {
        ArrayList<T> list = list(c);
        for (T t : list) if (t.id == id) {
            long at = t.nextStir();
            if (t.paused() || at <= 0) return;
            if (at > System.currentTimeMillis() + 5000) { scheduleStir(c, t); return; } // alarme en avance : on la remet à l'heure
            long now = System.currentTimeMillis();
            do t.stirDone++; while (t.nextStir() > 0 && t.nextStir() <= now + 5000); // remuages manqués (téléphone en veille) : un seul rappel
            save(c, list);
            channels(c);
            PendingIntent open = openPi(c, t, 0);
            Notification n = new Notification.Builder(c, CH_STIR)
                    .setSmallIcon(R.drawable.ic_timer)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setContentTitle("Remuez : " + t.label)
                    .setContentText(t.stirDone + " sur " + t.stirs)
                    .setCategory(Notification.CATEGORY_REMINDER)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setTimeoutAfter(60000)
                    .build();
            nm(c).notify(notifId(id) + 1, n);
            scheduleStir(c, t);
            return;
        }
    }

    /** « 4:32 » */
    static String clock(long ms) {
        long s = (ms + 999) / 1000;
        return s >= 3600 ? String.format(Locale.FRANCE, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.FRANCE, "%d:%02d", s / 60, s % 60);
    }

    private static PendingIntent action(Context c, String act, long id, int slot) {
        return PendingIntent.getBroadcast(c, notifId(id) + slot,
                new Intent(c, TimerReceiver.class).setAction(act).putExtra("id", id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void showPaused(Context c, T t) {
        channels(c);
        PendingIntent open = openPi(c, t, 0);
        Notification n = new Notification.Builder(c, CH_RUN)
                .setSmallIcon(R.drawable.ic_timer)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentTitle(t.label)
                .setContentText("En pause, " + clock(t.left) + " restantes")
                .setShowWhen(false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Reprendre", action(c, TimerReceiver.RESUME, t.id, 3)).build())
                .addAction(new Notification.Action.Builder(null, "Annuler", action(c, TimerReceiver.CANCEL, t.id, 1)).build())
                .build();
        nm(c).notify(notifId(t.id), n);
    }

    /** Fin du minuteur : appelé par l'alarme, ou par le mode cuisine s'il est à l'écran. Une seule fois. */
    static synchronized void fire(Context c, long id) {
        T found = null;
        ArrayList<T> list = list(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == id) found = list.remove(i);
        if (found == null) return;
        if (found.paused()) { list.add(found); save(c, list); return; } // une alarme en retard ne fait pas sonner un minuteur en pause
        save(c, list);
        if (!found.sid.isEmpty()) SharedTimers.ringing(c, found.id, found.sid, found.label, found.dur, found.known, found.maj);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(firePi(c, id));
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(stirPi(c, id));
        nm(c).cancel(notifId(id) + 1);
        channels(c);
        PendingIntent stop = PendingIntent.getBroadcast(c, notifId(id),
                new Intent(c, TimerReceiver.class).setAction(TimerReceiver.STOP).putExtra("id", id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CH_END)
                .setSmallIcon(R.drawable.ic_timer)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentTitle("Minuteur terminé")
                .setContentText(found.rid > 0 ? found.label + " · toucher pour ouvrir la recette" : found.label)
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(found.rid > 0 ? openPi(c, found, id) : stop)
                .setDeleteIntent(stop)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(null, "Arrêter", stop).build())
                .build();
        n.flags |= Notification.FLAG_INSISTENT; // la sonnerie se répète jusqu'à ce qu'on l'arrête
        nm(c).notify(notifId(id), n);
    }

    /**
     * Ce qu'ouvre un toucher sur le minuteur : sa recette, en mode cuisine à l'étape du minuteur ;
     * sans recette, l'accueil. stopId > 0 : la sonnerie de ce minuteur s'arrête aussi.
     */
    static Intent openIntent(Context c, T t, long stopId) {
        if (t != null && t.rid > 0 && Store.find(c, t.rid) != null) {
            Intent i = new Intent(c, CookActivity.class).putExtra("id", t.rid).putExtra("page", t.step)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (t.serv > 0) i.putExtra("serv", t.serv);
            if (stopId > 0) i.putExtra("stopTimer", stopId);
            return i;
        }
        return new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static PendingIntent openPi(Context c, T t, long stopId) {
        // un code par minuteur : sinon toutes les notifications ouvriraient la même recette
        return PendingIntent.getActivity(c, notifId(t.id) + 3, openIntent(c, t, stopId),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Arrêt de la sonnerie : le minuteur est arrêté partout (retiré du site). */
    static void stop(Context c, long id) {
        nm(c).cancel(notifId(id));
        SharedTimers.stopped(c, id, false);
    }

    /** Prévenu (fil principal) quand une sonnerie est arrêtée ailleurs : l'écran cuisine ferme sa fenêtre. */
    interface Stopped { void stopped(long id); }
    static volatile Stopped onStopped;

    /** Arrêté sur le casque, le PC ou le site : on coupe seulement la sonnerie ici. */
    static void stopQuiet(Context c, final long id) {
        nm(c).cancel(notifId(id));
        final Stopped l = onStopped;
        if (l != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() { public void run() { l.stopped(id); } });
    }

    /** Sonnerie d'un minuteur terminé ailleurs (casque) que le téléphone ne connaissait pas. */
    static void ringRemote(Context c, long id, String label) {
        channels(c);
        PendingIntent stop = PendingIntent.getBroadcast(c, notifId(id),
                new Intent(c, TimerReceiver.class).setAction(TimerReceiver.STOP).putExtra("id", id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CH_END)
                .setSmallIcon(R.drawable.ic_timer)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentTitle("Minuteur terminé")
                .setContentText(label)
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(stop)
                .setDeleteIntent(stop)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(null, "Arrêter", stop).build())
                .build();
        n.flags |= Notification.FLAG_INSISTENT;
        nm(c).notify(notifId(id), n);
    }

    static boolean exactAllowed(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        return ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms();
    }

    private static void showRunning(Context c, T t) {
        channels(c);
        PendingIntent cancel = PendingIntent.getBroadcast(c, notifId(t.id) + 1,
                new Intent(c, TimerReceiver.class).setAction(TimerReceiver.CANCEL).putExtra("id", t.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = openPi(c, t, 0);
        String at = new SimpleDateFormat("HH:mm", Locale.FRANCE).format(new Date(t.end));
        Notification n = new Notification.Builder(c, CH_RUN)
                .setSmallIcon(R.drawable.ic_timer)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentTitle(t.label)
                .setContentText("Sonne à " + at)
                .setWhen(t.end)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Pause", action(c, TimerReceiver.PAUSE, t.id, 3)).build())
                .addAction(new Notification.Action.Builder(null, "Annuler", cancel).build())
                .build();
        nm(c).notify(notifId(t.id), n);
    }

    private static PendingIntent firePi(Context c, long id) {
        return PendingIntent.getBroadcast(c, notifId(id) + 2,
                new Intent(c, TimerReceiver.class).setAction(TimerReceiver.FIRE).putExtra("id", id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Même code de requête que firePi mais action différente : Android les distingue. */
    private static PendingIntent stirPi(Context c, long id) {
        return PendingIntent.getBroadcast(c, notifId(id) + 2,
                new Intent(c, TimerReceiver.class).setAction(TimerReceiver.STIR).putExtra("id", id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** id = millisecondes × 1000 + compteur : le compteur compte aussi (deux minuteurs reçus dans la même milliseconde). */
    private static int notifId(long id) { return (int) (((id / 1000) % 100000) * 1000 + id % 1000) * 4 + 1000; }

    private static NotificationManager nm(Context c) {
        return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private static void channels(Context c) {
        NotificationManager m = nm(c);
        m.deleteNotificationChannel("minuteur_cours"); // ancien canal « silencieux », masqué sur l'écran verrouillé
        // Importance normale mais sans son ni vibration : le minuteur reste visible sur l'écran verrouillé
        NotificationChannel run = new NotificationChannel(CH_RUN, "Minuteurs en cours", NotificationManager.IMPORTANCE_DEFAULT);
        run.setSound(null, null);
        run.enableVibration(false);
        run.setShowBadge(false);
        run.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        m.createNotificationChannel(run);
        NotificationChannel end = new NotificationChannel(CH_END, "Fin des minuteurs", NotificationManager.IMPORTANCE_HIGH);
        Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (sound == null) sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        end.setSound(sound, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        end.enableVibration(true);
        end.setVibrationPattern(new long[]{0, 600, 400, 600});
        end.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        m.createNotificationChannel(end);
        NotificationChannel stir = new NotificationChannel(CH_STIR, "Rappels pour remuer", NotificationManager.IMPORTANCE_HIGH);
        stir.enableVibration(true);
        stir.setVibrationPattern(new long[]{0, 300, 200, 300});
        stir.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        m.createNotificationChannel(stir);
    }
}
