package com.auxfourneaux.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Recettes et liste de courses, enregistrées en JSON dans le stockage privé de l'application. */
final class Store {

    static final class Recipe {
        long id;
        String name = "";
        int servings = 4;
        String yieldUnit = "personnes";   // « personnes », « crêpes », « pains »…
        String photo = "";
        String source = "";   // lien d'origine (recette importée, Marmiton…)
        String video = "";    // lien de la recette en vidéo (YouTube, Instagram…)
        String notes = "";
        int prep, cook, rest;             // temps en minutes (0 = pas indiqué)
        int total() { return prep + cook + rest; }
        String group = "";                              // ex. « Pains », « Desserts »
        ArrayList<String> tags = new ArrayList<>();     // ex. levain, rapide
        boolean fav;          // favori ★
        long lastUsed;        // dernière ouverture de la fiche (ms)
        int uses;             // nombre d'ouvertures
        ArrayList<Qty.Ing> ings = new ArrayList<>();
        ArrayList<String> steps = new ArrayList<>();
    }

    static final class Item {
        long id;
        Qty.Ing ing;
        boolean done;
    }

    private static long seq = 0;

    static synchronized long nextId() { return System.currentTimeMillis() * 1000 + (seq++ % 1000); }

    // ---------- fichiers ----------

    static String read(Context c, String f) {
        try {
            File file = new File(c.getFilesDir(), f);
            if (!file.exists()) return null;
            byte[] b = new byte[(int) file.length()];
            FileInputStream in = new FileInputStream(file);
            int off = 0, r;
            while (off < b.length && (r = in.read(b, off, b.length - off)) > 0) off += r;
            in.close();
            return new String(b, "UTF-8");
        } catch (Exception e) { return null; }
    }

    static void write(Context c, String f, String s) {
        try {
            File tmp = new File(c.getFilesDir(), f + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(s.getBytes("UTF-8"));
            out.close();
            tmp.renameTo(new File(c.getFilesDir(), f));
        } catch (Exception ignored) { }
    }

    private static JSONObject ingJson(Qty.Ing g) throws Exception {
        return new JSONObject().put("q", g.qty).put("u", g.unit).put("n", g.name);
    }

    private static Qty.Ing ingFrom(JSONObject o) {
        return new Qty.Ing(o.optDouble("q", 0), o.optString("u", ""), o.optString("n", ""));
    }

    // ---------- recettes ----------

    static synchronized ArrayList<Recipe> recipes(Context c) {
        return parseRecipes(read(c, "recipes.json"));
    }

    /** Lit une liste de recettes au format JSON de l'application (fichier interne ou sauvegarde). */
    static ArrayList<Recipe> parseRecipes(String s) {
        ArrayList<Recipe> list = new ArrayList<>();
        try {
            if (s == null) return list;
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Recipe r = new Recipe();
                r.id = o.getLong("id");
                r.name = o.optString("name");
                r.servings = o.optInt("servings", 4);
                r.yieldUnit = o.optString("unit", "personnes");
                r.fav = o.optBoolean("fav");
                r.lastUsed = o.optLong("lastUsed");
                r.uses = o.optInt("uses");
                r.photo = o.optString("photo", "");
                r.source = o.optString("source", "");
                r.video = o.optString("video", "");
                r.notes = o.optString("notes", "");
                r.prep = o.optInt("prep", 0);
                r.cook = o.optInt("cook", 0);
                r.rest = o.optInt("rest", 0);
                r.group = o.optString("group", "");
                JSONArray tg = o.optJSONArray("tags");
                if (tg != null) for (int j = 0; j < tg.length(); j++) r.tags.add(tg.getString(j));
                JSONArray ig = o.optJSONArray("ings");
                if (ig != null) for (int j = 0; j < ig.length(); j++) r.ings.add(ingFrom(ig.getJSONObject(j)));
                JSONArray st = o.optJSONArray("steps");
                if (st != null) for (int j = 0; j < st.length(); j++) r.steps.add(st.getString(j));
                list.add(r);
            }
        } catch (Exception ignored) { }
        return list;
    }

    static synchronized void saveRecipes(Context c, List<Recipe> list) {
        try {
            JSONArray a = new JSONArray();
            for (Recipe r : list) {
                JSONArray ig = new JSONArray();
                for (Qty.Ing g : r.ings) ig.put(ingJson(g));
                JSONArray st = new JSONArray();
                for (String s : r.steps) st.put(s);
                JSONArray tg = new JSONArray();
                for (String t : r.tags) tg.put(t);
                a.put(new JSONObject().put("id", r.id).put("name", r.name).put("servings", r.servings).put("unit", r.yieldUnit)
                        .put("fav", r.fav).put("lastUsed", r.lastUsed).put("uses", r.uses)
                        .put("photo", r.photo).put("source", r.source).put("video", r.video).put("notes", r.notes).put("prep", r.prep).put("cook", r.cook).put("rest", r.rest).put("group", r.group).put("tags", tg).put("ings", ig).put("steps", st));
            }
            write(c, "recipes.json", a.toString());
        } catch (Exception ignored) { }
    }

    static synchronized Recipe find(Context c, long id) {
        for (Recipe r : recipes(c)) if (r.id == id) return r;
        return null;
    }

    static synchronized void putRecipe(Context c, Recipe r) {
        ArrayList<Recipe> list = recipes(c);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id == r.id) { list.set(i, r); found = true; }
        if (!found) list.add(0, r);
        saveRecipes(c, list);
    }

    static synchronized void deleteRecipe(Context c, long id) {
        ArrayList<Recipe> list = recipes(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == id) {
                if (!list.get(i).photo.isEmpty()) new File(list.get(i).photo).delete();
                list.remove(i);
            }
        }
        saveRecipes(c, list);
    }

    /** Recette créée à partir d'un import (page web, fichier ou texte). */
    static Recipe fromImport(RecipeParser.Result res) {
        Recipe r = new Recipe();
        r.id = nextId();
        r.name = res.name;
        r.servings = res.servings;
        r.yieldUnit = res.yieldUnit;
        r.source = res.source;
        r.video = res.video;
        r.notes = res.notes;
        r.prep = res.prep;
        r.cook = res.cook;
        r.rest = res.rest;
        r.group = res.group;
        r.tags.addAll(res.tags);
        for (String line : res.ings) { Qty.Ing g = Qty.parse(line); if (g != null) r.ings.add(g); }
        r.steps.addAll(res.steps);
        return r;
    }

    /** Ajoute la recette, ou remplace celle qui porte déjà le même nom (garde sa photo, favori, historique).
     *  Renvoie true si une recette existante a été mise à jour. */
    static synchronized boolean putOrReplaceByName(Context c, Recipe r) {
        for (Recipe old : recipes(c)) {
            if (old.name.trim().equalsIgnoreCase(r.name.trim())) {
                r.id = old.id;
                if (r.photo.isEmpty()) r.photo = old.photo;
                r.fav = old.fav;
                r.lastUsed = old.lastUsed;
                r.uses = old.uses;
                putRecipe(c, r);
                return true;
            }
        }
        putRecipe(c, r);
        return false;
    }

    /** Note l'ouverture d'une fiche (tri « dernière utilisation » et « plus utilisées »). */
    static synchronized void touch(Context c, long id) {
        ArrayList<Recipe> list = recipes(c);
        for (Recipe r : list) if (r.id == id) { r.lastUsed = System.currentTimeMillis(); r.uses++; }
        saveRecipes(c, list);
    }

    static synchronized void setFav(Context c, long id, boolean fav) {
        ArrayList<Recipe> list = recipes(c);
        for (Recipe r : list) if (r.id == id) r.fav = fav;
        saveRecipes(c, list);
    }

    /** « 20 crêpes », « 1 crêpe », « 4 personnes », « 1 personne ». */
    static String yieldText(int n, String unit) {
        String u = unit == null || unit.trim().isEmpty() ? "personnes" : unit.trim();
        if (n <= 1) {
            int sp = u.indexOf(' ');
            String w = sp < 0 ? u : u.substring(0, sp), rest = sp < 0 ? "" : u.substring(sp);
            if (w.endsWith("aux")) w = w.substring(0, w.length() - 3) + "al";
            else if (w.endsWith("s") && w.length() > 2) w = w.substring(0, w.length() - 1);
            u = w + rest;
        }
        return n + " " + u;
    }

    /** Groupes existants, triés. */
    static ArrayList<String> groups(List<Recipe> list) {
        java.util.TreeSet<String> set = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Recipe r : list) if (!r.group.isEmpty()) set.add(r.group);
        return new ArrayList<>(set);
    }

    // ---------- liste de courses ----------

    static synchronized ArrayList<Item> list(Context c) {
        ArrayList<Item> items = new ArrayList<>();
        try {
            String s = read(c, "list.json");
            if (s == null) return items;
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.id = o.getLong("id");
                it.ing = ingFrom(o);
                it.done = o.optBoolean("done");
                items.add(it);
            }
        } catch (Exception ignored) { }
        return items;
    }

    static synchronized void saveList(Context c, List<Item> items) {
        try {
            JSONArray a = new JSONArray();
            for (Item it : items) a.put(ingJson(it.ing).put("id", it.id).put("done", it.done));
            write(c, "list.json", a.toString());
        } catch (Exception ignored) { }
        ListWidget.refresh(c);
    }

    /** Ajoute des ingrédients en fusionnant les doublons non cochés. Renvoie le nombre ajouté. */
    static synchronized int addToList(Context c, List<Qty.Ing> ings) {
        ArrayList<Item> items = list(c);
        int n = 0;
        for (Qty.Ing g : ings) {
            if (g == null || g.name.isEmpty()) continue;
            boolean merged = false;
            for (Item it : items) if (!it.done && Qty.merge(it.ing, g)) { merged = true; break; }
            if (!merged) {
                Item it = new Item();
                it.id = nextId();
                it.ing = new Qty.Ing(g.qty, g.unit, g.name);
                items.add(it);
            }
            n++;
        }
        saveList(c, items);
        return n;
    }

    static synchronized void toggle(Context c, long id) {
        ArrayList<Item> items = list(c);
        for (Item it : items) if (it.id == id) it.done = !it.done;
        saveList(c, items);
    }

    /** Ordre d'affichage : à acheter d'abord, cochés en bas. */
    static ArrayList<Item> sorted(List<Item> items) {
        ArrayList<Item> out = new ArrayList<>();
        for (Item it : items) if (!it.done) out.add(it);
        for (Item it : items) if (it.done) out.add(it);
        return out;
    }
}
