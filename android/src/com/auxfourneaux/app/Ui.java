package com.auxfourneaux.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;

/** Couleurs et petits constructeurs de vues partagés par les écrans. */
final class Ui {
    // Couleurs de l'application : réglables dans Paramètres > Couleurs (Ui.applyColors), valeurs d'origine dans DEF.
    // Aux Fourneaux : lin chaud, vert bouteille, encre brune (différent de Mes Recettes, terre cuite)
    static int BG = 0xFFF4EDE3, CARD = 0xFFFFFDF9, ACC = 0xFF1F4D3A, ACC_LIGHT = 0xFFDCE8DF,
            TXT = 0xFF221C17, SUB = 0xFF6F665D, LINE = 0xFFE3D9CC;
    /** Texte posé sur la couleur d'accent : blanc, ou presque noir si l'accent choisi est clair. */
    static int ON_ACC = 0xFFFFFFFF;

    static final String[] COLOR_NAMES = {"Fond", "Cartes", "Accent (boutons, titres)", "Accent clair", "Texte", "Texte secondaire", "Lignes et bordures"};
    static final String[] COLOR_KEYS = {"bg", "card", "acc", "acc_light", "txt", "sub", "line"};
    static final int[] DEF = {0xFFF4EDE3, 0xFFFFFDF9, 0xFF1F4D3A, 0xFFDCE8DF, 0xFF221C17, 0xFF6F665D, 0xFFE3D9CC};

    static int[] colors() { return new int[]{BG, CARD, ACC, ACC_LIGHT, TXT, SUB, LINE}; }

    /** Relit les couleurs enregistrées (ou celles d'origine). */
    static void loadColors(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences("colors", 0);
        int[] v = new int[DEF.length];
        for (int i = 0; i < v.length; i++) v[i] = p.getInt(COLOR_KEYS[i], DEF[i]);
        BG = v[0]; CARD = v[1]; ACC = v[2]; ACC_LIGHT = v[3]; TXT = v[4]; SUB = v[5]; LINE = v[6];
        ON_ACC = luminance(ACC) > 0.6 ? 0xFF1E1A17 : 0xFFFFFFFF;
    }

    static void saveColors(Context c, int[] v) {
        android.content.SharedPreferences.Editor e = c.getSharedPreferences("colors", 0).edit();
        for (int i = 0; i < v.length; i++) e.putInt(COLOR_KEYS[i], v[i]);
        e.apply();
        loadColors(c);
        Opts.touch(c); // l'accueil se reconstruit avec les nouvelles couleurs
    }

    /** Couleurs + barres du système, à appeler au début de chaque écran. */
    static void applyColors(android.app.Activity a) {
        loadColors(a);
        android.view.Window w = a.getWindow();
        int opaque = BG | 0xFF000000;
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(opaque));
        w.setStatusBarColor(opaque);
        w.setNavigationBarColor(opaque);
        int f = 0;
        if (luminance(opaque) > 0.5) {
            f |= android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (android.os.Build.VERSION.SDK_INT >= 27) f |= android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(f);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            android.view.WindowInsetsController ic = w.getInsetsController();
            if (ic != null) ic.setSystemBarsAppearance(luminance(opaque) > 0.5 ? light : 0, light);
        }
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            // Android 15+ : l'écran passe sous les barres du système (obligatoire pour le Play Store).
            // Le contenu est décalé de la hauteur des barres, de l'encoche et du clavier ouvert.
            android.view.View content = w.getDecorView().findViewById(android.R.id.content);
            if (content != null) {
                content.setOnApplyWindowInsetsListener(new android.view.View.OnApplyWindowInsetsListener() {
                    public android.view.WindowInsets onApplyWindowInsets(android.view.View v, android.view.WindowInsets ins) {
                        android.graphics.Insets b = ins.getInsets(android.view.WindowInsets.Type.systemBars()
                                | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
                        v.setPadding(b.left, b.top, b.right, b.bottom);
                        return android.view.WindowInsets.CONSUMED;
                    }
                });
                content.requestApplyInsets();
            }
        }
    }

    /** Luminance perçue de 0 (noir) à 1 (blanc), transparence ignorée. */
    static double luminance(int c) {
        return (0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255)) / 255.0;
    }

    /** « #C4572E », ou « #80C4572E » si la couleur est transparente. */
    static String hex(int c) {
        int a = (c >>> 24);
        return a == 255 ? String.format("#%06X", c & 0xFFFFFF) : String.format("#%08X", c);
    }

    /** Lit « #RGB », « #RRGGBB » ou « #AARRGGBB » (le # est facultatif) ; null si invalide. */
    static Integer parseHex(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (!s.matches("[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) return null;
        if (s.length() == 3) s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
        if (s.length() == 6) s = "FF" + s;
        return (int) Long.parseLong(s, 16);
    }

    /** Agrandissement général des textes (v0.9 : lisible de plus loin en cuisine). */
    static final float K = 1.12f;

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(Context c, int fill, float radiusDp, int stroke) {
        // Style « cartes douces » (v0.6) : une carte blanche bordée d'un filet devient une carte sans bordure, très arrondie ;
        // elle se détache du fond lin par sa couleur (et une ombre là où l'écran en ajoute une).
        if (fill == CARD && stroke == LINE && radiusDp >= 10) { radiusDp = Math.max(radiusDp, 22); stroke = 0; }
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) d.setStroke(dp(c, 1), stroke);
        return d;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp * K);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Bouton arrondi, texte centré horizontalement et verticalement. */
    static TextView button(Context c, String s, boolean primary) {
        TextView b = text(c, s, 16, primary ? ON_ACC : ACC, true);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setMinHeight(dp(c, 56));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        GradientDrawable bg = round(c, primary ? ACC : CARD, 14, primary ? 0 : ACC);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), bg, null));
        b.setClickable(true);
        return b;
    }

    /** Case carrée avec contenu centré (boutons − / +, numéros d'étape…). */
    static TextView box(Context c, String s, int sizeDp, int fill, int textColor, float radius) {
        TextView t = text(c, s, 18, textColor, true);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setBackground(round(c, fill, radius, fill == CARD ? ACC : 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    /** Fond avec effet d'onde au toucher. */
    static RippleDrawable touch(GradientDrawable bg) { return new RippleDrawable(ColorStateList.valueOf(0x22000000), bg, null); }

    /** « 1 recette », « 3 recettes » (0 et 1 au singulier, comme en français). */
    static String n(int count, String one, String many) { return count + " " + (count > 1 ? many : one); }

    /** Pastille (pilule) : rayon = moitié de la hauteur, pour qu'elle reste bien ronde quelle que soit sa taille. */
    static GradientDrawable pill(Context c, int fill, int heightDp, int stroke) { return round(c, fill, heightDp / 2f, stroke); }

    /** Bouton-icône (icône vectorielle Material), zone tactile carrée de sizeDp, effet d'onde rond. */
    static android.widget.ImageView icon(Context c, int res, int color, String description, int sizeDp) {
        android.widget.ImageView v = new android.widget.ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN);
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        v.setContentDescription(description);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), null, round(c, 0xFFFFFFFF, sizeDp / 2f, 0)));
        v.setClickable(true);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    static final int CHIP_H = 48;

    /** Pastille de choix (même style que les filtres de l'accueil) : pilule de 48 dp, texte centré. */
    static TextView chip(Context c, String label, boolean on) {
        TextView t = text(c, label, 14, on ? ON_ACC : ACC, true);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        t.setBackground(touch(pill(c, on ? ACC : CARD, CHIP_H, on ? 0 : ACC)));
        t.setLayoutParams(margins(c, -2, dp(c, CHIP_H), 0, 0, 8, 0));
        return t;
    }

    /** Rangée de pastilles qui défile ; alignées en haut (pas sur la ligne de base du texte), 16 dp de marge à chaque bout. */
    static LinearLayout chipRow(Context c, android.view.ViewGroup parent, int sidePadDp) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(c);
        row.setBaselineAligned(false);
        row.setPadding(dp(c, sidePadDp), dp(c, 2), dp(c, Math.max(0, sidePadDp - 8)), dp(c, 2));
        hs.addView(row);
        parent.addView(hs, margins(c, -1, -2, -sidePadDp, 0, -sidePadDp, 4));
        return row;
    }

    /**
     * Bouton retour flottant, en bas à gauche (sous le pouce) : on n'a plus besoin d'aller chercher la flèche en haut.
     * Enveloppe le contenu de l'écran ; le contenu garde une marge en bas pour ne pas être caché par le bouton.
     */
    static android.widget.FrameLayout withBack(final android.app.Activity a, View content) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(a);
        f.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -1));
        android.widget.ImageView b = new android.widget.ImageView(a);
        b.setImageResource(R.drawable.ic_back);
        b.setColorFilter(ON_ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        b.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        b.setContentDescription("Retour");
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), round(a, ACC, 32, 0), null));
        b.setElevation(dp(a, 6));
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { a.onBackPressed(); } });
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(dp(a, 64), dp(a, 64),
                android.view.Gravity.BOTTOM | android.view.Gravity.START);
        lp.setMargins(dp(a, 16), 0, 0, dp(a, 20));
        f.addView(b, lp);
        return f;
    }

    /** Petit intitulé de section en capitales espacées (comme « CE SOIR »), discret. */
    static TextView label(Context c, String s) {
        TextView t = text(c, s.toUpperCase(java.util.Locale.FRENCH), 13, SUB, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    /** Ombre douce sous une carte (contour arrondi suivi par l'ombre). */
    static void lift(View v, float dpElev) {
        v.setElevation(dp(v.getContext(), dpElev));
        v.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
    }

    /** Titre de section d'un écran. */
    static TextView section(Context c, String s) {
        TextView t = text(c, s, 19, ACC, true);
        t.setPadding(0, dp(c, 20), 0, dp(c, 8));
        return t;
    }

    static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    static LinearLayout.LayoutParams margins(Context c, int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    /** Charge une photo réduite pour l'affichage (évite de saturer la mémoire). */
    static Bitmap load(String path, int maxPx) {
        if (path == null || path.isEmpty()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        if (o.outWidth <= 0) return null;
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxPx) s *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = s;
        return BitmapFactory.decodeFile(path, o2);
    }
}
