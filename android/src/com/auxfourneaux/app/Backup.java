package com.auxfourneaux.app;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Sauvegarde complète des recettes dans un fichier .zip (recettes.json + photos/…),
 * et restauration : les recettes absentes du téléphone sont ajoutées, celles déjà présentes sont gardées telles quelles.
 */
final class Backup {

    /** Écrit la sauvegarde ; renvoie le nombre de recettes sauvegardées. */
    static int write(Context c, OutputStream os) throws Exception {
        ArrayList<Store.Recipe> list = Store.recipes(c);
        ZipOutputStream zip = new ZipOutputStream(os);
        File json = new File(c.getFilesDir(), "recipes.json");
        zip.putNextEntry(new ZipEntry("recettes.json"));
        if (json.exists()) copy(new FileInputStream(json), zip, true);
        else zip.write("[]".getBytes("UTF-8"));
        zip.closeEntry();
        for (String extra : new String[]{"dishes.json", "cookings.json", "journal.json"}) { // plats habituels, cuissons (v1.0), journal (v1.1)
            File f = new File(c.getFilesDir(), extra);
            if (!f.exists()) continue;
            zip.putNextEntry(new ZipEntry(extra));
            copy(new FileInputStream(f), zip, true);
            zip.closeEntry();
        }
        HashSet<String> done = new HashSet<>();
        for (Store.Recipe r : list) {
            if (r.photo.isEmpty()) continue;
            File f = new File(r.photo);
            if (!f.exists() || !done.add(f.getName())) continue;
            zip.putNextEntry(new ZipEntry("photos/" + f.getName()));
            copy(new FileInputStream(f), zip, true);
            zip.closeEntry();
        }
        zip.finish();
        zip.flush();
        os.close();
        return list.size();
    }

    /** Restaure ; renvoie {ajoutées, déjà présentes}. Lève une exception si le fichier n'est pas une sauvegarde. */
    static int[] restore(Context c, InputStream is) throws Exception {
        ZipInputStream zip = new ZipInputStream(is);
        String json = null;
        HashMap<String, byte[]> photos = new HashMap<>();
        HashMap<String, String> extras = new HashMap<>();
        ZipEntry e;
        while ((e = zip.getNextEntry()) != null) {
            String name = e.getName();
            if (name.contains("..")) continue;
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            copy(zip, b, false);
            if (name.equals("recettes.json")) json = new String(b.toByteArray(), "UTF-8");
            else if (name.equals("dishes.json") || name.equals("cookings.json") || name.equals("journal.json")) extras.put(name, new String(b.toByteArray(), "UTF-8"));
            else if (name.startsWith("photos/") && name.length() > 7) photos.put(name.substring(7), b.toByteArray());
        }
        zip.close();
        if (json == null) throw new Exception("pas une sauvegarde Mes Recettes");

        ArrayList<Store.Recipe> mine = Store.recipes(c);
        HashSet<Long> ids = new HashSet<>();
        for (Store.Recipe r : mine) ids.add(r.id);
        File dir = new File(c.getFilesDir(), "photos");
        dir.mkdirs();
        int added = 0, kept = 0;
        for (Store.Recipe r : Store.parseRecipes(json)) {
            if (ids.contains(r.id)) { kept++; continue; }
            if (!r.photo.isEmpty()) {
                String file = new File(r.photo).getName();
                byte[] data = photos.get(file);
                if (data != null) {
                    File out = new File(dir, file);
                    if (!out.exists()) { FileOutputStream fo = new FileOutputStream(out); fo.write(data); fo.close(); }
                    r.photo = out.getAbsolutePath();
                } else {
                    r.photo = "";
                }
            }
            mine.add(r);
            ids.add(r.id);
            added++;
        }
        Store.saveRecipes(c, mine);
        restoreExtras(c, extras);
        return new int[]{added, kept};
    }

    /** Plats habituels et cuissons : on ajoute ceux qui manquent (même nom = déjà présent). */
    private static void restoreExtras(Context c, HashMap<String, String> extras) {
        if (extras.containsKey("dishes.json")) {
            java.util.ArrayList<Ideas.Dish> l = IdeasStore.dishes(c);
            try {
                org.json.JSONArray a = new org.json.JSONArray(extras.get("dishes.json"));
                for (int i = 0; i < a.length(); i++) {
                    org.json.JSONObject o = a.getJSONObject(i);
                    String n = o.optString("name");
                    boolean found = false;
                    for (Ideas.Dish d : l) if (d.name.equalsIgnoreCase(n)) found = true;
                    if (!found && !n.isEmpty()) l.add(new Ideas.Dish(n, IdeasStore.findRecipe(c, n), 0));
                }
                IdeasStore.saveDishes(c, l);
            } catch (Exception ignored) { }
        }
        if (extras.containsKey("journal.json")) { // ajoute les entrées absentes (même recette, même date = déjà là)
            java.util.ArrayList<Kitchen.Entry> l = IdeasStore.journal(c);
            try {
                org.json.JSONArray a = new org.json.JSONArray(extras.get("journal.json"));
                for (int i = 0; i < a.length(); i++) {
                    org.json.JSONObject o = a.getJSONObject(i);
                    long r = o.optLong("recipe"), d = o.optLong("date");
                    boolean found = false;
                    for (Kitchen.Entry e : l) if (e.recipeId == r && e.date == d) found = true;
                    if (!found) l.add(new Kitchen.Entry(r, d, o.optInt("stars", 0), o.optString("note")));
                }
                IdeasStore.saveJournal(c, l);
            } catch (Exception ignored) { }
        }
        if (extras.containsKey("cookings.json")) {
            java.util.ArrayList<Ideas.Cooking> l = IdeasStore.cookings(c);
            try {
                org.json.JSONArray a = new org.json.JSONArray(extras.get("cookings.json"));
                for (int i = 0; i < a.length(); i++) {
                    org.json.JSONObject o = a.getJSONObject(i);
                    String n = o.optString("name");
                    boolean found = false;
                    for (Ideas.Cooking k : l) if (k.name.equalsIgnoreCase(n)) found = true;
                    if (!found && !n.isEmpty()) l.add(new Ideas.Cooking(n, o.optInt("min", 1), o.optString("note")));
                }
                IdeasStore.saveCookings(c, l);
            } catch (Exception ignored) { }
        }
    }

    private static void copy(InputStream in, OutputStream out, boolean closeIn) throws Exception {
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        if (closeIn) in.close();
    }
}
