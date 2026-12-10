package com.auxfourneaux.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.Gravity;

/** Paramètres : sauvegarde, restauration et À propos. */
public class SettingsActivity extends Screen {
    private static final int SAVE_BACKUP = 11, OPEN_BACKUP = 12;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    /** Construit (ou reconstruit, après un changement de couleurs) tout l'écran. */
    private void build() {
        frame("Paramètres");

        body.addView(Ui.section(this, "Mesures"));
        hint("Les quantités en grammes et millilitres, ou en onces, livres et tasses américaines. Les températures des étapes reçoivent aussi leur équivalent en °F. Le partage WhatsApp reste en métrique.");
        final LinearLayout units = Ui.chipRow(this, body, 20);
        fillUnits(units);

        body.addView(Ui.section(this, "Magasin"));
        hint("Votre magasin habituel (ex. : Colruyt, Delhaize, Aldi). Le bouton des Courses le cherchera autour de vous dans l'appli de cartes. Vide : « supermarché ».");
        final EditText shop = new EditText(this);
        shop.setSingleLine(true);
        shop.setHint("Ex. : Colruyt");
        shop.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        shop.setTextSize(16 * Ui.K);
        shop.setTextColor(Ui.TXT);
        shop.setText(getSharedPreferences("ui", 0).getString("shop", ""));
        shop.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable e) { getSharedPreferences("ui", 0).edit().putString("shop", e.toString().trim()).apply(); }
        });
        body.addView(shop, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));

        body.addView(Ui.section(this, "Options"));
        hint("Tout est activé au départ. Désactivez ce qui ne vous sert pas.");
        option("Effet de page qui tourne", "En mode cuisine, quand on change d'étape", Opts.PAGE_TURN);
        option("Mains libres", "En mode cuisine : passer la main = suivant, la laisser 1,5 s = précédent", Opts.HANDS);
        option("Commande à la voix", "En mode cuisine : « suivant », « précédent », « répète », « minuteur »", Opts.VOICE);
        option("Courses rangées par rayon", "Légumes, boucherie, crèmerie, épicerie…", Opts.AISLES);
        option("Journal de cuisine", "« J'ai fait cette recette », note et remarques sur chaque fiche", Opts.JOURNAL);

        colorsSection();

        siteSection();

        body.addView(Ui.section(this, "Sauvegarde"));
        hint("Un fichier .zip avec toutes vos recettes, leurs photos, vos plats habituels, vos cuissons et votre journal. Gardez-le sur Google Drive ou un ordinateur.");
        addButton("Créer une sauvegarde", true, new View.OnClickListener() {
            public void onClick(View v) {
                String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.FRANCE).format(new java.util.Date());
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/zip").putExtra(Intent.EXTRA_TITLE, "Aux-Fourneaux-sauvegarde-" + day + ".zip");
                startActivityForResult(i, SAVE_BACKUP);
            }
        });
        addButton("Restaurer une sauvegarde", false, new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(i, OPEN_BACKUP);
            }
        });
        hint("La restauration ajoute ce qui manque : les recettes déjà présentes sur le téléphone ne sont pas modifiées.");

        body.addView(Ui.section(this, "À propos"));
        String version = "";
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        body.addView(Ui.text(this, "Aux Fourneaux " + version, 17, Ui.TXT, true));
        hint("La petite sœur de Mes Recettes, réinventée autour du moment où l'on cuisine : ce soir, les recettes, les courses et les outils de cuisine. Elle lit aussi les sauvegardes de Mes Recettes.");
        hint(Sync.configured(this)
                ? "L'application va sur Internet pour importer une recette depuis un lien, et sur votre Zima (par Tailscale) pour se synchroniser avec le site."
                : "Tout reste sur ce téléphone. L'application ne va sur Internet que pour importer une recette depuis un lien.");
        TextView build = Ui.text(this, "Aux Fourneaux " + version + " · mise à jour le "
                + new java.text.SimpleDateFormat("dd/MM/yyyy 'à' HH:mm", java.util.Locale.FRANCE).format(new java.util.Date(BuildInfo.TIME)), 13, Ui.SUB, false);
        body.addView(build, Ui.margins(this, -1, -2, 0, 12, 0, 0));
    }

    // ---------- Site Aux Fourneaux (synchronisation) ----------

    private void siteSection() {
        body.addView(Ui.section(this, "Site Aux Fourneaux"));
        hint("Relie l'appli au site installé sur votre Zima : recettes, photos, courses, plats habituels, cuissons, journal et menu de la semaine sont les mêmes des deux côtés. Tailscale doit être allumé.");
        final EditText addr = new EditText(this);
        addr.setSingleLine(true);
        addr.setHint("Ex. : zima:18455 ou https://zima.xxx.ts.net");
        addr.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addr.setTextSize(16 * Ui.K);
        addr.setTextColor(Ui.TXT);
        addr.setText(Sync.address(this));
        body.addView(Ui.text(this, "Adresse du site", 14, Ui.SUB, true));
        body.addView(addr, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));
        final EditText code = new EditText(this);
        code.setSingleLine(true);
        code.setHint(Secret.get(this).isEmpty() ? "Le code choisi sur le Zima" : "Enregistré (laisser vide pour le garder)");
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        code.setTextSize(16 * Ui.K);
        code.setTextColor(Ui.TXT);
        body.addView(Ui.text(this, "Code d'accès", 14, Ui.SUB, true), Ui.margins(this, -1, -2, 0, 10, 0, 0));
        body.addView(code, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));
        final TextView status = hint(syncStatus());
        addButton(Sync.configured(this) ? "Synchroniser maintenant" : "Enregistrer et synchroniser", true, new View.OnClickListener() {
            public void onClick(View v) {
                String[] why = new String[1];
                String a = Sync.cleanAddress(addr.getText().toString(), why);
                if (a == null) { status.setText(why[0]); return; }
                String k = code.getText().toString().trim();
                if (!k.isEmpty() && !Secret.put(SettingsActivity.this, k)) { status.setText("Le code n'a pas pu être enregistré de façon sûre sur ce téléphone."); return; }
                if (Secret.get(SettingsActivity.this).isEmpty()) { status.setText("Indiquez le code d'accès du site."); return; }
                Sync.prefs(SettingsActivity.this).edit().putString("address", a).apply();
                addr.setText(a);
                code.setText("");
                status.setText("Synchronisation…");
                Sync.now(SettingsActivity.this, new Sync.Done() {
                    public void done(boolean ok, boolean changed, String message) {
                        if (!isFinishing()) status.setText(ok ? syncStatus() : message);
                    }
                });
            }
        });
        if (Sync.configured(this)) addButton("Vérifier les mises à jour de l'appli", false, new View.OnClickListener() {
            public void onClick(View v) { Update.check(SettingsActivity.this, true); }
        });
        if (Sync.configured(this)) addButton("Délier le site", false, new View.OnClickListener() {
            public void onClick(View v) {
                Secret.put(SettingsActivity.this, "");
                Sync.prefs(SettingsActivity.this).edit().clear().apply();
                new java.io.File(getFilesDir(), "sync_base.json").delete();
                Toast.makeText(SettingsActivity.this, "Site délié. Vos recettes restent sur le téléphone.", Toast.LENGTH_LONG).show();
                build();
            }
        });
        hint("Mise à jour automatique dans les deux sens : vos changements partent et ceux du site arrivent en 15 secondes environ tant que l'appli est ouverte (et en la quittant). Si une même chose a été modifiée des deux côtés, la version du téléphone l'emporte.");
    }

    private String syncStatus() {
        long last = Sync.prefs(this).getLong("last", 0);
        if (!Sync.configured(this)) return "Pas encore relié.";
        String st = Sync.prefs(this).getString("status", "");
        String when = last == 0 ? "Jamais synchronisé." : "Dernière synchronisation le "
                + new java.text.SimpleDateFormat("dd/MM 'à' HH:mm", java.util.Locale.FRANCE).format(new java.util.Date(last)) + ".";
        return st.isEmpty() || st.equals("Synchronisé") ? when : when + " Dernier essai : " + st;
    }

    // ---------- Couleurs (page à part, avec un exemple en direct) ----------

    private void colorsSection() {
        body.addView(Ui.section(this, "Couleurs"));
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 72));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 16, Ui.LINE)));
        r.addView(Ui.text(this, "Changer les couleurs", 17, Ui.TXT, true));
        r.addView(Ui.text(this, "Roue, luminosité, transparence, code # ; un exemple montre le résultat tout de suite", 14, Ui.SUB, false));
        LinearLayout dots = new LinearLayout(this);
        for (int c : Ui.colors()) {
            View d = new View(this);
            d.setBackground(Ui.round(this, c, 10, 0xFF9E9E9E));
            dots.addView(d, Ui.margins(this, Ui.dp(this, 20), Ui.dp(this, 20), 0, 8, 6, 0));
        }
        r.addView(dots);
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new android.content.Intent(SettingsActivity.this, ColorsActivity.class)); }
        });
        body.addView(r);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (shownStamp != 0 && shownStamp != Opts.stamp(this)) build(); // couleurs changées dans la page Couleurs
        shownStamp = Opts.stamp(this);
    }

    private long shownStamp;

    private void fillUnits(final LinearLayout row) {
        row.removeAllViews();
        boolean us = Opts.on(this, Opts.US_UNITS);
        TextView m = Ui.chip(this, "Métrique (g, ml, °C)", !us);
        TextView a = Ui.chip(this, "Américain (oz, lb, tasses)", us);
        m.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Opts.set(SettingsActivity.this, Opts.US_UNITS, false); fillUnits(row); } });
        a.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Opts.set(SettingsActivity.this, Opts.US_UNITS, true); fillUnits(row); } });
        row.addView(m);
        row.addView(a);
    }

    /** Ligne d'option : titre, explication, interrupteur ; toute la ligne se touche. */
    private void option(String title, String sub, final String key) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 64));
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        r.setBackground(Ui.touch(Ui.round(this, 0x00000000, 8, 0)));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(Ui.text(this, title, 16, Ui.TXT, true));
        txt.addView(Ui.text(this, sub, 13, Ui.SUB, false));
        r.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
        final android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(Opts.on(this, key));
        sw.setContentDescription(title);
        sw.setClickable(false); // c'est la ligne entière qui bascule
        sw.setFocusable(false);
        r.addView(sw, Ui.margins(this, -2, -2, 12, 0, 0, 0));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sw.setChecked(!sw.isChecked());
                Opts.set(SettingsActivity.this, key, sw.isChecked());
            }
        });
        body.addView(r);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == SAVE_BACKUP || req == OPEN_BACKUP) runBackup(req, data.getData());
    }

    private void runBackup(final int req, final android.net.Uri uri) {
        Toast.makeText(this, req == SAVE_BACKUP ? "Sauvegarde en cours…" : "Restauration en cours…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                String msg;
                try {
                    if (req == SAVE_BACKUP) {
                        int n = Backup.write(SettingsActivity.this, getContentResolver().openOutputStream(uri));
                        msg = Ui.n(n, "recette sauvegardée", "recettes sauvegardées") + " (avec les photos).";
                    } else {
                        int[] r = Backup.restore(SettingsActivity.this, getContentResolver().openInputStream(uri));
                        msg = Ui.n(r[0], "recette ajoutée", "recettes ajoutées") + (r[1] > 0 ? ", " + Ui.n(r[1], "déjà présente gardée telle quelle.", "déjà présentes gardées telles quelles.") : ".");
                    }
                } catch (Exception e) {
                    msg = req == SAVE_BACKUP ? "La sauvegarde a échoué." : "Ce fichier n'est pas une sauvegarde (Aux Fourneaux ou Mes Recettes).";
                }
                final String m = msg;
                runOnUiThread(new Runnable() {
                    public void run() { new AlertDialog.Builder(SettingsActivity.this).setMessage(m).setPositiveButton("OK", null).show(); }
                });
            }
        }).start();
    }
}
