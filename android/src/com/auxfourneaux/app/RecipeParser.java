package com.auxfourneaux.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lit une recette dans une page web (Marmiton et la plupart des sites de cuisine) grâce au bloc
 * « schema.org Recipe » que ces sites publient pour Google. Logique pure, sans Android.
 */
final class RecipeParser {
    static final class Result {
        String name = "";
        int servings = 4;
        String yieldUnit = "personnes";
        List<String> ings = new ArrayList<>();
        List<String> steps = new ArrayList<>();
        String image = "";
        String notes = "";
        String source = "";
        String video = "";
        String group = "";
        List<String> tags = new ArrayList<>();
        int prep, cook, rest; // minutes
    }

    // ---------- Recette en texte (fichier .txt, texte copié, message WhatsApp de l'application) ----------

    /**
     * Format attendu (souple) :
     *   première ligne = nom ; « Personnes : 8 » ou « Pour 8 personnes » ;
     *   puis des titres « Ingrédients », « Étapes » (ou « Préparation »), « Notes » (ou « Astuces »),
     *   écrits seuls sur leur ligne, avec ou sans #, *, « : ». Puces et numéros sont retirés.
     * null si aucun ingrédient n'est trouvé.
     */
    /** Plusieurs recettes dans un même texte, séparées par une ligne « ===== ». Liste vide si aucune. */
    static List<Result> parseAll(String text) {
        List<Result> out = new ArrayList<>();
        if (text == null) return out;
        for (String part : text.replace("\r", "").split("(?m)^\\s*={3,}\\s*$")) {
            Result r = parseText(part);
            if (r != null) out.add(r);
        }
        return out;
    }

    static Result parseText(String text) {
        if (text == null) return null;
        Result r = new Result();
        r.servings = -1;
        int section = 0; // 0 = en-tête, 1 = ingrédients, 2 = étapes, 3 = notes
        StringBuilder notes = new StringBuilder();
        // « Pour : 20 crêpes », « Quantité : 8 pains », « Personnes : 4 », « Pour 6 personnes »
        Pattern yieldLine = Pattern.compile("(?i)^\\**\\s*(?:pour|quantité|quantite|rendement|personnes?)\\s*:?\\s*(\\d+)\\s*(.*)$");
        Pattern serv = Pattern.compile("(?i)(?:personnes?|pers\\.?|parts?)\\s*:?\\s*(\\d+)|(\\d+)\\s*(?:personnes?|pers\\b|parts?)");
        for (String raw : text.replace("\r", "").split("\n")) {
            String line = raw.trim();
            String head = heading(line);
            if (head != null) {
                section = head.equals("ing") ? 1 : head.equals("steps") ? 2 : 3;
                continue;
            }
            if (line.isEmpty()) { if (section == 3 && notes.length() > 0) notes.append('\n'); continue; }
            if (line.toLowerCase().replace(" ", "").startsWith("source:")) {
                String u = findUrl(line);
                if (u != null) { r.source = u; continue; }
            }
            String lv = Search.norm(line).replace(" ", "").replace("*", "");
            if (lv.startsWith("video:") || lv.startsWith("lienvideo:") || lv.startsWith("recetteenvideo:")) {
                String u = findUrl(line);
                if (u != null) { r.video = u; continue; }
            }
            if (section == 0 && !r.name.isEmpty()) {
                String low = line.toLowerCase().replace("*", "").trim();
                if (low.startsWith("groupe") && line.contains(":")) { r.group = line.substring(line.indexOf(':') + 1).replace("*", "").trim(); continue; }
                // Temps : seulement si la ligne n'est qu'une durée (« Cuisson : 25 min à 200 °C » reste une étape)
                if (line.contains(":")) {
                    String after = line.substring(line.indexOf(':') + 1).replace("*", "");
                    String key = low.replace("*", "").trim();
                    if (Times.isPure(after)) {
                        if (key.startsWith("préparation") || key.startsWith("preparation")) { r.prep = Times.parse(after); continue; }
                        if (key.startsWith("cuisson")) { r.cook = Times.parse(after); continue; }
                        if (key.startsWith("repos") || key.startsWith("attente") || key.startsWith("levée") || key.startsWith("levee")) { r.rest = Times.parse(after); continue; }
                    }
                }
                if (low.startsWith("tags") && line.contains(":")) { r.tags = splitTags(line.substring(line.indexOf(':') + 1)); continue; }
            }
            if (section == 0) {
                if (r.name.isEmpty()) { r.name = line.replaceAll("^[#*\\s🍽️]+|[*\\s]+$", "").trim(); continue; }
                Matcher y = yieldLine.matcher(line);
                if (r.servings < 0 && y.find()) {
                    r.servings = Integer.parseInt(y.group(1));
                    String u = y.group(2).replaceAll("[*.:;!]+$", "").trim();
                    if (!u.isEmpty()) r.yieldUnit = u;
                    continue;
                }
                Matcher m = serv.matcher(line);
                if (r.servings < 0 && m.find()) r.servings = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
            } else if (section == 1) {
                String t = line.replaceAll("^[•·*\\-–]+\\s*", "").trim();
                if (!t.isEmpty()) r.ings.add(t);
            } else if (section == 2) {
                String t = line.replaceAll("^(?:[•·*\\-–]+|\\d+\\s*[.)])\\s*", "").trim();
                if (!t.isEmpty()) r.steps.add(t);
            } else {
                notes.append(line).append('\n');
            }
        }
        r.notes = notes.toString().trim();
        if (r.servings < 1 || r.servings > 99) r.servings = 4;
        if (r.name.isEmpty() || r.ings.isEmpty()) return null;
        return r;
    }

    /** « ## Ingrédients », « *Préparation* », « Notes : » → ing / steps / notes ; sinon null. */
    private static String heading(String line) {
        String k = line.replaceAll("[#*_:=\\s]", "").toLowerCase()
                .replace("é", "e").replace("è", "e");
        if (k.isEmpty() || k.length() > 20) return null;
        if (k.equals("ingredients") || k.equals("ingredient")) return "ing";
        if (k.equals("etapes") || k.equals("etape") || k.equals("preparation") || k.equals("instructions")) return "steps";
        if (k.equals("notes") || k.equals("note") || k.equals("astuces") || k.equals("astuce") || k.equals("conseils")) return "notes";
        return null;
    }

    private static final Pattern LD = Pattern.compile(
            "<script[^>]*application/ld\\+json[^>]*>(.*?)</script>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern URL = Pattern.compile("https?://[^\\s\"'<>]+");

    /** Premier lien trouvé dans un texte partagé (« Découvre cette recette : https://… »). */
    static String findUrl(String text) {
        if (text == null) return null;
        Matcher m = URL.matcher(text);
        return m.find() ? m.group() : null;
    }

    /** null si la page ne contient pas de recette lisible. */
    static Result parse(String html) {
        Matcher m = LD.matcher(html);
        while (m.find()) {
            String block = m.group(1).trim();
            if (block.startsWith("<!--")) block = block.replaceAll("^<!--|-->$", "").trim();
            Object root;
            try { root = Json.parse(block); } catch (Exception e) { continue; }
            Map<?, ?> recipe = findRecipe(root, 0);
            if (recipe != null) {
                Result r = build(recipe);
                if (!r.name.isEmpty() && !r.ings.isEmpty()) return r;
            }
        }
        return fromPageText(html);
    }

    // ---------- Pages sans bloc schema.org (Julie Andrieu…) : lecture des titres de la page ----------

    private static final String H = "\uE000H"; // usage privé : pas retiré par trim()
    private static final Pattern DROP = Pattern.compile(
            "<(script|style|noscript|svg|header|footer|nav|form|button|select|iframe)\\b[^>]*>.*?</\\1\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern OG_IMAGE = Pattern.compile(
            "<meta[^>]+property=[\"']og:image[\"'][^>]*content=[\"']([^\"']+)[\"']|<meta[^>]+content=[\"']([^\"']+)[\"'][^>]*property=[\"']og:image[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_TITLE = Pattern.compile(
            "<meta[^>]+property=[\"']og:title[\"'][^>]*content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern SERVES = Pattern.compile("(?i)\\bpour\\s*:?\\s*(\\d{1,2})(?:\\s*(?:à|a|-)\\s*(\\d{1,2}))?\\s+([a-zà-ÿ]{3,20})");

    /** Lignes de texte de la page ; les titres h1 à h6 sont marqués « \uE000H<niveau> ». */
    static List<String> pageLines(String html) {
        String s = DROP.matcher(html).replaceAll(" ");
        s = s.replaceAll("(?s)<!--.*?-->", " ");
        s = s.replaceAll("(?i)<h([1-6])\\b[^>]*>", "\n" + H + "$1 ");
        s = s.replaceAll("(?i)</h[1-6]\\s*>|<br\\s*/?>|</p\\s*>|<li\\b[^>]*>|</li\\s*>|</div\\s*>|</tr\\s*>|</dt\\s*>|</dd\\s*>", "\n");
        s = s.replaceAll("<[^>]*>", " ");
        s = decodeEntities(s).replace('\u00a0', ' ');
        List<String> out = new ArrayList<>();
        for (String line : s.split("\n")) {
            String t = line.replaceAll("[ \\t\\r]+", " ").trim();
            if (t.isEmpty() || t.equals(H.trim())) continue;
            if (t.startsWith(H) && t.length() <= H.length() + 2) continue; // titre vide
            out.add(t);
        }
        return out;
    }

    private static boolean isHeading(String l) { return l.startsWith(H); }
    private static int level(String l) { return l.charAt(H.length()) - '0'; }
    private static String text(String l) { return isHeading(l) ? l.substring(H.length() + 1).trim() : l; }

    private static boolean ingHeading(String t) { return Search.norm(t).replaceAll("[^a-z ]", "").trim().startsWith("ingredient"); }

    private static boolean stepHeading(String t) {
        String k = Search.norm(t).replaceAll("[^a-z ]", " ").replaceAll(" +", " ").trim();
        String[] starts = {"preparation", "etape", "la recette", "recette pas", "pas a pas", "instructions", "realisation", "deroule", "methode", "progression", "la preparation", "les etapes"};
        for (String w : starts) if (k.startsWith(w)) return true;
        return false;
    }

    private static boolean stopLine(String t) {
        String k = Search.norm(t);
        String[] stops = {"partager", "commentaire", "vous aimerez", "a decouvrir", "recettes similaires", "newsletter", "imprimer la recette", "voir aussi", "dans la meme categorie", "notez cette recette"};
        for (String w : stops) if (k.startsWith(w)) return true;
        return false;
    }

    /** Recette lue d'après les titres « Ingrédients » et « Préparation / La recette pas à pas… ». null si introuvable. */
    static Result fromPageText(String html) {
        List<String> lines = pageLines(html);
        int ing = -1, step = -1;
        for (int i = 0; i < lines.size(); i++) {
            String t = text(lines.get(i));
            if (ing < 0 && t.length() <= 40 && ingHeading(t)) ing = i;
            else if (ing >= 0 && t.length() <= 60 && stepHeading(t) && (isHeading(lines.get(i)) || t.length() <= 30)) { step = i; break; }
        }
        if (ing < 0 || step < 0) return null;
        Result r = new Result();
        for (String l : lines) if (l.startsWith(H + "1")) { r.name = text(l); break; }
        if (r.name.isEmpty()) {
            Matcher m = OG_TITLE.matcher(html);
            if (m.find()) r.name = decodeEntities(m.group(1)).trim();
        }
        if (r.name.isEmpty()) return null;
        for (int i = ing + 1; i < step; i++) {
            String t = text(lines.get(i)).replaceAll("^[•·*\\-–]\\s*", "").trim();
            if (isHeading(lines.get(i)) || t.endsWith(":") || t.length() > 160 || t.length() < 2) continue; // « Pour la garniture : »
            r.ings.add(t);
        }
        int stepLevel = isHeading(lines.get(step)) ? level(lines.get(step)) : 9;
        for (int i = step + 1; i < lines.size() && r.steps.size() < 60; i++) {
            String l = lines.get(i), t = text(l);
            if (stopLine(t)) break;
            if (isHeading(l)) {
                if (Search.norm(t).matches("(etape|step)\\s*\\d+.*")) continue; // « Étape 2 »
                if (level(l) <= stepLevel || r.steps.size() > 0) break;
                continue;
            }
            t = t.replaceAll("^\\d{1,2}\\s*[.)]\\s*", "").trim();
            if (t.length() < 4 || t.matches("\\d+")) continue;
            r.steps.add(t);
        }
        // temps et quantité, cherchés avant les ingrédients
        for (int i = 0; i < ing; i++) {
            String t = text(lines.get(i)), k = Search.norm(t);
            String rest = t.indexOf(':') > 0 ? t.substring(t.indexOf(':') + 1).trim() : t.replaceFirst("^\\S+\\s*", "");
            if (k.startsWith("preparation") && Times.isPure(rest)) r.prep = Times.parse(rest);
            else if (k.startsWith("cuisson") && Times.isPure(rest)) r.cook = Times.parse(rest);
            else if ((k.startsWith("repos") || k.startsWith("levee") || k.startsWith("attente")) && Times.parse(rest) > 0 && rest.length() < 30) r.rest = Times.parse(rest);
            Matcher m = SERVES.matcher(t);
            if (r.servings == 4 && m.find()) {
                int n = Integer.parseInt(m.group(2) != null ? m.group(2) : m.group(1));
                if (n >= 1 && n <= 99) { r.servings = n; r.yieldUnit = m.group(3).toLowerCase(); }
            }
        }
        Matcher im = OG_IMAGE.matcher(html);
        if (im.find()) r.image = decodeEntities(im.group(1) != null ? im.group(1) : im.group(2)).trim();
        return r.ings.isEmpty() || r.steps.isEmpty() ? null : r;
    }

    private static Map<?, ?> findRecipe(Object o, int depth) {
        if (depth > 6 || o == null) return null;
        if (o instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) o;
            if (isRecipe(m.get("@type"))) return m;
            for (Object v : m.values()) { Map<?, ?> r = findRecipe(v, depth + 1); if (r != null) return r; }
        } else if (o instanceof List) {
            for (Object v : (List<?>) o) { Map<?, ?> r = findRecipe(v, depth + 1); if (r != null) return r; }
        }
        return null;
    }

    private static boolean isRecipe(Object type) {
        if ("Recipe".equals(type)) return true;
        if (type instanceof List) for (Object t : (List<?>) type) if ("Recipe".equals(t)) return true;
        return false;
    }

    private static Result build(Map<?, ?> m) {
        Result r = new Result();
        r.name = clean(str(m.get("name")));

        Object y = m.get("recipeYield");
        if (y instanceof List && !((List<?>) y).isEmpty()) y = ((List<?>) y).get(0);
        if (y instanceof Double) r.servings = (int) Math.round((Double) y);
        else if (y instanceof String) {
            Matcher d = Pattern.compile("(\\d+)\\s*([^\\d,(]*)").matcher((String) y);
            if (d.find()) {
                r.servings = Integer.parseInt(d.group(1));
                String u = clean(d.group(2));
                if (u.length() > 1 && u.length() < 30) r.yieldUnit = u.toLowerCase();
            }
        }
        if (r.servings < 1 || r.servings > 99) r.servings = 4;

        Object ing = m.get("recipeIngredient");
        if (ing == null) ing = m.get("ingredients");
        if (ing instanceof List) for (Object o : (List<?>) ing) {
            String t = clean(str(o));
            if (!t.isEmpty()) r.ings.add(t);
        }

        addSteps(m.get("recipeInstructions"), r.steps, 0);

        Object cat = m.get("recipeCategory");
        if (cat instanceof List && !((List<?>) cat).isEmpty()) cat = ((List<?>) cat).get(0);
        if (cat instanceof String) r.group = capitalize(clean((String) cat));
        Object kw = m.get("keywords");
        if (kw instanceof List) { StringBuilder b = new StringBuilder(); for (Object o : (List<?>) kw) b.append(str(o)).append(','); kw = b.toString(); }
        if (kw instanceof String) {
            r.tags = splitTags(clean((String) kw));
            while (r.tags.size() > 6) r.tags.remove(r.tags.size() - 1);
        }

        r.prep = Times.iso(str(m.get("prepTime")));
        r.cook = Times.iso(str(m.get("cookTime")));
        int total = Times.iso(str(m.get("totalTime")));
        if (total > r.prep + r.cook) r.rest = total - r.prep - r.cook; // le reste du temps total : repos, levée, attente

        Object img = m.get("image");
        if (img instanceof List && !((List<?>) img).isEmpty()) img = ((List<?>) img).get(0);
        if (img instanceof Map) img = ((Map<?, ?>) img).get("url");
        if (img instanceof String) r.image = ((String) img).trim();

        // vidéo de la recette (schema.org VideoObject)
        Object vid = m.get("video");
        if (vid instanceof List && !((List<?>) vid).isEmpty()) vid = ((List<?>) vid).get(0);
        if (vid instanceof Map) {
            Map<?, ?> v = (Map<?, ?>) vid;
            for (String k : new String[]{"url", "embedUrl", "contentUrl"}) {
                String u = str(v.get(k)).trim();
                if (Links.clean(u) != null) { r.video = u; break; }
            }
        }
        return r;
    }

    private static void addSteps(Object o, List<String> out, int depth) {
        if (o == null || depth > 4) return;
        if (o instanceof String) {
            for (String line : ((String) o).split("\\r?\\n|<br\\s*/?>|</p>|</li>")) {
                String t = clean(line);
                if (!t.isEmpty()) out.add(t);
            }
        } else if (o instanceof List) {
            for (Object v : (List<?>) o) addSteps(v, out, depth + 1);
        } else if (o instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) o;
            if (m.get("itemListElement") != null) addSteps(m.get("itemListElement"), out, depth + 1); // HowToSection
            else if (m.get("text") != null) addSteps(m.get("text"), out, depth + 1);              // HowToStep
            else if (m.get("name") != null) addSteps(m.get("name"), out, depth + 1);
        }
    }

    /** « levain, Cocotte ;#rapide » → [levain, cocotte, rapide] (sans doublons). */
    static List<String> splitTags(String s) {
        List<String> out = new ArrayList<>();
        for (String t : s.split("[,;]")) {
            t = t.replace("#", "").trim().toLowerCase();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    static String capitalize(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase() + s.substring(1); }

    private static String str(Object o) { return o instanceof String ? (String) o : o == null ? "" : String.valueOf(o); }

    /** Retire les balises HTML, décode les entités courantes et resserre les espaces. */
    static String clean(String s) {
        s = s.replaceAll("<[^>]+>", " ");
        s = decodeEntities(s);
        s = s.replace(' ', ' ').replaceAll("\\s+", " ").trim();
        return s;
    }

    private static final java.util.HashMap<String, String> NAMED = new java.util.HashMap<>();
    static {
        String[] kv = {"eacute", "é", "egrave", "è", "ecirc", "ê", "euml", "ë", "agrave", "à", "acirc", "â",
                "icirc", "î", "iuml", "ï", "ocirc", "ô", "ugrave", "ù", "ucirc", "û", "ccedil", "ç", "oelig", "œ",
                "Eacute", "É", "deg", "°", "frac12", "½", "frac14", "¼", "frac34", "¾", "rsquo", "’", "lsquo", "‘",
                "hellip", "…", "laquo", "«", "raquo", "»", "ndash", "–", "mdash", "—"};
        for (int i = 0; i < kv.length; i += 2) NAMED.put(kv[i], kv[i + 1]);
    }

    private static String decodeEntities(String s) {
        if (s.indexOf('&') < 0) return s;
        Matcher m = Pattern.compile("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z][a-zA-Z0-9]*);").matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String e = m.group(1), rep;
            if (e.startsWith("#x")) rep = String.valueOf((char) Integer.parseInt(e.substring(2), 16));
            else if (e.startsWith("#")) rep = String.valueOf((char) Integer.parseInt(e.substring(1)));
            else if (e.equals("amp")) rep = "&";
            else if (e.equals("quot")) rep = "\"";
            else if (e.equals("apos")) rep = "'";
            else if (e.equals("lt")) rep = "<";
            else if (e.equals("gt")) rep = ">";
            else if (e.equals("nbsp")) rep = " ";
            else if (NAMED.containsKey(e)) rep = NAMED.get(e);
            else rep = m.group();
            m.appendReplacement(b, Matcher.quoteReplacement(rep));
        }
        m.appendTail(b);
        return b.toString();
    }
}
