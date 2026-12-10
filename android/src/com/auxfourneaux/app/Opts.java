package com.auxfourneaux.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Options réglables dans Paramètres (toutes activées par défaut) et système de mesure. */
final class Opts {
    static final String PAGE_TURN = "opt_page", HANDS = "opt_hands", VOICE = "opt_voice", AISLES = "opt_aisles",
            JOURNAL = "opt_journal", IDEAS = "opt_ideas", US_UNITS = "opt_us";

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("ui", 0); }

    static boolean on(Context c, String key) { return p(c).getBoolean(key, !key.equals(US_UNITS)); }

    static void set(Context c, String key, boolean v) {
        p(c).edit().putBoolean(key, v).putLong("opt_stamp", System.currentTimeMillis()).apply();
        if (key.equals(US_UNITS)) Qty.US = v;
    }

    /** Note qu'un réglage a changé (l'accueil se reconstruira). */
    static void touch(Context c) { p(c).edit().putLong("opt_stamp", System.currentTimeMillis()).apply(); }

    /** Moment du dernier changement d'option (l'accueil se reconstruit s'il a changé). */
    static long stamp(Context c) { return p(c).getLong("opt_stamp", 0); }

    /** À appeler au début de chaque écran qui affiche des quantités. */
    static void load(Context c) { Qty.US = on(c, US_UNITS); }
}
