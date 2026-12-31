package com.auxfourneaux.app;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;

/** Fiches de référence, en lecture : températures à cœur, remplacements, fruits et légumes de saison. */
public class ReferenceActivity extends Screen {
    static final String KIND = "kind", TEMPS = "temps", SUBS = "subs", SEASON = "season", TIPS = "tips";
    private int month = Calendar.getInstance().get(Calendar.MONTH);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    private void build() {
        String k = getIntent().getStringExtra(KIND);
        if (TEMPS.equals(k)) temps();
        else if (SUBS.equals(k)) subs();
        else if (TIPS.equals(k)) tips();
        else season();
    }

    private void temps() {
        frame("Températures à cœur");
        hint(Kitchen.TEMPS_NOTE);
        for (String[] sec : Kitchen.TEMPS) {
            body.addView(Ui.section(this, sec[0]));
            for (int i = 1; i + 1 < sec.length; i += 2) {
                LinearLayout r = new LinearLayout(this);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setMinimumHeight(Ui.dp(this, 48));
                r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
                r.addView(Ui.text(this, sec[i], 16, Ui.TXT, false), new LinearLayout.LayoutParams(0, -2, 1));
                TextView v = Ui.text(this, sec[i + 1], 16, Ui.ACC, true);
                v.setGravity(Gravity.END);
                r.addView(v, Ui.margins(this, Ui.dp(this, 140), -2, 12, 0, 0, 0));
                body.addView(r);
                if (i + 2 < sec.length) body.addView(line());
            }
        }
    }

    private void subs() {
        frame("Remplacements");
        hint("Quand il manque un ingrédient : par quoi le remplacer, et en quelle quantité.");
        for (int i = 0; i + 1 < Kitchen.SUBS.length; i += 2) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.VERTICAL);
            r.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
            r.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
            r.addView(Ui.text(this, Kitchen.SUBS[i], 16, Ui.TXT, true));
            r.addView(Ui.text(this, Kitchen.SUBS[i + 1], 15, Ui.ACC, false), Ui.margins(this, -1, -2, 0, 4, 0, 0));
            body.addView(r, Ui.margins(this, -1, -2, 0, 0, 0, 8));
        }
    }

    private void tips() {
        frame("Astuces");
        hint("Les gestes qui sauvent une recette.");
        for (int i = 0; i + 1 < Kitchen.TIPS.length; i += 2) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.VERTICAL);
            r.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
            r.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
            r.addView(Ui.text(this, Kitchen.TIPS[i], 16, Ui.TXT, true));
            r.addView(Ui.text(this, Kitchen.TIPS[i + 1], 15, Ui.TXT, false), Ui.margins(this, -1, -2, 0, 4, 0, 0));
            body.addView(r, Ui.margins(this, -1, -2, 0, 0, 0, 8));
        }
    }

    private void season() {
        frame("De saison");
        hint("Repères pour la Belgique : la météo de l'année peut avancer ou retarder un peu les récoltes.");
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView prev = Ui.icon(this, R.drawable.ic_back, Ui.ACC, "Mois précédent", 48);
        ImageView next = Ui.icon(this, R.drawable.ic_back, Ui.ACC, "Mois suivant", 48);
        next.setRotation(180);
        TextView m = Ui.text(this, Kitchen.MONTHS[month], 20, Ui.TXT, true);
        m.setGravity(Gravity.CENTER);
        m.setIncludeFontPadding(false);
        bar.addView(prev);
        bar.addView(m, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(next);
        body.addView(bar, Ui.margins(this, -1, -2, 0, 4, 0, 0));
        prev.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { month = (month + 11) % 12; season(); } });
        next.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { month = (month + 1) % 12; season(); } });
        body.addView(Ui.section(this, "Légumes"));
        body.addView(Ui.text(this, Kitchen.VEG[month], 16, Ui.TXT, false));
        body.addView(Ui.section(this, "Fruits"));
        body.addView(Ui.text(this, Kitchen.FRUITS[month], 16, Ui.TXT, false));
    }

    private View line() {
        View l = new View(this);
        l.setBackgroundColor(Ui.LINE);
        l.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1) / 2 + 1)));
        return l;
    }
}
