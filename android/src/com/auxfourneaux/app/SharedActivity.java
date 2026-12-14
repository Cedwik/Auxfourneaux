package com.auxfourneaux.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/** Recettes que les autres comptes partagent (lues sur le site) ; on peut en copier une chez soi. */
public class SharedActivity extends Screen {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        load();
    }

    private void load() {
        frame("Recettes partagées");
        hint("Chargement…");
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                final java.util.ArrayList<JSONObject> kitchens = new java.util.ArrayList<>();
                try {
                    Sync.Http r = Sync.api(SharedActivity.this, "GET", "/api/cuisines", null, 65536);
                    if (r.status != 200) err = r.error();
                    else {
                        JSONArray list = new JSONObject(new String(r.body, "UTF-8")).optJSONArray("cuisines");
                        for (int i = 0; list != null && i < list.length() && i < 50; i++) {
                            JSONObject k = list.optJSONObject(i);
                            String id = k == null ? "" : k.optString("id", "");
                            if (!id.matches("principale|[0-9a-f]{1,64}")) continue; // on ne met dans l'adresse que ce qui est sûr
                            Sync.Http rr = Sync.api(SharedActivity.this, "GET", "/api/cuisine/" + id + "/recettes", null, 20 * 1024 * 1024);
                            if (rr.status != 200) continue;
                            JSONObject o = new JSONObject(new String(rr.body, "UTF-8"));
                            o.put("id", id);
                            if (o.optJSONArray("recettes") != null) kitchens.add(o);
                        }
                    }
                } catch (Exception e) { err = "Site injoignable. Tailscale est-il allumé ?"; }
                final String fErr = err;
                runOnUiThread(new Runnable() {
                    public void run() { if (!isFinishing()) show(kitchens, fErr); }
                });
            }
        }).start();
    }

    private void show(java.util.ArrayList<JSONObject> kitchens, String err) {
        frame("Recettes partagées");
        if (err != null) { hint(err); return; }
        if (kitchens.isEmpty()) {
            hint("Personne ne partage ses recettes pour l'instant. Chacun peut l'activer dans Paramètres > Compte (ou Réglages > Compte sur le site).");
            return;
        }
        hint("Touchez une recette pour la voir et la copier dans vos recettes.");
        for (JSONObject k : kitchens) {
            final String kid = k.optString("id");
            String nom = k.optString("nom", "");
            body.addView(Ui.section(this, "Recettes de " + (nom.isEmpty() ? "?" : nom)));
            JSONArray rs = k.optJSONArray("recettes");
            java.util.ArrayList<JSONObject> list = new java.util.ArrayList<>();
            for (int i = 0; i < rs.length(); i++) if (rs.optJSONObject(i) != null) list.add(rs.optJSONObject(i));
            final java.text.Collator coll = java.text.Collator.getInstance(java.util.Locale.FRENCH);
            java.util.Collections.sort(list, new java.util.Comparator<JSONObject>() {
                public int compare(JSONObject a, JSONObject b) { return coll.compare(a.optString("name"), b.optString("name")); }
            });
            if (list.isEmpty()) hint("Pas encore de recette.");
            for (final JSONObject r : list) {
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(Ui.dp(this, 64));
                row.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
                row.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 16, Ui.LINE)));
                LinearLayout t = new LinearLayout(this);
                t.setOrientation(LinearLayout.VERTICAL);
                TextView name = Ui.text(this, r.optString("name", "Sans nom"), 17, Ui.TXT, true);
                name.setMaxLines(2);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.addView(name);
                String time = times(r);
                if (!time.isEmpty()) t.addView(Ui.text(this, time, 14, Ui.SUB, false));
                row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                row.addView(Ui.icon(this, R.drawable.ic_chevron_right, Ui.ACC, null, 48));
                row.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { detail(kid, r); }
                });
                body.addView(row, Ui.margins(this, -1, -2, 0, 0, 0, 8));
            }
        }
    }

    private static String min(long m) {
        if (m <= 0) return "";
        return m < 60 ? m + " min" : (m / 60) + " h" + (m % 60 == 0 ? "" : " " + String.format(java.util.Locale.FRENCH, "%02d", m % 60));
    }

    private static String times(JSONObject r) {
        StringBuilder sb = new StringBuilder();
        String p = min(r.optLong("prep")), c = min(r.optLong("cook"));
        if (!p.isEmpty()) sb.append("Préparation ").append(p);
        if (!c.isEmpty()) sb.append(sb.length() > 0 ? "  ·  " : "").append("Cuisson ").append(c);
        return sb.toString();
    }

    private static String qty(double q) {
        if (q <= 0) return "";
        if (Math.abs(q - Math.round(q)) < 1e-9) return String.valueOf(Math.round(q));
        return String.format(java.util.Locale.FRENCH, "%.2f", q).replaceAll("0+$", "").replaceAll(",$", "");
    }

    /** Aperçu de la recette, avec « Copier dans mes recettes ». */
    private void detail(final String kid, final JSONObject r) {
        StringBuilder sb = new StringBuilder();
        String t = times(r);
        if (!t.isEmpty()) sb.append(t).append("\n\n");
        sb.append("Ingrédients (").append(r.optInt("servings", 4)).append(" ").append(r.optString("unit", "personnes")).append(")\n");
        JSONArray ings = r.optJSONArray("ings");
        for (int i = 0; ings != null && i < ings.length(); i++) {
            JSONObject g = ings.optJSONObject(i);
            if (g == null) continue;
            String q = qty(g.optDouble("q", 0)), u = g.optString("u", "");
            sb.append("• ").append(q).append(q.isEmpty() ? "" : " ").append(u).append(u.isEmpty() ? "" : " ").append(g.optString("n", "")).append("\n");
        }
        JSONArray steps = r.optJSONArray("steps");
        if (steps != null && steps.length() > 0) {
            sb.append("\nÉtapes\n");
            for (int i = 0; i < steps.length(); i++) sb.append(i + 1).append(". ").append(steps.optString(i)).append("\n");
        }
        AlertDialog.Builder d = new AlertDialog.Builder(this).setTitle(r.optString("name", "Recette")).setMessage(sb.toString().trim())
                .setNegativeButton("Fermer", null);
        if (!"lecture".equals(Sync.prefs(this).getString("role", ""))) d.setPositiveButton("Copier dans mes recettes", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface di, int w) { copy(kid, r.optLong("id")); }
        });
        d.show();
    }

    private void copy(final String kid, final long id) {
        Toast.makeText(this, "Copie…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                String err = null, name = "";
                try {
                    Sync.Http h = Sync.api(SharedActivity.this, "POST", "/api/cuisine/" + kid + "/copier", new JSONObject().put("id", id), 65536);
                    if (h.status != 200) err = h.error();
                    else name = new JSONObject(new String(h.body, "UTF-8")).optString("name", "");
                } catch (Exception e) { err = "Site injoignable. Tailscale est-il allumé ?"; }
                final String fErr = err, fName = name;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (fErr != null) { Toast.makeText(SharedActivity.this, fErr, Toast.LENGTH_LONG).show(); return; }
                        // la recette copiée arrive sur le téléphone par la synchronisation
                        Sync.now(SharedActivity.this, new Sync.Done() {
                            public void done(boolean ok, boolean changed, String message) {
                                Opts.touch(SharedActivity.this);
                                Toast.makeText(SharedActivity.this, ok ? "« " + fName + " » est copiée dans vos recettes." : "Copiée sur le site ; elle arrivera ici à la prochaine synchronisation.", Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                });
            }
        }).start();
    }
}
