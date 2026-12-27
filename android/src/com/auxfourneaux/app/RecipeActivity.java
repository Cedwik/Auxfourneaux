package com.auxfourneaux.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Fiche d'une recette, avec le choix du nombre de personnes. */
public class RecipeActivity extends Activity {
    private long id;
    private Store.Recipe r;
    private int serv = -1;
    private LinearLayout ingBox;
    private TextView servTxt, moldTxt, moldBtn;
    private int moldFrom = 0, moldTo = 0; // moule de la recette et moule utilisé (cm) ; 0 = pas d'adaptation

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyColors(this); // couleurs choisies dans Paramètres
        id = getIntent().getLongExtra("id", -1);
        Store.touch(this, id); // pour le tri « dernière utilisation »
    }

    @Override
    protected void onResume() {
        super.onResume();
        Opts.load(this);
        int oldBase = r == null ? -1 : r.servings;
        r = Store.find(this, id);
        if (r == null) { finish(); return; }
        if (serv < 0 || oldBase != r.servings) serv = r.servings;
        build();
    }

    private void build() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root);

        Bitmap bmp = Ui.load(r.photo, 1080);
        if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            root.addView(iv, new LinearLayout.LayoutParams(-1, Ui.dp(this, 240)));
        }

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        body.setPadding(p, p, p, Ui.dp(this, 100)); // place pour le bouton retour flottant
        root.addView(body);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(Ui.text(this, r.name, 26, Ui.TXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        // Partager (WhatsApp ou autre appli) : icône à côté de l'étoile, à la place du gros bouton
        android.widget.ImageView shareIcon = Ui.icon(this, R.drawable.ic_share, Ui.ACC, "Partager la recette", 56);
        shareIcon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        int ip = Ui.dp(this, 15); // icône de 26 dp dans sa zone de 56 dp, à la taille visuelle de l'étoile
        shareIcon.setPadding(ip, ip, ip, ip);
        titleRow.addView(shareIcon);
        shareIcon.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Share.send(RecipeActivity.this, Share.recipeText(r, serv), r.photo); }
        });
        final TextView star = Ui.text(this, r.fav ? "★" : "☆", 30, Ui.ACC, false);
        star.setGravity(Gravity.CENTER);
        star.setIncludeFontPadding(false);
        star.setBackground(Ui.touch(Ui.round(this, 0x00000000, 28, 0))); // même effet au toucher que l'icône Partager
        star.setContentDescription(r.fav ? "Retirer des favoris" : "Ajouter aux favoris");
        titleRow.addView(star, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        star.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                r.fav = !r.fav;
                Store.setFav(RecipeActivity.this, id, r.fav);
                star.setText(r.fav ? "★" : "☆");
                star.setContentDescription(r.fav ? "Retirer des favoris" : "Ajouter aux favoris");
                Toast.makeText(RecipeActivity.this, r.fav ? "Ajoutée aux favoris" : "Retirée des favoris", Toast.LENGTH_SHORT).show();
            }
        });
        body.addView(titleRow);
        if (!r.group.isEmpty() || !r.tags.isEmpty()) {
            StringBuilder sb = new StringBuilder(r.group);
            for (String t : r.tags) sb.append(sb.length() > 0 ? "  " : "").append('#').append(t);
            body.addView(Ui.text(this, sb.toString(), 14, Ui.ACC, false), Ui.margins(this, -2, -2, 0, 4, 0, 0));
        }

        // Sélecteur de portions : −  [ 4 personnes ]  +
        LinearLayout servRow = new LinearLayout(this);
        servRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = Ui.box(this, "−", 56, Ui.CARD, Ui.ACC, 12);
        minus.setTextSize(26 * Ui.K);
        servTxt = Ui.text(this, "", 17, Ui.TXT, true);
        servTxt.setGravity(Gravity.CENTER);
        servTxt.setIncludeFontPadding(false);
        TextView plus = Ui.box(this, "+", 56, Ui.CARD, Ui.ACC, 12);
        plus.setTextSize(26 * Ui.K);
        servRow.addView(minus);
        servTxt.setMinWidth(Ui.dp(this, 130));
        servTxt.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        servRow.addView(servTxt, new LinearLayout.LayoutParams(-2, Ui.dp(this, 56)));
        servRow.addView(plus);
        body.addView(servRow, Ui.margins(this, -2, -2, 0, 14, 0, 4));
        // Temps de la recette : indiqué (préparation · cuisson · repos · total) ou estimé d'après les étapes
        String times = timesLine(r);
        if (!times.isEmpty()) {
            TextView tl = Ui.text(this, times, 15, Ui.TXT, false);
            body.addView(tl, Ui.margins(this, -1, -2, 0, 4, 0, 4));
        }
        minus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (serv > 1) { serv--; fillIngs(); } }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (serv < 99) { serv++; fillIngs(); } }
        });

        body.addView(section("Ingrédients"));
        moldTxt = Ui.text(this, "", 14, Ui.ACC, true);
        body.addView(moldTxt, Ui.margins(this, -1, -2, 0, 0, 0, 6));
        ingBox = new LinearLayout(this);
        ingBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(ingBox);
        // simple lien (pas un bouton) : « Aux fourneaux » reste le premier vrai bouton de la fiche
        moldBtn = Ui.text(this, "Adapter à mon moule", 15, Ui.ACC, true);
        moldBtn.setGravity(Gravity.CENTER_VERTICAL);
        moldBtn.setMinHeight(Ui.dp(this, 48));
        moldBtn.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0);
        moldBtn.setBackground(Ui.touch(Ui.round(this, 0x00000000, 8, 0)));
        body.addView(moldBtn, Ui.margins(this, -2, -2, -4, 4, 0, 0));
        moldBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (moldFrom > 0) { moldFrom = 0; moldTo = 0; fillIngs(); } else askMold();
            }
        });
        // Diviser la préparation : poids total ÷ nombre de parts (pâte en boules, portions…)
        TextView divBtn = Ui.text(this, "Diviser la préparation", 15, Ui.ACC, true);
        divBtn.setGravity(Gravity.CENTER_VERTICAL);
        divBtn.setMinHeight(Ui.dp(this, 48));
        divBtn.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0);
        divBtn.setBackground(Ui.touch(Ui.round(this, 0x00000000, 8, 0)));
        body.addView(divBtn, Ui.margins(this, -2, -2, -4, 0, 0, 0));
        divBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Divide.show(RecipeActivity.this, scaledIngs()); }
        });
        // Tirage au sort de « Qu'est-ce qu'on mange ? » : ajouter ce plat, ou l'en retirer
        final TextView drawBtn = Ui.text(this, "", 15, Ui.ACC, true);
        drawBtn.setGravity(Gravity.CENTER_VERTICAL);
        drawBtn.setMinHeight(Ui.dp(this, 48));
        drawBtn.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0);
        drawBtn.setBackground(Ui.touch(Ui.round(this, 0x00000000, 8, 0)));
        body.addView(drawBtn, Ui.margins(this, -2, -2, -4, 0, 0, 0));
        drawLabel(drawBtn);
        drawBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { toggleDraw(drawBtn); }
        });
        fillIngs();

        if (!r.steps.isEmpty()) body.addView(section("Préparation"));
        for (int i = 0; i < r.steps.size(); i++) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false); // sinon le texte est décalé vers le bas et sa dernière ligne coupée (p, g, q)
            TextView num = Ui.box(this, String.valueOf(i + 1), 34, Ui.ACC, Ui.ON_ACC, 17);
            num.setTextSize(16 * Ui.K);
            row.addView(num);
            TextView t = Ui.text(this, Qty.temps(r.steps.get(i)), 16, Ui.TXT, false);
            t.setLineSpacing(0, 1.15f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.leftMargin = Ui.dp(this, 12);
            lp.topMargin = Ui.dp(this, 3);
            row.addView(t, lp);
            body.addView(row, Ui.margins(this, -1, -2, 0, 6, 0, 6));
        }

        if (!r.notes.isEmpty()) {
            body.addView(section("Notes"));
            TextView n = Ui.text(this, Qty.temps(r.notes), 16, Ui.TXT, false);
            n.setLineSpacing(0, 1.15f);
            n.setTextIsSelectable(true);
            body.addView(n);
        }

        // « Aux fourneaux » : toujours le premier bouton, et le plus imposant (seul bouton plein, plus haut, texte plus grand)
        TextView cook = Ui.button(this, "Aux fourneaux", true);
        cook.setMinHeight(Ui.dp(this, 68));
        cook.setTextSize(20 * Ui.K);
        body.addView(cook, Ui.margins(this, -1, -2, 0, 24, 0, 0));
        cook.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(RecipeActivity.this, CookActivity.class).putExtra("id", id).putExtra("serv", serv)
                        .putExtra("moldFrom", moldFrom).putExtra("moldTo", moldTo));
            }
        });

        TextView addList = Ui.button(this, "Ajouter à la liste de courses", false);
        body.addView(addList, Ui.margins(this, -1, -2, 0, 10, 0, 0));
        addList.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ArrayList<Qty.Ing> s = new ArrayList<>();
                for (Qty.Ing g : r.ings) s.add(scaled(g));
                int n = Store.addToList(RecipeActivity.this, s);
                Toast.makeText(RecipeActivity.this, Ui.n(n, "ingrédient ajouté", "ingrédients ajoutés") + " pour " + Store.yieldText(serv, r.yieldUnit) + ".", Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout row = new LinearLayout(this);
        TextView edit = Ui.button(this, "Modifier", false);
        TextView del = Ui.button(this, "Supprimer", false);
        del.setTextColor(0xFFB3261E); // action destructrice : rouge, bien distincte de « Modifier »
        del.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 14, 0xFFB3261E)));
        row.addView(edit, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, -2, 1);
        dp.leftMargin = Ui.dp(this, 10);
        row.addView(del, dp);
        body.addView(row, Ui.margins(this, -1, -2, 0, 10, 0, 0));
        links(body);
        if (Opts.on(this, Opts.JOURNAL)) journal(body); // le journal vient après tous les boutons, pour ne pas passer avant « Aux fourneaux »
        edit.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(RecipeActivity.this, EditActivity.class).putExtra("id", id)); }
        });
        del.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(RecipeActivity.this).setMessage("Supprimer la recette « " + r.name + " » ?")
                        .setPositiveButton("Supprimer", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { Store.deleteRecipe(RecipeActivity.this, id); finish(); }
                        }).setNegativeButton("Annuler", null).show();
            }
        });

        setContentView(Ui.withBack(this, sv)); // bouton retour flottant en bas à gauche
    }

    /** Moule rond (diamètre) ou carré (côté) : on demande celui de la recette et le sien. */
    private void askMold() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        box.addView(Ui.text(this, "Diamètre (moule rond) ou côté (moule carré), en cm.", 14, Ui.SUB, false));
        final android.widget.EditText from = moldField(box, "Moule de la recette (ex. : 24)",
                getSharedPreferences("ui", 0).getInt("mold_" + id, 0));
        final android.widget.EditText to = moldField(box, "Mon moule (ex. : 28)", getSharedPreferences("ui", 0).getInt("mold_mine", 0));
        new AlertDialog.Builder(this).setTitle("Adapter à mon moule").setView(box)
                .setPositiveButton("Adapter", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int a, b;
                        try { a = Integer.parseInt(from.getText().toString().trim()); b = Integer.parseInt(to.getText().toString().trim()); }
                        catch (Exception e) { a = 0; b = 0; }
                        if (a < 5 || b < 5 || a > 80 || b > 80) {
                            Toast.makeText(RecipeActivity.this, "Donnez deux tailles entre 5 et 80 cm.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        getSharedPreferences("ui", 0).edit().putInt("mold_" + id, a).putInt("mold_mine", b).apply();
                        moldFrom = a; moldTo = b;
                        fillIngs();
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    private android.widget.EditText moldField(LinearLayout box, String hint, int value) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (value > 0) e.setText(String.valueOf(value));
        box.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    // ---------- Journal ----------

    /** Recette en vidéo et page d'origine : ouvertes dans l'appli qui convient (YouTube, Instagram, navigateur). */
    private void drawLabel(TextView b) {
        b.setText(IdeasStore.drawIndex(IdeasStore.dishes(this), r) >= 0 ? "Retirer du tirage au sort" : "Ajouter au tirage au sort");
    }

    private void toggleDraw(final TextView b) {
        final ArrayList<Ideas.Dish> l = IdeasStore.dishes(this);
        final int k = IdeasStore.drawIndex(l, r);
        if (k < 0) {
            l.add(new Ideas.Dish(r.name, r.id, 0));
            IdeasStore.saveDishes(this, l);
            Toast.makeText(this, "Ajouté au tirage au sort.", Toast.LENGTH_SHORT).show();
            drawLabel(b);
            return;
        }
        new android.app.AlertDialog.Builder(this).setMessage("Retirer « " + l.get(k).name + " » du tirage au sort ?")
                .setPositiveButton("Retirer", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        l.remove(k);
                        IdeasStore.saveDishes(RecipeActivity.this, l);
                        Toast.makeText(RecipeActivity.this, "Retiré du tirage au sort.", Toast.LENGTH_SHORT).show();
                        drawLabel(b);
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    private void links(LinearLayout body) {
        if (r.video.isEmpty() && r.source.isEmpty()) return;
        body.addView(section("Liens"));
        if (!r.video.isEmpty()) body.addView(linkButton("Voir la recette en vidéo", r.video), Ui.margins(this, -1, -2, 0, 4, 0, 0));
        if (!r.source.isEmpty()) body.addView(linkButton("Ouvrir la recette sur " + Links.site(r.source), r.source), Ui.margins(this, -1, -2, 0, 10, 0, 0));
    }

    private TextView linkButton(String title, final String url) {
        TextView b = Ui.button(this, title, false);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (Links.clean(url) == null || url.isEmpty()) return;
                try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))); }
                catch (Exception e) { Toast.makeText(RecipeActivity.this, "Aucune appli pour ouvrir ce lien.", Toast.LENGTH_SHORT).show(); }
            }
        });
        return b;
    }

    private void journal(LinearLayout body) {
        body.addView(section("Journal"));
        final ArrayList<Kitchen.Entry> mine = Kitchen.of(IdeasStore.journal(this), id);
        if (mine.isEmpty()) body.addView(Ui.text(this, "Pas encore notée. Après l'avoir cuisinée, notez-la ici avec vos remarques.", 14, Ui.SUB, false));
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.FRANCE);
        for (final Kitchen.Entry e : mine) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.VERTICAL);
            r.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, Ui.LINE)));
            r.addView(Ui.text(this, "Faite le " + df.format(new java.util.Date(e.date)) + (e.stars > 0 ? "   " + Kitchen.stars(e.stars) : ""), 15, Ui.TXT, true));
            if (!e.note.isEmpty()) r.addView(Ui.text(this, e.note, 15, Ui.SUB, false), Ui.margins(this, -1, -2, 0, 2, 0, 0));
            r.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    new AlertDialog.Builder(RecipeActivity.this).setMessage("Effacer cette ligne du journal ?")
                            .setPositiveButton("Effacer", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    ArrayList<Kitchen.Entry> all = IdeasStore.journal(RecipeActivity.this);
                                    for (int i = 0; i < all.size(); i++)
                                        if (all.get(i).recipeId == e.recipeId && all.get(i).date == e.date) { all.remove(i); break; }
                                    IdeasStore.saveJournal(RecipeActivity.this, all);
                                    build();
                                }
                            }).setNegativeButton("Annuler", null).show();
                    return true;
                }
            });
            body.addView(r, Ui.margins(this, -1, -2, 0, 0, 0, 8));
        }
        TextView done = Ui.button(this, "J'ai fait cette recette", false);
        body.addView(done, Ui.margins(this, -1, -2, 0, 6, 0, 0));
        done.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { askJournal(); }
        });
    }

    /** Note de 1 à 5 étoiles (facultative) et remarque. */
    private void askJournal() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        final int[] stars = {0};
        final LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setBaselineAligned(false);
        final TextView[] st = new TextView[5];
        for (int i = 0; i < 5; i++) {
            final int n = i + 1;
            st[i] = Ui.text(this, "☆", 28, Ui.ACC, false);
            st[i].setGravity(Gravity.CENTER);
            st[i].setIncludeFontPadding(false);
            st[i].setContentDescription(n + (n > 1 ? " étoiles" : " étoile"));
            st[i].setBackground(Ui.touch(Ui.round(this, 0x00000000, 24, 0)));
            row.addView(st[i], new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
            st[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    stars[0] = stars[0] == n ? 0 : n;
                    for (int k = 0; k < 5; k++) st[k].setText(k < stars[0] ? "★" : "☆");
                }
            });
        }
        box.addView(row);
        final android.widget.EditText note = new android.widget.EditText(this);
        note.setHint("Remarque (ex. : moins de sel la prochaine fois)");
        note.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box.addView(note, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("J'ai fait cette recette").setView(box)
                .setPositiveButton("Enregistrer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        IdeasStore.cooked(RecipeActivity.this, id, stars[0], note.getText().toString().trim());
                        build();
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    static String timesLine(Store.Recipe r) {
        StringBuilder b = new StringBuilder();
        if (r.prep > 0) b.append("Préparation ").append(Times.fmt(r.prep));
        if (r.cook > 0) b.append(b.length() > 0 ? " · " : "").append("Cuisson ").append(Times.fmt(r.cook));
        if (r.rest > 0) b.append(b.length() > 0 ? " · " : "").append("Repos ").append(Times.fmt(r.rest));
        if (r.total() > 0) return b.append(b.length() > 0 ? "\n" : "").append("Total ").append(Times.fmt(r.total())).toString();
        int e = Times.estimate(r.steps);
        return e > 0 ? "Environ " + Times.fmt(e) + " d'après les étapes" : "";
    }

    private TextView section(String s) {
        TextView t = Ui.text(this, s, 19, Ui.ACC, true);
        t.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 8));
        return t;
    }

    /** Quantité pour le nombre choisi, et pour le moule choisi si on a adapté (surface : (moule / moule de la recette)²). */
    private Qty.Ing scaled(Qty.Ing g) {
        if (moldFrom > 0 && moldTo > 0) return Qty.scaled(g, r.servings * moldFrom * moldFrom, serv * moldTo * moldTo);
        return Qty.scaled(g, r.servings, serv);
    }

    private void fillIngs() {
        servTxt.setText(Store.yieldText(serv, r.yieldUnit));
        if (moldFrom > 0 && moldTo > 0) {
            moldTxt.setVisibility(View.VISIBLE);
            moldTxt.setText("Adapté à un moule de " + moldTo + " cm au lieu de " + moldFrom + " cm : quantités × "
                    + String.format(java.util.Locale.FRANCE, "%.2f", Kitchen.moldFactor(moldFrom, moldTo)));
            moldBtn.setText("Annuler l'adaptation au moule");
        } else {
            moldTxt.setVisibility(View.GONE);
            moldBtn.setText("Adapter à mon moule");
        }
        ingBox.removeAllViews();
        for (Qty.Ing g : r.ings) {
            Qty.Ing s = scaled(g);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(this, 44));
            TextView q = Ui.text(this, Qty.fmt(s.qty, s.unit), 16, Ui.ACC, true);
            row.addView(q, new LinearLayout.LayoutParams(Ui.dp(this, 124), -2));
            row.addView(Ui.text(this, s.name, 16, Ui.TXT, false), new LinearLayout.LayoutParams(0, -2, 1));
            ingBox.addView(row);
        }
    }

    /** Ingrédients pour le nombre de parts et le moule choisis (comme affichés). */
    private java.util.ArrayList<Qty.Ing> scaledIngs() {
        java.util.ArrayList<Qty.Ing> out = new java.util.ArrayList<>();
        int sv = serv > 0 ? serv : r.servings;
        for (Qty.Ing g : r.ings) out.add(moldFrom > 0 && moldTo > 0
                ? Qty.scaled(g, r.servings * moldFrom * moldFrom, sv * moldTo * moldTo) : Qty.scaled(g, r.servings, sv));
        return out;
    }
}
