package com.auxfourneaux.app;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Données de référence et calculs purs (testables sur ordinateur) :
 * températures à cœur, remplacements, fruits et légumes de saison, rayons du magasin, conversions, moule.
 */
final class Kitchen {

    // ---------- Températures à cœur ----------

    /** Sections : titre puis paires « aliment », « température ». */
    static final String[][] TEMPS = {
            {"Bœuf, agneau, canard (pièces entières)",
                    "Bleu", "45 à 50 °C",
                    "Saignant", "50 à 54 °C",
                    "À point", "55 à 60 °C",
                    "Bien cuit", "65 °C et plus",
                    "Agneau rosé", "58 °C",
                    "Magret de canard rosé", "54 à 57 °C"},
            {"Porc et veau",
                    "Filet mignon, carré de porc juste rosé", "63 °C, puis 3 min de repos",
                    "Rôti de veau", "58 à 62 °C",
                    "Porc effiloché (pulled pork)", "90 à 95 °C"},
            {"À cuire à cœur (sécurité)",
                    "Volaille (poulet, dinde)", "74 °C",
                    "Viande hachée (burger, boulettes)", "71 °C",
                    "Saucisses crues", "71 °C",
                    "Plats réchauffés et restes", "74 °C"},
            {"Poissons",
                    "Saumon nacré", "45 à 50 °C",
                    "Poisson blanc", "55 à 60 °C",
                    "Poisson cuit à fond", "63 °C"},
            {"Pains",
                    "Pain", "93 à 98 °C",
                    "Brioche, potato buns", "88 °C"}};

    static final String TEMPS_NOTE = "Mesurer au cœur, dans la partie la plus épaisse, loin de l'os. "
            + "Une viande gagne encore 2 à 5 °C au repos : la sortir un peu avant la température visée.";

    // ---------- Remplacements ----------

    /** Paires « il me manque », « je remplace par ». */
    /** Astuces de cuisine : titre, puis l'astuce (mêmes textes que le site). */
    static final String[] TIPS = {
            "Blancs en neige : quand s'arrêter", "Trois stades : mousseux (continuer), neige souple, puis bec d'oiseau : brillants, la pointe se courbe au bout du fouet. Pour une mousse, s'arrêter au bec d'oiseau.",
            "Blancs en neige : bien les monter", "Bol en verre ou inox parfaitement propre, aucune trace de jaune ni de gras, blancs à température ambiante. Une pincée de sel ou quelques gouttes de citron au départ.",
            "Serrer les blancs", "Ajouter le sucre en pluie à la fin et fouetter encore 30 s à 1 min : ils deviennent fermes, brillants et ne rendent plus d'eau. Les utiliser tout de suite.",
            "Blancs qui rendent de l'eau", "Ils ont attendu ou ont été trop battus. Refouetter 20 à 30 s avec une pincée de sucre. Granuleux : ajouter un blanc frais et refouetter. Ne pas verser le liquide du fond.",
            "Chocolat qui fige avec les jaunes", "Ajouter 1 à 2 c. à s. de lait ou de crème très chauds et fouetter vivement (ou mixer). Si besoin, quelques secondes au bain-marie en fouettant.",
            "Éviter que le chocolat fige", "Œufs à température ambiante, chocolat tiédi vers 40 à 45 °C, jaunes fouettés d'abord avec le sucre ou ajoutés un par un.",
            "Jaunes et sucre", "Ne jamais laisser le sucre posé sur les jaunes sans remuer : il les « cuit » et forme des grains. Fouetter aussitôt.",
            "Incorporer les blancs", "Fouetter franchement un quart des blancs dans la préparation pour la détendre, puis ajouter le reste à la maryse en soulevant la masse du fond vers le haut.",
            "Mousse au chocolat trop liquide", "La laisser prendre une nuit (crème dense), ou ajouter 2 à 3 blancs bien montés, ou 15 à 20 cl de crème fouettée. Sinon, la cuire 20 à 25 min à 180 °C comme un fondant.",
            "Buns bien plats", "Les faire lever et cuire dans des cercles de 10 cm (ou des anneaux de papier alu plié). Les couvrir d'un torchon à la sortie du four pour qu'ils restent moelleux."
    };

    static final String[] SUBS = {
            "Babeurre (lait battu), 250 ml", "250 ml de lait + 1 c. à s. de jus de citron ou de vinaigre, 10 min de repos",
            "Levure fraîche, 21 g", "7 g de levure sèche (3 fois moins)",
            "Levure sèche, 7 g", "21 g de levure fraîche (3 fois plus)",
            "Levure chimique, 1 c. à c.", "¼ c. à c. de bicarbonate + ½ c. à c. de vinaigre ou de jus de citron",
            "Beurre (gâteau), 100 g", "80 g d'huile neutre",
            "Crème fraîche", "Yaourt grec ou mascarpone (le yaourt ne doit pas bouillir)",
            "Crème liquide (sauce), 20 cl", "15 cl de lait + 50 g de beurre fondu",
            "Œuf (gâteau), 1", "60 g de compote de pommes, ou ½ banane écrasée",
            "Sucre, 100 g", "75 g de miel (20 ml de liquide en moins, four 10 °C plus bas)",
            "Sucre vanillé, 1 sachet", "7 g de sucre + ½ c. à c. d'extrait de vanille",
            "Farine pour épaissir, 1 c. à s.", "½ c. à s. de maïzena délayée dans un peu d'eau froide",
            "Vin blanc (sauce)", "Même quantité de bouillon + 1 c. à s. de vinaigre de cidre",
            "Chapelure", "Biscottes ou corn flakes écrasés",
            "Ail frais, 1 gousse", "¼ c. à c. d'ail en poudre",
            "Herbes fraîches, 1 c. à s.", "1 c. à c. d'herbes séchées",
            "Mascarpone", "Ricotta + un peu de crème",
            "Parmesan", "Grana padano ou pecorino"};

    // ---------- Fruits et légumes de saison (repères pour la Belgique) ----------

    static final String[] MONTHS = {"Janvier", "Février", "Mars", "Avril", "Mai", "Juin",
            "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"};

    static final String[] VEG = {
            "Chicon, chou de Bruxelles, chou rouge, chou blanc, chou de Savoie, poireau, céleri-rave, panais, carotte, betterave rouge, salsifis, topinambour, mâche, oignon",
            "Chicon, chou de Bruxelles, chou rouge, chou blanc, poireau, céleri-rave, panais, carotte, betterave rouge, salsifis, topinambour, mâche",
            "Chicon, poireau, chou blanc, panais, carotte, céleri-rave, épinard, mâche, radis",
            "Asperge (fin avril), épinard, radis, laitue, chicon, poireau, oignon nouveau",
            "Asperge, épinard, radis, laitue, chou-rave, oignon nouveau, petits pois (fin mai)",
            "Asperge (jusqu'à la Saint-Jean), petits pois, fèves, courgette, laitue, radis, concombre, chou-fleur, carotte nouvelle",
            "Courgette, tomate, concombre, haricot vert, fèves, petits pois, chou-fleur, brocoli, laitue, betterave, carotte",
            "Tomate, courgette, haricot vert, poivron, concombre, maïs, brocoli, chou-fleur, laitue, aubergine",
            "Tomate, courgette, haricot vert, poireau, potiron, brocoli, chou-fleur, céleri, carotte, maïs, épinard",
            "Potiron, potimarron, poireau, chou de Bruxelles, céleri-rave, carotte, panais, chicon, épinard, champignons, betterave",
            "Chou de Bruxelles, chicon, poireau, potiron, céleri-rave, panais, salsifis, topinambour, chou rouge, carotte, betterave, mâche",
            "Chou de Bruxelles, chicon, poireau, chou rouge, céleri-rave, panais, salsifis, topinambour, carotte, mâche"};

    static final String[] FRUITS = {
            "Pomme, poire (de conservation)",
            "Pomme, poire (de conservation)",
            "Pomme, poire (de conservation)",
            "Rhubarbe, pomme (de conservation)",
            "Rhubarbe, fraise (début)",
            "Fraise, cerise, rhubarbe, groseille (fin juin)",
            "Fraise, cerise, framboise, groseille, cassis, myrtille",
            "Framboise, mûre, myrtille, prune, mirabelle, premières pommes et poires",
            "Pomme, poire, prune, quetsche, mûre, raisin, framboise",
            "Pomme, poire, raisin, coing, noix, châtaigne",
            "Pomme, poire, coing, noix, châtaigne",
            "Pomme, poire, noix"};

    // ---------- Rayons du magasin ----------

    static final String[] AISLES = {"Fruits et légumes", "Boucherie, poisson, charcuterie", "Crèmerie et œufs",
            "Boulangerie", "Épicerie", "Surgelés", "Boissons", "Autres"};

    /** Mots-clés (début de mot, sans accents) → rayon. L'ordre compte : les plus précis d'abord. */
    private static final String[][] AISLE_WORDS = {
            {"4", "sucre glace", "farine", "vinaigre", "pomme de terre en flocons", "lait de coco", "tomates pelees", "tomates concassees", "tomate concassee", "coulis", "passata",
                    "concentre de tomate", "puree de tomate", "pulpe de tomate", "sauce tomate", "beurre de cacahuete", "levure", "chapelure",
                    "pain de mie", "jus de citron", "creme de coco", "fecule"},
            {"5", "surgel*", "glace", "creme glacee", "frites surgelees", "petits pois surgeles"},
            {"0", "pomme de terre", "patate", "oignon", "ail", "echalote", "carotte", "tomate", "salade", "laitue", "roquette", "mache",
                    "courgette", "poivron", "champignon", "citron", "pomme", "poire", "banane", "fraise", "framboise", "myrtille", "orange",
                    "persil", "ciboulette", "basilic", "thym", "romarin", "coriandre", "menthe", "aneth", "estragon", "laurier", "poireau",
                    "chou", "celeri", "epinard", "concombre", "avocat", "aubergine", "brocoli", "haricot vert", "chicon", "endive", "gingembre",
                    "potiron", "potimarron", "courge", "radis", "navet", "panais", "betterave", "asperge", "fenouil", "mangue", "ananas",
                    "raisin frais", "kiwi", "rhubarbe", "petits pois frais", "piment frais"},
            {"1", "viande", "boeuf", "porc", "veau", "agneau", "poulet", "dinde", "canard", "hache", "steak", "saucisse", "lard", "jambon",
                    "bacon", "lardon", "chorizo", "salami", "pancetta", "filet", "escalope", "cuisse", "blanc de poulet", "cote", "roti", "saumon",
                    "poisson", "cabillaud", "colin", "crevette", "moule", "scampi", "thon frais", "merguez", "boulette"},
            {"2", "lait battu", "babeurre", "lait", "beurre", "creme", "oeuf", "fromage", "yaourt", "yogourt", "mozzarella", "parmesan",
                    "emmental", "gruyere", "comte", "cheddar", "mascarpone", "ricotta", "feta", "reblochon", "raclette", "fromage blanc",
                    "skyr", "pate brisee", "pate feuilletee", "pate a pizza"},
            {"3", "pain", "baguette", "brioche", "pita", "tortilla", "wrap", "pistolet", "bun", "croissant"},
            {"6", "eau gazeuse", "eau petillante", "biere", "vin", "jus", "soda", "cidre", "limonade"},
            {"4", "farine", "sucre", "cassonade", "sel", "poivre", "huile", "vinaigre", "pates", "spaghetti", "macaroni", "penne", "tagliatelle",
                    "lasagne", "riz", "semoule", "couscous", "chocolat", "cacao", "vanille", "cannelle", "paprika", "cumin", "curry", "muscade",
                    "epice*", "moutarde", "ketchup", "mayonnaise", "sauce", "bouillon", "conserve", "miel", "confiture", "cafe", "the",
                    "lentille", "pois chiche", "haricot", "maizena", "noix", "amande", "noisette", "raisin sec", "flocons", "biscuit",
                    "speculoo*", "gelatine", "bicarbonate", "thon", "olive", "cornichon", "capre", "sirop", "nouilles", "quinoa"}};

    /** Rayon d'un article (« 200 g lardons fumés » → Boucherie, poisson, charcuterie). */
    static String aisle(String name) {
        // mots entiers, au singulier des deux côtés (« haricots verts » = « haricot vert », « ail » ne trouve pas « ailes »)
        String n = " " + words(name) + " ";
        for (String[] group : AISLE_WORDS)
            for (int i = 1; i < group.length; i++) {
                String k = group[i];
                boolean hit = k.endsWith("*") ? n.contains(" " + k.substring(0, k.length() - 1)) : n.contains(" " + words(k) + " ");
                if (hit) return AISLES[Integer.parseInt(group[0])];
            }
        return AISLES[AISLES.length - 1];
    }

    private static String words(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : Search.norm(s == null ? "" : s).replaceAll("[^a-z0-9]+", " ").trim().split(" ")) {
            if (w.length() > 3 && (w.endsWith("s") || w.endsWith("x"))) w = w.substring(0, w.length() - 1);
            if (b.length() > 0) b.append(' ');
            b.append(w);
        }
        return b.toString();
    }

    // ---------- Conversions ----------

    /** Grammes pour 1 tasse (cup US) selon l'ingrédient ; « Liquide » = 240 ml. */
    static final String[] CUP_KINDS = {"Liquide", "Farine", "Sucre", "Cassonade", "Sucre glace", "Beurre", "Riz", "Flocons d'avoine", "Cacao"};
    static final double[] CUP_GRAMS = {240, 125, 200, 220, 120, 227, 185, 90, 85};

    static final String[] UNITS = {"tasse (cup)", "c. à s.", "c. à c.", "once (oz)", "livre (lb)", "fl oz", "°F", "°C", "thermostat", "pouce (inch)"};

    /** Résultat lisible de la conversion de « value » dans l'unité u (index de UNITS), kind = index de CUP_KINDS pour les tasses. */
    static String convert(double value, int u, int kind) {
        switch (u) {
            case 0: return kind == 0 ? fmt(value * 240) + " ml" : fmt(value * CUP_GRAMS[kind]) + " g de " + CUP_KINDS[kind].toLowerCase(Locale.FRENCH);
            case 1: return fmt(value * 15) + " ml";
            case 2: return fmt(value * 5) + " ml";
            case 3: return fmt(value * 28.35) + " g";
            case 4: return fmt(value * 453.6) + " g";
            case 5: return fmt(value * 29.57) + " ml";
            case 6: return fmt((value - 32) * 5 / 9) + " °C" + thermo((value - 32) * 5 / 9);
            case 7: return fmt(value * 9 / 5 + 32) + " °F" + thermo(value);
            case 8: return fmt(value * 30) + " °C";
            default: return fmt(value * 2.54) + " cm";
        }
    }

    private static String thermo(double celsius) {
        double t = celsius / 30;
        if (t < 1 || t > 10) return "";
        return " (thermostat " + fmt(Math.round(t * 2) / 2.0) + ")";
    }

    /** Arrondi lisible : 5 près au-dessus de 100, 1 près au-dessus de 10, sinon 0,5 près ; virgule française. */
    static String fmt(double v) {
        double r = Math.abs(v) >= 100 ? Math.round(v / 5) * 5 : Math.abs(v) >= 10 ? Math.round(v) : Math.round(v * 2) / 2.0;
        if (r == Math.floor(r)) return String.valueOf((long) r);
        return String.valueOf(r).replace('.', ',');
    }

    // ---------- Moule ----------

    /** Coefficient pour passer d'un moule rond de diamètre a (ou carré de côté a) à b : (b / a)². */
    static double moldFactor(int fromCm, int toCm) {
        if (fromCm <= 0 || toCm <= 0) return 1;
        return (double) toCm * toCm / ((double) fromCm * fromCm);
    }

    // ---------- Journal ----------

    static final class Entry {
        long recipeId, date;
        int stars;
        String note;
        Entry(long r, long d, int s, String n) { recipeId = r; date = d; stars = s; note = n == null ? "" : n; }
    }

    static String stars(int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 1; i <= 5; i++) b.append(i <= n ? '★' : '☆');
        return b.toString();
    }

    /** Entrées d'une recette, la plus récente d'abord. */
    static ArrayList<Entry> of(ArrayList<Entry> all, long recipeId) {
        ArrayList<Entry> out = new ArrayList<>();
        for (Entry e : all) if (e.recipeId == recipeId) out.add(e);
        java.util.Collections.sort(out, new java.util.Comparator<Entry>() {
            public int compare(Entry a, Entry b) { return Long.compare(b.date, a.date); }
        });
        return out;
    }
}
