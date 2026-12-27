package com.auxfourneaux.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/** Création / modification d'une recette. */
public class EditActivity extends Activity {
    private static final int PICK = 1, CAMERA = 2;
    private Store.Recipe r;
    private boolean isNew;
    private String photo;        // photo affichée (ancienne ou nouvelle)
    private String picked = "";  // nouvelle photo pas encore enregistrée
    private EditText name, servings, ings, steps, notes, tags, prep, cook, rest, source, video;
    private AutoCompleteTextView group, unit;
    private ImageView preview;
    private TextView photoBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyColors(this); // couleurs choisies dans Paramètres
        long id = getIntent().getLongExtra("id", -1);
        r = id >= 0 ? Store.find(this, id) : null;
        isNew = r == null;
        if (isNew) { r = new Store.Recipe(); r.id = Store.nextId(); }
        photo = r.photo;

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        body.setPadding(p, p, p, p);
        sv.addView(body);

        body.addView(Ui.text(this, isNew ? "Nouvelle recette" : "Modifier la recette", 24, Ui.TXT, true));

        body.addView(label("Nom"));
        name = field(r.name, "Ex. : Quiche lorraine", false);
        body.addView(name);

        body.addView(label("Pour (quantité de la recette)"));
        LinearLayout yieldRow = new LinearLayout(this);
        servings = field(String.valueOf(r.servings), "4", false);
        servings.setInputType(InputType.TYPE_CLASS_NUMBER);
        servings.setGravity(Gravity.CENTER);
        yieldRow.addView(servings, new LinearLayout.LayoutParams(Ui.dp(this, 80), -2));
        java.util.TreeSet<String> units = new java.util.TreeSet<>(java.util.Arrays.asList(
                "personnes", "parts", "pièces", "crêpes", "pains", "cookies", "pizzas", "bocaux", "biscuits"));
        for (Store.Recipe x : Store.recipes(this)) units.add(x.yieldUnit);
        unit = suggest(r.yieldUnit, "personnes, crêpes, pains…", new java.util.ArrayList<>(units));
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(0, -2, 1);
        up.leftMargin = Ui.dp(this, 8);
        yieldRow.addView(unit, up);
        body.addView(yieldRow);

        // Temps : en minutes ou « 1 h 30 » ; vide = pas indiqué (une estimation d'après les étapes s'affiche alors)
        body.addView(label("Temps (ex. : 20 min, 1 h 30)"));
        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setBaselineAligned(false);
        prep = timeField(timeRow, "Préparation", r.prep, false);
        cook = timeField(timeRow, "Cuisson", r.cook, true);
        rest = timeField(timeRow, "Repos", r.rest, true);
        body.addView(timeRow);

        body.addView(label("Groupe"));
        java.util.ArrayList<String> gs = Store.groups(Store.recipes(this));
        for (String c : new String[]{"Entrées", "Plats", "Desserts"}) { // rubriques de l'accueil, toujours proposées
            boolean has = false;
            for (String g : gs) if (Ideas.category(g).equals(Ideas.category(c))) has = true;
            if (!has) gs.add(c);
        }
        // Liste déroulante : un groupe déjà utilisé, ou « Nouveau groupe… » pour en écrire un autre
        final java.util.TreeMap<String, String> uniq = new java.util.TreeMap<>(java.text.Collator.getInstance(java.util.Locale.FRENCH));
        for (String g : gs) if (!g.trim().isEmpty()) uniq.put(g.trim(), g.trim());
        final java.util.ArrayList<String> groups = new java.util.ArrayList<>(uniq.values());
        group = suggest(r.group, "Choisir un groupe", new java.util.ArrayList<String>());
        group.setFocusable(false);
        group.setCursorVisible(false);
        group.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.arrow_down_float, 0);
        group.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickGroup(groups); }
        });
        body.addView(group);

        body.addView(label("Tags (séparés par des virgules)"));
        // Tags déjà utilisés dans les recettes, proposés en liste (plusieurs, séparés par des virgules)
        java.util.TreeMap<String, String> known = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Store.Recipe x : Store.recipes(this)) for (String t : x.tags) if (!t.trim().isEmpty()) known.put(t.trim(), t.trim());
        final android.widget.MultiAutoCompleteTextView mt = new android.widget.MultiAutoCompleteTextView(this);
        mt.setTokenizer(new android.widget.MultiAutoCompleteTextView.CommaTokenizer());
        mt.setThreshold(0);
        mt.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_dropdown_item_1line, new java.util.ArrayList<>(known.values())));
        String cur = android.text.TextUtils.join(", ", r.tags);
        mt.setText(cur.isEmpty() ? "" : cur + ", ");
        mt.setHint("Ex. : levain, cocotte, week-end");
        mt.setSingleLine(true);
        mt.setInputType(InputType.TYPE_CLASS_TEXT);
        mt.setTextSize(16 * Ui.K);
        mt.setTextColor(Ui.TXT);
        mt.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
        int tp = Ui.dp(this, 12);
        mt.setPadding(tp, tp, tp, tp);
        mt.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) { if (has && mt.getAdapter().getCount() > 0) mt.showDropDown(); }
        });
        mt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (mt.getAdapter().getCount() > 0) mt.showDropDown(); }
        });
        tags = mt;
        body.addView(tags);

        body.addView(label("Photo"));
        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackground(Ui.round(this, Ui.ACC_LIGHT, 14, 0));
        preview.setClipToOutline(true);
        body.addView(preview, new LinearLayout.LayoutParams(-1, Ui.dp(this, 180)));
        photoBtn = Ui.button(this, "", false);
        body.addView(photoBtn, Ui.margins(this, -1, -2, 0, 8, 0, 0));
        photoBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(EditActivity.this).setTitle("Photo de la recette")
                        .setItems(new String[]{"Prendre une photo", "Choisir dans la galerie"}, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { if (w == 0) takePhoto(); else pickPhoto(); }
                        }).show();
            }
        });
        showPhoto();

        body.addView(label("Ingrédients (une ligne par ingrédient)"));
        StringBuilder sb = new StringBuilder();
        for (Qty.Ing g : r.ings) sb.append(Qty.raw(g)).append('\n');
        ings = field(sb.toString().trim(), "200 g farine\n3 œufs\n25 cl crème\n1 pincée sel", true);
        body.addView(ings);
        TextView help = Ui.text(this, "Quantité, unité (g, kg, ml, cl, l, c. à s., c. à c., pincée…), puis le nom.", 13, Ui.SUB, false);
        body.addView(help, Ui.margins(this, -1, -2, 0, 4, 0, 0));

        body.addView(label("Étapes (une ligne par étape)"));
        StringBuilder st = new StringBuilder();
        for (String s : r.steps) st.append(s).append('\n');
        steps = field(st.toString().trim(), "Préchauffer le four à 180 °C.\nMélanger la farine et les œufs.\nCuire 35 min.", true);
        body.addView(steps);

        body.addView(label("Notes (astuces, variantes…)"));
        notes = field(r.notes, "Ex. : plus le levain est fort, moins le goût est acide.", true);
        notes.setMinLines(3);
        body.addView(notes);

        body.addView(label("Lien de la recette (Marmiton, site…)"));
        source = field(r.source, "https://www.marmiton.org/…", false);
        source.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        body.addView(source);
        body.addView(label("Lien de la vidéo (YouTube, Instagram…)"));
        video = field(r.video, "https://www.youtube.com/…", false);
        video.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        body.addView(video);

        TextView save = Ui.button(this, "Enregistrer", true);
        body.addView(save, Ui.margins(this, -1, -2, 0, 24, 0, 0));
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { save(); }
        });

        setContentView(sv);
    }

    /** Champ avec liste de suggestions qui s'ouvre au toucher. */
    private AutoCompleteTextView suggest(String value, String hint, java.util.List<String> items) {
        final AutoCompleteTextView a = new AutoCompleteTextView(this);
        a.setThreshold(0);
        a.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_dropdown_item_1line, items));
        a.setText(value);
        a.setHint(hint);
        a.setSingleLine(true);
        a.setTextSize(16 * Ui.K);
        a.setTextColor(Ui.TXT);
        a.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
        int p = Ui.dp(this, 12);
        a.setPadding(p, p, p, p);
        a.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) { if (has && a.getAdapter().getCount() > 0) a.showDropDown(); }
        });
        return a;
    }

    private void pickGroup(final java.util.ArrayList<String> groups) {
        final String[] items = new String[groups.size() + 1];
        for (int i = 0; i < groups.size(); i++) items[i] = groups.get(i);
        items[groups.size()] = "Nouveau groupe…";
        new android.app.AlertDialog.Builder(this).setTitle("Groupe").setItems(items, new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface d, int w) {
                if (w < groups.size()) { group.setText(groups.get(w)); return; }
                final EditText e = field("", "Ex. : Pains", false);
                android.widget.LinearLayout wrap = new android.widget.LinearLayout(EditActivity.this);
                wrap.setPadding(Ui.dp(EditActivity.this, 20), Ui.dp(EditActivity.this, 8), Ui.dp(EditActivity.this, 20), 0);
                wrap.addView(e, new android.widget.LinearLayout.LayoutParams(-1, -2));
                new android.app.AlertDialog.Builder(EditActivity.this).setTitle("Nouveau groupe").setView(wrap)
                        .setPositiveButton("Valider", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface x, int y) {
                                String n = e.getText().toString().trim();
                                if (!n.isEmpty()) group.setText(n);
                            }
                        }).setNegativeButton("Annuler", null).show();
            }
        }).setNegativeButton("Annuler", null).show();
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 15, Ui.ACC, true);
        t.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 4));
        return t;
    }

    /** Petit champ de temps avec son nom au-dessus, un tiers de la largeur. */
    private EditText timeField(LinearLayout row, String title, int minutes, boolean gap) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.text(this, title, 13, Ui.SUB, false));
        EditText e = field(minutes > 0 ? Times.fmt(minutes) : "", "-", false);
        e.setGravity(Gravity.CENTER);
        col.addView(e, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (gap) lp.leftMargin = Ui.dp(this, 8);
        row.addView(col, lp);
        return e;
    }

    private EditText field(String value, String hint, boolean multi) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setTextSize(16 * Ui.K);
        e.setTextColor(Ui.TXT);
        e.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
        int p = Ui.dp(this, 12);
        e.setPadding(p, p, p, p);
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(5);
            e.setGravity(Gravity.TOP | Gravity.START);
        } else {
            e.setSingleLine(true);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        return e;
    }

    private void takePhoto() {
        File shot = FilesProvider.cameraFile(this);
        shot.delete();
        Uri out = FilesProvider.uriFor(this, shot);
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, out)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", out));
        try { startActivityForResult(i, CAMERA); }
        catch (Exception e) { Toast.makeText(this, "Aucune application appareil photo trouvée.", Toast.LENGTH_SHORT).show(); }
    }

    private void pickPhoto() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "Choisir une photo"), PICK);
    }

    private void showPhoto() {
        Bitmap b = Ui.load(photo, 1080);
        preview.setImageBitmap(b);
        preview.setVisibility(b == null ? View.GONE : View.VISIBLE);
        photoBtn.setText(b == null ? "Choisir une photo" : "Changer la photo");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK) return;
        String path;
        if (req == CAMERA) {
            File shot = FilesProvider.cameraFile(this);
            path = shot.length() > 0 ? Photos.fromUri(this, Uri.fromFile(shot)) : null;
            shot.delete();
        } else if (req == PICK && data != null && data.getData() != null) {
            path = Photos.fromUri(this, data.getData());
        } else return;
        if (path == null) { Toast.makeText(this, "Impossible de lire cette photo.", Toast.LENGTH_SHORT).show(); return; }
        if (!picked.isEmpty()) new File(picked).delete();
        picked = path;
        photo = path;
        showPhoto();
    }

    private void save() {
        String n = name.getText().toString().trim();
        if (n.isEmpty()) { Toast.makeText(this, "Donnez un nom à la recette.", Toast.LENGTH_SHORT).show(); return; }
        String src = Links.clean(source.getText().toString()), vid = Links.clean(video.getText().toString());
        if (src == null || vid == null) { Toast.makeText(this, "Un lien doit commencer par http:// ou https://.", Toast.LENGTH_LONG).show(); return; }
        r.source = src;
        r.video = vid;
        int sv = 4;
        try { sv = Integer.parseInt(servings.getText().toString().trim()); } catch (Exception ignored) { }
        sv = Math.max(1, Math.min(99, sv));

        r.name = n;
        r.servings = sv;
        String u = unit.getText().toString().trim();
        r.yieldUnit = u.isEmpty() ? "personnes" : u;
        r.ings.clear();
        for (String line : ings.getText().toString().split("\n")) {
            Qty.Ing g = Qty.parse(line);
            if (g != null) r.ings.add(g);
        }
        r.steps.clear();
        for (String line : steps.getText().toString().split("\n")) if (!line.trim().isEmpty()) r.steps.add(line.trim());
        r.notes = notes.getText().toString().trim();
        r.prep = Times.parse(prep.getText().toString());
        r.cook = Times.parse(cook.getText().toString());
        r.rest = Times.parse(rest.getText().toString());
        r.group = RecipeParser.capitalize(group.getText().toString().trim());
        r.tags.clear();
        r.tags.addAll(RecipeParser.splitTags(tags.getText().toString()));
        if (!picked.isEmpty()) {
            if (!r.photo.isEmpty() && !r.photo.equals(picked)) new File(r.photo).delete();
            r.photo = picked;
            picked = "";
        }
        Store.putRecipe(this, r);
        if (isNew) startActivity(new Intent(this, RecipeActivity.class).putExtra("id", r.id));
        finish();
    }

    @Override
    protected void onDestroy() {
        if (!picked.isEmpty()) new File(picked).delete(); // photo choisie mais recette non enregistrée
        super.onDestroy();
    }
}
