package com.auxfourneaux.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** Choix d'une couleur : roue (teinte et saturation), luminosité, transparence, code #, aperçu. */
final class ColorPicker {

    interface Done { void color(int argb); }

    /** Roue des couleurs : l'angle donne la teinte, la distance au centre la saturation. */
    static final class Wheel extends View {
        final float[] hsv = {0, 0, 1};
        Runnable onChange;
        private final Paint hue = new Paint(Paint.ANTI_ALIAS_FLAG), sat = new Paint(Paint.ANTI_ALIAS_FLAG),
                dark = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);

        Wheel(Context c) {
            super(c);
            ring.setStyle(Paint.Style.STROKE);
            setContentDescription("Roue des couleurs");
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f;
            // SweepGradient tourne dans le sens des aiguilles d'une montre (à l'écran), alors que la teinte lue au toucher
            // tourne dans l'autre sens (angle mathématique) : on donne donc les couleurs à l'envers (rouge, magenta, bleu,
            // cyan, vert, jaune) pour que la couleur sous le doigt soit exactement celle choisie.
            hue.setShader(new SweepGradient(cx, cy, new int[]{0xFFFF0000, 0xFFFF00FF, 0xFF0000FF, 0xFF00FFFF,
                    0xFF00FF00, 0xFFFFFF00, 0xFFFF0000}, null));
            sat.setShader(new RadialGradient(cx, cy, Math.max(1, r), 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas cv) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(getWidth(), getHeight()) / 2f - dp(2);
            cv.drawCircle(cx, cy, r, hue);
            cv.drawCircle(cx, cy, r, sat);
            dark.setColor(Color.argb(Math.round((1 - hsv[2]) * 255), 0, 0, 0)); // la roue suit la luminosité choisie
            cv.drawCircle(cx, cy, r, dark);
            double a = Math.toRadians(-hsv[0]);
            float x = cx + (float) (Math.cos(a) * hsv[1] * r), y = cy + (float) (Math.sin(a) * hsv[1] * r);
            ring.setStrokeWidth(dp(3));
            ring.setColor(0xFFFFFFFF);
            cv.drawCircle(x, y, dp(10), ring);
            ring.setStrokeWidth(dp(1.5f));
            ring.setColor(0xFF000000);
            cv.drawCircle(x, y, dp(12), ring);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(getWidth(), getHeight()) / 2f - dp(2);
            float dx = e.getX() - cx, dy = e.getY() - cy;
            hsv[0] = (float) ((Math.toDegrees(Math.atan2(-dy, dx)) + 360) % 360);
            hsv[1] = (float) Math.min(1, Math.hypot(dx, dy) / r);
            getParent().requestDisallowInterceptTouchEvent(true); // le défilement ne vole pas le geste
            invalidate();
            if (onChange != null) onChange.run();
            return true;
        }

        private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
    }

    /** Réglages d'une couleur à intégrer dans une page : roue, luminosité, opacité, code #. Prévient à chaque changement. */
    static final class Editor extends LinearLayout {
        private final Wheel wheel;
        private final SeekBar bright, opac;
        private final EditText hex;
        private final TextView err;
        private int alpha = 255;
        private boolean lock;
        Done listener;

        Editor(final Context c) {
            super(c);
            setOrientation(VERTICAL);
            wheel = new Wheel(c);
            int size = Ui.dp(c, 200);
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(size, size);
            wl.gravity = Gravity.CENTER_HORIZONTAL;
            wl.topMargin = Ui.dp(c, 8);
            addView(wheel, wl);
            addView(label(c, "Luminosité"));
            bright = new SeekBar(c);
            bright.setMax(100);
            addView(bright, new LinearLayout.LayoutParams(-1, Ui.dp(c, 48)));
            addView(label(c, "Opacité (100 % = pas transparent)"));
            opac = new SeekBar(c);
            opac.setMax(100);
            addView(opac, new LinearLayout.LayoutParams(-1, Ui.dp(c, 48)));
            addView(label(c, "Code couleur (#RRGGBB ou #AARRGGBB)"));
            hex = new EditText(c);
            hex.setSingleLine(true);
            hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            hex.setTextSize(18 * Ui.K);
            hex.setTextColor(Ui.TXT);
            hex.setTypeface(android.graphics.Typeface.MONOSPACE);
            addView(hex, new LinearLayout.LayoutParams(-1, -2));
            err = Ui.text(c, "", 13, 0xFFB3261E, false);
            addView(err);

            wheel.onChange = new Runnable() { public void run() { changed(true); } };
            bright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int v, boolean user) { if (user) { wheel.hsv[2] = v / 100f; wheel.invalidate(); changed(true); } }
                public void onStartTrackingTouch(SeekBar s) { }
                public void onStopTrackingTouch(SeekBar s) { }
            });
            opac.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int v, boolean user) { if (user) { alpha = Math.round(v * 255 / 100f); changed(true); } }
                public void onStartTrackingTouch(SeekBar s) { }
                public void onStopTrackingTouch(SeekBar s) { }
            });
            hex.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
                public void onTextChanged(CharSequence s, int a, int b, int d) { }
                public void afterTextChanged(Editable e) {
                    if (lock) return;
                    Integer v = Ui.parseHex(e.toString());
                    if (v == null) { err.setText(e.length() > 0 ? "Code incomplet ou invalide (ex. : #C4572E)" : ""); return; }
                    err.setText("");
                    show(v, false);
                    if (listener != null) listener.color(v);
                }
            });
        }

        int color() { return (alpha << 24) | (Color.HSVToColor(wheel.hsv) & 0xFFFFFF); }

        /** Affiche une couleur sans prévenir (quand on change de couleur à régler). */
        void set(int argb) { show(argb, true); }

        private void show(int argb, boolean writeHex) {
            alpha = Color.alpha(argb);
            Color.colorToHSV(argb, wheel.hsv);
            bright.setProgress(Math.round(wheel.hsv[2] * 100));
            opac.setProgress(Math.round(alpha * 100 / 255f));
            wheel.invalidate();
            if (writeHex) { lock = true; hex.setText(Ui.hex(argb)); lock = false; err.setText(""); }
        }

        private void changed(boolean writeHex) {
            int col = color();
            if (writeHex) { lock = true; hex.setText(Ui.hex(col)); hex.setSelection(hex.getText().length()); lock = false; }
            err.setText("");
            if (listener != null) listener.color(col);
        }
    }

    private static TextView label(Context c, String s) {
        TextView t = Ui.text(c, s, 14, Ui.SUB, true);
        t.setPadding(0, Ui.dp(c, 12), 0, 0);
        return t;
    }
}
