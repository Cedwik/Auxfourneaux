package com.auxfourneaux.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashSet;

/**
 * Synchronisation avec le site Aux Fourneaux (serveur sur le Zima, par Tailscale).
 * Le téléphone envoie ses fichiers et l'état commun de la dernière fois ; le serveur fusionne et renvoie le résultat.
 */
final class Sync {
    static final String[] FILES = {"recipes", "list", "dishes", "cookings", "journal", "week"};
    private static final String BASE = "sync_base.json";
    private static final long CHECK_EVERY = 14 * 1000L; // regarder s'il y a du nouveau sur le site, au plus toutes les 15 s environ
    private static final int PHOTO_MAX = 8 * 1024 * 1024;
    private static volatile boolean running = false;

    interface Done { void done(boolean ok, boolean changed, String message); }

    private Sync() { }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sync", 0); }
    static String address(Context c) { return prefs(c).getString("address", ""); }
    static boolean configured(Context c) { return !address(c).isEmpty() && !Secret.get(c).isEmpty(); }

    /** Préfixe du secret quand l'appli est reliée par un compte (nom et mot de passe) : le jeton de session suit. */
    static final String SESSION = "session:";

    /** Relié avec un compte (sinon avec le code d'accès du propriétaire). */
    static boolean byAccount(Context c) { return Secret.get(c).startsWith(SESSION); }

    /**
     * Connexion par nom et mot de passe : renvoie le jeton de session (le mot de passe n'est jamais gardé).
     * En cas de refus, le message est dans why[0] et la réponse est null.
     */
    static String login(String addr, String name, String password, String[] why) {
        try {
            JSONObject b = new JSONObject().put("nom", name).put("mdp", password);
            HttpURLConnection k = (HttpURLConnection) new URL(addr + "/api/connexion").openConnection();
            k.setInstanceFollowRedirects(false);
            k.setConnectTimeout(10000);
            k.setReadTimeout(30000);
            k.setRequestMethod("POST");
            k.setRequestProperty("User-Agent", "AuxFourneaux-Android");
            k.setRequestProperty("X-Fourneaux", "1");
            k.setRequestProperty("Content-Type", "application/json");
            byte[] data = b.toString().getBytes("UTF-8");
            k.setDoOutput(true);
            k.setFixedLengthStreamingMode(data.length);
            OutputStream out = k.getOutputStream();
            out.write(data);
            out.close();
            int st = k.getResponseCode();
            String token = null;
            if (st == 200) {
                java.util.List<String> cookies = k.getHeaderFields().get("Set-Cookie");
                if (cookies != null) for (String ck : cookies) {
                    String v = ck.split(";")[0].trim();
                    if (v.startsWith("af_session=")) token = v.substring(11);
                }
            }
            k.disconnect();
            if (st == 401) { why[0] = "Nom ou mot de passe incorrect."; return null; }
            if (st == 429) { why[0] = "Trop d'essais : réessayez dans 15 minutes."; return null; }
            if (st != 200) { why[0] = st == 404 ? "Ce n'est pas l'adresse du site Aux Fourneaux (ou il est trop ancien)." : "Le site a répondu " + st + "."; return null; }
            if (token == null || !token.matches("[0-9a-f]{64}")) { why[0] = "Réponse du site incorrecte."; return null; }
            return token;
        } catch (Exception e) {
            why[0] = "Site injoignable. Tailscale est-il allumé ?";
            return null;
        }
    }

    /** Ferme la session sur le site (en arrière-plan, avec l'identifiant pris avant de l'effacer). */
    static void endSession(final String addr, final String cred) {
        if (addr == null || cred == null || !cred.startsWith(SESSION)) return;
        new Thread(new Runnable() {
            public void run() {
                try { http("POST", addr + "/api/deconnexion", "{}".getBytes("UTF-8"), "application/json", cred, 4096); } catch (Exception ignored) { }
            }
        }).start();
    }

    /** Petit appel au site avec les identifiants enregistrés (JSON en entrée et en sortie). */
    static Http api(Context c, String method, String path, JSONObject body, int max) throws Exception {
        String addr = cleanAddress(address(c), new String[1]);
        if (addr == null) throw new Exception("adresse");
        return http(method, addr + path, body == null ? null : body.toString().getBytes("UTF-8"), body == null ? null : "application/json", Secret.get(c), max);
    }

    /** Adresse propre (« 100.101.102.103:18455 » → « http://100.101.102.103:18455 ») ou null si elle est refusée ; la raison dans why[0]. */
    static String cleanAddress(String raw, String[] why) {
        String a = raw == null ? "" : raw.trim();
        while (a.endsWith("/")) a = a.substring(0, a.length() - 1);
        if (a.isEmpty()) { why[0] = "Indiquez l'adresse du site."; return null; }
        if (!a.startsWith("http://") && !a.startsWith("https://")) a = "http://" + a;
        String rest = a.substring(a.indexOf("://") + 3);
        String host = rest.split("[/:?#]")[0].toLowerCase(java.util.Locale.ROOT);
        if (host.isEmpty() || rest.contains("@") || a.contains(" ")) { why[0] = "Adresse incorrecte."; return null; }
        if (a.startsWith("https://")) return a;
        // http : seulement à l'intérieur de Tailscale, dont le tunnel est chiffré
        if (tailscaleHost(host)) return a;
        why[0] = "En http, seules les adresses Tailscale sont acceptées : 100.x.y.z:18455 ou nom-du-zima.xxx.ts.net:18455 (un nom court comme « zima » ne l'est plus). Sinon, utilisez https://.";
        return null;
    }

    static boolean tailscaleHost(String host) {
        if (host.endsWith(".ts.net")) return true;
        // (un nom court comme « zima » n'est plus accepté : s'il est résolu par la box au lieu de Tailscale,
        // le code ou la session partirait en clair sur le Wi-Fi)
        String[] p = host.split("\\.");
        if (p.length != 4) return false;
        try {
            int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]);
            for (String x : p) { int v = Integer.parseInt(x); if (v < 0 || v > 255) return false; }
            return a == 100 && b >= 64 && b <= 127; // 100.64.0.0/10
        } catch (NumberFormatException e) { return false; }
    }

    static String localHash(Context c) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String f : FILES) {
                String s = Store.read(c, f + ".json");
                md.update((s == null ? "" : s).getBytes("UTF-8"));
                md.update((byte) 0);
            }
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    /**
     * Mise à jour automatique : synchronise tout de suite si le téléphone a changé quelque chose ;
     * sinon demande au site son numéro de révision (petite requête) et synchronise seulement s'il a bougé.
     * pushOnly : en quittant l'appli, on envoie seulement ce qui a changé.
     */
    static void auto(Context ctx, boolean pushOnly, final Done done) {
        final Context c = ctx.getApplicationContext();
        if (!configured(c) || running) return;
        final SharedPreferences p = prefs(c);
        if (!localHash(c).equals(p.getString("hash", ""))) { start(c, done); return; }
        if (pushOnly) return;
        long now = System.currentTimeMillis();
        if (now - p.getLong("checked", 0) < CHECK_EVERY) return;
        p.edit().putLong("checked", now).apply();
        new Thread(new Runnable() {
            public void run() {
                try {
                    String[] why = new String[1];
                    String addr = cleanAddress(address(c), why);
                    if (addr == null) return;
                    Http r = http("GET", addr + "/api/rev", null, null, Secret.get(c), 4096);
                    if (r.status != 200) return;
                    long rev = new JSONObject(new String(r.body, "UTF-8")).optLong("rev", -1);
                    if (rev != p.getLong("rev", -2) && !running) {
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            public void run() { if (!running) start(c, done); }
                        });
                    }
                } catch (Exception ignored) { } // hors de la maison sans Tailscale : on réessaiera
            }
        }).start();
    }

    static void now(Context c, Done done) {
        if (running) { if (done != null) done.done(false, false, "Synchronisation déjà en cours…"); return; }
        start(c, done);
    }

    private static void start(Context ctx, final Done done) {
        final Context c = ctx.getApplicationContext();
        running = true;
        new Thread(new Runnable() {
            public void run() {
                final String before = localHash(c);
                String msg;
                boolean ok;
                try { msg = sync(c); ok = msg == null; } catch (Exception e) { msg = "Site injoignable. Tailscale est-il allumé ?"; ok = false; }
                running = false;
                final boolean fOk = ok;
                final String fMsg = ok ? "Synchronisé" : msg;
                final boolean changed = ok && !before.equals(localHash(c));
                prefs(c).edit().putString("status", fMsg).apply();
                if (done != null) new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() { done.done(fOk, changed, fMsg); }
                });
            }
        }).start();
    }

    private static Object parse(String s, boolean object) throws Exception {
        if (s == null || s.trim().isEmpty()) return object ? JSONObject.NULL : new JSONArray();
        return object ? new JSONObject(s) : new JSONArray(s);
    }

    private static boolean same(String a, String b) { return a == null ? b == null : a.equals(b); }

    private static File photoDir(Context c) {
        File d = new File(c.getFilesDir(), "photos");
        d.mkdirs();
        return d;
    }

    private static boolean safeName(String n) {
        return n != null && n.length() > 0 && n.length() <= 100 && !n.startsWith(".") && n.matches("[A-Za-z0-9._-]+");
    }

    private static String nameOf(String path) {
        if (path == null || path.isEmpty()) return "";
        int i = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return path.substring(i + 1);
    }

    private static boolean isImage(byte[] b) {
        if (b == null || b.length < 12) return false;
        if ((b[0] & 0xff) == 0xFF && (b[1] & 0xff) == 0xD8 && (b[2] & 0xff) == 0xFF) return true;
        if ((b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return true;
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return true;
        return b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8';
    }

    /** null si tout s'est bien passé, sinon un message pour l'utilisateur. */
    private static String sync(Context c) throws Exception {
        String[] why = new String[1];
        String addr = cleanAddress(address(c), why);
        if (addr == null) return why[0];
        String code = Secret.get(c);
        if (code.isEmpty()) return "Connectez-vous au site dans Paramètres > Compte.";

        // 1. État du téléphone et état commun de la dernière fois
        String[] raw = new String[FILES.length];
        JSONObject local = new JSONObject();
        for (int i = 0; i < FILES.length; i++) {
            raw[i] = Store.read(c, FILES[i] + ".json");
            local.put(FILES[i], parse(raw[i], FILES[i].equals("week")));
        }
        String baseRaw = Store.read(c, BASE);
        JSONObject base = baseRaw == null ? new JSONObject() : new JSONObject(baseRaw);
        JSONObject body = new JSONObject().put("base", base).put("local", local);

        // 2. Fusion par le serveur
        Http r = http("POST", addr + "/api/synchro", body.toString().getBytes("UTF-8"), "application/json", code, 40 * 1024 * 1024);
        if (r.status != 200) return r.error();
        JSONObject m = new JSONObject(new String(r.body, "UTF-8"));
        for (String f : FILES) {
            if (f.equals("week") ? !(m.opt(f) instanceof JSONObject) : !(m.opt(f) instanceof JSONArray)) return "Réponse du site incorrecte.";
        }
        JSONArray recipes = m.getJSONArray("recipes");

        // 3. Photos que le site n'a pas encore
        JSONArray missing = m.optJSONArray("missingPhotos");
        if (missing != null) {
            for (int i = 0; i < missing.length(); i++) {
                String n = missing.optString(i);
                File f = new File(photoDir(c), n);
                if (!safeName(n) || !f.isFile() || f.length() > PHOTO_MAX) continue;
                byte[] b = readFile(f);
                if (!isImage(b)) continue;
                http("PUT", addr + "/api/photo-fichier/" + n, b, "application/octet-stream", code, 4096);
            }
        }
        // 4. Photos que le téléphone n'a pas encore
        for (int i = 0; i < recipes.length(); i++) {
            String n = nameOf(recipes.getJSONObject(i).optString("photo", ""));
            if (!safeName(n)) continue;
            File f = new File(photoDir(c), n);
            if (f.exists()) continue;
            Http p = http("GET", addr + "/photos/" + n, null, null, code, PHOTO_MAX);
            if (p.status == 200 && isImage(p.body)) {
                File tmp = new File(photoDir(c), n + ".tmp");
                FileOutputStream out = new FileOutputStream(tmp);
                out.write(p.body);
                out.close();
                tmp.renameTo(f);
            }
        }

        // 5. Écriture, sauf si l'utilisateur a modifié quelque chose pendant ce temps (on réessaiera)
        synchronized (Store.class) {
            for (int i = 0; i < FILES.length; i++) {
                if (!same(Store.read(c, FILES[i] + ".json"), raw[i])) return "Modifié pendant la synchronisation : elle sera refaite.";
            }
            HashSet<String> keep = new HashSet<>();
            JSONArray mine = new JSONArray();
            for (int i = 0; i < recipes.length(); i++) {
                JSONObject o = new JSONObject(recipes.getJSONObject(i).toString());
                String n = nameOf(o.optString("photo", ""));
                // même si la photo n'a pas pu être reçue cette fois : on garde son nom (sinon la photo serait effacée sur le site)
                if (safeName(n)) {
                    o.put("photo", new File(photoDir(c), n).getAbsolutePath());
                    keep.add(n);
                } else o.put("photo", "");
                mine.put(o);
            }
            Store.write(c, "recipes.json", mine.toString());
            for (String f : FILES) if (!f.equals("recipes")) Store.write(c, f + ".json", m.get(f).toString());
            JSONObject newBase = new JSONObject();
            for (String f : FILES) newBase.put(f, m.get(f));
            Store.write(c, BASE, newBase.toString());
            // photos des recettes supprimées
            try {
                JSONArray old = raw[0] == null ? new JSONArray() : new JSONArray(raw[0]);
                for (int i = 0; i < old.length(); i++) {
                    String n = nameOf(old.getJSONObject(i).optString("photo", ""));
                    if (safeName(n) && !keep.contains(n)) new File(photoDir(c), n).delete();
                }
            } catch (Exception ignored) { }
        }
        // cuisine de ce téléphone (pour ne pas mélanger deux cuisines si l'on change de compte)
        SharedPreferences kp = c.getSharedPreferences("cuisine", 0);
        if (!kp.contains("id") && !byAccount(c)) kp.edit().putString("id", "principale").apply();
        prefs(c).edit().putLong("last", System.currentTimeMillis()).putString("hash", localHash(c)).putLong("rev", m.optLong("rev", -1)).apply();
        ListWidget.refresh(c);
        return null;
    }

    private static byte[] readFile(File f) throws Exception {
        byte[] b = new byte[(int) f.length()];
        FileInputStream in = new FileInputStream(f);
        int off = 0, n;
        while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
        in.close();
        return b;
    }

    static final class Http {
        int status;
        byte[] body = new byte[0];

        String error() {
            if (status == 401) return "Connexion refusée par le site : reconnectez-vous dans Paramètres > Compte.";
            if (status == 429) return "Trop d'essais avec un mauvais code : réessayez dans 15 minutes.";
            try {
                String e = new JSONObject(new String(body, "UTF-8")).optString("erreur", "");
                if (!e.isEmpty()) return e;
            } catch (Exception ignored) { }
            return status == 404 ? "Ce n'est pas l'adresse du site Aux Fourneaux (ou il est trop ancien)." : "Le site a répondu " + status + ".";
        }
    }

    static Http httpGet(String url, String code, int max) throws Exception { return http("GET", url, null, null, code, max); }

    private static Http http(String method, String url, byte[] data, String type, String code, int max) throws Exception {
        HttpURLConnection k = (HttpURLConnection) new URL(url).openConnection();
        k.setInstanceFollowRedirects(false);
        k.setConnectTimeout(10000);
        k.setReadTimeout(30000);
        k.setRequestMethod(method);
        if (code.startsWith(SESSION)) {
            // compte : jeton de session, comme le navigateur (en-tête exigé pour les écritures)
            k.setRequestProperty("Cookie", "af_session=" + code.substring(SESSION.length()));
            k.setRequestProperty("X-Fourneaux", "1");
        } else k.setRequestProperty("X-Fourneaux-Code", code);
        k.setRequestProperty("User-Agent", "AuxFourneaux-Android");
        if (data != null) {
            k.setDoOutput(true);
            k.setRequestProperty("Content-Type", type);
            k.setFixedLengthStreamingMode(data.length);
            OutputStream out = k.getOutputStream();
            out.write(data);
            out.close();
        }
        Http r = new Http();
        r.status = k.getResponseCode();
        InputStream in = r.status >= 400 ? k.getErrorStream() : k.getInputStream();
        if (in != null) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                b.write(buf, 0, n);
                if (b.size() > max) { in.close(); k.disconnect(); throw new Exception("réponse trop grosse"); }
            }
            in.close();
            r.body = b.toByteArray();
        }
        k.disconnect();
        return r;
    }
}
