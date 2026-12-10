package com.auxfourneaux.app;

/**
 * Geste de la main devant le capteur de proximité, sans dépendance Android (testable sur ordinateur).
 * Passer la main (moins de HOLD ms) = SUIVANT ; la laisser HOLD ms = PRECEDENT, puis encore PRECEDENT toutes les
 * REPEAT ms tant que la main reste (on remonte étape par étape sans retirer la main).
 * Un retrait plus court que RELEASE ms est ignoré (le capteur « clignote » parfois pendant que la main reste).
 */
final class HandGesture {
    static final int NONE = 0, NEXT = 1, PREV = 2;
    static final long HOLD = 1500, REPEAT = 1200, RELEASE = 300, GAP = 800;

    private boolean covering, heldBack, releasing;
    private long coverStart, releaseAt, nextBack, last = -10000;

    /** Nouvel état du capteur à l'instant t (ms). */
    int sensor(boolean near, long t) {
        int a = tick(t);
        if (near) {
            releasing = false;                       // retrait trop court : même main
            if (!covering) { covering = true; heldBack = false; coverStart = t; nextBack = t + HOLD; }
        } else if (covering && !releasing) {
            releasing = true;
            releaseAt = t + RELEASE;
        }
        return a;
    }

    /** À appeler régulièrement (et à chaque mesure) : déclenche le retour arrière ou valide le retrait. */
    int tick(long t) {
        if (covering && releasing && t >= releaseAt) {   // la main est partie pour de bon
            covering = false;
            releasing = false;
            boolean was = heldBack;
            heldBack = false;
            if (!was && t - last > GAP) { last = t; return NEXT; }
            return NONE;
        }
        if (covering && !releasing && t >= nextBack) {
            heldBack = true;
            nextBack = t + REPEAT;
            last = t;
            return PREV;
        }
        return NONE;
    }

    void reset() { covering = false; releasing = false; heldBack = false; }
}
