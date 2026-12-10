package com.auxfourneaux.app;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Temps d'une recette (préparation, cuisson, repos), en minutes. Logique pure, testable sur ordinateur. */
final class Times {
    private static final Pattern H = Pattern.compile("(\\d+)\\s*(?:h|heures?)(?:\\s*(\\d+)\\s*(?:min|minutes?|mn)?)?(?![a-zé])", Pattern.CASE_INSENSITIVE);
    private static final Pattern M = Pattern.compile("(\\d+)\\s*(?:min|minutes?|mn)(?![a-zé])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PURE = Pattern.compile("^\\s*\\d+\\s*(?:(?:h|heures?)(?:\\s*\\d+\\s*(?:min|minutes?|mn)?)?|min|minutes?|mn)?\\s*\\.?\\s*$", Pattern.CASE_INSENSITIVE);

    /** « 1 h 30 », « 1h30 », « 90 min », « 2 heures », « 45 » (minutes) → minutes ; 0 si rien. */
    static int parse(String s) {
        if (s == null) return 0;
        Matcher h = H.matcher(s);
        if (h.find()) return Integer.parseInt(h.group(1)) * 60 + (h.group(2) != null ? Integer.parseInt(h.group(2)) : 0);
        Matcher m = M.matcher(s);
        if (m.find()) return Integer.parseInt(m.group(1));
        String t = s.trim();
        return t.matches("\\d{1,3}") ? Integer.parseInt(t) : 0;
    }

    /** Le texte n'est-il qu'une durée (« 30 min », « 1 h 15 ») ? Sert à ne pas prendre une étape « Cuisson : 25 min à 200 °C » pour un temps. */
    static boolean isPure(String s) { return s != null && PURE.matcher(s).matches() && parse(s) > 0; }

    /** Durée ISO 8601 des pages de recettes (« PT1H30M », « PT45M », « P0DT2H ») → minutes. */
    static int iso(String s) {
        if (s == null) return 0;
        Matcher m = Pattern.compile("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?)?", Pattern.CASE_INSENSITIVE).matcher(s.trim());
        if (!m.matches()) return 0;
        int d = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
        int h = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        int mi = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        return d * 1440 + h * 60 + mi;
    }

    /** 45 → « 45 min », 60 → « 1 h », 90 → « 1 h 30 », 1500 → « 25 h ». */
    static String fmt(int min) {
        if (min <= 0) return "";
        int h = min / 60, m = min % 60;
        if (h == 0) return m + " min";
        return m == 0 ? h + " h" : h + " h " + (m < 10 ? "0" : "") + m;
    }

    /** Estimation d'après les étapes : la première durée trouvée dans chaque étape, additionnées. */
    static int estimate(List<String> steps) {
        int t = 0;
        for (String s : steps) t += parse(s.replaceAll("^\\s*\\d+\\s*[.)]\\s*", "")); // pas le numéro d'étape
        return t;
    }
}
