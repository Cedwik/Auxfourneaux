package com.auxfourneaux.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * Couleurs : un exemple d'écran en haut (toujours visible) qui change en direct pendant qu'on règle.
 * Rien n'est appliqué à l'application avant « Appliquer ».
 */
public class ColorsActivity extends Screen {
    private int[] work;          // couleurs en cours de réglage (pas encore appliquées)
    private int sel = 2;         // couleur réglée (Accent au départ)
    private LinearLayout preview, chips;
    private ColorPicker.Editor editor;
    private TextView resetOne;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        work = Ui.colors();
        build();
    }

    private void build() {
        frame("Couleurs");
        // L'exemple est placé AVANT la zone qui défile : il reste en haut pendant qu'on règle.
        preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        root.addView(preview, 1, Ui.margins(this, -1, -2, 20, 0, 20, 8));
        drawPreview();

        hint("Dans l'exemple, chaque élément porte le nom de sa couleur. Choisissez la couleur à régler, puis tournez la roue : l'exemple change tout de suite. « Appliquer » l'enregistre dans toute l'application.");
        hint("Accent = la couleur principale : boutons pleins (Aux fourneaux, + Nouvelle), filtres choisis, contours des boutons, titres de section, #tags, icônes, chiffres des minuteurs.");
        chips = Ui.chipRow(this, body, 20);
        fillChips();
        editor = new ColorPicker.Editor(this);
        editor.set(work[sel]);
        editor.listener = new ColorPicker.Done() {
            public void color(int argb) { work[sel] = argb; drawPreview(); fillChips(); }
        };
        body.addView(editor);

        addButton("Appliquer", true, new View.OnClickListener() {
            public void onClick(View v) {
                Ui.saveColors(ColorsActivity.this, work.clone());
                Toast.makeText(ColorsActivity.this, "Couleurs appliquées.", Toast.LENGTH_SHORT).show();
                build(); // l'écran lui-même prend les nouvelles couleurs
            }
        });
        addButton("Enregistrer ces couleurs", false, new View.OnClickListener() {
            public void onClick(View v) { askName(); }
        });
        resetOne = addButton("Remettre « " + Ui.COLOR_NAMES[sel] + " » d'origine", false, new View.OnClickListener() {
            public void onClick(View v) { work[sel] = Ui.DEF[sel]; editor.set(work[sel]); drawPreview(); fillChips(); }
        });
        addButton("Annuler les changements", false, new View.OnClickListener() {
            public void onClick(View v) { work = Ui.colors(); editor.set(work[sel]); drawPreview(); fillChips(); }
        });
        addButton("Toutes les couleurs d'origine", false, new View.OnClickListener() {
            public void onClick(View v) { work = Ui.DEF.clone(); editor.set(work[sel]); drawPreview(); fillChips(); }
        });

        body.addView(Ui.section(this, "Mes couleurs enregistrées"));
        ArrayList<Palette> pals = palettes();
        if (pals.isEmpty()) hint("Aucune pour l'instant.");
        else hint("Toucher : voir dans l'exemple. Appui long : supprimer.");
        for (Palette p : pals) body.addView(paletteRow(p));
    }

    /** Retour : si l'exemple a des couleurs pas encore appliquées, on demande. */
    @Override
    public void onBackPressed() {
        if (java.util.Arrays.equals(work, Ui.colors())) { super.onBackPressed(); return; }
        new AlertDialog.Builder(this).setMessage("Appliquer ces couleurs à l'application ?")
                .setPositiveButton("Appliquer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { Ui.saveColors(ColorsActivity.this, work.clone()); finish(); }
                })
                .setNegativeButton("Ne pas appliquer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { finish(); }
                })
                .setNeutralButton("Rester", null).show();
    }

    /** Pastilles des 7 couleurs ; celle en cours de réglage est pleine. */
    private void fillChips() {
        chips.removeAllViews();
        String[] shortNames = {"Fond", "Cartes", "Accent", "Accent clair", "Texte", "Texte 2", "Lignes"};
        for (int i = 0; i < shortNames.length; i++) {
            final int k = i;
            TextView c = Ui.chip(this, shortNames[i], i == sel);
            // Rond de la couleur, entouré de gris : visible même blanc sur blanc (Cartes) ou de la couleur de la pastille
            android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
            dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            dot.setColor(work[i] | 0xFF000000);
            dot.setStroke(Ui.dp(this, 2), 0xFF8C8C8C);
            dot.setSize(Ui.dp(this, 16), Ui.dp(this, 16));
            c.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
            c.setCompoundDrawablePadding(Ui.dp(this, 8));
            c.setContentDescription("Régler la couleur " + Ui.COLOR_NAMES[i]);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {        // sans reconstruire la page : on garde la position de défilement
                    sel = k;
                    editor.set(work[sel]);
                    resetOne.setText("Remettre « " + Ui.COLOR_NAMES[sel] + " » d'origine");
                    fillChips();
                }
            });
            chips.addView(c);
        }
    }

    /** Mini écran d'exemple dessiné avec les couleurs en cours de réglage. */
    private void drawPreview() {
        int bg = work[0], card = work[1], acc = work[2], accL = work[3], txt = work[4], sub = work[5], line = work[6];
        int onAcc = Ui.luminance(acc) > 0.6 ? 0xFF1E1A17 : 0xFFFFFFFF;
        preview.removeAllViews();
        preview.setBackground(Ui.round(this, bg, 16, 0xFF9E9E9E));
        preview.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 12));
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        // Chaque élément porte le nom de la couleur qu'il utilise.
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "Texte", 18, txt, true), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(Ui.text(this, "Fond (derrière tout)", 13, sub, false));
        preview.addView(head);
        LinearLayout pills = new LinearLayout(this);
        pills.setBaselineAligned(false);
        pills.addView(pill("Accent", true, acc, card, onAcc), Ui.margins(this, -2, Ui.dp(this, 32), 0, 6, 6, 0));
        pills.addView(pill("Accent sur Cartes", false, acc, card, onAcc), Ui.margins(this, -2, Ui.dp(this, 32), 0, 6, 6, 0));
        preview.addView(pills);

        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.round(this, card, 12, line));
        c.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        TextView ph = Ui.text(this, "Accent\nclair", 11, acc, true);
        ph.setGravity(Gravity.CENTER);
        ph.setIncludeFontPadding(false);
        ph.setBackground(Ui.round(this, accL, 10, 0));
        c.addView(ph, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 48)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(Ui.text(this, "Cartes (fond de la carte)", 15, txt, true));
        tx.addView(Ui.text(this, "Texte secondaire", 13, sub, false));
        tx.addView(Ui.text(this, "Accent (#tags, titres)", 13, acc, false));
        c.addView(tx, Ui.margins(this, 0, -2, 10, 0, 0, 0));
        ((LinearLayout.LayoutParams) tx.getLayoutParams()).weight = 1;
        preview.addView(c, Ui.margins(this, -1, -2, 0, 8, 0, 2));
        TextView lines = Ui.text(this, "Lignes = bordure de la carte", 12, sub, false);
        preview.addView(lines, Ui.margins(this, -1, -2, 4, 0, 0, 6));

        LinearLayout btns = new LinearLayout(this);
        btns.setBaselineAligned(false);
        TextView b1 = Ui.text(this, "Accent", 14, onAcc, true);
        b1.setGravity(Gravity.CENTER);
        b1.setBackground(Ui.round(this, acc, 10, 0));
        TextView b2 = Ui.text(this, "Accent sur Cartes", 14, acc, true);
        b2.setGravity(Gravity.CENTER);
        b2.setBackground(Ui.round(this, card, 10, acc));
        btns.addView(b1, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1);
        p2.leftMargin = Ui.dp(this, 8);
        btns.addView(b2, p2);
        preview.addView(btns);
    }

    private TextView pill(String s, boolean on, int acc, int card, int onAcc) {
        TextView t = Ui.text(this, s, 13, on ? onAcc : acc, true);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        t.setBackground(Ui.pill(this, on ? acc : card, 32, on ? 0 : acc));
        return t;
    }

    // ---------- Enregistrements ----------

    static final class Palette { String name; int[] colors; }

    private ArrayList<Palette> palettes() {
        ArrayList<Palette> l = new ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(getSharedPreferences("colors", 0).getString("palettes", "[]"));
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                Palette p = new Palette();
                p.name = o.optString("name");
                org.json.JSONArray c = o.getJSONArray("colors");
                p.colors = Ui.DEF.clone();
                for (int k = 0; k < Math.min(c.length(), p.colors.length); k++) p.colors[k] = c.getInt(k);
                l.add(p);
            }
        } catch (Exception ignored) { }
        return l;
    }

    private void savePalettes(ArrayList<Palette> l) {
        try {
            org.json.JSONArray a = new org.json.JSONArray();
            for (Palette p : l) {
                org.json.JSONArray c = new org.json.JSONArray();
                for (int v : p.colors) c.put(v);
                a.put(new org.json.JSONObject().put("name", p.name).put("colors", c));
            }
            getSharedPreferences("colors", 0).edit().putString("palettes", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void askName() {
        final EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint("Ex. : Bleu nuit");
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        wrap.addView(e, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("Nom de ces couleurs").setView(wrap)
                .setPositiveButton("Enregistrer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = e.getText().toString().trim();
                        if (n.isEmpty()) n = "Mes couleurs";
                        ArrayList<Palette> l = palettes();
                        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).name.equalsIgnoreCase(n)) l.remove(i); // même nom : remplacé
                        Palette p = new Palette();
                        p.name = n;
                        p.colors = work.clone(); // les couleurs de l'exemple, appliquées ou pas
                        l.add(p);
                        savePalettes(l);
                        Toast.makeText(ColorsActivity.this, "« " + n + " » enregistré.", Toast.LENGTH_SHORT).show();
                        build();
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    private View paletteRow(final Palette p) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, Ui.LINE)));
        r.addView(Ui.text(this, p.name, 16, Ui.TXT, true));
        LinearLayout dots = new LinearLayout(this);
        for (int c : p.colors) {
            View d = new View(this);
            d.setBackground(Ui.round(this, c, 12, 0xFF9E9E9E));
            dots.addView(d, Ui.margins(this, Ui.dp(this, 24), Ui.dp(this, 24), 0, 6, 6, 0));
        }
        r.addView(dots);
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                work = p.colors.clone();
                editor.set(work[sel]);
                drawPreview();
                fillChips();
                Toast.makeText(ColorsActivity.this, "« " + p.name + " » dans l'exemple. Touchez « Appliquer » pour le garder.", Toast.LENGTH_SHORT).show();
            }
        });
        r.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                new AlertDialog.Builder(ColorsActivity.this).setMessage("Supprimer « " + p.name + " » de vos couleurs enregistrées ?")
                        .setPositiveButton("Supprimer", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                ArrayList<Palette> l = palettes();
                                for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).name.equals(p.name)) l.remove(i);
                                savePalettes(l);
                                build();
                            }
                        }).setNegativeButton("Annuler", null).show();
                return true;
            }
        });
        r.setLayoutParams(Ui.margins(this, -1, -2, 0, 0, 0, 8));
        return r;
    }
}
