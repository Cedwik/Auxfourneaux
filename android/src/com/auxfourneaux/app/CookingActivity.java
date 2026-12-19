package com.auxfourneaux.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Cuissons courantes : un toucher lance le minuteur (plusieurs à la fois possible). Appui long : retirer. */
public class CookingActivity extends Screen {

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private void build() {
        frame("Cuissons");
        ArrayList<Timers.T> live = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Timers.T t : Timers.list(this)) if (t.paused() || t.end > now) live.add(t);
        if (!live.isEmpty()) {
            body.addView(Ui.section(this, "En cours"));
            java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE);
            for (final Timers.T t : live) {
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(Ui.dp(this, 56));
                row.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 4), 0);
                row.setBackground(Ui.round(this, Ui.ACC_LIGHT, 12, 0));
                LinearLayout txt = new LinearLayout(this);
                txt.setOrientation(LinearLayout.VERTICAL);
                txt.addView(Ui.text(this, t.label, 16, Ui.TXT, true));
                String st = t.stirs > 0 ? ", remué " + t.stirDone + " sur " + t.stirs : "";
                txt.addView(Ui.text(this, (t.paused() ? "En pause, " + Timers.clock(t.left) + " restantes"
                        : "Sonne à " + hm.format(new java.util.Date(t.end))) + st, 14, Ui.SUB, false));
                row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
                android.widget.ImageView pp = Ui.icon(this, t.paused() ? R.drawable.ic_play : R.drawable.ic_pause, Ui.ACC,
                        t.paused() ? "Reprendre le minuteur" : "Mettre le minuteur en pause", 48);
                pp.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, 0)));
                row.addView(pp, Ui.margins(this, Ui.dp(this, 48), Ui.dp(this, 48), 0, 0, 6, 0));
                pp.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (t.paused()) Timers.resume(CookingActivity.this, t.id); else Timers.pause(CookingActivity.this, t.id);
                        build();
                    }
                });
                TextView x = Ui.box(this, "✕", 48, Ui.CARD, Ui.ACC, 12);
                x.setContentDescription("Arrêter ce minuteur");
                x.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { Timers.cancel(CookingActivity.this, t.id); build(); }
                });
                row.addView(x);
                if (t.rid > 0) {
                    // toucher le minuteur ramène à sa recette, à son étape
                    row.setBackground(Ui.touch(Ui.round(this, Ui.ACC_LIGHT, 12, 0)));
                    row.setContentDescription(t.label + ", toucher pour ouvrir la recette");
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { startActivity(Timers.openIntent(CookingActivity.this, t, 0)); }
                    });
                }
                body.addView(row, Ui.margins(this, -1, -2, 0, 0, 0, 8));
            }
            if (!Timers.exactAllowed(this)) {
                TextView h = hint("Pour que le minuteur sonne à l'heure même écran éteint : touchez ici et autorisez « Alarmes et rappels ».");
                h.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))); }
                        catch (Exception ignored) { }
                    }
                });
            }
        }

        body.addView(Ui.section(this, "Cuissons"));
        hint("Touchez une cuisson pour lancer son minuteur. Appui long pour la modifier ou la retirer.");
        final ArrayList<Ideas.Cooking> list = IdeasStore.cookings(this);
        for (int i = 0; i < list.size(); i++) body.addView(row(list, i));
        addButton("+ Ajouter une cuisson", false, new View.OnClickListener() {
            public void onClick(View v) { ask(-1); }
        });
    }

    private View row(final ArrayList<Ideas.Cooking> list, final int i) {
        final Ideas.Cooking k = list.get(i);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 64));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, Ui.LINE)));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(Ui.text(this, k.name, 17, Ui.TXT, true));
        if (!k.note.isEmpty()) txt.addView(Ui.text(this, k.note, 14, Ui.SUB, false));
        if (k.stirs > 0) txt.addView(Ui.text(this, "Remuer " + k.stirs + " fois pendant la cuisson", 14, Ui.ACC, false));
        r.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
        TextView min = Ui.text(this, k.minutes + " min", 18, Ui.ACC, true);
        min.setGravity(Gravity.CENTER);
        min.setIncludeFontPadding(false);
        min.setMinWidth(Ui.dp(this, 72));
        r.addView(min);
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
                Timers.start(CookingActivity.this, k.name + " (" + k.minutes + " min)", k.minutes * 60, k.stirs);
                Toast.makeText(CookingActivity.this, "Minuteur lancé : " + k.name + ", " + k.minutes + " min.", Toast.LENGTH_SHORT).show();
                build();
            }
        });
        r.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                new AlertDialog.Builder(CookingActivity.this).setTitle(k.name)
                        .setItems(new String[]{"Modifier", "Retirer"}, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                if (w == 0) { ask(i); return; }
                                new AlertDialog.Builder(CookingActivity.this).setMessage("Retirer « " + k.name + " » des cuissons ?")
                                        .setPositiveButton("Retirer", new DialogInterface.OnClickListener() {
                                            public void onClick(DialogInterface d2, int w2) { list.remove(i); IdeasStore.saveCookings(CookingActivity.this, list); build(); }
                                        }).setNegativeButton("Annuler", null).show();
                            }
                        }).show();
                return true;
            }
        });
        r.setLayoutParams(Ui.margins(this, -1, -2, 0, 0, 0, 8));
        return r;
    }

    private EditText field(LinearLayout box, String label, String hint, int type) {
        TextView l = Ui.text(this, label, 14, Ui.SUB, false);
        l.setPadding(0, Ui.dp(this, 12), 0, 0);
        box.addView(l);
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(type);
        box.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    /** Ajouter (index -1) ou modifier une cuisson. */
    private void ask(final int index) {
        final ArrayList<Ideas.Cooking> l = IdeasStore.cookings(this);
        final Ideas.Cooking old = index >= 0 && index < l.size() ? l.get(index) : null;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        final EditText name = field(box, "Nom", "ex. : Tagliatelles", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        final EditText min = field(box, "Minutes", "ex. : 8", InputType.TYPE_CLASS_NUMBER);
        final EditText note = field(box, "Remarque (facultatif)", "ex. : feu coupé", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        final EditText stirs = field(box, "Remuer combien de fois (facultatif)", "ex. : 3", InputType.TYPE_CLASS_NUMBER);
        if (old != null) {
            name.setText(old.name);
            min.setText(String.valueOf(old.minutes));
            note.setText(old.note);
            if (old.stirs > 0) stirs.setText(String.valueOf(old.stirs));
        }
        new AlertDialog.Builder(this).setTitle(old == null ? "Ajouter une cuisson" : "Modifier la cuisson").setView(box)
                .setPositiveButton(old == null ? "Ajouter" : "Enregistrer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = name.getText().toString().trim();
                        int m, st;
                        try { m = Integer.parseInt(min.getText().toString().trim()); } catch (Exception e) { m = 0; }
                        try { st = Integer.parseInt(stirs.getText().toString().trim()); } catch (Exception e) { st = 0; }
                        if (n.isEmpty() || m <= 0 || m > 600) {
                            Toast.makeText(CookingActivity.this, "Donnez un nom et une durée entre 1 et 600 minutes.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (st < 0 || st > 20) {
                            Toast.makeText(CookingActivity.this, "Remuer : entre 0 et 20 fois.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        Ideas.Cooking k = new Ideas.Cooking(n, m, note.getText().toString().trim(), st);
                        if (old != null) l.set(index, k); else l.add(k);
                        IdeasStore.saveCookings(CookingActivity.this, l);
                        build();
                    }
                }).setNegativeButton("Annuler", null).show();
    }
}
