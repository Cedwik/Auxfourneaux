package com.auxfourneaux.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/**
 * Minuteurs partagés avec le casque (AlfVRed) par le site : /api/minuteurs.
 *
 * Chaque minuteur du téléphone qui change est envoyé au site ; ceux qu'on arrête en sont retirés ;
 * la liste du site est relue et ce qui a changé sur le casque est appliqué ici (lancé, mis en pause,
 * arrêté, terminé). Chaque appareil fait sonner lui-même ses minuteurs : en enlevant le casque, le
 * téléphone prend le relais, y compris écran éteint.
 *
 * Rythme : toutes les 4 s quand l'appli est à l'écran ; sinon une alarme toutes les minutes pendant
 * deux heures après la dernière utilisation ou tant qu'un minuteur est partagé, et tous les quarts
 * d'heure le reste du temps (Android peut espacer davantage quand le téléphone dort).
 * Les durées voyagent en relatif (« dans » : ms restantes) : l'heure du téléphone importe peu.
 */
final class SharedTimers {
    private SharedTimers() { }

    /** Pendant qu'un minuteur partagé sonne ici : on relit vite, pour s'arrêter dès qu'on l'arrête ailleurs (PC, casque). */
    private static final long RINGING_MS = 5000;
    private static final long FG_MS = 4000, BG_ACTIVE_MS = 60_000, BG_IDLE_MS = 15 * 60_000, ACTIVE_FOR_MS = 2 * 3600_000L;
    /** Un minuteur du casque déjà terminé depuis plus longtemps ne fait plus sonner le téléphone. */
    private static final long RING_RECENT_MS = 10 * 60_000;

    /** Appelé (fil principal) quand des minuteurs ont changé à cause du casque. */
    static volatile Runnable onChange;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Context fgContext;
    private static final Runnable fgTick = new Runnable() {
        public void run() {
            if (fgContext == null) return;
            tickAsync(fgContext);
            main.postDelayed(this, FG_MS);
        }
    };

    private static final java.security.SecureRandom RND = new java.security.SecureRandom();

    /** 16 chiffres hexadécimaux au hasard (format accepté par le site). */
    static String newId() {
        byte[] b = new byte[8];
        RND.nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }

    private static boolean validId(String s) { return s != null && s.matches("[0-9a-z]{4,32}"); }

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("partage_minuteurs", 0); }

    // ---------- Appli à l'écran ----------

    static void foreground(Context c) {
        fgContext = c.getApplicationContext();
        p(c).edit().putLong("actif", System.currentTimeMillis()).apply();
        main.removeCallbacks(fgTick);
        main.post(fgTick);
    }

    static void background(Context c) {
        main.removeCallbacks(fgTick);
        fgContext = null;
        p(c).edit().putLong("actif", System.currentTimeMillis()).apply();
        tickAsync(c.getApplicationContext()); // envoie tout de suite ce qui vient de changer, puis programme l'alarme
    }

    /** Un minuteur vient de changer ici : on l'envoie sans attendre. */
    static void soon(Context c) {
        tickAsync(c.getApplicationContext());
    }

    // ---------- Événements venus de Timers ----------

    /** Arrêté (annulé) sur le téléphone : à retirer du site. */
    static synchronized void closed(Context c, String sid) {
        if (!validId(sid)) return;
        JSONArray a = arr(c, "fermes");
        a.put(sid);
        p(c).edit().putString("fermes", a.toString()).apply();
        soon(c);
    }

    /** Un minuteur partagé vient de sonner ici : le site le saura (« sonne ») jusqu'à l'arrêt. */
    static synchronized void ringing(Context c, long id, String sid, String label, long dur, boolean known, long maj) {
        JSONArray a = arr(c, "sonnes");
        try {
            a.put(new JSONObject().put("id", id).put("sid", sid).put("label", label).put("dur", dur)
                    .put("known", known).put("sent", false).put("maj", maj));
        } catch (Exception ignored) { }
        p(c).edit().putString("sonnes", a.toString()).apply();
        soon(c);
    }

    /** Sonnerie arrêtée ici : le minuteur est retiré du site (fromSite : c'est le casque qui l'a arrêté). */
    static synchronized void stopped(Context c, long id, boolean fromSite) {
        JSONArray a = arr(c, "sonnes"), keep = new JSONArray();
        String sid = null;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (o.optLong("id") == id) sid = o.optString("sid");
            else keep.put(o);
        }
        p(c).edit().putString("sonnes", keep.toString()).apply();
        if (!fromSite && validId(sid)) closed(c, sid);
    }

    private static JSONArray arr(Context c, String k) {
        try { return new JSONArray(p(c).getString(k, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    // ---------- Le tour d'échange avec le site ----------

    private static volatile boolean running, again;

    static void tickAsync(final Context c) {
        if (!Sync.configured(c)) return;
        new Thread(new Runnable() {
            public void run() { tick(c.getApplicationContext()); }
        }).start();
    }

    /** Un tour complet (fil de fond). Renvoie quand il est fini ; un seul tour à la fois. */
    static void tick(Context c) {
        synchronized (SharedTimers.class) {
            // un tour est déjà en cours : il en refera un à la fin (rien n'attend l'alarme suivante)
            if (running) { again = true; return; }
            running = true;
        }
        boolean any = false;
        try {
            for (int n = 0; n < 3; n++) {
                again = false;
                try { any = exchange(c); } catch (Exception ignored) { }
                if (!again) break;
            }
        } finally {
            running = false;
            scheduleBackground(c, any);
        }
    }

    private static final class R {
        String id, nom, etat, source; long duree, dans, reste, maj;
    }

    /** Vrai si au moins un minuteur est partagé (pour le rythme de l'alarme). */
    private static boolean exchange(Context c) throws Exception {
        if (!Sync.configured(c)) return false;
        // 1. Envoyer ce qui a changé ici
        for (Timers.T t : Timers.list(c)) {
            if (!validId(t.sid)) continue;
            String sig = t.signature();
            if (sig.equals(t.sig)) continue;
            long now = System.currentTimeMillis();
            JSONObject b = new JSONObject().put("nom", t.label).put("duree", t.dur / 1000)
                    .put("etat", t.paused() ? "pause" : "tourne")
                    .put("dans", t.paused() ? 0 : Math.max(0, t.end - now))
                    .put("reste", t.paused() ? t.left / 1000 : 0).put("source", "telephone");
            Sync.Http h = Sync.api(c, "POST", "/api/minuteurs/" + t.sid, b, 8192);
            if (h.status == 410) { Timers.cancel(c, t.id, true); notifyChange(); continue; } // arrêté sur le casque entre-temps
            long maj = 0;
            if (h.status == 200) maj = new JSONObject(new String(h.body, "UTF-8")).optLong("maj", 0);
            else if (h.status >= 500 || h.status == 401) return false; // site en difficulté ou session expirée : on réessaiera
            // (refusé, 400 ou 403 : inutile d'insister, on le note comme envoyé et l'échange continue)
            synchronized (Timers.class) {
                ArrayList<Timers.T> list = Timers.list(c);
                for (Timers.T x : list) if (x.id == t.id) { x.sig = sig; x.known = true; if (maj > x.maj) x.maj = maj; }
                Timers.save(c, list);
            }
        }
        // 2. Ce qui sonne ici
        JSONArray sonnes = arr(c, "sonnes");
        for (int i = 0; i < sonnes.length(); i++) {
            JSONObject o = sonnes.optJSONObject(i);
            if (o == null || o.optBoolean("sent") || !validId(o.optString("sid"))) continue;
            JSONObject b = new JSONObject().put("nom", o.optString("label")).put("duree", o.optLong("dur") / 1000)
                    .put("etat", "sonne").put("source", "telephone");
            Sync.Http h = Sync.api(c, "POST", "/api/minuteurs/" + o.optString("sid"), b, 8192);
            if (h.status == 410) {
                // déjà arrêté sur le casque : la sonnerie s'arrête ici aussi
                Timers.stopQuiet(c, o.optLong("id"));
                stopped(c, o.optLong("id"), true);
                notifyChange();
                continue;
            }
            if (h.status >= 500 || h.status == 401) return false;
            long maj = h.status == 200 ? new JSONObject(new String(h.body, "UTF-8")).optLong("maj", 0) : 0;
            markSonne(c, o.optLong("id"), maj);
        }
        // 3. Retirer du site ce qu'on a arrêté ici
        JSONArray fermes = arr(c, "fermes");
        HashSet<String> done = new HashSet<>();
        for (int i = 0; i < fermes.length(); i++) {
            String sid = fermes.optString(i);
            if (!validId(sid)) { done.add(sid); continue; }
            Sync.Http h = Sync.api(c, "DELETE", "/api/minuteurs/" + sid, null, 4096);
            if (h.status != 200) break;
            done.add(sid);
        }
        removeFermes(c, done);
        // 4. Relire le site
        Sync.Http h = Sync.api(c, "GET", "/api/minuteurs", null, 65536);
        if (h.status != 200) return false;
        JSONObject resp = new JSONObject(new String(h.body, "UTF-8"));
        JSONArray list = resp.optJSONArray("minuteurs");
        long srvNow = resp.optLong("maintenant", 0);
        HashMap<String, R> remote = new HashMap<>();
        for (int i = 0; list != null && i < list.length() && i < 30; i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null || !validId(o.optString("id"))) continue;
            R r = new R();
            r.id = o.optString("id");
            r.nom = clean(o.optString("nom", ""));
            r.etat = o.optString("etat", "");
            if (!r.etat.equals("tourne") && !r.etat.equals("pause") && !r.etat.equals("sonne")) continue;
            r.source = o.optString("source", "");
            r.duree = clamp(o.optLong("duree", 0), 0, 24 * 3600);
            r.dans = clamp(o.optLong("dans", 0), 0, 24 * 3600 * 1000L);
            r.reste = clamp(o.optLong("reste", 0), 0, 24 * 3600);
            r.maj = o.optLong("maj", 0);
            remote.put(r.id, r);
        }
        apply(c, remote, srvNow);
        return !remote.isEmpty();
    }

    private static long clamp(long v, long lo, long hi) { return Math.max(lo, Math.min(hi, v)); }

    private static String clean(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length() && b.length() < 80; i++) { char ch = s.charAt(i); if (!Character.isISOControl(ch)) b.append(ch); }
        String r = b.toString().trim();
        return r.isEmpty() ? "Minuteur" : r;
    }

    private static synchronized void markSonne(Context c, long id, long maj) {
        JSONArray a = arr(c, "sonnes");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("id") == id) try { o.put("sent", true).put("known", true).put("maj", Math.max(maj, o.optLong("maj"))); } catch (Exception ignored) { }
        }
        p(c).edit().putString("sonnes", a.toString()).apply();
    }

    private static synchronized void removeFermes(Context c, HashSet<String> done) {
        if (done.isEmpty()) return;
        JSONArray a = arr(c, "fermes"), keep = new JSONArray();
        for (int i = 0; i < a.length(); i++) if (!done.contains(a.optString(i))) keep.put(a.optString(i));
        p(c).edit().putString("fermes", keep.toString()).apply();
    }

    /** Applique ce qui a changé sur le casque. */
    private static void apply(Context c, HashMap<String, R> remote, long srvNow) {
        boolean changed = false;
        long now = System.currentTimeMillis();
        HashSet<String> here = new HashSet<>();
        HashSet<String> closing = new HashSet<>();
        JSONArray fermes = arr(c, "fermes");
        for (int i = 0; i < fermes.length(); i++) closing.add(fermes.optString(i));

        // minuteurs qui tournent ou sont en pause ici
        for (Timers.T t : Timers.list(c)) {
            if (!validId(t.sid)) continue;
            here.add(t.sid);
            R r = remote.get(t.sid);
            if (r == null) {
                // connu du site, plus là, pas changé ici depuis : arrêté sur le casque
                if (t.known && t.sig.equals(t.signature())) { Timers.cancel(c, t.id, true); changed = true; }
            } else if (r.maj > t.maj) {
                if (r.etat.equals("sonne")) {
                    Timers.fire(c, t.id); // terminé là-bas : il sonne ici aussi
                    markSonneById(c, t.sid, r.maj);
                } else if (r.etat.equals("pause")) {
                    Timers.applyShared(c, r.id, r.nom, r.duree * 1000, now, Math.max(1000, r.reste * 1000), r.maj);
                } else {
                    Timers.applyShared(c, r.id, r.nom, r.duree * 1000, now + r.dans, 0, r.maj);
                }
                changed = true;
            }
        }
        // minuteurs qui sonnent ici
        JSONArray sonnes = arr(c, "sonnes");
        for (int i = 0; i < sonnes.length(); i++) {
            JSONObject o = sonnes.optJSONObject(i);
            if (o == null) continue;
            String sid = o.optString("sid");
            here.add(sid);
            R r = remote.get(sid);
            boolean known = o.optBoolean("known") || o.optBoolean("sent");
            if (r == null && known) {
                // arrêté sur le casque : la sonnerie s'arrête ici
                Timers.stopQuiet(c, o.optLong("id"));
                stopped(c, o.optLong("id"), true);
                changed = true;
            } else if (r != null && r.maj > o.optLong("maj") && !r.etat.equals("sonne")) {
                // relancé ou remis à zéro sur le casque
                Timers.stopQuiet(c, o.optLong("id"));
                stopped(c, o.optLong("id"), true);
                if (r.etat.equals("pause")) Timers.addShared(c, r.id, r.nom, r.duree * 1000, now, Math.max(1000, r.reste * 1000), r.maj);
                else Timers.addShared(c, r.id, r.nom, r.duree * 1000, now + r.dans, 0, r.maj);
                changed = true;
            }
        }
        // nouveaux minuteurs du casque
        for (R r : remote.values()) {
            if (here.contains(r.id) || closing.contains(r.id)) continue;
            if (r.etat.equals("tourne") && r.dans > 0) Timers.addShared(c, r.id, r.nom, r.duree * 1000, now + r.dans, 0, r.maj);
            else if (r.etat.equals("pause")) Timers.addShared(c, r.id, r.nom, r.duree * 1000, now, Math.max(1000, r.reste * 1000), r.maj);
            else {
                // déjà terminé sur le casque (ou à zéro) : il sonne ici, s'il vient juste de finir
                long id = Store.nextId();
                synchronized (SharedTimers.class) {
                    JSONArray a = arr(c, "sonnes");
                    try {
                        a.put(new JSONObject().put("id", id).put("sid", r.id).put("label", r.nom).put("dur", r.duree * 1000)
                                .put("known", true).put("sent", true).put("maj", r.maj));
                    } catch (Exception ignored) { }
                    p(c).edit().putString("sonnes", a.toString()).apply();
                }
                // (heure du serveur contre heure du serveur : l'heure du téléphone n'entre pas en jeu)
                if (r.etat.equals("tourne") || srvNow - r.maj < RING_RECENT_MS) Timers.ringRemote(c, id, r.nom);
            }
            changed = true;
        }
        if (changed) notifyChange();
    }

    private static void notifyChange() {
        final Runnable cb = onChange;
        if (cb != null) main.post(cb);
    }

    private static synchronized void markSonneById(Context c, String sid, long maj) {
        JSONArray a = arr(c, "sonnes");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && sid.equals(o.optString("sid"))) try { o.put("sent", true).put("known", true).put("maj", maj); } catch (Exception ignored) { }
        }
        p(c).edit().putString("sonnes", a.toString()).apply();
    }

    // ---------- Alarme de fond ----------

    private static void scheduleBackground(Context c, boolean anyShared) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 77,
                new Intent(c, TimerReceiver.class).setAction(TimerReceiver.POLL),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (!Sync.configured(c)) { am.cancel(pi); return; }
        long now = System.currentTimeMillis();
        if (arr(c, "sonnes").length() > 0) {
            // une sonnerie en cours : relecture toutes les 5 s (alarme exacte si permise, comme les minuteurs)
            if (Timers.exactAllowed(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + RINGING_MS, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + RINGING_MS, pi);
            return;
        }
        boolean active = anyShared || now - p(c).getLong("actif", 0) < ACTIVE_FOR_MS || !Timers.list(c).isEmpty();
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + (active ? BG_ACTIVE_MS : BG_IDLE_MS), pi);
    }
}
