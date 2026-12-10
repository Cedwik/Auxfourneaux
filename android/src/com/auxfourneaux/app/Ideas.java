package com.auxfourneaux.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Logique pure (testable sur ordinateur) des idées de repas :
 * rubrique d'accueil d'un groupe, tirage au sort « malin », menu de la semaine, « avec ce que j'ai ».
 */
final class Ideas {

    // ---------- Rubriques de l'accueil ----------

    static final String ENTREE = "Entrées", PLAT = "Plats", DESSERT = "Desserts", AUTRES = "Autres";
    static final String[] CATS = {ENTREE, PLAT, DESSERT, AUTRES};

    /** Rubrique d'accueil d'un groupe : Entrée(s), Plat(s), Dessert(s), sinon Autres (y compris sans groupe). */
    static String category(String group) {
        String k = Search.norm(group == null ? "" : group).trim();
        if (k.equals("entree") || k.equals("entrees")) return ENTREE;
        if (k.equals("plat") || k.equals("plats")) return PLAT;
        if (k.equals("dessert") || k.equals("desserts")) return DESSERT;
        return AUTRES;
    }

    // ---------- Plats habituels et tirage au sort ----------

    static final class Dish {
        String name;
        long recipeId; // 0 = pas de recette liée
        long last;     // dernière fois choisi (ms), 0 = jamais
        Dish(String n, long r, long l) { name = n; recipeId = r; last = l; }
    }

    static final long DAY = 24L * 3600 * 1000;
    /** Un plat choisi il y a moins de RECENT_DAYS jours n'est pas re-proposé (sauf s'il n'y a pas d'autre choix). */
    static final int RECENT_DAYS = 5;

    /**
     * Tire un plat au hasard en évitant ceux choisis récemment et ceux de « exclude ».
     * Si tout est exclu, on relâche d'abord la règle « récent », puis « exclude ». Renvoie -1 si la liste est vide.
     */
    static int pick(List<Dish> dishes, long now, List<String> exclude, Random rnd) {
        if (dishes.isEmpty()) return -1;
        ArrayList<Integer> c = candidates(dishes, now, exclude, true);
        if (c.isEmpty()) c = candidates(dishes, now, exclude, false);
        if (c.isEmpty()) c = candidates(dishes, now, new ArrayList<String>(), false);
        return c.get(rnd.nextInt(c.size()));
    }

    private static ArrayList<Integer> candidates(List<Dish> dishes, long now, List<String> exclude, boolean avoidRecent) {
        ArrayList<Integer> c = new ArrayList<>();
        for (int i = 0; i < dishes.size(); i++) {
            Dish d = dishes.get(i);
            if (contains(exclude, d.name)) continue;
            if (avoidRecent && d.last > 0 && now - d.last < RECENT_DAYS * DAY) continue;
            c.add(i);
        }
        return c;
    }

    private static boolean contains(List<String> l, String s) {
        for (String x : l) if (x.equalsIgnoreCase(s)) return true;
        return false;
    }

    /** Tri des plats habituels : 0 = A → Z, 1 = choisis récemment d'abord, 2 = pas faits depuis longtemps d'abord (jamais = en tête). */
    static void sortDishes(List<Dish> l, final int mode) {
        final java.text.Collator col = java.text.Collator.getInstance(java.util.Locale.FRENCH);
        col.setStrength(java.text.Collator.PRIMARY);
        java.util.Collections.sort(l, new java.util.Comparator<Dish>() {
            public int compare(Dish a, Dish b) {
                int c = mode == 1 ? Long.compare(b.last, a.last) : mode == 2 ? Long.compare(a.last, b.last) : 0;
                return c != 0 ? c : col.compare(a.name, b.name);
            }
        });
    }

    /** Menu de n jours : plats tous différents tant que la liste le permet. */
    static ArrayList<Integer> week(List<Dish> dishes, long now, int n, Random rnd) {
        ArrayList<Integer> out = new ArrayList<>();
        ArrayList<String> used = new ArrayList<>();
        for (int i = 0; i < n && !dishes.isEmpty(); i++) {
            if (used.size() >= dishes.size()) { // moins de plats que de jours : on recommence, sans répéter le plat de la veille
                String last = used.get(used.size() - 1);
                used.clear();
                if (dishes.size() > 1) used.add(last);
            }
            int k = pick(dishes, now, used, rnd);
            out.add(k);
            used.add(dishes.get(k).name);
        }
        return out;
    }

    // ---------- Avec ce que j'ai ----------

    /** Ingrédients qu'on a presque toujours : ils ne comptent pas comme « manquants ». */
    static final String[] STAPLES = {"sel", "poivre", "eau", "huile"};

    static final class Match {
        Store.Recipe recipe;
        ArrayList<String> missing = new ArrayList<>();
        int have;
    }

    /** Découpe la saisie « oeufs, lait farine » en mots-clés normalisés (au moins 3 lettres). */
    static ArrayList<String> terms(String input) {
        ArrayList<String> t = new ArrayList<>();
        for (String p : Search.norm(input == null ? "" : input).split("[,;\\n]+")) {
            p = p.replaceAll("[^a-z0-9]+", " ").trim();
            if (p.length() >= 3) t.add(singular(p));
        }
        return t;
    }

    private static String singular(String w) {
        StringBuilder b = new StringBuilder();
        for (String x : w.split("\\s+")) {
            if (x.length() > 3 && (x.endsWith("s") || x.endsWith("x"))) x = x.substring(0, x.length() - 1);
            if (b.length() > 0) b.append(' ');
            b.append(x);
        }
        return b.toString();
    }

    static boolean staple(String ingName) {
        String n = Search.norm(ingName).trim();
        for (String s : STAPLES) if (n.equals(s) || n.startsWith(s + " ")) return true;
        return n.startsWith("sel ") || n.startsWith("poivre");
    }

    /** L'ingrédient fait-il partie de ce qu'on a ? (« oeuf » trouve « oeufs frais », « lait » trouve « lait entier ») */
    static boolean have(String ingName, List<String> terms) {
        // comparaison en début de mot : « riz » ne trouve pas « chorizo », « oeuf » trouve « jaunes d'oeuf »
        String n = " " + singular(clean(ingName)) + " ";
        for (String t : terms) if (n.contains(" " + t)) return true;
        return false;
    }

    private static String clean(String s) {
        return Search.norm(s == null ? "" : s).replaceAll("[^a-z0-9]+", " ").trim();
    }

    /**
     * Recettes classées : d'abord celles où rien ne manque, puis celles où il manque 1 ou 2 ingrédients.
     * Une recette doit utiliser au moins un des ingrédients donnés.
     */
    static ArrayList<Match> withWhatIHave(List<Store.Recipe> recipes, String input) {
        ArrayList<String> t = terms(input);
        ArrayList<Match> out = new ArrayList<>();
        if (t.isEmpty()) return out;
        for (Store.Recipe r : recipes) {
            if (r.ings.isEmpty()) continue;
            Match m = new Match();
            m.recipe = r;
            for (Qty.Ing g : r.ings) {
                if (have(g.name, t)) m.have++;
                else if (!staple(g.name)) m.missing.add(g.name);
            }
            if (m.have > 0 && m.missing.size() <= 2) out.add(m);
        }
        final java.text.Collator col = java.text.Collator.getInstance(java.util.Locale.FRENCH);
        col.setStrength(java.text.Collator.PRIMARY);
        java.util.Collections.sort(out, new java.util.Comparator<Match>() {
            public int compare(Match a, Match b) {
                int c = Integer.compare(a.missing.size(), b.missing.size());
                if (c == 0) c = Integer.compare(b.have, a.have);
                return c != 0 ? c : col.compare(a.recipe.name, b.recipe.name);
            }
        });
        return out;
    }

    // ---------- Cuissons courantes ----------

    static final class Cooking {
        String name; int minutes; String note;
        int stirs; // nombre de fois à remuer pendant la cuisson (0 = jamais)
        Cooking(String n, int m, String no) { name = n; minutes = m; note = no; }
        Cooking(String n, int m, String no, int st) { this(n, m, no); stirs = st; }
    }

    /** Remuages proposés par défaut pour une cuisson de base (par son nom), 0 sinon. */
    static int defaultStirs(String name) {
        for (Cooking k : defaultCookings()) if (k.name.equals(name)) return k.stirs;
        return 0;
    }

    /** Cuissons proposées au départ (l'utilisateur peut en ajouter et en retirer). */
    static ArrayList<Cooking> defaultCookings() {
        ArrayList<Cooking> l = new ArrayList<>();
        l.add(new Cooking("Spaghetti", 16, "Induction coupée", 3));
        l.add(new Cooking("Macaroni, penne", 11, "Dans l'eau bouillante salée", 3));
        l.add(new Cooking("Riz blanc", 12, "Puis 5 min à couvert, feu coupé"));
        l.add(new Cooking("Riz basmati", 10, "Puis 5 min à couvert, feu coupé"));
        l.add(new Cooking("Couscous", 5, "Feu coupé, à couvert, dans l'eau bouillante"));
        l.add(new Cooking("Pommes de terre à l'eau", 20, "Départ eau froide, compter dès l'ébullition"));
        l.add(new Cooking("Frites, 1er bain", 6, "Huile à 160 °C"));
        l.add(new Cooking("Frites, 2e bain", 2, "Huile à 180 °C"));
        l.add(new Cooking("Œuf à la coque", 3, "Dans l'eau bouillante"));
        l.add(new Cooking("Œufs mollets", 6, "Puis eau froide"));
        l.add(new Cooking("Œufs durs", 9, "Puis eau froide"));
        l.add(new Cooking("Haricots verts", 10, "Dans l'eau bouillante salée"));
        l.add(new Cooking("Brocoli", 5, "Vapeur ou eau bouillante"));
        return l;
    }
}
