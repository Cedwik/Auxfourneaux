package com.auxfourneaux.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * « Diviser la préparation » : poids total ÷ nombre de parts (boules de pâte, buns, portions…).
 * Le total est proposé à partir des ingrédients en grammes et en litres (1 ml compté 1 g) ; on peut
 * le corriger après avoir pesé la préparation, ce qui est le plus juste.
 */
final class Divide {
    private Divide() { }

    /** Total en grammes des ingrédients pesés ou mesurés, et nombre d'ingrédients non comptés. */
    static double[] estimate(List<Qty.Ing> ings) {
        double total = 0;
        int skipped = 0;
        for (Qty.Ing g : ings) {
            if (g == null || g.qty <= 0) { skipped++; continue; }
            String u = g.unit == null ? "" : g.unit.trim().toLowerCase(Locale.FRENCH);
            double m = Qty.massFactor(u), v = Qty.volFactor(u);
            if (m > 0) total += g.qty * m;
            else if (v > 0) total += g.qty * v; // liquides : 1 ml ≈ 1 g (eau, lait)
            else skipped++;
        }
        return new double[]{total, skipped};
    }

    private static String fmt(double v) {
        if (v >= 100) return String.valueOf(Math.round(v));
        String s = String.format(Locale.FRANCE, "%.1f", v);
        return s.endsWith(",0") ? s.substring(0, s.length() - 2) : s;
    }

    private static double num(String s) {
        try { return Double.parseDouble(s.trim().replace(',', '.')); } catch (Exception e) { return 0; }
    }

    /** Ouvre la calculette, avec le total estimé à partir des ingrédients (déjà mis à l'échelle). */
    static void show(Activity a, List<Qty.Ing> ings) {
        double[] est = estimate(ings);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 20);
        box.setPadding(pad, Ui.dp(a, 8), pad, 0);

        box.addView(Ui.text(a, "Poids total de la préparation (g)", 14, Ui.SUB, true));
        final EditText total = new EditText(a);
        total.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        total.setTextSize(22 * Ui.K);
        total.setTextColor(Ui.TXT);
        total.setHint("Ex. : 540");
        if (est[0] > 0) total.setText(String.valueOf(Math.round(est[0])));
        box.addView(total);
        String note = est[0] > 0
                ? "Calculé d'après les ingrédients" + (est[1] > 0 ? ", sans ceux comptés à la pièce ou à la cuillère" : "") + ". Pour être exact, pesez la préparation et corrigez."
                : "Pesez la préparation et indiquez son poids.";
        TextView hint = Ui.text(a, note, 13, Ui.SUB, false);
        box.addView(hint, Ui.margins(a, -1, -2, 0, 0, 0, 12));

        box.addView(Ui.text(a, "En combien de parts ?", 14, Ui.SUB, true));
        final EditText parts = new EditText(a);
        parts.setInputType(InputType.TYPE_CLASS_NUMBER);
        parts.setTextSize(22 * Ui.K);
        parts.setTextColor(Ui.TXT);
        parts.setHint("Ex. : 6");
        box.addView(parts);

        final TextView result = Ui.text(a, "", 26, Ui.ACC, true);
        result.setGravity(Gravity.CENTER);
        result.setIncludeFontPadding(false);
        result.setMinHeight(Ui.dp(a, 56));
        box.addView(result, Ui.margins(a, -1, -2, 0, 12, 0, 4));

        TextWatcher w = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            public void onTextChanged(CharSequence s, int x, int y, int z) { }
            public void afterTextChanged(Editable e) {
                double t = num(total.getText().toString()), n = num(parts.getText().toString());
                if (t <= 0 || t > 1_000_000 || n < 1 || n > 1000 || n != Math.floor(n)) { result.setText(""); return; }
                result.setText(fmt(t / n) + " g par part");
                result.setContentDescription(fmt(t / n) + " grammes par part");
            }
        };
        total.addTextChangedListener(w);
        parts.addTextChangedListener(w);

        new AlertDialog.Builder(a).setTitle("Diviser la préparation").setView(box).setPositiveButton("Fermer", null).show();
        parts.requestFocus();
    }
}
