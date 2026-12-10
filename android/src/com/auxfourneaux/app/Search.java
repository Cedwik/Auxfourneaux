package com.auxfourneaux.app;

import java.text.Normalizer;
import java.util.Locale;

/** Recherche dans les recettes : chaque mot doit se retrouver dans le nom, le groupe, un tag ou un ingrédient.
 *  « #levain » ne cherche que dans les tags. Majuscules et accents ignorés. */
final class Search {
    static String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.FRENCH), Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").replace("œ", "oe");
    }

    static boolean matches(Store.Recipe r, String query) {
        String q = norm(query).trim();
        if (q.isEmpty()) return true;
        for (String word : q.split("\\s+")) {
            boolean tagOnly = word.startsWith("#");
            String w = tagOnly ? word.substring(1) : word;
            if (w.isEmpty()) continue;
            boolean hit = false;
            for (String t : r.tags) if (norm(t).startsWith(w) || (!tagOnly && norm(t).contains(w))) hit = true;
            if (!tagOnly && !hit) {
                if (norm(r.name).contains(w) || norm(r.group).contains(w)) hit = true;
                for (Qty.Ing g : r.ings) if (norm(g.name).contains(w)) hit = true;
            }
            if (!hit) return false;
        }
        return true;
    }
}
