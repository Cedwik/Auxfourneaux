package com.auxfourneaux.app;

/** Liens d'une recette (page d'origine, vidéo) : seulement http et https. Logique pure, sans Android. */
final class Links {
    private Links() { }

    /** "" pour un champ vide, le lien nettoyé s'il est accepté, null s'il est refusé. */
    static String clean(String raw) {
        String u = raw == null ? "" : raw.trim();
        if (u.isEmpty()) return "";
        if (u.length() > 2000 || u.matches(".*\\s.*")) return null;
        String low = u.toLowerCase(java.util.Locale.ROOT);
        if (!low.startsWith("http://") && !low.startsWith("https://")) {
            if (low.matches("[a-z0-9.-]+\\.[a-z]{2,}(/.*)?")) return "https://" + u; // « marmiton.org/… »
            return null;
        }
        String host = u.substring(u.indexOf("://") + 3).split("[/?#]")[0];
        if (host.isEmpty() || host.contains("@")) return null;
        return u;
    }

    /** « https://www.marmiton.org/recettes/… » → « marmiton.org ». */
    static String site(String url) {
        String h = url.substring(url.indexOf("://") + 3).split("[/?#:]")[0].toLowerCase(java.util.Locale.ROOT);
        return h.startsWith("www.") ? h.substring(4) : h;
    }
}
