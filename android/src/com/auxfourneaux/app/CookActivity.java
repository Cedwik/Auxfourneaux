package com.auxfourneaux.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;
import android.os.Bundle;
import android.hardware.Sensor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Mode cuisine : écran toujours allumé, une étape à la fois, en grand, avec minuteurs intégrés. */
public class CookActivity extends Activity {
    private static final Pattern HOURS = Pattern.compile("(\\d+)\\s*(?:h|heures?)(?:\\s*(\\d+))?(?![a-zé])", Pattern.CASE_INSENSITIVE);
    private static final Pattern MINUTES = Pattern.compile("(\\d+)\\s*(?:min|minutes?|mn)(?![a-zé])", Pattern.CASE_INSENSITIVE);

    private Store.Recipe r;
    private int serv, page, moldFrom, moldTo;
    private View pageView;          // la « page » qui tourne
    private boolean turning;

    // ---------- Page qui tourne ----------

    /** Étape suivante (ou précédente) avec un effet de page tournée autour de son bord gauche. */
    private void goNext(boolean fromVoice) {
        if (page >= r.steps.size() || turning) return;
        turn(+1);
    }

    private void goPrev() {
        if (page <= 0 || turning) return;
        turn(-1);
    }

    private void turn(final int dir) {
        boolean anim = Opts.on(this, Opts.PAGE_TURN) // désactivable dans Paramètres
                && (Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled()); // « supprimer les animations » respecté
        if (!anim || pageView == null) { page += dir; show(); return; }
        turning = true;
        final View v = pageView;
        v.setCameraDistance(8000 * getResources().getDisplayMetrics().density);
        v.setPivotX(dir > 0 ? 0 : v.getWidth());
        v.setPivotY(v.getHeight() / 2f);
        v.animate().rotationY(dir > 0 ? -90 : 90).alpha(0.3f).setDuration(220)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(new Runnable() {
                    public void run() {
                        page += dir;
                        show();
                        v.setPivotX(dir > 0 ? v.getWidth() : 0);
                        v.setRotationY(dir > 0 ? 90 : -90);
                        v.animate().rotationY(0).alpha(1f).setDuration(240)
                                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                                .withEndAction(new Runnable() { public void run() { turning = false; } }).start();
                    }
                }).start();
    }

    // ---------- À la voix ----------

    private static final int MIC = 7;
    private TextView voiceBtn;
    private boolean voice, listening, resumed;
    private SpeechRecognizer sr;
    private TextToSpeech tts;
    private boolean ttsReady, speaking;
    private long lastCommand;
    private final Handler voiceHandler = new Handler();
    private final Runnable relisten = new Runnable() { public void run() { listen(); } };

    private void styleVoice() {
        if (voiceBtn == null) return;
        voiceBtn.setTextColor(voice ? Ui.ON_ACC : Ui.ACC);
        voiceBtn.setBackground(Ui.touch(Ui.pill(this, voice ? Ui.ACC : Ui.CARD, Ui.CHIP_H, voice ? 0 : Ui.ACC)));
        voiceBtn.setContentDescription(voice ? "Commande à la voix activée" : "Commande à la voix désactivée");
    }

    private void setVoice(boolean on) {
        voice = on;
        getSharedPreferences("ui", 0).edit().putBoolean("voice", on).apply();
        styleVoice();
        if (on) {
            Toast.makeText(this, "Dites « suivant », « précédent », « répète » ou « minuteur ».", Toast.LENGTH_LONG).show();
            startVoice();
        } else stopVoice();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code != MIC) return;
        if (res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) setVoice(true);
        else Toast.makeText(this, "Sans accès au micro, la commande à la voix ne peut pas fonctionner.", Toast.LENGTH_LONG).show();
    }

    private void startVoice() {
        if (!voice || !resumed) return;
        if (tts == null) tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            public void onInit(int status) {
                ttsReady = status == TextToSpeech.SUCCESS;
                if (ttsReady) {
                    tts.setLanguage(Locale.FRANCE);
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        public void onStart(String id) { }
                        public void onDone(String id) { speaking = false; voiceHandler.postDelayed(relisten, 300); }
                        public void onError(String id) { speaking = false; voiceHandler.postDelayed(relisten, 300); }
                    });
                }
            }
        });
        if (sr == null) {
            sr = SpeechRecognizer.createSpeechRecognizer(this);
            sr.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle b) { }
                public void onBeginningOfSpeech() { }
                public void onRmsChanged(float v) { }
                public void onBufferReceived(byte[] b) { }
                public void onEndOfSpeech() { }
                public void onEvent(int t, Bundle b) { }
                public void onPartialResults(Bundle b) { heard(b); }
                public void onResults(Bundle b) { heard(b); listening = false; again(150); }
                public void onError(int err) {
                    listening = false;
                    if (err == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { setVoice(false); return; }
                    if (err == SpeechRecognizer.ERROR_CLIENT || err == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        sr.destroy(); sr = null; voiceHandler.postDelayed(new Runnable() { public void run() { startVoice(); } }, 600);
                        return;
                    }
                    again(err == SpeechRecognizer.ERROR_NETWORK || err == SpeechRecognizer.ERROR_SERVER ? 2000 : 250);
                }
            });
        }
        listen();
    }

    private void again(long ms) {
        voiceHandler.removeCallbacks(relisten);
        voiceHandler.postDelayed(relisten, ms);
    }

    /** Écoute une phrase ; on relance après chaque résultat ou silence, tant que le mode est actif et l'écran affiché. */
    private void listen() {
        if (!voice || !resumed || sr == null || listening || speaking) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        try { sr.startListening(i); listening = true; } catch (Exception e) { listening = false; again(1000); }
    }

    private void stopVoice() {
        voiceHandler.removeCallbacksAndMessages(null);
        listening = false;
        if (sr != null) { try { sr.cancel(); sr.destroy(); } catch (Exception ignored) { } sr = null; }
        if (tts != null) tts.stop();
        speaking = false;
    }

    /** Cherche un mot de commande dans ce qui a été entendu (résultats partiels compris, une commande par seconde). */
    private void heard(Bundle b) {
        ArrayList<String> said = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (said == null) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastCommand < 1200) return;
        for (String phrase : said) {
            String c = Search.norm(phrase);
            if (c.matches(".*\\b(suivant|suivante)\\b.*")) { lastCommand = now; goNext(true); return; }
            if (c.matches(".*\\b(precedent|precedente|retour)\\b.*")) { lastCommand = now; goPrev(); return; }
            if (c.matches(".*\\b(repete|repeter|relis|relire)\\b.*")) { lastCommand = now; speak(); return; }
            if (c.matches(".*\\b(minuteur|chrono|timer)\\b.*")) {
                lastCommand = now;
                if (timer.getVisibility() == View.VISIBLE) timer.performClick();
                else Toast.makeText(this, "Pas de durée dans cette étape : touchez « + Minuteur ».", Toast.LENGTH_SHORT).show();
                return;
            }
        }
    }

    /** Lit la page à voix haute ; l'écoute est coupée pendant la lecture (sinon le téléphone s'entendrait lui-même). */
    private void speak() {
        if (!ttsReady) return;
        speaking = true;
        if (sr != null) sr.cancel();
        listening = false;
        tts.speak(big.getText().toString(), TextToSpeech.QUEUE_FLUSH, null, "page");
    }

    // Mains libres : un passage de la main devant le capteur de proximité (en haut de l'écran) = étape suivante.
    private Sensor proximity;
    private TextView handsBtn;
    private boolean hands, waitFar;
    private long lastWave;
    private boolean primed;
    // Geste de la main : logique dans HandGesture (testée) ; ici on lui passe les mesures et on vérifie toutes les 100 ms.
    private final HandGesture gesture = new HandGesture();
    private final Handler handHandler = new Handler();
    private final Runnable handTick = new Runnable() {
        public void run() {
            act(gesture.tick(android.os.SystemClock.elapsedRealtime()));
            if (hands) handHandler.postDelayed(this, 100);
        }
    };

    private void act(int a) {
        if (a == HandGesture.NEXT) goNext(false);
        else if (a == HandGesture.PREV && page > 0 && !turning) {
            goPrev(); // pas de message : ils s'empileraient en remontant plusieurs étapes ; le compteur en bas suffit
        }
    }

    private final SensorEventListener wave = new SensorEventListener() {
        public void onSensorChanged(SensorEvent e) {
            // « proche » = valeur sous la portée maximale (capteurs tout-ou-rien : 0 = couvert, max = libre)
            boolean isNear = e.values[0] < proximity.getMaximumRange();
            if (!primed) { primed = true; waitFar = isNear; return; } // 1re mesure : état de départ, pas un geste
            if (waitFar) { if (!isNear) waitFar = false; return; }    // téléphone déjà couvert à l'activation : on attend qu'il soit libre
            act(gesture.sensor(isNear, android.os.SystemClock.elapsedRealtime()));
        }
        public void onAccuracyChanged(Sensor s, int a) { }
    };

    private void styleHands() {
        if (handsBtn == null) return;
        handsBtn.setTextColor(hands ? Ui.ON_ACC : Ui.ACC);
        handsBtn.setBackground(Ui.touch(Ui.pill(this, hands ? Ui.ACC : Ui.CARD, Ui.CHIP_H, hands ? 0 : Ui.ACC)));
        handsBtn.setContentDescription(hands ? "Mains libres activé" : "Mains libres désactivé");
    }

    private void listenHands() {
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm == null || proximity == null) return;
        sm.unregisterListener(wave);
        waitFar = false;
        primed = false;
        gesture.reset();
        handHandler.removeCallbacks(handTick);
        if (hands) handHandler.postDelayed(handTick, 100);
        if (hands) sm.registerListener(wave, proximity, SensorManager.SENSOR_DELAY_GAME); // lecture plus fréquente
    }
    private TextView counter, big, timer, custom, prev, next;
    private LinearLayout timersBox;
    private String shownIds = null;                                  // minuteurs actuellement affichés
    private final java.util.HashMap<Long, TextView> times = new java.util.HashMap<>();
    private final Handler tick = new Handler();
    private final Runnable tickRun = new Runnable() {
        public void run() { refreshTimers(); tick.postDelayed(this, 500); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyColors(this); // couleurs choisies dans Paramètres
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Opts.load(this);
        r = Store.find(this, getIntent().getLongExtra("id", -1));
        if (r == null) { finish(); return; }
        serv = getIntent().getIntExtra("serv", r.servings);
        moldFrom = getIntent().getIntExtra("moldFrom", 0);
        moldTo = getIntent().getIntExtra("moldTo", 0);
        // ouvert depuis un minuteur : à son étape, et sa sonnerie s'arrête
        int startPage = getIntent().getIntExtra("page", 0);
        long stopTimer = getIntent().getLongExtra("stopTimer", 0);
        if (stopTimer > 0) Timers.stop(this, stopTimer);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.dp(this, 20);
        root.setPadding(p, p, p, p);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBaselineAligned(false);
        TextView title = Ui.text(this, r.name, 18, Ui.SUB, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        proximity = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        root.addView(top);
        // Modes sans les mains, sur leur propre ligne (le titre garde toute la largeur)
        LinearLayout modes = new LinearLayout(this);
        modes.setBaselineAligned(false);
        modes.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
        if (proximity != null && Opts.on(this, Opts.HANDS)) {
            handsBtn = Ui.chip(this, "Mains libres", false);
            modes.addView(handsBtn);
            handsBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    hands = !hands;
                    getSharedPreferences("ui", 0).edit().putBoolean("handsfree", hands).apply();
                    styleHands();
                    listenHands();
                    if (hands) Toast.makeText(CookActivity.this, "Passez la main devant le haut du téléphone : étape suivante. Laissez-la 1 seconde et demie : étape précédente.", Toast.LENGTH_LONG).show();
                }
            });
            hands = getSharedPreferences("ui", 0).getBoolean("handsfree", false);
            styleHands();
        }
        if (SpeechRecognizer.isRecognitionAvailable(this) && Opts.on(this, Opts.VOICE)) {
            voiceBtn = Ui.chip(this, "À la voix", false);
            modes.addView(voiceBtn);
            voiceBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (!voice && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, MIC);
                        return;
                    }
                    setVoice(!voice);
                }
            });
            voice = getSharedPreferences("ui", 0).getBoolean("voice", false)
                    && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED;
            styleVoice();
        }
        if (modes.getChildCount() > 0) root.addView(modes, Ui.margins(this, -1, -2, 0, 8, 0, 0));
        // « Étape 3 / 8 » en bas à gauche, sous les boutons Précédent / Suivant : visible même avec la main devant le haut du téléphone
        counter = Ui.text(this, "", 18, Ui.ACC, true);

        ScrollView sv = new ScrollView(this);
        pageView = sv;
        big = Ui.text(this, "", 26, Ui.TXT, false);
        big.setLineSpacing(0, 1.25f);
        LinearLayout pageBox = new LinearLayout(this);
        pageBox.setOrientation(LinearLayout.VERTICAL);
        pageBox.addView(big);
        mise = new LinearLayout(this);          // mise en place : les ingrédients à cocher en les sortant
        mise.setOrientation(LinearLayout.VERTICAL);
        pageBox.addView(mise);
        sv.addView(pageBox);
        root.addView(sv, Ui.margins(this, -1, 0, 0, 16, 0, 0));
        ((LinearLayout.LayoutParams) sv.getLayoutParams()).weight = 1;

        timersBox = new LinearLayout(this);
        timersBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(timersBox, Ui.margins(this, -1, -2, 0, 8, 0, 0));

        LinearLayout trow = new LinearLayout(this);
        timer = Ui.button(this, "", false);
        custom = Ui.button(this, "+ Minuteur", false);
        trow.addView(timer, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1);
        cp.leftMargin = Ui.dp(this, 10);
        trow.addView(custom, cp);
        TextView divide = Ui.button(this, "Diviser", false);
        divide.setContentDescription("Diviser la préparation en parts");
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, -2, 1);
        dp.leftMargin = Ui.dp(this, 10);
        trow.addView(divide, dp);
        divide.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                java.util.ArrayList<Qty.Ing> l = new java.util.ArrayList<>();
                for (Qty.Ing g : r.ings) l.add(moldFrom > 0 && moldTo > 0
                        ? Qty.scaled(g, r.servings * moldFrom * moldFrom, serv * moldTo * moldTo) : Qty.scaled(g, r.servings, serv));
                Divide.show(CookActivity.this, l);
            }
        });
        root.addView(trow, Ui.margins(this, -1, -2, 0, 8, 0, 8));
        custom.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { askDuration(); }
        });

        LinearLayout nav = new LinearLayout(this);
        prev = Ui.button(this, "Précédent", false);
        next = Ui.button(this, "Suivant", true);
        // Précédent / Suivant 2 fois plus gros (128 dp au lieu de 64), faciles à toucher avec le coude ou un doigt sale
        prev.setTextSize(24 * Ui.K);
        next.setTextSize(24 * Ui.K);
        prev.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0); // « Commencer » tient sur une ligne même sur un petit écran
        next.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        nav.addView(prev, new LinearLayout.LayoutParams(0, Ui.dp(this, 128), 1));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, Ui.dp(this, 128), 1);
        np.leftMargin = Ui.dp(this, 10);
        nav.addView(next, np);
        root.addView(nav);
        root.addView(counter, Ui.margins(this, -2, -2, 0, 8, 0, 0)); // sous les boutons, en bas à gauche

        prev.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { goPrev(); }
        });
        next.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (page < r.steps.size()) goNext(false); else finish(); }
        });

        setContentView(root);
        page = Math.max(0, Math.min(startPage, r.steps.size())); // 0 sauf si ouvert depuis un minuteur
        show();
    }

    /** Page 0 = ingrédients ; pages 1..n = étapes. */
    private LinearLayout mise;
    private boolean[] got;

    /** Mise en place : on coche chaque ingrédient en le sortant ; le compteur dit combien il en reste. */
    private void fillMise() {
        if (got == null || got.length != r.ings.size()) got = new boolean[r.ings.size()];
        mise.removeAllViews();
        int done = 0;
        for (boolean b : got) if (b) done++;
        counter.setText("Mise en place " + done + " / " + r.ings.size() + " · pour " + Store.yieldText(serv, r.yieldUnit));
        for (int i = 0; i < r.ings.size(); i++) {
            final int k = i;
            Qty.Ing g = r.ings.get(i);
            String t = Qty.display(moldFrom > 0 && moldTo > 0
                    ? Qty.scaled(g, r.servings * moldFrom * moldFrom, serv * moldTo * moldTo) : Qty.scaled(g, r.servings, serv));
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(this, 60));
            row.setBackground(Ui.touch(Ui.round(this, 0x00000000, 10, 0)));
            TextView box = Ui.box(this, got[i] ? "✓" : "", 36, got[i] ? Ui.ACC : Ui.CARD, Ui.ON_ACC, 10);
            if (!got[i]) box.setBackground(Ui.round(this, Ui.CARD, 10, Ui.ACC));
            row.addView(box);
            TextView tv = Ui.text(this, t, 24, got[i] ? Ui.SUB : Ui.TXT, false);
            if (got[i]) tv.setPaintFlags(tv.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            row.addView(tv, Ui.margins(this, 0, -2, 14, 0, 0, 0));
            ((LinearLayout.LayoutParams) tv.getLayoutParams()).weight = 1;
            row.setContentDescription(t + (got[i] ? ", sorti" : ", à sortir"));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { got[k] = !got[k]; fillMise(); }
            });
            mise.addView(row);
        }
    }

    private void show() {
        int n = r.steps.size();
        if (page == 0) {
            counter.setText("Ingrédients pour " + Store.yieldText(serv, r.yieldUnit));
            StringBuilder sb = new StringBuilder();
            for (Qty.Ing g : r.ings) sb.append("•  ").append(Qty.display(moldFrom > 0 && moldTo > 0
                    ? Qty.scaled(g, r.servings * moldFrom * moldFrom, serv * moldTo * moldTo) : Qty.scaled(g, r.servings, serv))).append('\n');
            big.setText(sb.toString().trim()); // gardé pour la lecture à voix haute (« répète »)
            big.setVisibility(View.GONE);
            fillMise();
        } else {
            big.setVisibility(View.VISIBLE);
            mise.removeAllViews();
            counter.setText("Étape " + page + " / " + n);
            big.setText(Qty.temps(r.steps.get(page - 1)));
            big.setTextSize(30 * Ui.K);
        }
        prev.setVisibility(page == 0 ? View.INVISIBLE : View.VISIBLE);
        next.setText(page == 0 ? (n == 0 ? "Terminé" : "Commencer") : (page == n ? "Terminé" : "Suivant"));

        final int secs = page == 0 ? 0 : duration(r.steps.get(page - 1));
        timer.setVisibility(secs > 0 ? View.VISIBLE : View.GONE);
        ((LinearLayout.LayoutParams) custom.getLayoutParams()).leftMargin = secs > 0 ? Ui.dp(this, 10) : 0;
        if (secs > 0) {
            timer.setText("Minuteur " + label(secs));
            timer.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { startTimer(secs); }
            });
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    private void startTimer(int secs) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        String label = r.name + (page > 0 ? ", étape " + page : "") + " (" + label(secs) + ")";
        Timers.start(this, label, secs, 0, r.id, page, serv);
        refreshTimers();
    }

    private void askDuration() {
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setHint("Minutes");
        e.setGravity(Gravity.CENTER);
        new AlertDialog.Builder(this).setTitle("Durée du minuteur (minutes)").setView(e)
                .setPositiveButton("Lancer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            int m = Integer.parseInt(e.getText().toString().trim());
                            if (m > 0 && m <= 24 * 60) startTimer(m * 60);
                        } catch (Exception ignored) { }
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        shownIds = null; // force le réaffichage (ex. retour des réglages d'alarme)
        if (r != null) tick.post(tickRun);
        listenHands();
        resumed = true;
        if (voice) startVoice();
        SharedTimers.foreground(this); // l'écran se met à jour tout seul : il relit la liste à chaque seconde
        Timers.onStopped = new Timers.Stopped() { public void stopped(long id) { if (!isFinishing()) stoppedElsewhere(id); } };
    }

    @Override
    protected void onPause() {
        tick.removeCallbacks(tickRun);
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm != null) sm.unregisterListener(wave); // le capteur ne tourne que quand l'écran cuisine est affiché
        handHandler.removeCallbacks(handTick);
        gesture.reset();
        resumed = false;
        stopVoice(); // le micro est coupé dès qu'on quitte l'écran cuisine
        Timers.onStopped = null;
        SharedTimers.background(this);
        super.onPause();
    }

    /** Affiche les minuteurs en cours ; déclenche ceux qui arrivent à zéro pendant que l'écran est ouvert. */
    private void refreshTimers() {
        long now = System.currentTimeMillis();
        ArrayList<Timers.T> list = Timers.list(this);
        ArrayList<Timers.T> live = new ArrayList<>();
        StringBuilder ids = new StringBuilder();
        for (Timers.T t : list) {
            if (!t.paused() && t.end <= now) { Timers.fire(this, t.id); ringHere(t); }
            else { live.add(t); ids.append(t.id).append(t.paused() ? "p," : ","); }
        }
        if (ids.toString().equals(shownIds)) {                       // même liste : on met juste l'heure à jour
            for (Timers.T t : live) if (!t.paused()) times.get(t.id).setText(clock((t.end - now + 999) / 1000));
            return;
        }
        shownIds = ids.toString();
        times.clear();
        timersBox.removeAllViews();
        for (final Timers.T t : live) {
            long left = ((t.paused() ? t.left : t.end - now) + 999) / 1000;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.round(this, Ui.ACC_LIGHT, 14, 0));
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
            TextView name = Ui.text(this, t.label, 14, Ui.TXT, false);
            name.setMaxLines(2);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            TextView time = Ui.text(this, clock(left), 24, t.paused() ? Ui.SUB : Ui.ACC, true);
            time.setGravity(Gravity.CENTER);
            time.setIncludeFontPadding(false);
            time.setFontFeatureSettings("tnum"); // chiffres de même largeur : le compte à rebours ne « danse » pas
            row.addView(time, Ui.margins(this, -2, Ui.dp(this, 40), 8, 0, 8, 0));
            times.put(t.id, time);
            // Pause / reprise
            android.widget.ImageView pp = Ui.icon(this, t.paused() ? R.drawable.ic_play : R.drawable.ic_pause, Ui.ACC,
                    t.paused() ? "Reprendre le minuteur" : "Mettre le minuteur en pause", 48);
            pp.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, 0)));
            row.addView(pp, Ui.margins(this, Ui.dp(this, 48), Ui.dp(this, 48), 0, 0, 6, 0));
            pp.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (t.paused()) Timers.resume(CookActivity.this, t.id); else Timers.pause(CookActivity.this, t.id);
                    refreshTimers();
                }
            });
            TextView x = Ui.box(this, "✕", 48, Ui.CARD, Ui.ACC, 12);
            row.addView(x);
            x.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { Timers.cancel(CookActivity.this, t.id); refreshTimers(); }
            });
            timersBox.addView(row, Ui.margins(this, -1, -2, 0, 0, 0, 6));
        }
        if (live.isEmpty() || Timers.exactAllowed(this)) return;
        TextView hint = Ui.text(this, "Pour que le minuteur sonne à l'heure même écran éteint : touchez ici et autorisez « Alarmes et rappels ».", 13, Ui.SUB, false);
        hint.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))); }
                catch (Exception ignored) { }
            }
        });
        timersBox.addView(hint);
    }

    /** Minuteur fini pendant que le mode cuisine est à l'écran : fenêtre « Arrêter ». Si les notifications
     *  sont refusées, l'application fait sonner elle-même. */
    private void ringHere(final Timers.T t) {
        final android.media.Ringtone tone;
        if (!((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled()) {
            android.net.Uri u = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM);
            tone = u == null ? null : android.media.RingtoneManager.getRingtone(this, u);
            if (tone != null) {
                tone.setAudioAttributes(new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM).build());
                if (Build.VERSION.SDK_INT >= 28) tone.setLooping(true);
                tone.play();
            }
        } else tone = null;
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle("Minuteur terminé").setMessage(t.label).setCancelable(false)
                .setPositiveButton("Arrêter", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Timers.stop(CookActivity.this, t.id);
                        if (tone != null) tone.stop();
                    }
                }).show();
        ringDialogs.put(t.id, new Object[]{dlg, tone});
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface d) { ringDialogs.remove(t.id); }
        });
    }

    /** Fenêtres « Minuteur terminé » ouvertes, par minuteur : fermées si on l'arrête ailleurs (PC, casque). */
    private final java.util.HashMap<Long, Object[]> ringDialogs = new java.util.HashMap<>();

    private void stoppedElsewhere(long id) {
        Object[] o = ringDialogs.remove(id);
        if (o == null) return;
        if (o[1] != null) ((android.media.Ringtone) o[1]).stop();
        if (((AlertDialog) o[0]).isShowing()) ((AlertDialog) o[0]).dismiss();
        Toast.makeText(this, "Minuteur arrêté sur un autre appareil.", Toast.LENGTH_SHORT).show();
    }

    private static String clock(long secs) {
        long h = secs / 3600, m = (secs % 3600) / 60, s = secs % 60;
        return h > 0 ? String.format(Locale.FRANCE, "%d:%02d:%02d", h, m, s) : String.format(Locale.FRANCE, "%d:%02d", m, s);
    }

    /** Première durée trouvée dans l'étape (« 35 min », « 1 h 30 », « 2 heures »), en secondes. */
    static int duration(String s) {
        Matcher h = HOURS.matcher(s);
        if (h.find()) {
            int sec = Integer.parseInt(h.group(1)) * 3600;
            if (h.group(2) != null) sec += Integer.parseInt(h.group(2)) * 60;
            return sec;
        }
        Matcher m = MINUTES.matcher(s);
        if (m.find()) return Integer.parseInt(m.group(1)) * 60;
        return 0;
    }

    private static String label(int secs) {
        int h = secs / 3600, m = (secs % 3600) / 60;
        if (h == 0) return m + " min";
        return m == 0 ? h + " h" : h + " h " + (m < 10 ? "0" : "") + m;
    }
}
