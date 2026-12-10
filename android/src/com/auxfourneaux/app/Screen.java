package com.auxfourneaux.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Écran secondaire : en-tête avec retour et titre, puis contenu qui défile (marges 20 dp, comme l'accueil). */
abstract class Screen extends Activity {
    protected LinearLayout body;
    protected LinearLayout root;

    /** (Re)construit l'écran vide ; le contenu s'ajoute ensuite dans body. */
    protected void frame(String title) {
        Ui.applyColors(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 4));
        android.widget.ImageView back = Ui.icon(this, R.drawable.ic_back, Ui.TXT, "Retour", 48);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onBackPressed(); } });
        head.addView(back);
        TextView t = Ui.text(this, title, 22, Ui.TXT, true);
        t.setIncludeFontPadding(false);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(t, Ui.margins(this, 0, -2, 8, 0, 0, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        root.addView(head);

        ScrollView sv = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), Ui.dp(this, 100)); // place pour le bouton retour flottant
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(Ui.withBack(this, root));
    }

    /** Texte d'explication gris sous un titre. */
    protected TextView hint(String s) {
        TextView t = Ui.text(this, s, 14, Ui.SUB, false);
        body.addView(t, Ui.margins(this, -1, -2, 0, 0, 0, 8));
        return t;
    }

    protected TextView addButton(String s, boolean primary, View.OnClickListener l) {
        TextView b = Ui.button(this, s, primary);
        b.setOnClickListener(l);
        body.addView(b, Ui.margins(this, -1, -2, 0, 6, 0, 4));
        return b;
    }
}
