package com.auxfourneaux.app;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** « Avec ce que j'ai » : on tape ce qu'il reste, l'application propose les recettes possibles. */
public class PantryActivity extends Screen {
    private EditText input;
    private LinearLayout results;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        frame("Avec ce que j'ai");
        hint("Tapez ce que vous avez, séparé par des virgules. Le sel, le poivre, l'eau et l'huile sont comptés comme toujours là.");
        input = new EditText(this);
        input.setHint("Ex. : œufs, lait, jambon, fromage");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(2);
        input.setTextSize(16 * Ui.K);
        input.setTextColor(Ui.TXT);
        input.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
        input.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        input.setText(getSharedPreferences("ui", 0).getString("pantry", ""));
        body.addView(input, Ui.margins(this, -1, -2, 0, 4, 0, 4));
        addButton("Chercher les recettes", true, new View.OnClickListener() {
            public void onClick(View v) {
                getSharedPreferences("ui", 0).edit().putString("pantry", input.getText().toString()).apply();
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0);
                search();
            }
        });
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        body.addView(results);
        if (input.getText().length() > 0) search();
    }

    private void search() {
        results.removeAllViews();
        ArrayList<Ideas.Match> ms = Ideas.withWhatIHave(Store.recipes(this), input.getText().toString());
        if (ms.isEmpty()) {
            TextView e = Ui.text(this, Ideas.terms(input.getText().toString()).isEmpty()
                    ? "Tapez au moins un ingrédient." : "Aucune recette avec ces ingrédients, même en comptant 1 ou 2 courses.", 16, Ui.SUB, false);
            e.setGravity(Gravity.CENTER);
            results.addView(e, Ui.margins(this, -1, -2, 0, 24, 0, 0));
            return;
        }
        int ready = 0;
        for (Ideas.Match m : ms) if (m.missing.isEmpty()) ready++;
        if (ready > 0) results.addView(Ui.section(this, ready > 1 ? ready + " recettes possibles" : "1 recette possible"));
        boolean almost = false;
        for (Ideas.Match m : ms) {
            if (!m.missing.isEmpty() && !almost) { results.addView(Ui.section(this, "Il manque 1 ou 2 choses")); almost = true; }
            results.addView(row(m));
        }
    }

    private View row(final Ideas.Match m) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 64));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, Ui.LINE)));
        TextView n = Ui.text(this, m.recipe.name, 17, Ui.TXT, true);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(n);
        StringBuilder miss = new StringBuilder();
        for (String x : m.missing) { if (miss.length() > 0) miss.append(", "); miss.append(x); }
        r.addView(Ui.text(this, m.missing.isEmpty() ? "Vous avez tout" : "Il manque : " + miss, 14, m.missing.isEmpty() ? Ui.ACC : Ui.SUB, false));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(PantryActivity.this, RecipeActivity.class).putExtra("id", m.recipe.id)); }
        });
        r.setLayoutParams(Ui.margins(this, -1, -2, 0, 0, 0, 8));
        return r;
    }
}
