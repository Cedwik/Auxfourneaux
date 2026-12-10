package com.auxfourneaux.app;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Convertisseur : tasses, cuillères, onces, livres, °F, °C, thermostat, pouces. */
public class ConvertActivity extends Screen {
    private int unit = 0, kind = 1;
    private EditText value;
    private TextView result;
    private LinearLayout units, kinds, kindsBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        frame("Convertisseur");
        hint("Pour les recettes américaines ou anciennes. Tapez une quantité, puis choisissez son unité.");
        value = new EditText(this);
        value.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        value.setHint("Ex. : 2");
        value.setText("1");
        value.setTextSize(20 * Ui.K);
        value.setTextColor(Ui.TXT);
        value.setGravity(Gravity.CENTER);
        value.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
        value.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        body.addView(value, Ui.margins(this, -1, Ui.dp(this, 56), 0, 4, 0, 8));
        value.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { update(); }
        });
        units = Ui.chipRow(this, body, 20);
        kindsBox = new LinearLayout(this);
        kindsBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(kindsBox);
        result = Ui.text(this, "", 22, Ui.ACC, true); // 22 : « = 125 g de flocons d avoine » tient sur une ligne même sur un écran étroit
        result.setGravity(Gravity.CENTER);
        body.addView(result, Ui.margins(this, -1, -2, 0, 20, 0, 4));
        TextView note = Ui.text(this, "Tasse américaine (cup) = 240 ml ; c. à s. = 15 ml ; c. à c. = 5 ml. Pour les tasses, le poids dépend de l'ingrédient.", 13, Ui.SUB, false);
        note.setGravity(Gravity.CENTER);
        body.addView(note, Ui.margins(this, -1, -2, 0, 8, 0, 0));
        chips();
    }

    private void chips() {
        units.removeAllViews();
        for (int i = 0; i < Kitchen.UNITS.length; i++) {
            final int k = i;
            TextView c = Ui.chip(this, Kitchen.UNITS[i], i == unit);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { unit = k; chips(); } });
            units.addView(c);
        }
        kindsBox.removeAllViews();
        if (unit == 0) {
            TextView l = Ui.text(this, "Ingrédient", 14, Ui.SUB, true);
            kindsBox.addView(l, Ui.margins(this, -1, -2, 0, 8, 0, 4));
            kinds = Ui.chipRow(this, kindsBox, 20);
            for (int i = 0; i < Kitchen.CUP_KINDS.length; i++) {
                final int k = i;
                TextView c = Ui.chip(this, Kitchen.CUP_KINDS[i], i == kind);
                c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { kind = k; chips(); } });
                kinds.addView(c);
            }
        }
        update();
    }

    private void update() {
        double v;
        try { v = Double.parseDouble(value.getText().toString().trim().replace(',', '.')); }
        catch (Exception e) { result.setText("Tapez un nombre"); return; }
        result.setText("= " + Kitchen.convert(v, unit, kind));
    }
}
