package com.auxfourneaux.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** Fichiers des idées de repas : plats habituels (dishes.json), cuissons (cookings.json), menu de la semaine (week.json). */
final class IdeasStore {

    // ---------- Plats habituels ----------

    static synchronized ArrayList<Ideas.Dish> dishes(Context c) {
        ArrayList<Ideas.Dish> l = new ArrayList<>();
        String s = Store.read(c, "dishes.json");
        if (s == null) return l; // Aux Fourneaux démarre vide : pas de plats d'exemple
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Ideas.Dish(o.optString("name"), o.optLong("recipe", 0), o.optLong("last", 0)));
            }
        } catch (Exception ignored) { }
        return l;
    }

    static synchronized void saveDishes(Context c, ArrayList<Ideas.Dish> l) {
        try {
            JSONArray a = new JSONArray();
            for (Ideas.Dish d : l) a.put(new JSONObject().put("name", d.name).put("recipe", d.recipeId).put("last", d.last));
            Store.write(c, "dishes.json", a.toString());
        } catch (Exception ignored) { }
    }

    /** Recette dont le nom correspond (accents et majuscules ignorés), 0 sinon. */
    static long findRecipe(Context c, String name) {
        String k = Search.norm(name).trim();
        for (Store.Recipe r : Store.recipes(c)) if (Search.norm(r.name).trim().equals(k)) return r.id;
        return 0;
    }

    /** Le plat de cette recette dans le tirage au sort (lié, ou même nom), sinon -1. */
    static int drawIndex(ArrayList<Ideas.Dish> l, Store.Recipe r) {
        String k = Search.norm(r.name).trim();
        for (int i = 0; i < l.size(); i++) {
            Ideas.Dish d = l.get(i);
            if (d.recipeId == r.id || Search.norm(d.name).trim().equals(k)) return i;
        }
        return -1;
    }

    /** Le plat a été choisi aujourd'hui : il ne sera pas re-proposé pendant quelques jours. */
    static synchronized void chosen(Context c, String name) {
        ArrayList<Ideas.Dish> l = dishes(c);
        for (Ideas.Dish d : l) if (d.name.equalsIgnoreCase(name)) d.last = System.currentTimeMillis();
        saveDishes(c, l);
    }

    // ---------- Cuissons ----------

    static synchronized ArrayList<Ideas.Cooking> cookings(Context c) {
        String s = Store.read(c, "cookings.json");
        if (s == null) return Ideas.defaultCookings();
        ArrayList<Ideas.Cooking> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String n = o.optString("name");
                l.add(new Ideas.Cooking(n, o.optInt("min", 1), o.optString("note"),
                        o.has("stirs") ? o.optInt("stirs", 0) : Ideas.defaultStirs(n)));
            }
        } catch (Exception e) { return Ideas.defaultCookings(); }
        return l;
    }

    static synchronized void saveCookings(Context c, ArrayList<Ideas.Cooking> l) {
        try {
            JSONArray a = new JSONArray();
            for (Ideas.Cooking k : l) a.put(new JSONObject().put("name", k.name).put("min", k.minutes).put("note", k.note).put("stirs", k.stirs));
            Store.write(c, "cookings.json", a.toString());
        } catch (Exception ignored) { }
    }

    // ---------- Journal de cuisine ----------

    static synchronized ArrayList<Kitchen.Entry> journal(Context c) {
        ArrayList<Kitchen.Entry> l = new ArrayList<>();
        String s = Store.read(c, "journal.json");
        if (s == null) return l;
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Kitchen.Entry(o.optLong("recipe"), o.optLong("date"), o.optInt("stars", 0), o.optString("note")));
            }
        } catch (Exception ignored) { }
        return l;
    }

    static synchronized void saveJournal(Context c, ArrayList<Kitchen.Entry> l) {
        try {
            JSONArray a = new JSONArray();
            for (Kitchen.Entry e : l) a.put(new JSONObject().put("recipe", e.recipeId).put("date", e.date).put("stars", e.stars).put("note", e.note));
            Store.write(c, "journal.json", a.toString());
        } catch (Exception ignored) { }
    }

    /** Recette faite aujourd'hui : entrée au journal, et les plats habituels liés ne sont plus tirés au sort pendant quelques jours. */
    static synchronized void cooked(Context c, long recipeId, int stars, String note) {
        ArrayList<Kitchen.Entry> l = journal(c);
        l.add(new Kitchen.Entry(recipeId, System.currentTimeMillis(), stars, note));
        saveJournal(c, l);
        ArrayList<Ideas.Dish> ds = dishes(c);
        boolean changed = false;
        for (Ideas.Dish d : ds) if (d.recipeId == recipeId) { d.last = System.currentTimeMillis(); changed = true; }
        if (changed) saveDishes(c, ds);
    }

    // ---------- Menu de la semaine ----------

    /** Noms des plats du menu, du jour de départ au 7e jour ; liste vide s'il n'y a pas de menu. */
    static synchronized ArrayList<String> week(Context c) {
        ArrayList<String> l = new ArrayList<>();
        String s = Store.read(c, "week.json");
        if (s == null) return l;
        try {
            JSONArray a = new JSONObject(s).getJSONArray("dishes");
            for (int i = 0; i < a.length(); i++) l.add(a.getString(i));
        } catch (Exception ignored) { }
        return l;
    }

    static synchronized long weekStart(Context c) {
        String s = Store.read(c, "week.json");
        try { return s == null ? 0 : new JSONObject(s).optLong("start", 0); } catch (Exception e) { return 0; }
    }

    static synchronized void saveWeek(Context c, long start, ArrayList<String> names) {
        try {
            JSONArray a = new JSONArray();
            for (String n : names) a.put(n);
            Store.write(c, "week.json", new JSONObject().put("start", start).put("dishes", a).toString());
        } catch (Exception ignored) { }
    }
}
