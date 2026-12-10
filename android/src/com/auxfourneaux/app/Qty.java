package com.auxfourneaux.app;

import java.util.Locale;

/** Logique pure (sans Android) : lecture d'une ligne d'ingrédient, mise à l'échelle, arrondis, fusion. */
public final class Qty {

    public static final class Ing {
        public double qty;   // 0 = pas de quantité (« sel », « poivre »…)
        public String unit;  // forme canonique, "" = à la pièce
        public String name;
        public Ing(double q, String u, String n) { qty = q; unit = u; name = n; }
    }

    // Unités reconnues juste après le nombre. Une unité n'est prise que si elle est suivie d'un
    // espace ou de la fin de ligne (« 2 gousses » ≠ « 2 g ousses »).
    private static final String[] UNITS = {
        "cuillères à soupe", "cuillère à soupe", "cuil. à soupe", "c. à soupe", "càs",
        "cuillères à café", "cuillère à café", "cuil. à café", "c. à café", "càc",
        "c. à s.", "c. à c.", "c.à.s.", "c.à.c.", "c.à.s", "c.à.c", "cas", "cac", "cs", "cc",
        "kg", "mg", "g", "cl", "dl", "ml", "l",
        "pincées", "pincée", "sachets", "sachet", "gousses", "gousse", "tranches", "tranche",
        "boîtes", "boîte", "verres", "verre", "tasses", "tasse", "brins", "brin",
        "feuilles", "feuille", "bottes", "botte"};

    private static final String[] WORD_UNITS = {
        "pincée", "sachet", "gousse", "tranche", "boîte", "verre", "tasse", "brin", "feuille", "botte"};

    // ---------- Lecture ----------

    /** « 200 g de farine », « 1 1/2 c. à s. sucre », « 3 œufs », « sel » → Ing (null si ligne vide). */
    public static Ing parse(String line) {
        String s = line.trim();
        if (s.isEmpty()) return null;
        int n = s.length(), i = 0;
        double v = -1;
        while (i < n && (Character.isDigit(s.charAt(i))
                || ((s.charAt(i) == '.' || s.charAt(i) == ',') && i > 0 && i + 1 < n && Character.isDigit(s.charAt(i + 1))))) i++;
        if (i > 0) {
            v = Double.parseDouble(s.substring(0, i).replace(',', '.'));
            if (i < n && s.charAt(i) == '/') {                       // « 1/2 »
                int k = i + 1;
                while (k < n && Character.isDigit(s.charAt(k))) k++;
                if (k > i + 1) {
                    double d = Double.parseDouble(s.substring(i + 1, k));
                    if (d > 0) v = v / d;
                    i = k;
                }
            } else {                                                 // « 1 1/2 »
                int j = i;
                while (j < n && s.charAt(j) == ' ') j++;
                int k = j;
                while (k < n && Character.isDigit(s.charAt(k))) k++;
                if (k > j && k < n && s.charAt(k) == '/') {
                    int e = k + 1;
                    while (e < n && Character.isDigit(s.charAt(e))) e++;
                    if (e > k + 1) {
                        double d = Double.parseDouble(s.substring(k + 1, e));
                        if (d > 0) { v += Double.parseDouble(s.substring(j, k)) / d; i = e; }
                    }
                }
            }
        }
        if (i < n) {                                                 // « ½ », « 1½ »
            double f = frac(s.charAt(i));
            if (f > 0) { v = (v < 0 ? 0 : v) + f; i++; }
        }
        if (v < 0) return new Ing(0, "", s);

        String rest = s.substring(i).trim();
        String low = rest.toLowerCase(Locale.FRENCH);
        String unit = "";
        for (String u : UNITS) {
            if (low.startsWith(u) && (low.length() == u.length() || !Character.isLetter(low.charAt(u.length())))) {
                unit = canon(u);
                rest = rest.substring(u.length()).trim();
                break;
            }
        }
        String lr = rest.toLowerCase(Locale.FRENCH);
        if (lr.startsWith("de ")) rest = rest.substring(3).trim();
        else if (lr.startsWith("d'") || lr.startsWith("d’")) rest = rest.substring(2).trim();
        if (rest.isEmpty()) { rest = unit; unit = ""; }
        return new Ing(v, unit, rest);
    }

    private static double frac(char c) {
        switch (c) {
            case '½': return 0.5;
            case '¼': return 0.25;
            case '¾': return 0.75;
            case '⅓': return 1.0 / 3;
            case '⅔': return 2.0 / 3;
            default: return 0;
        }
    }

    private static String canon(String u) {
        if (u.equals("cs") || u.equals("cas") || u.equals("càs") || u.startsWith("c.à.s") || u.endsWith("soupe")) return "c. à s.";
        if (u.equals("cc") || u.equals("cac") || u.equals("càc") || u.startsWith("c.à.c") || u.endsWith("café")) return "c. à c.";
        for (String w : WORD_UNITS) if (u.equals(w + "s")) return w;
        return u;
    }

    // ---------- Échelle et affichage ----------

    public static Ing scaled(Ing g, int from, int to) {
        double f = from > 0 ? (double) to / from : 1;
        return new Ing(g.qty * f, g.unit, g.name);
    }

    static double massFactor(String u) {
        if (u.equals("mg")) return 0.001;
        if (u.equals("g")) return 1;
        if (u.equals("kg")) return 1000;
        return 0;
    }

    static double volFactor(String u) {
        if (u.equals("ml")) return 1;
        if (u.equals("cl")) return 10;
        if (u.equals("dl")) return 100;
        if (u.equals("l")) return 1000;
        return 0;
    }

    private static boolean isWord(String u) {
        for (String w : WORD_UNITS) if (u.equals(w)) return true;
        return false;
    }

    private static double roundTo(double x, double step) { return Math.round(x / step) * step; }

    /** Arrondi « de cuisine » pour les grammes / millilitres. */
    private static double measure(double x) {
        if (x >= 100) return roundTo(x, 5);
        if (x >= 10) return Math.round(x);
        return Math.max(0.5, roundTo(x, 0.5));
    }

    /** Grammes → onces (sous 1 livre) ou livres ; les petites quantités (moins de 15 g, ex. levure) restent en grammes. */
    static String usMass(double g) {
        if (g >= 453.6) return num(Math.max(0.25, roundTo(g / 453.6, 0.25))) + " lb";
        double oz = g / 28.35;
        return num(oz >= 10 ? Math.round(oz) : Math.max(0.5, roundTo(oz, 0.5))) + " oz";
    }

    /** Millilitres → c. à c. (moins de 15 ml), c. à s. (moins de 60 ml) ou tasses américaines de 240 ml, au quart près. */
    static String usVolume(double ml) {
        if (ml < 15) return num(Math.max(0.25, roundTo(ml / 5, 0.25))) + " c. à c.";
        if (ml < 60) return num(Math.max(0.5, roundTo(ml / 15, 0.5))) + " c. à s.";
        double cups = Math.max(0.25, roundTo(ml / 240, 0.25));
        return fraction(cups) + (cups > 1 ? " tasses" : " tasse");
    }

    /** 1,25 → « 1 ¼ », 0,5 → « ½ ». */
    static String fraction(double x) {
        long whole = (long) Math.floor(x + 1e-9);
        double rest = x - whole;
        String f = rest > 0.7 ? "¾" : rest > 0.4 ? "½" : rest > 0.1 ? "¼" : "";
        if (whole == 0) return f.isEmpty() ? "0" : f;
        return f.isEmpty() ? String.valueOf(whole) : whole + " " + f;
    }

    /** « 180 °C » dans un texte → « 180 °C (355 °F) » en mode américain ; texte inchangé sinon. */
    static String temps(String text) {
        if (!US || text == null) return text;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{2,3})\\s*°\\s*C\\b").matcher(text);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            long f = Math.round((Integer.parseInt(m.group(1)) * 9 / 5.0 + 32) / 5) * 5;
            m.appendReplacement(b, m.group(1) + " °C (" + f + " °F)");
        }
        m.appendTail(b);
        return b.toString();
    }

    /** Quantité arrondie + unité, prête à afficher. "" si pas de quantité. */
    /** Affichage en mesures américaines (oz, lb, tasses) au lieu du système métrique. Réglé par Opts au démarrage d'un écran. */
    static boolean US = false;

    public static String fmt(double q, String unit) {
        if (q <= 0) return "";
        double mf = massFactor(unit), vf = volFactor(unit);
        if (US && mf > 0 && q * mf >= 15) return usMass(q * mf);
        if (US && vf > 0) return usVolume(q * vf);
        if (mf > 0) {
            double g = q * mf;
            if (g >= 1000) return num(roundTo(g, 50) / 1000) + " kg";
            if (g < 1) return num(Math.max(1, Math.round(g * 1000))) + " mg";
            return num(measure(g)) + " g";
        }
        if (vf > 0) {
            double ml = q * vf;
            if (ml >= 1000) return num(roundTo(ml, 50) / 1000) + " l";
            if (!unit.equals("ml")) return num(measure(ml / 10)) + " cl";
            return num(measure(ml)) + " ml";
        }
        if (unit.equals("c. à s.") || unit.equals("c. à c.")) {
            return num(Math.max(0.5, roundTo(q, 0.5))) + " " + unit;
        }
        // À la pièce ou unité-mot : on arrondit au demi supérieur (2,67 œufs → 3 œufs)
        double r = Math.max(0.5, Math.ceil(q * 2 - 1e-6) / 2);
        if (unit.isEmpty()) return num(r);
        String u = unit;
        if (isWord(unit) && r > 1) u = unit + "s";
        return num(r) + " " + u;
    }

    public static String display(Ing g) {
        String f = fmt(g.qty, g.unit);
        if (f.isEmpty()) return g.name;
        return f + " " + (g.unit.isEmpty() && pieces(g.qty) > 1 ? plural(g.name) : g.name);
    }

    /** Nombre de pièces tel qu'affiché (arrondi au demi supérieur, comme fmt). */
    private static double pieces(double q) { return Math.max(0.5, Math.ceil(q * 2 - 1e-6) / 2); }

    /** « oeuf » → « oeufs », « cébette » → « cébettes » : met au pluriel le premier mot seulement. */
    static String plural(String name) {
        int sp = name.indexOf(' ');
        String w = sp < 0 ? name : name.substring(0, sp);
        if (w.isEmpty() || w.endsWith("s") || w.endsWith("x") || w.endsWith("z") || !Character.isLetter(w.charAt(w.length() - 1))) return name;
        return w + "s" + (sp < 0 ? "" : name.substring(sp));
    }

    /** Ligne non arrondie, pour pré-remplir l'éditeur. */
    public static String raw(Ing g) {
        if (g.qty <= 0) return g.name;
        return num(Math.round(g.qty * 1000) / 1000.0) + (g.unit.isEmpty() ? "" : " " + g.unit) + " " + g.name;
    }

    static String num(double x) {
        if (Math.abs(x - Math.rint(x)) < 1e-9) return String.valueOf((long) Math.rint(x));
        String s = String.format(Locale.US, "%.2f", x);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s.replace('.', ',');
    }

    // ---------- Fusion pour la liste de courses ----------

    static String key(String name) {
        String k = name.trim().toLowerCase(Locale.FRENCH).replace("œ", "oe");
        while (k.endsWith("s") || k.endsWith("x")) k = k.substring(0, k.length() - 1);
        return k;
    }

    /** Ajoute « add » dans « into » si même ingrédient et unités compatibles. */
    public static boolean merge(Ing into, Ing add) {
        if (!key(into.name).equals(key(add.name))) return false;
        if (add.qty <= 0) return true;
        if (into.qty <= 0) { into.qty = add.qty; into.unit = add.unit; return true; }
        double m1 = massFactor(into.unit), m2 = massFactor(add.unit);
        if (m1 > 0 && m2 > 0) { into.qty = into.qty * m1 + add.qty * m2; into.unit = "g"; return true; }
        double v1 = volFactor(into.unit), v2 = volFactor(add.unit);
        if (v1 > 0 && v2 > 0) { into.qty = into.qty * v1 + add.qty * v2; into.unit = "ml"; return true; }
        if (into.unit.equals(add.unit)) { into.qty += add.qty; return true; }
        return false;
    }
}
