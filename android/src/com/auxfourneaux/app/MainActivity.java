package com.auxfourneaux.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Écran d'accueil : onglets « Recettes » et « Courses ». */
public class MainActivity extends Activity {
    private int tab;
    private LinearLayout content;
    private long optStamp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyColors(this); // couleurs choisies dans Paramètres
        Opts.load(this);
        optStamp = Opts.stamp(this);
        tab = getIntent().getIntExtra("tab", 0); // 0 Accueil, 1 Recettes, 2 Courses, 3 Cuisine

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // Fond : un léger dégradé de l'accent clair vers le lin, en haut de l'écran
        android.graphics.drawable.GradientDrawable sky = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Ui.ACC_LIGHT | 0xFF000000, Ui.BG | 0xFF000000, Ui.BG | 0xFF000000});
        root.setBackground(sky);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        // marge droite 8 dp : l'icône de 24 dp centrée dans sa zone de 48 dp tombe à 20 dp du bord, comme le titre à gauche
        head.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 10));
        title = Ui.label(this, "");                // intitulé discret en capitales, la carte du dessous porte l'écran
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView gear = Ui.icon(this, R.drawable.ic_settings, Ui.ACC, "Paramètres", 48);
        head.addView(gear);
        gear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(MainActivity.this, SettingsActivity.class)); }
        });
        root.addView(head);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        // Barre du bas : 4 destinations, icône + mot, toujours sous le pouce
        // (v0.6) Barre flottante : pilule blanche décollée des bords, ombre douce, gros bouton « + » rond au milieu
        android.widget.FrameLayout navArea = new android.widget.FrameLayout(this);
        LinearLayout nav = new LinearLayout(this);
        nav.setBaselineAligned(false);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setBackground(Ui.round(this, Ui.CARD, 34, 0));
        Ui.lift(nav, 10);
        nav.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        int[] icons = {R.drawable.ic_flame, R.drawable.ic_book, R.drawable.ic_cart, R.drawable.ic_pot};
        String[] names = {"Accueil", "Recettes", "Courses", "Cuisine"};
        for (int i = 0; i < 4; i++) {
            nav.addView(navItem(icons[i], names[i], i), new LinearLayout.LayoutParams(0, -2, 1));
            if (i == 1) nav.addView(new View(this), new LinearLayout.LayoutParams(Ui.dp(this, 72), 1)); // place du « + »
        }
        android.widget.FrameLayout.LayoutParams np = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        np.setMargins(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 12));
        navArea.addView(nav, np);
        ImageView plus = new ImageView(this);
        plus.setImageResource(R.drawable.ic_plus);
        plus.setColorFilter(Ui.ON_ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        plus.setScaleType(ImageView.ScaleType.CENTER);
        plus.setContentDescription("Ajouter");
        plus.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF),
                Ui.round(this, Ui.ACC, 32, 0), null));
        Ui.lift(plus, 12);
        android.widget.FrameLayout.LayoutParams pp = new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        navArea.addView(plus, pp);
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (tab == 2 && listInput != null) {              // Courses : on écrit un article
                    listInput.requestFocus();
                    ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(listInput, 0);
                }
                else startActivity(new Intent(MainActivity.this, EditActivity.class)); // ailleurs : une recette
            }
        });
        root.addView(navArea, new LinearLayout.LayoutParams(-1, Ui.dp(this, 100)));
        setContentView(root);
    }

    private TextView title;
    private EditText listInput;
    private final LinearLayout[] navItems = new LinearLayout[4];

    /** Destination de la barre du bas : pastille derrière l'icône quand elle est choisie (comme Android). */
    private View navItem(int icon, String label, final int index) {
        LinearLayout it = new LinearLayout(this);
        it.setOrientation(LinearLayout.VERTICAL);
        it.setGravity(Gravity.CENTER_HORIZONTAL);
        it.setMinimumHeight(Ui.dp(this, 64));
        it.setContentDescription(label);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4)); // icône de 28 dp dans un carré doux de 56 × 36
        it.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 36)));
        TextView t = Ui.text(this, label, 13, Ui.TXT, true);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        it.addView(t, Ui.margins(this, -2, -2, 0, 4, 0, 0));
        it.setBackground(Ui.touch(Ui.round(this, 0x00000000, 16, 0)));
        it.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (tab != index) { tab = index; render(); } }
        });
        navItems[index] = it;
        return it;
    }

    private void styleNav() {
        for (int i = 0; i < 4; i++) {
            boolean on = i == tab;
            ImageView iv = (ImageView) navItems[i].getChildAt(0);
            TextView t = (TextView) navItems[i].getChildAt(1);
            iv.setColorFilter(on ? Ui.ACC : Ui.TXT, android.graphics.PorterDuff.Mode.SRC_IN);
            iv.setBackground(on ? Ui.round(this, Ui.ACC_LIGHT, 14, 0) : null);   // carré doux derrière l'onglet choisi
            t.setTextColor(on ? Ui.ACC : Ui.TXT);
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        tab = i.getIntExtra("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Opts.stamp(this) != optStamp) { recreate(); return; } // une option a changé dans Paramètres
        render(); // relit aussi la liste, qui a pu être modifiée depuis le widget
        syncTick.run();
        Update.check(this, false); // nouvelle version de l'appli sur le Zima ?
        // minuteurs partagés avec le casque : relus toutes les 4 s tant que l'appli est à l'écran
        SharedTimers.onChange = new Runnable() { public void run() { if (!isFinishing()) render(); } };
        SharedTimers.foreground(this);
    }

    // Mise à jour automatique avec le site : tout de suite si on a changé quelque chose, sinon toutes les 15 s si le site a bougé.
    private final Sync.Done syncDone = new Sync.Done() {
        public void done(boolean ok, boolean changed, String message) { if (changed && !isFinishing()) render(); }
    };
    private final Runnable syncTick = new Runnable() {
        public void run() {
            Sync.auto(MainActivity.this, false, syncDone);
            tick.removeCallbacks(this);
            tick.postDelayed(this, 15000);
        }
    };

    private void render() {
        if (tab < 0 || tab > 3) tab = 0;
        title.setText(new String[]{"AUX FOURNEAUX", "MES RECETTES", "MES COURSES", "EN CUISINE"}[tab]);
        styleNav();
        tick.removeCallbacks(tickRun);
        content.removeAllViews();
        if (tab == 0) renderTonight(); else if (tab == 1) renderRecipes(); else if (tab == 2) renderList(); else renderTools();
    }

    // ---------- Glisser pour changer d'onglet ----------

    private android.view.GestureDetector swipe;

    /** Glisser vers la gauche = onglet suivant, vers la droite = précédent ; sauf sur ce qui défile déjà de côté. */
    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (swipe == null) swipe = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
                if (a == null || b == null) return false;
                float dx = b.getX() - a.getX(), dy = b.getY() - a.getY();
                if (Math.abs(dx) < Ui.dp(MainActivity.this, 90) || Math.abs(dx) < Math.abs(dy) * 2 || Math.abs(vx) < Ui.dp(MainActivity.this, 300)) return false;
                if (onSideScroller(content, a.getRawX(), a.getRawY())) return false; // pastilles, semaine… : on les laisse défiler
                int to = tab + (dx < 0 ? 1 : -1);
                if (to < 0 || to > 3) return false;
                tab = to;
                render();
                content.setTranslationX(dx < 0 ? Ui.dp(MainActivity.this, 40) : -Ui.dp(MainActivity.this, 40));
                content.setAlpha(0.6f);
                content.animate().translationX(0).alpha(1f).setDuration(160).start();
                return true;
            }
        });
        swipe.onTouchEvent(e);
        return super.dispatchTouchEvent(e);
    }

    /** Le doigt a-t-il commencé sur une rangée qui défile de côté (HorizontalScrollView) ou sur une zone de saisie ? */
    private boolean onSideScroller(View v, float x, float y) {
        if (v.getVisibility() != View.VISIBLE) return false;
        int[] p = new int[2];
        v.getLocationOnScreen(p);
        if (x < p[0] || y < p[1] || x > p[0] + v.getWidth() || y > p[1] + v.getHeight()) return false;
        if (v instanceof android.widget.HorizontalScrollView || v instanceof EditText) return true;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (onSideScroller(g.getChildAt(i), x, y)) return true;
        }
        return false;
    }

    /** « · 50 min » (temps indiqué) ou « · env. 50 min » (estimé d'après les étapes), vide si inconnu. */
    static String timeTag(Store.Recipe r) {
        if (r.total() > 0) return " · " + Times.fmt(r.total());
        int e = Times.estimate(r.steps);
        return e > 0 ? " · env. " + Times.fmt(e) : "";
    }

    /** Retour : depuis Recettes, Courses ou Cuisine, on revient d'abord à « Ce soir » ; depuis « Ce soir », on quitte. */
    @Override
    public void onBackPressed() {
        if (tab != 0) { tab = 0; render(); return; }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        tick.removeCallbacks(tickRun);
        tick.removeCallbacks(syncTick);
        Sync.auto(this, true, null); // envoie au site ce qui a changé
        SharedTimers.onChange = null;
        SharedTimers.background(this);
        super.onPause();
    }

    // ---------- Recettes ----------

    private String query = "";       // texte de recherche
    private String groupFilter = null; // null = tous les groupes, "" = sans groupe
    private LinearLayout recipeList;
    private static final int PICK_FILE = 10;

    private void renderRecipes() {
        final ArrayList<Store.Recipe> recipes = Store.recipes(this);
        boolean anyOther = false;
        for (Store.Recipe r : recipes) if (Ideas.category(r.group).equals(Ideas.AUTRES)) anyOther = true;
        if (Ideas.AUTRES.equals(groupFilter) && !anyOther) groupFilter = null;

        if (!recipes.isEmpty()) {
            final EditText search = new EditText(this);
            search.setHint("Nom, #tag, ingrédient"); // court : tient avec la loupe et le bouton de tri, même en gros caractères
            android.graphics.drawable.Drawable loupe = getDrawable(R.drawable.ic_search).mutate();
            loupe.setTint(Ui.SUB);
            search.setCompoundDrawablesRelativeWithIntrinsicBounds(loupe, null, null, null);
            search.setCompoundDrawablePadding(Ui.dp(this, 10));
            search.setSingleLine(true);
            search.setTextSize(16 * Ui.K);
            search.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
            search.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
            search.setText(query);
            search.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
                public void onTextChanged(CharSequence c, int a, int b, int d) { }
                public void afterTextChanged(Editable e) { query = e.toString(); fillRecipes(recipes); }
            });
            LinearLayout srow = new LinearLayout(this);
            srow.setGravity(Gravity.CENTER_VERTICAL);
            srow.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
            ImageView sortBtn = Ui.icon(this, R.drawable.ic_sort, Ui.ACC, "Trier", 52);
            sortBtn.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, Ui.ACC)));
            LinearLayout.LayoutParams sp = (LinearLayout.LayoutParams) sortBtn.getLayoutParams();
            sp.leftMargin = Ui.dp(this, 8);
            srow.addView(sortBtn, sp);
            sortBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { askSort(); }
            });
            content.addView(srow, Ui.margins(this, -1, -2, 16, 2, 16, 6));
            TextView sortInfo = Ui.text(this, "Tri : " + SORTS[sort()], 12, Ui.SUB, false);
            content.addView(sortInfo, Ui.margins(this, -2, -2, 20, 0, 16, 4));
        }

        if (!recipes.isEmpty()) {
            // Rubriques fixes Entrées · Plats · Desserts ; tous les autres groupes sont rangés dans « Autres ».
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(this);
            // Pas d'alignement sur la ligne de base du texte : l'étoile de « ★ Favoris » vient d'une autre police,
            // elle décalait les pastilles vers le bas et leur bas était coupé. Toutes alignées en haut, 2 dp de marge dessous.
            chips.setBaselineAligned(false);
            chips.setPadding(Ui.dp(this, 16), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2)); // + 8 dp après la dernière pastille = 16 dp du bord
            hs.addView(chips);
            chips.addView(chip("Tous", null));
            for (Store.Recipe r : recipes) if (r.fav) { chips.addView(chip("★ Favoris", FAV)); break; }
            chips.addView(chip(Ideas.ENTREE, Ideas.ENTREE));
            chips.addView(chip(Ideas.PLAT, Ideas.PLAT));
            chips.addView(chip(Ideas.DESSERT, Ideas.DESSERT));
            if (anyOther) chips.addView(chip(Ideas.AUTRES, Ideas.AUTRES));
            content.addView(hs, Ui.margins(this, -1, -2, 0, 0, 0, 4));
        }

        ScrollView sv = new ScrollView(this);
        recipeList = new LinearLayout(this);
        recipeList.setOrientation(LinearLayout.VERTICAL);
        recipeList.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.addView(recipeList);
        // « Importer une recette » en carte pointillée au bout de la liste ; « Nouvelle recette » = le « + » de la barre
        TextView imp = Ui.text(this, "+  Importer une recette", 16, Ui.ACC, true);
        imp.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable dash = new android.graphics.drawable.GradientDrawable();
        dash.setCornerRadius(Ui.dp(this, 22));
        dash.setColor(0x00000000);
        dash.setStroke(Ui.dp(this, 2), Ui.ACC, Ui.dp(this, 8), Ui.dp(this, 6));
        imp.setBackground(Ui.touch(dash));
        imp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { askImport(); }
        });
        listBox.addView(imp, Ui.margins(this, -1, Ui.dp(this, 64), 16, 8, 16, 16));
        sv.addView(listBox);
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        fillRecipes(recipes);

    }

    private static final int CHIP_H = 48; // hauteur des pastilles (dp) ; leur rayon en découle (Ui.pill)

    /** Pastille de filtre par rubrique ; texte centré dans la pastille. */
    private TextView chip(String label, final String group) {
        boolean on = group == null ? groupFilter == null : group.equals(groupFilter);
        TextView t = Ui.text(this, label, 14, on ? Ui.ON_ACC : Ui.ACC, true);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        t.setBackground(Ui.touch(Ui.pill(this, on ? Ui.ACC : Ui.CARD, CHIP_H, on ? 0 : Ui.ACC)));
        t.setLayoutParams(Ui.margins(this, -2, Ui.dp(this, CHIP_H), 0, 0, 8, 0));
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { groupFilter = group; render(); }
        });
        return t;
    }

    /** Remplit la liste selon la recherche et le groupe choisi ; rangée par groupe quand tout est affiché. */
    private void fillRecipes(ArrayList<Store.Recipe> recipes) {
        recipeList.removeAllViews();
        if (recipes.isEmpty()) {
            TextView e = Ui.text(this, "Aucune recette pour l'instant.\nAppuyez sur « + Nouvelle » ou « Importer ».", 16, Ui.SUB, false);
            e.setGravity(Gravity.CENTER);
            recipeList.addView(e, Ui.margins(this, -1, -2, 24, 60, 24, 0));
            return;
        }
        ArrayList<Store.Recipe> shown = new ArrayList<>();
        for (Store.Recipe r : recipes) {
            if (FAV.equals(groupFilter)) { if (!r.fav) continue; }
            else if (groupFilter != null && !groupFilter.equals(Ideas.category(r.group))) continue;
            if (Search.matches(r, query)) shown.add(r);
        }
        sortList(shown);
        if (shown.isEmpty()) {
            String msg = !query.trim().isEmpty() || FAV.equals(groupFilter) || groupFilter == null ? "Aucune recette ne correspond."
                    : "Aucune recette dans « " + groupFilter + " » pour l'instant.\nDonnez le groupe « " + groupFilter + " » à une recette (Modifier) pour la ranger ici.";
            TextView e = Ui.text(this, msg, 16, Ui.SUB, false);
            e.setGravity(Gravity.CENTER);
            recipeList.addView(e, Ui.margins(this, -1, -2, 24, 40, 24, 0));
            return;
        }
        if (FAV.equals(groupFilter) || !query.trim().isEmpty()) { for (Store.Recipe r : shown) recipeList.addView(card(r)); return; }
        if (groupFilter != null) { addCategory(groupFilter, shown); return; }
        for (String cat : Ideas.CATS) {
            int n = 0;
            for (Store.Recipe r : shown) if (Ideas.category(r.group).equals(cat)) n++;
            if (n == 0) continue;
            recipeList.addView(groupHeader(cat, n));
            if (!folded().contains(cat)) addCategory(cat, shown);
        }
    }

    /** Recettes d'une rubrique ; dans « Autres », un petit intertitre par groupe (Pains, Pizzas…). */
    private void addCategory(String cat, ArrayList<Store.Recipe> shown) {
        if (!cat.equals(Ideas.AUTRES)) {
            for (Store.Recipe r : shown) if (Ideas.category(r.group).equals(cat)) recipeList.addView(card(r));
            return;
        }
        ArrayList<String> order = new ArrayList<>();
        for (String g : Store.groups(shown)) if (Ideas.category(g).equals(Ideas.AUTRES)) order.add(g);
        order.add("");
        for (String g : order) {
            boolean label = false;
            for (Store.Recipe r : shown) {
                if (!r.group.equalsIgnoreCase(g) || !Ideas.category(r.group).equals(Ideas.AUTRES)) continue;
                if (!label) {
                    TextView l = Ui.text(this, g.isEmpty() ? "Sans groupe" : g, 14, Ui.SUB, true);
                    l.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 2));
                    recipeList.addView(l);
                    label = true;
                }
                recipeList.addView(card(r));
            }
        }
    }

    // ---------- Tri, favoris, groupes repliables ----------

    private static final String FAV = "\u2605";
    private static final String[] SORTS = {"ordre alphabétique", "dernière utilisation", "les plus utilisées", "ajout récent"};

    private int sort() { return getSharedPreferences("ui", 0).getInt("sort", 0); }

    private void askSort() {
        new AlertDialog.Builder(this).setTitle("Trier les recettes")
                .setSingleChoiceItems(new String[]{"Ordre alphabétique (A → Z)", "Dernière utilisation", "Les plus utilisées", "Ajout récent"},
                        sort(), new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                getSharedPreferences("ui", 0).edit().putInt("sort", w).apply();
                                d.dismiss();
                                render();
                            }
                        })
                .setNeutralButton("Tout replier", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { foldAll(Store.recipes(MainActivity.this), true); }
                })
                .setPositiveButton("Tout déplier", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { foldAll(Store.recipes(MainActivity.this), false); }
                }).show();
    }

    private void sortList(ArrayList<Store.Recipe> list) {
        final int mode = sort();
        final java.text.Collator col = java.text.Collator.getInstance(java.util.Locale.FRENCH);
        col.setStrength(java.text.Collator.PRIMARY); // « Éclair » rangé avec les E, majuscules ignorées
        java.util.Collections.sort(list, new java.util.Comparator<Store.Recipe>() {
            public int compare(Store.Recipe a, Store.Recipe b) {
                int c = 0;
                if (mode == 1) c = Long.compare(b.lastUsed, a.lastUsed);
                else if (mode == 2) c = Integer.compare(b.uses, a.uses);
                else if (mode == 3) c = Long.compare(b.id, a.id);
                return c != 0 ? c : col.compare(a.name, b.name);
            }
        });
    }

    private java.util.Set<String> folded() {
        return new java.util.HashSet<>(getSharedPreferences("ui", 0).getStringSet("folded", new java.util.HashSet<String>()));
    }

    /** Titre de rubrique : touché, la rubrique se replie ou se déplie (mémorisé). */
    private View groupHeader(final String g, int n) {
        final boolean closed = folded().contains(g);
        TextView h = Ui.text(this, (closed ? "▸  " : "▾  ") + g + "  (" + n + ")", 16, Ui.ACC, true);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setMinHeight(Ui.dp(this, 52));
        h.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), 0);
        h.setBackground(Ui.touch(Ui.round(this, 0x00000000, 0, 0)));
        h.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                java.util.Set<String> f = folded();
                if (closed) f.remove(g); else f.add(g);
                getSharedPreferences("ui", 0).edit().putStringSet("folded", f).apply();
                render();
            }
        });
        return h;
    }

    /** Replier ou déplier tous les groupes d'un coup. */
    private void foldAll(ArrayList<Store.Recipe> recipes, boolean fold) {
        java.util.Set<String> f = new java.util.HashSet<>();
        if (fold) java.util.Collections.addAll(f, Ideas.CATS);
        getSharedPreferences("ui", 0).edit().putStringSet("folded", f).apply();
        render();
    }

    /** Lien Marmiton, fichier, ou recette copiée. */
    private void askImport() {
        new AlertDialog.Builder(this).setTitle("Importer une recette")
                .setItems(new String[]{"Depuis un lien (Marmiton…)", "Depuis un fichier", "Coller la recette copiée"},
                        new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                if (w == 0) askLink();
                                else if (w == 1) {
                                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
                                    startActivityForResult(i, PICK_FILE);
                                } else {
                                    String t = clipboardText();
                                    if (t == null || t.trim().isEmpty()) {
                                        Toast.makeText(MainActivity.this, "Rien à coller : copiez d'abord la recette.", Toast.LENGTH_SHORT).show();
                                        return;
                                    }
                                    startActivity(new Intent(MainActivity.this, ImportActivity.class).putExtra("text", t));
                                }
                            }
                        }).show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req != PICK_FILE) return;
        startActivity(new Intent(this, ImportActivity.class).putExtra(Intent.EXTRA_STREAM, data.getData())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    private String clipboardText() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                return t == null ? null : t.toString();
            }
        } catch (Exception ignored) { }
        return null;
    }

    /** Demande le lien de la recette (pré-rempli si le presse-papiers en contient un). */
    private void askLink() {
        final EditText e = new EditText(this);
        e.setHint("https://www.marmiton.org/recettes/…");
        e.setSingleLine(true);
        String u = RecipeParser.findUrl(clipboardText());
        if (u != null) e.setText(u);
        new AlertDialog.Builder(this).setTitle("Importer depuis un lien")
                .setMessage("Collez le lien de la recette. Astuce : depuis Marmiton, « Partager » puis « Aux Fourneaux » fonctionne aussi.")
                .setView(e)
                .setPositiveButton("Importer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        startActivity(new Intent(MainActivity.this, ImportActivity.class).putExtra("url", e.getText().toString()));
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    private View card(final Store.Recipe r) {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 16, Ui.LINE)));
        Ui.lift(c, 2);
        c.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));

        Bitmap bmp = Ui.load(r.photo, 260);
        if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(this, Ui.ACC_LIGHT, 12, 0));
            iv.setClipToOutline(true);
            iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 88), Ui.dp(this, 88)));
            c.addView(iv);
        } else {
            String letter = r.name.isEmpty() ? "?" : r.name.substring(0, 1).toUpperCase();
            TextView ph = Ui.box(this, letter, 88, Ui.ACC_LIGHT, Ui.ACC, 12);
            ph.setTextSize(34 * Ui.K);
            c.addView(ph);
        }

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView nm = Ui.text(this, r.name, 17, Ui.TXT, true);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(nm);
        // Carte épurée (v0.5) : juste le nom et le temps (★ si favori) ; portions, ingrédients, étapes et #tags sont sur la fiche
        String time = timeTag(r);                 // « · 50 min » ou « · env. 50 min »
        String line2 = (r.fav ? "★ " : "") + (time.isEmpty() ? "" : time.substring(3));
        if (!line2.trim().isEmpty()) texts.addView(Ui.text(this, line2.trim(), 15, Ui.SUB, false));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
        tp.leftMargin = Ui.dp(this, 12);
        c.addView(texts, tp);

        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, RecipeActivity.class).putExtra("id", r.id));
            }
        });
        c.setLayoutParams(Ui.margins(this, -1, -2, 16, 5, 16, 5));
        return c;
    }

    // ---------- Idées ----------

    private String drawn = null;                          // plat tiré au sort affiché
    private final ArrayList<String> seen = new ArrayList<>(); // déjà proposés depuis l'ouverture de l'onglet (« Un autre »)

    private void renderTonight() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 16));
        sv.addView(box);
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        final ArrayList<Ideas.Dish> dishes = IdeasStore.dishes(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(this, Ui.CARD, 28, 0));
        Ui.lift(card, 4);
        card.setPadding(Ui.dp(this, 20), Ui.dp(this, 22), Ui.dp(this, 20), Ui.dp(this, 20));
        Ideas.Dish cur = null;
        if (drawn != null) for (Ideas.Dish d : dishes) if (d.name.equalsIgnoreCase(drawn)) cur = d;
        if (cur == null) drawn = null;
        // pas encore de plat tiré : la question en grand (midi ou soir) ; plat tiré : la question en petit au-dessus
        TextView q = cur == null ? Ui.text(this, "Qu'est-ce qu'on mange\u00a0?", 28, Ui.TXT, true) : Ui.label(this, "Qu'est-ce qu'on mange\u00a0?");
        q.setGravity(Gravity.CENTER);
        q.setIncludeFontPadding(false);
        card.addView(q, new LinearLayout.LayoutParams(-1, -2));
        TextView big = Ui.text(this, cur != null ? cur.name : dishes.isEmpty()
                ? "Ajoutez d'abord vos plats habituels." : "Laissez le hasard choisir parmi vos " + Ui.n(dishes.size(), "plat habituel", "plats habituels") + ".",
                cur != null ? 32 : 15, cur != null ? Ui.ACC : Ui.SUB, cur != null);
        big.setGravity(Gravity.CENTER);             // le plat du soir, en grand et centré : c'est le cœur de l'écran
        card.addView(big, Ui.margins(this, -1, -2, 0, 12, 0, 16));

        View.OnClickListener rollIt = new View.OnClickListener() {
            public void onClick(View v) {
                if (drawn != null) seen.add(drawn);
                if (seen.size() >= dishes.size()) seen.clear();
                int k = Ideas.pick(dishes, System.currentTimeMillis(), seen, new java.util.Random());
                drawn = k < 0 ? null : dishes.get(k).name;
                render();
            }
        };
        if (dishes.isEmpty()) {
            TextView add = Ui.button(this, "Ajouter mes plats", true);
            add.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { startActivity(new Intent(MainActivity.this, DishesActivity.class)); }
            });
            card.addView(add);
        } else if (cur == null) {
            TextView roll = Ui.button(this, "Tirer au sort", true);
            roll.setOnClickListener(rollIt);
            card.addView(roll);
        } else {
            final Ideas.Dish d = cur;
            final Store.Recipe rec = d.recipeId == 0 ? null : Store.find(this, d.recipeId);
            if (rec != null) {
                // « Aux fourneaux » : premier et plus imposant, direct en mode cuisine
                TextView cook = Ui.button(this, "Aux fourneaux", true);
                cook.setMinHeight(Ui.dp(this, 68));
                cook.setTextSize(20 * Ui.K);
                cook.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        IdeasStore.chosen(MainActivity.this, d.name);
                        drawn = null;
                        seen.clear();
                        startActivity(new Intent(MainActivity.this, CookActivity.class).putExtra("id", rec.id).putExtra("serv", rec.servings));
                    }
                });
                card.addView(cook);
                TextView see = Ui.button(this, "Voir la recette", false);
                see.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { startActivity(new Intent(MainActivity.this, RecipeActivity.class).putExtra("id", rec.id)); }
                });
                card.addView(see, Ui.margins(this, -1, -2, 0, 10, 0, 0));
            }
            TextView ok = Ui.button(this, "C'est choisi", rec == null);
            ok.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    IdeasStore.chosen(MainActivity.this, d.name);
                    Toast.makeText(MainActivity.this, d.name + " noté. Il ne sera pas reproposé pendant " + Ideas.RECENT_DAYS + " jours.", Toast.LENGTH_LONG).show();
                    drawn = null;
                    seen.clear();
                    render();
                }
            });
            card.addView(ok, Ui.margins(this, -1, -2, 0, rec != null ? 10 : 0, 0, 0));
            TextView roll = Ui.button(this, "Un autre", false);
            roll.setOnClickListener(rollIt);
            card.addView(roll, Ui.margins(this, -1, -2, 0, 10, 0, 0));
        }
        box.addView(card, Ui.margins(this, -1, -2, 0, 4, 0, 12));

        // Minuteurs en cours, en tête : ce qui cuit passe avant tout
        timersCard(box);
        // Cette semaine
        weekStrip(box, dishes);
        // Avec ce que j'ai
        pantryCard(box);
        // À refaire (journal)
        redo(box);
        box.addView(ideaRow("Mes plats habituels (" + dishes.size() + ")", dishes.isEmpty()
                ? "Ajoutez les plats que vous faites souvent : le tirage au sort pioche dedans" : "La liste du tirage au sort",
                new Intent(this, DishesActivity.class)));
        // remonter le tirage au-dessus des minuteurs n'aurait pas de sens : la carte du tirage est déjà en premier si rien ne cuit
    }

    // ---------- Ce soir : morceaux ----------

    private final android.os.Handler tick = new android.os.Handler();
    private final java.util.HashMap<Long, TextView> liveTimes = new java.util.HashMap<>();
    private final Runnable tickRun = new Runnable() {
        public void run() {
            long now = System.currentTimeMillis();
            for (Timers.T t : Timers.list(MainActivity.this)) {
                TextView v = liveTimes.get(t.id);
                if (v != null && !t.paused()) v.setText(t.end > now ? Timers.clock(t.end - now) : "Terminé");
            }
            tick.postDelayed(this, 1000);
        }
    };

    private void timersCard(LinearLayout box) {
        liveTimes.clear();
        ArrayList<Timers.T> list = Timers.list(this);
        if (list.isEmpty()) return;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.touch(Ui.round(this, Ui.ACC_LIGHT, 16, 0)));
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        card.addView(Ui.text(this, list.size() > 1 ? "Minuteurs (" + list.size() + ")" : "Minuteur", 15, Ui.ACC, true));
        long now = System.currentTimeMillis();
        for (Timers.T t : list) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setMinimumHeight(Ui.dp(this, 56));
            TextView n = Ui.text(this, t.label, 16, Ui.TXT, false);
            n.setMaxLines(2); // le nom entier (recette, étape, durée) tient sur deux lignes
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            TextView v = Ui.text(this, t.paused() ? "En pause " + Timers.clock(t.left) : Timers.clock(Math.max(0, t.end - now)), 22, t.paused() ? Ui.SUB : Ui.ACC, true);
            v.setFontFeatureSettings("tnum");
            r.addView(v);
            liveTimes.put(t.id, v);
            // Pause / reprise directement depuis l'accueil
            final Timers.T tt = t;
            ImageView pp = Ui.icon(this, t.paused() ? R.drawable.ic_play : R.drawable.ic_pause, Ui.ACC,
                    t.paused() ? "Reprendre " + t.label : "Mettre " + t.label + " en pause", 48);
            pp.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 24, 0)));
            pp.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    if (tt.paused()) Timers.resume(MainActivity.this, tt.id); else Timers.pause(MainActivity.this, tt.id);
                    render();
                }
            });
            r.addView(pp, Ui.margins(this, Ui.dp(this, 48), Ui.dp(this, 48), 10, 0, 0, 0));
            if (tt.rid > 0) {
                // minuteur d'une recette : le toucher ramène à la recette, à son étape
                r.setBackground(Ui.touch(Ui.round(this, 0x00000000, 10, 0)));
                r.setContentDescription(tt.label + ", toucher pour ouvrir la recette");
                r.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { startActivity(Timers.openIntent(MainActivity.this, tt, 0)); }
                });
            }
            card.addView(r);
        }
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(MainActivity.this, CookingActivity.class)); }
        });
        card.setContentDescription("Minuteurs en cours, toucher pour les gérer");
        box.addView(card, 0, Ui.margins(this, -1, -2, 0, 4, 0, 12)); // tout en haut
        tick.post(tickRun);
    }

    private static final String[] DAY3 = {"Dim", "Lun", "Mar", "Mer", "Jeu", "Ven", "Sam"};

    /** Les 7 jours du menu, en bande qui défile ; aujourd'hui en couleur. */
    private void weekStrip(LinearLayout box, ArrayList<Ideas.Dish> dishes) {
        box.addView(ideasTitle("Cette semaine"));
        ArrayList<String> menu = IdeasStore.week(this);
        long start = IdeasStore.weekStart(this);
        java.util.Calendar today = java.util.Calendar.getInstance();
        today.set(java.util.Calendar.HOUR_OF_DAY, 0); today.set(java.util.Calendar.MINUTE, 0);
        today.set(java.util.Calendar.SECOND, 0); today.set(java.util.Calendar.MILLISECOND, 0);
        boolean stale = menu.isEmpty() || start == 0 || today.getTimeInMillis() - start >= 7 * Ideas.DAY;
        if (stale) {
            box.addView(ideaRow("Composer le menu de la semaine", dishes.isEmpty()
                    ? "Ajoutez d'abord quelques plats habituels" : "7 plats tirés au sort, puis les courses en un geste",
                    new Intent(this, dishes.isEmpty() ? DishesActivity.class : WeekActivity.class)));
            return;
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        hs.addView(row);
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(start);
        for (int i = 0; i < menu.size(); i++) {
            boolean isToday = c.getTimeInMillis() == today.getTimeInMillis();
            LinearLayout d = new LinearLayout(this);
            d.setOrientation(LinearLayout.VERTICAL);
            d.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            d.setBackground(Ui.touch(Ui.round(this, isToday ? Ui.ACC : Ui.CARD, 14, isToday ? 0 : Ui.LINE)));
            d.addView(Ui.text(this, DAY3[c.get(java.util.Calendar.DAY_OF_WEEK) - 1] + " " + c.get(java.util.Calendar.DAY_OF_MONTH), 13, isToday ? Ui.ON_ACC : Ui.SUB, true));
            TextView n = Ui.text(this, menu.get(i), 15, isToday ? Ui.ON_ACC : Ui.TXT, true);
            n.setMaxLines(2);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            d.addView(n, Ui.margins(this, -1, -2, 0, 4, 0, 0));
            d.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { startActivity(new Intent(MainActivity.this, WeekActivity.class)); }
            });
            row.addView(d, Ui.margins(this, Ui.dp(this, 116), Ui.dp(this, 92), 0, 0, 8, 0));
            c.add(java.util.Calendar.DAY_OF_MONTH, 1);
        }
        box.addView(hs, Ui.margins(this, -1, -2, 0, 0, 0, 12));
    }

    private void pantryCard(LinearLayout box) {
        box.addView(ideasTitle("Avec ce que j'ai"));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        final EditText in = new EditText(this);
        in.setHint("Ce qu'il reste : œufs, jambon…");
        in.setSingleLine(true);
        in.setTextSize(16 * Ui.K);
        in.setTextColor(Ui.TXT);
        in.setText(getSharedPreferences("ui", 0).getString("pantry", ""));
        in.setBackground(Ui.round(this, Ui.CARD, 12, Ui.LINE));
        in.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        in.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        r.addView(in, new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1));
        ImageView go = Ui.icon(this, R.drawable.ic_search, Ui.ON_ACC, "Chercher les recettes", 52);
        go.setBackground(Ui.touch(Ui.round(this, Ui.ACC, 12, 0)));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52));
        gp.leftMargin = Ui.dp(this, 8);
        r.addView(go, gp);
        View.OnClickListener search = new View.OnClickListener() {
            public void onClick(View v) {
                getSharedPreferences("ui", 0).edit().putString("pantry", in.getText().toString()).apply();
                startActivity(new Intent(MainActivity.this, PantryActivity.class));
            }
        };
        go.setOnClickListener(search);
        final View.OnClickListener s2 = search;
        in.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int a, android.view.KeyEvent e) { s2.onClick(v); return true; }
        });
        box.addView(r, Ui.margins(this, -1, -2, 0, 0, 0, 12));
    }

    /** Les dernières recettes faites (journal), pour les refaire. */
    private void redo(LinearLayout box) {
        ArrayList<Kitchen.Entry> all = IdeasStore.journal(this);
        java.util.Collections.sort(all, new java.util.Comparator<Kitchen.Entry>() {
            public int compare(Kitchen.Entry a, Kitchen.Entry b) { return Long.compare(b.date, a.date); }
        });
        java.util.LinkedHashSet<Long> seenIds = new java.util.LinkedHashSet<>();
        boolean titled = false;
        for (Kitchen.Entry e : all) {
            if (seenIds.size() >= 3 || !seenIds.add(e.recipeId)) continue;
            final Store.Recipe r = Store.find(this, e.recipeId);
            if (r == null) continue;
            if (!titled) { box.addView(ideasTitle("À refaire")); titled = true; }
            box.addView(ideaRow(r.name, (e.stars > 0 ? Kitchen.stars(e.stars) + "  " : "") + (e.note.isEmpty() ? "Faite récemment" : e.note),
                    new Intent(this, RecipeActivity.class).putExtra("id", r.id)));
        }
    }

    // ---------- Cuisine : les outils ----------

    private void renderTools() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 16));
        sv.addView(box);
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        Object[][] tools = {
                {"Cuissons et minuteurs", "Pâtes, riz, œufs, frites : un toucher lance le minuteur", new Intent(this, CookingActivity.class)},
                {"Températures à cœur", "Viandes, volaille, poissons, pains", new Intent(this, ReferenceActivity.class).putExtra(ReferenceActivity.KIND, ReferenceActivity.TEMPS)},
                {"Convertisseur", "Tasses, onces, °F, thermostat", new Intent(this, ConvertActivity.class)},
                {"Remplacements", "Il manque un ingrédient ?", new Intent(this, ReferenceActivity.class).putExtra(ReferenceActivity.KIND, ReferenceActivity.SUBS)},
                {"De saison", "Fruits et légumes du mois", new Intent(this, ReferenceActivity.class).putExtra(ReferenceActivity.KIND, ReferenceActivity.SEASON)},
                {"Astuces", "Blancs en neige, chocolat qui fige…", new Intent(this, ReferenceActivity.class).putExtra(ReferenceActivity.KIND, ReferenceActivity.TIPS)},
                {"Menu de la semaine", "7 jours, et les courses en un geste", new Intent(this, WeekActivity.class)}};
        for (int i = 0; i < tools.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            for (int k = i; k < Math.min(i + 2, tools.length); k++) {
                final Intent go = (Intent) tools[k][2];
                LinearLayout t = new LinearLayout(this);
                t.setOrientation(LinearLayout.VERTICAL);
                t.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
                t.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 16, Ui.LINE)));
                t.addView(Ui.text(this, (String) tools[k][0], 16, Ui.TXT, true));
                t.addView(Ui.text(this, (String) tools[k][1], 13, Ui.SUB, false), Ui.margins(this, -1, -2, 0, 4, 0, 0));
                t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startActivity(go); } });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
                if (k > i) lp.leftMargin = Ui.dp(this, 10);
                row.addView(t, lp);
            }
            if (tools.length - i == 1) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            box.addView(row, Ui.margins(this, -1, -2, 0, 0, 0, 10));
        }
    }

    private View aisleTitle(String s) {
        TextView t = Ui.text(this, s, 14, Ui.SUB, true);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 4));
        return t;
    }

    private View ideasTitle(String s) {
        TextView t = Ui.label(this, s);
        t.setPadding(Ui.dp(this, 6), Ui.dp(this, 14), 0, Ui.dp(this, 8));
        return t;
    }

    private View ideaRow(String title, String sub, final Intent screen) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 72));
        r.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 22, Ui.LINE)));
        Ui.lift(r, 2);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(Ui.text(this, title, 17, Ui.TXT, true));
        tx.addView(Ui.text(this, sub, 14, Ui.SUB, false), Ui.margins(this, -1, -2, 0, 2, 0, 0));
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        // chevron dans un rond doux, à droite
        ImageView ch = new ImageView(this);
        ch.setImageResource(R.drawable.ic_chevron_right);
        ch.setColorFilter(Ui.ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        ch.setScaleType(ImageView.ScaleType.CENTER);
        ch.setBackground(Ui.round(this, Ui.ACC_LIGHT, 20, 0));
        r.addView(ch, Ui.margins(this, Ui.dp(this, 40), Ui.dp(this, 40), 10, 0, 0, 0));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(screen); }
        });
        r.setLayoutParams(Ui.margins(this, -1, -2, 0, 0, 0, 10));
        return r;
    }

    // ---------- Liste de courses ----------

    private void renderList() {
        LinearLayout addRow = new LinearLayout(this);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText input = new EditText(this);
        input.setHint("Ajouter un article (ex. : 1 l lait)");
        listInput = input;
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        addRow.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        TextView addBtn = Ui.button(this, "Ajouter", true);
        addRow.addView(addBtn, Ui.margins(this, -2, -2, 8, 0, 0, 0));
        content.addView(addRow, Ui.margins(this, -1, -2, 16, 4, 16, 4));
        // Trouver un magasin : ouvre l'appli de navigation par défaut (Google Maps…) sur une recherche autour de soi
        final String shop = getSharedPreferences("ui", 0).getString("shop", "").trim();
        TextView find = Ui.button(this, shop.isEmpty() ? "Trouver un supermarché" : "Trouver un magasin : " + shop, false);
        find.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Nav.findShop(MainActivity.this, shop); }
        });
        content.addView(find, Ui.margins(this, -1, -2, 16, 4, 16, 6));

        final Runnable doAdd = new Runnable() {
            public void run() {
                Qty.Ing g = Qty.parse(input.getText().toString());
                if (g == null) return;
                ArrayList<Qty.Ing> one = new ArrayList<>();
                one.add(g);
                Store.addToList(MainActivity.this, one);
                render();
            }
        };
        addBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { doAdd.run(); }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent e) { doAdd.run(); return true; }
        });

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);

        final ArrayList<Store.Item> items = Store.sorted(Store.list(this));
        if (items.isEmpty()) {
            TextView e = Ui.text(this, "Votre liste est vide.\nAjoutez les ingrédients d'une recette, ou un article ci-dessus.", 16, Ui.SUB, false);
            e.setGravity(Gravity.CENTER);
            list.addView(e, Ui.margins(this, -1, -2, 24, 50, 24, 0));
        }
        // Rangée par rayon du magasin (désactivable) ; les articles déjà pris (cochés) à la fin.
        if (!Opts.on(this, Opts.AISLES)) for (final Store.Item it : items) list.addView(itemRow(it));
        else for (String aisle : Kitchen.AISLES) {
            boolean head = false;
            for (final Store.Item it : items) {
                if (it.done || !Kitchen.aisle(it.ing.name).equals(aisle)) continue;
                if (!head) { list.addView(aisleTitle(aisle)); head = true; }
                list.addView(itemRow(it));
            }
        }
        boolean doneHead = false;
        if (Opts.on(this, Opts.AISLES)) for (final Store.Item it : items) {
            if (!it.done) continue;
            if (!doneHead) { list.addView(aisleTitle("Dans le panier")); doneHead = true; }
            list.addView(itemRow(it));
        }
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        if (!items.isEmpty()) {
            TextView shareList = Ui.button(this, "Partager la liste sur WhatsApp", false);
            content.addView(shareList, Ui.margins(this, -1, -2, 16, 4, 16, 0));
            shareList.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { Share.send(MainActivity.this, Share.listText(Store.list(MainActivity.this)), null); }
            });
            LinearLayout bottom = new LinearLayout(this);
            TextView clearDone = Ui.button(this, "Retirer les cochés", false);
            TextView clearAll = Ui.button(this, "Tout vider", false);
            clearDone.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0); // deux boutons côte à côte : « Retirer les cochés » tient sur une ligne
            clearAll.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
            bottom.addView(clearDone, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.leftMargin = Ui.dp(this, 8);
            bottom.addView(clearAll, p);
            content.addView(bottom, Ui.margins(this, -1, -2, 16, 4, 16, 16));
            clearDone.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    ArrayList<Store.Item> keep = new ArrayList<>();
                    for (Store.Item it : Store.list(MainActivity.this)) if (!it.done) keep.add(it);
                    Store.saveList(MainActivity.this, keep);
                    render();
                }
            });
            clearAll.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    new AlertDialog.Builder(MainActivity.this).setMessage("Vider toute la liste de courses ?")
                            .setPositiveButton("Vider", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    Store.saveList(MainActivity.this, new ArrayList<Store.Item>());
                                    render();
                                }
                            }).setNegativeButton("Annuler", null).show();
                }
            });
        }
    }

    private View itemRow(final Store.Item it) {
        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 64));
        row.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        row.setBackground(Ui.touch(Ui.round(this, 0x00000000, 0, 0)));

        TextView check = Ui.box(this, it.done ? "✓" : "", 32, it.done ? Ui.ACC : Ui.CARD, Ui.ON_ACC, 8);
        row.addView(check);

        TextView t = Ui.text(this, Qty.display(it.ing), 17, it.done ? Ui.SUB : Ui.TXT, false);
        if (it.done) t.setPaintFlags(t.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.leftMargin = Ui.dp(this, 14);
        row.addView(t, p);

        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Store.toggle(MainActivity.this, it.id); render(); }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setMessage("Supprimer « " + it.ing.name + " » ?")
                        .setPositiveButton("Supprimer", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                ArrayList<Store.Item> keep = new ArrayList<>();
                                for (Store.Item x : Store.list(MainActivity.this)) if (x.id != it.id) keep.add(x);
                                Store.saveList(MainActivity.this, keep);
                                render();
                            }
                        }).setNegativeButton("Annuler", null).show();
                return true;
            }
        });
        return row;
    }
}
