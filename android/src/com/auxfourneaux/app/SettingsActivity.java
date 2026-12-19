package com.auxfourneaux.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.Gravity;

/** Paramètres, rangés en rubriques comme sur le site : Compte, Mesures, Magasin, Options, Apparence, Sauvegarde, À propos. */
public class SettingsActivity extends Screen {
    private static final int SAVE_BACKUP = 11, OPEN_BACKUP = 12;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    /** Rubriques, dans le même ordre que sur le site. */
    private static final String[][] SECTIONS = {{"compte", "Compte"}, {"mesures", "Mesures"}, {"magasin", "Magasin"}, {"options", "Options"},
            {"apparence", "Apparence"}, {"sauvegarde", "Sauvegarde"}, {"apropos", "À propos"}};
    private static String sec = "compte";
    private android.widget.HorizontalScrollView tabsScroll;

    /** Construit (ou reconstruit) l'écran : rangée de rubriques en haut, puis la rubrique choisie. */
    private void build() {
        String want = getIntent().getStringExtra("sec");
        if (want != null) { sec = want; getIntent().removeExtra("sec"); }
        frame("Paramètres");
        final LinearLayout tabs = Ui.chipRow(this, body, 20);
        tabsScroll = (android.widget.HorizontalScrollView) tabs.getParent();
        TextView current = null;
        for (final String[] t : SECTIONS) {
            TextView c = Ui.chip(this, t[1], t[0].equals(sec));
            c.setContentDescription("Rubrique " + t[1]);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { sec = t[0]; build(); }
            });
            tabs.addView(c);
            if (t[0].equals(sec)) current = c;
        }
        if (current != null) {
            final TextView cur = current;
            tabsScroll.post(new Runnable() { public void run() { tabsScroll.scrollTo(Math.max(0, cur.getLeft() - Ui.dp(SettingsActivity.this, 20)), 0); } });
        }
        if (sec.equals("mesures")) mesures();
        else if (sec.equals("magasin")) magasin();
        else if (sec.equals("options")) options();
        else if (sec.equals("apparence")) colorsSection();
        else if (sec.equals("sauvegarde")) sauvegarde();
        else if (sec.equals("apropos")) apropos();
        else { sec = "compte"; compte(); }
    }

    private void mesures() {
        body.addView(Ui.section(this, "Mesures"));
        hint("Les quantités en grammes et millilitres, ou en onces, livres et tasses américaines. Les températures des étapes reçoivent aussi leur équivalent en °F. Le partage reste en métrique.");
        final LinearLayout units = Ui.chipRow(this, body, 20);
        fillUnits(units);
    }

    private void magasin() {
        body.addView(Ui.section(this, "Magasin"));
        hint("Votre magasin habituel (ex. : Colruyt, Delhaize, Aldi). Le bouton des Courses le cherchera autour de vous dans l'appli de cartes. Vide : « supermarché ».");
        final EditText shop = field("Ex. : Colruyt", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        shop.setText(getSharedPreferences("ui", 0).getString("shop", ""));
        shop.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable e) { getSharedPreferences("ui", 0).edit().putString("shop", e.toString().trim()).apply(); }
        });
        body.addView(shop, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));
    }

    private void options() {
        body.addView(Ui.section(this, "Options"));
        hint("Tout est activé au départ. Désactivez ce qui ne vous sert pas.");
        option("Effet de page qui tourne", "En mode cuisine, quand on change d'étape", Opts.PAGE_TURN);
        option("Mains libres", "En mode cuisine : passer la main = suivant, la laisser 1,5 s = précédent", Opts.HANDS);
        option("Commande à la voix", "En mode cuisine : « suivant », « précédent », « répète », « minuteur »", Opts.VOICE);
        option("Courses rangées par rayon", "Légumes, boucherie, crèmerie, épicerie…", Opts.AISLES);
        option("Journal de cuisine", "« J'ai fait cette recette », note et remarques sur chaque fiche", Opts.JOURNAL);
    }

    private void sauvegarde() {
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
    }

    private void apropos() {
        body.addView(Ui.section(this, "À propos"));
        String version = "";
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        body.addView(Ui.text(this, "Aux Fourneaux " + version, 17, Ui.TXT, true));
        TextView build = Ui.text(this, "Mise à jour le "
                + new java.text.SimpleDateFormat("dd/MM/yyyy 'à' HH:mm", java.util.Locale.FRANCE).format(new java.util.Date(BuildInfo.TIME)), 13, Ui.SUB, false);
        body.addView(build, Ui.margins(this, -1, -2, 0, 2, 0, 10));
        hint("La petite sœur de Mes Recettes, réinventée autour du moment où l'on cuisine : l'accueil, les recettes, les courses et les outils de cuisine. Elle lit aussi les sauvegardes de Mes Recettes.");
        hint(Sync.configured(this)
                ? "L'application va sur Internet pour importer une recette depuis un lien, et sur votre Zima (par Tailscale) pour se synchroniser avec le site."
                : "Tout reste sur ce téléphone. L'application ne va sur Internet que pour importer une recette depuis un lien.");
        if (Sync.configured(this)) addButton("Vérifier les mises à jour de l'appli", false, new View.OnClickListener() {
            public void onClick(View v) { Update.check(SettingsActivity.this, true); }
        });
    }

    private EditText field(String hintText, int type) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint(hintText);
        e.setInputType(type);
        e.setTextSize(16 * Ui.K);
        e.setTextColor(Ui.TXT);
        return e;
    }

    private void fieldLabel(String s) {
        body.addView(Ui.text(this, s, 14, Ui.SUB, true), Ui.margins(this, -1, -2, 0, 10, 0, 0));
    }

    // ---------- Compte (site Aux Fourneaux) ----------

    private static boolean withCode = false;

    private SharedPreferences kitchenPrefs() { return getSharedPreferences("cuisine", 0); }

    private void compte() {
        if (!Sync.configured(this)) { connectForm(); return; }
        body.addView(Ui.section(this, "Compte"));
        SharedPreferences p = Sync.prefs(this);
        boolean acc = Sync.byAccount(this);
        String name = acc ? p.getString("nom", "") : "Propriétaire";
        String role = p.getString("role", "");
        LinearLayout who = new LinearLayout(this);
        who.setGravity(Gravity.CENTER_VERTICAL);
        who.setBaselineAligned(false);
        TextView initial = Ui.box(this, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.FRENCH), 56, Ui.ACC, Ui.ON_ACC, 28);
        initial.setTextSize(22 * Ui.K);
        who.addView(initial);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(Ui.text(this, name.isEmpty() ? "Mon compte" : name, 19, Ui.TXT, true));
        txt.addView(Ui.text(this, acc ? roleName(role) : "Entré avec le code d'accès", 14, Ui.SUB, false));
        who.addView(txt, Ui.margins(this, 0, -2, 14, 0, 0, 0));
        ((LinearLayout.LayoutParams) txt.getLayoutParams()).weight = 1;
        body.addView(who, Ui.margins(this, -1, -2, 0, 0, 0, 10));

        final TextView status = hint(syncStatus());
        addButton("Synchroniser maintenant", true, new View.OnClickListener() {
            public void onClick(View v) {
                status.setText("Synchronisation…");
                Sync.now(SettingsActivity.this, new Sync.Done() {
                    public void done(boolean ok, boolean changed, String message) { if (!isFinishing()) status.setText(ok ? syncStatus() : message); }
                });
            }
        });
        hint("Tout se met à jour dans les deux sens en 15 secondes environ tant que l'appli est ouverte. Si une même chose a changé des deux côtés, le téléphone l'emporte. Tailscale doit être allumé.");

        // Partage et recettes des autres
        body.addView(Ui.section(this, "Partage"));
        if (!"lecture".equals(role)) {
            final LinearLayout shareBox = new LinearLayout(this);
            shareBox.setOrientation(LinearLayout.VERTICAL);
            body.addView(shareBox);
            loadShare(shareBox);
        }
        LinearLayout row = linkRow("Recettes partagées", "Voir les recettes que les autres comptes partagent, et les copier chez vous");
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, SharedActivity.class)); }
        });
        body.addView(row, Ui.margins(this, -1, -2, 0, 6, 0, 0));

        body.addView(Ui.section(this, "Session"));
        hint("Photo de profil, mot de passe et invitations se gèrent sur le site, dans Réglages > Compte.");
        addButton("Se déconnecter", false, new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this).setMessage("Se déconnecter du site ? Vos recettes restent sur ce téléphone.")
                        .setNegativeButton("Annuler", null)
                        .setPositiveButton("Se déconnecter", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { logout(); }
                        }).show();
            }
        });
        refreshMe();
    }

    private static String roleName(String r) {
        return "proprietaire".equals(r) ? "Propriétaire" : "membre".equals(r) ? "Sa propre cuisine" : "lecture".equals(r) ? "Regarde seulement" : "";
    }

    /** Ligne touchable avec titre, explication et chevron (comme les lignes de l'accueil). */
    private LinearLayout linkRow(String title, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 72));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12));
        r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 16, Ui.LINE)));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.text(this, title, 17, Ui.TXT, true));
        t.addView(Ui.text(this, sub, 14, Ui.SUB, false));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(Ui.icon(this, R.drawable.ic_chevron_right, Ui.ACC, null, 48));
        return r;
    }

    /** Nom et rôle à jour (le propriétaire a pu changer un rôle sur le site). */
    private void refreshMe() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    Sync.Http r = Sync.api(SettingsActivity.this, "GET", "/api/moi", null, 8192);
                    if (r.status != 200) return;
                    org.json.JSONObject m = new org.json.JSONObject(new String(r.body, "UTF-8"));
                    String n = m.optString("name", ""), ro = m.optString("role", "");
                    SharedPreferences p = Sync.prefs(SettingsActivity.this);
                    if (n.equals(p.getString("nom", "")) && ro.equals(p.getString("role", ""))) return;
                    p.edit().putString("nom", n).putString("role", ro).apply();
                    runOnUiThread(new Runnable() { public void run() { if (!isFinishing() && sec.equals("compte")) build(); } });
                } catch (Exception ignored) { }
            }
        }).start();
    }

    /** Interrupteur « Partager mes recettes », lu sur le site. */
    private void loadShare(final LinearLayout box) {
        final TextView wait = Ui.text(this, "Lecture du partage…", 14, Ui.SUB, false);
        box.addView(wait);
        new Thread(new Runnable() {
            public void run() {
                Boolean on = null;
                try {
                    Sync.Http r = Sync.api(SettingsActivity.this, "GET", "/api/cuisines", null, 65536);
                    if (r.status == 200) on = new org.json.JSONObject(new String(r.body, "UTF-8")).optBoolean("partagee", false);
                } catch (Exception ignored) { }
                final Boolean fOn = on;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        box.removeAllViews();
                        if (fOn == null) { box.addView(Ui.text(SettingsActivity.this, "Site injoignable : le partage se règle quand Tailscale est allumé.", 14, Ui.SUB, false)); return; }
                        shareSwitch(box, fOn);
                    }
                });
            }
        }).start();
    }

    private void shareSwitch(LinearLayout box, boolean on) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 64));
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        r.setBackground(Ui.touch(Ui.round(this, 0x00000000, 8, 0)));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(Ui.text(this, "Partager mes recettes", 16, Ui.TXT, true));
        txt.addView(Ui.text(this, "Les autres comptes de la maison voient vos recettes et peuvent les copier chez eux. Vos courses, votre semaine et votre journal restent privés.", 13, Ui.SUB, false));
        r.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
        final android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(on);
        sw.setContentDescription("Partager mes recettes");
        sw.setClickable(false);
        sw.setFocusable(false);
        r.addView(sw, Ui.margins(this, -2, -2, 12, 0, 0, 0));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final boolean want = !sw.isChecked();
                sw.setChecked(want);
                new Thread(new Runnable() {
                    public void run() {
                        boolean ok = false;
                        try {
                            Sync.Http h = Sync.api(SettingsActivity.this, "PUT", "/api/cuisine/partage", new org.json.JSONObject().put("partage", want), 8192);
                            ok = h.status == 200;
                        } catch (Exception ignored) { }
                        final boolean fOk = ok;
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if (!fOk) sw.setChecked(!want);
                                Toast.makeText(SettingsActivity.this, !fOk ? "Changement impossible : site injoignable." : want ? "Vos recettes sont partagées." : "Vos recettes ne sont plus partagées.", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }).start();
            }
        });
        box.addView(r);
    }

    /** Pas encore relié : adresse, puis nom et mot de passe (ou code d'accès). */
    private void connectForm() {
        body.addView(Ui.section(this, "Compte"));
        hint("Connectez l'appli au site de votre Zima : vos recettes, photos, courses, plats, cuissons, journal et menu de la semaine seront les mêmes des deux côtés. Tailscale doit être allumé.");
        fieldLabel("Adresse du site");
        final EditText addr = field("Ex. : 100.x.y.z:18455 ou zima.xxx.ts.net:18455", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addr.setText(Sync.address(this));
        body.addView(addr, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));

        final LinearLayout how = Ui.chipRow(this, body, 20);
        ((View) how.getParent()).setPadding(0, Ui.dp(this, 10), 0, 0);
        TextView a = Ui.chip(this, "Avec mon nom", !withCode);
        TextView b = Ui.chip(this, "Avec le code d'accès", withCode);
        a.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { withCode = false; build(); } });
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { withCode = true; build(); } });
        how.addView(a);
        how.addView(b);

        final EditText name = field("Votre nom sur le site", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        final EditText pw = field(withCode ? "Le code choisi sur le Zima" : "Votre mot de passe", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (!withCode) {
            fieldLabel("Nom");
            body.addView(name, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));
        }
        fieldLabel(withCode ? "Code d'accès" : "Mot de passe");
        body.addView(pw, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));
        final TextView status = hint(withCode ? "Le code d'accès ouvre la cuisine du propriétaire." : "Le mot de passe n'est pas gardé sur le téléphone : seule une clé de session, chiffrée, l'est.");
        addButton("Se connecter", true, new View.OnClickListener() {
            public void onClick(View v) {
                String[] why = new String[1];
                final String a = Sync.cleanAddress(addr.getText().toString(), why);
                if (a == null) { status.setText(why[0]); return; }
                final String n = name.getText().toString().trim(), secret = pw.getText().toString().trim();
                if (!withCode && n.isEmpty()) { status.setText("Indiquez votre nom."); return; }
                if (secret.isEmpty()) { status.setText(withCode ? "Indiquez le code d'accès." : "Indiquez votre mot de passe."); return; }
                v.setEnabled(false);
                status.setText("Connexion…");
                final View btn = v;
                new Thread(new Runnable() {
                    public void run() {
                        String err = null, cred = null, kitchen = null, nom = "", role = "";
                        String[] w = new String[1];
                        if (withCode) cred = secret;
                        else {
                            String t = Sync.login(a, n, secret, w);
                            if (t == null) err = w[0]; else cred = Sync.SESSION + t;
                        }
                        if (err == null) {
                            // qui suis-je, et quelle cuisine ?
                            Sync.prefs(SettingsActivity.this).edit().putString("address", a).apply();
                            if (!Secret.put(SettingsActivity.this, cred)) err = "La connexion n'a pas pu être enregistrée de façon sûre sur ce téléphone.";
                            else try {
                                Sync.Http r = Sync.api(SettingsActivity.this, "GET", "/api/cuisines", null, 65536);
                                if (r.status != 200) err = r.error();
                                else kitchen = new org.json.JSONObject(new String(r.body, "UTF-8")).optString("moi", "");
                                Sync.Http m = Sync.api(SettingsActivity.this, "GET", "/api/moi", null, 8192);
                                if (m.status == 200) {
                                    org.json.JSONObject o = new org.json.JSONObject(new String(m.body, "UTF-8"));
                                    nom = o.optString("name", ""); role = o.optString("role", "");
                                }
                            } catch (Exception e) { err = "Site injoignable. Tailscale est-il allumé ?"; }
                            if (err != null || kitchen == null || kitchen.isEmpty()) { Secret.put(SettingsActivity.this, ""); if (err == null) err = "Réponse du site incorrecte."; }
                        }
                        final String fErr = err, fKitchen = kitchen, fNom = nom, fRole = role;
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if (isFinishing()) return;
                                btn.setEnabled(true);
                                if (fErr != null) { status.setText(fErr); return; }
                                linked(fKitchen, fNom, fRole);
                            }
                        });
                    }
                }).start();
            }
        });
    }

    /** Relié : si c'est une autre cuisine que celle de ce téléphone, on demande avant de remplacer son contenu. */
    private void linked(final String kitchen, String nom, String role) {
        Sync.prefs(this).edit().putString("nom", nom).putString("role", role).apply();
        String known = kitchenPrefs().getString("id", Sync.prefs(this).getLong("last", 0) > 0 ? "principale" : "");
        boolean hasData = Store.read(this, "recipes.json") != null || Store.read(this, "list.json") != null;
        if (!known.isEmpty() && !known.equals(kitchen) && hasData) {
            new AlertDialog.Builder(this).setTitle("Une autre cuisine")
                    .setMessage("Ce compte a sa propre cuisine. Les recettes, courses, plats, journal et menu de ce téléphone seront remplacés par les siens. Faites une sauvegarde avant si vous voulez les garder.")
                    .setCancelable(false)
                    .setNegativeButton("Annuler", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { logout(); }
                    })
                    .setPositiveButton("Remplacer", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            synchronized (Store.class) {
                                for (String f : Sync.FILES) new java.io.File(getFilesDir(), f + ".json").delete();
                                new java.io.File(getFilesDir(), "sync_base.json").delete();
                            }
                            Sync.prefs(SettingsActivity.this).edit().remove("hash").remove("rev").apply();
                            Opts.touch(SettingsActivity.this);
                            finishLink(kitchen);
                        }
                    }).show();
            return;
        }
        finishLink(kitchen);
    }

    private void finishLink(String kitchen) {
        kitchenPrefs().edit().putString("id", kitchen).apply();
        Toast.makeText(this, "Connecté. Synchronisation…", Toast.LENGTH_SHORT).show();
        build();
        Sync.now(this, new Sync.Done() {
            public void done(boolean ok, boolean changed, String message) {
                Opts.touch(SettingsActivity.this);
                if (!isFinishing()) { if (!ok) Toast.makeText(SettingsActivity.this, message, Toast.LENGTH_LONG).show(); build(); }
            }
        });
    }

    /** Déconnexion : la session est fermée sur le site ; les recettes restent sur le téléphone. */
    private void logout() {
        String addr = Sync.address(this);
        Sync.endSession(Sync.cleanAddress(addr, new String[1]), Secret.get(this));
        Secret.put(this, "");
        Sync.prefs(this).edit().clear().putString("address", addr).apply();
        new java.io.File(getFilesDir(), "sync_base.json").delete();
        Toast.makeText(this, "Déconnecté. Vos recettes restent sur le téléphone.", Toast.LENGTH_LONG).show();
        build();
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
