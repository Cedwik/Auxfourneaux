package com.auxfourneaux.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Import d'une recette : fichier texte, texte copié ou partagé (WhatsApp…), ou lien vers une page (Marmiton…). */
public class ImportActivity extends Activity {
    private TextView status;
    private ProgressBar spinner;
    private TextView close;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyColors(this); // couleurs choisies dans Paramètres
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.dp(this, 32);
        root.setPadding(p, p, p, p);
        spinner = new ProgressBar(this);
        root.addView(spinner);
        status = Ui.text(this, "Import de la recette…", 17, Ui.TXT, false);
        status.setGravity(Gravity.CENTER);
        root.addView(status, Ui.margins(this, -1, -2, 0, 20, 0, 0));
        close = Ui.button(this, "Fermer", false);
        close.setVisibility(View.GONE);
        root.addView(close, Ui.margins(this, -1, -2, 0, 24, 0, 0));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        setContentView(root);

        Intent i = getIntent();
        // 1) Une recette en texte : fichier choisi, fichier ouvert depuis WhatsApp / Fichiers, texte partagé ou collé
        String text = i.getStringExtra("text");
        if (text == null) text = i.getStringExtra(Intent.EXTRA_TEXT);
        Uri file = i.getParcelableExtra(Intent.EXTRA_STREAM);
        if (file == null && i.getData() != null && !"http".equals(i.getData().getScheme()) && !"https".equals(i.getData().getScheme())) file = i.getData();
        if (text == null && file != null) text = readText(file);
        java.util.List<RecipeParser.Result> asText = RecipeParser.parseAll(text);
        if (asText.size() == 1) { saveAndOpen(Store.fromImport(asText.get(0))); return; }
        if (asText.size() > 1) {
            int updated = 0;
            for (int k = asText.size() - 1; k >= 0; k--) // garde l'ordre du fichier
                if (Store.putOrReplaceByName(this, Store.fromImport(asText.get(k)))) updated++;
            Toast.makeText(this, asText.size() + " recettes importées" + (updated > 0 ? " (" + updated + " mises à jour)." : "."), Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, MainActivity.class).putExtra("tab", 1).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
            finish();
            return;
        }

        // 2) Sinon, un lien vers une page de recette (Marmiton…)
        String link = i.getStringExtra("url");
        if (link == null) link = text;
        if (link == null && i.getData() != null) link = i.getData().toString();
        final String url = RecipeParser.findUrl(link);
        if (url == null) { fail(text == null ? "Aucun lien ni fichier trouvé." : "Ce texte ne ressemble pas à une recette : il faut au moins un titre et une section « Ingrédients »."); return; }

        new Thread(new Runnable() {
            public void run() {
                try {
                    String html = new String(download(url, 4 << 20), "UTF-8");
                    RecipeParser.Result res = RecipeParser.parse(html);
                    if (res == null) { fail("Pas de recette lisible sur cette page."); return; }
                    res.source = url;
                    final Store.Recipe r = Store.fromImport(res);
                    if (!res.image.isEmpty()) {
                        try {
                            String path = Photos.fromBytes(ImportActivity.this, download(res.image, 10 << 20));
                            if (path != null) r.photo = path;
                        } catch (Exception ignored) { } // la recette est importée même sans photo
                    }
                    runOnUiThread(new Runnable() {
                        public void run() { saveAndOpen(r); }
                    });
                } catch (Exception e) {
                    fail("Impossible de lire la page (connexion ?).");
                }
            }
        }).start();
    }

    private void saveAndOpen(Store.Recipe r) {
        boolean updated = Store.putOrReplaceByName(this, r);
        Toast.makeText(this, updated ? "Recette mise à jour (même nom)." : "Recette importée : vous pouvez la modifier si besoin.", Toast.LENGTH_SHORT).show();
        startActivity(new Intent(this, RecipeActivity.class).putExtra("id", r.id));
        finish();
    }

    /** Lit un fichier texte (1 Mo au plus) ; null si illisible. */
    private String readText(Uri uri) {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < (1 << 20)) out.write(buf, 0, n);
            in.close();
            return new String(out.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    private void fail(final String msg) {
        runOnUiThread(new Runnable() {
            public void run() {
                spinner.setVisibility(View.GONE);
                status.setText(msg);
                close.setVisibility(View.VISIBLE);
            }
        });
    }

    /** Télécharge une adresse (redirections suivies), au plus « max » octets. */
    static byte[] download(String address, int max) throws Exception {
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36");
            c.setRequestProperty("Accept-Language", "fr-BE,fr;q=0.9");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                address = new URL(new URL(address), c.getHeaderField("Location")).toString();
                c.disconnect();
                continue;
            }
            if (code != 200) throw new Exception("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > max) break;
            }
            in.close();
            c.disconnect();
            return out.toByteArray();
        }
        throw new Exception("trop de redirections");
    }
}
