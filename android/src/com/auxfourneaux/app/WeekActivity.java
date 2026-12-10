package com.auxfourneaux.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Random;

/** Menu de la semaine : 7 plats habituels tirés au sort, modifiables jour par jour, ingrédients vers la liste de courses. */
public class WeekActivity extends Screen {
    private static final String[] DAYS = {"Dimanche", "Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi"};
    private static final String[] MONTHS = {"janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    private static long today() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private void build() {
        frame("Menu de la semaine");
        final ArrayList<Ideas.Dish> dishes = IdeasStore.dishes(this);
        ArrayList<String> menu = IdeasStore.week(this);
        long start = IdeasStore.weekStart(this);
        boolean stale = start == 0 || today() - start >= 7 * Ideas.DAY; // menu terminé
        if (dishes.isEmpty()) {
            hint("Ajoutez d'abord vos plats habituels (onglet Idées, « Mes plats habituels »).");
            return;
        }
        if (menu.isEmpty() || stale) {
            hint("Sept plats différents tirés parmi vos plats habituels, en évitant ceux mangés ces derniers jours.");
            addButton("Composer le menu", true, new View.OnClickListener() {
                public void onClick(View v) { compose(dishes); }
            });
            return;
        }
        hint("Touchez un jour pour changer son plat ou voir la recette.");
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(start);
        for (int i = 0; i < menu.size(); i++) {
            String label = DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)];
            body.addView(dayRow(label, menu, i, dishes, c.getTimeInMillis() == today()));
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        addButton("Tout ajouter aux courses", true, new View.OnClickListener() {
            public void onClick(View v) { toList(dishes); }
        });
        addButton("Nouveau menu", false, new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(WeekActivity.this).setMessage("Remplacer tout le menu par un nouveau tirage ?")
                        .setPositiveButton("Remplacer", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { compose(dishes); }
                        }).setNegativeButton("Annuler", null).show();
            }
        });
        addButton("Remettre le menu à zéro", false, new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(WeekActivity.this).setMessage("Effacer le menu de la semaine ? Vos plats habituels ne sont pas touchés.")
                        .setPositiveButton("Effacer", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                IdeasStore.saveWeek(WeekActivity.this, 0, new ArrayList<String>());
                                build();
                            }
                        }).setNegativeButton("Annuler", null).show();
            }
        });
    }

    private void compose(ArrayList<Ideas.Dish> dishes) {
        ArrayList<String> names = new ArrayList<>();
        for (int k : Ideas.week(dishes, System.currentTimeMillis(), 7, new Random())) names.add(dishes.get(k).name);
        IdeasStore.saveWeek(this, today(), names);
        build();
    }

    private View dayRow(String label, final ArrayList<String> menu, final int i, final ArrayList<Ideas.Dish> dishes, boolean isToday) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 64));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, isToday ? Ui.ACC : Ui.LINE)));
        r.addView(Ui.text(this, isToday ? label + " · aujourd'hui" : label, 14, isToday ? Ui.ACC : Ui.SUB, true));
        r.addView(Ui.text(this, menu.get(i), 18, Ui.TXT, true));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { askDay(menu, i, dishes); }
        });
        r.setLayoutParams(Ui.margins(this, -1, -2, 0, 0, 0, 8));
        return r;
    }

    private Ideas.Dish dish(ArrayList<Ideas.Dish> dishes, String name) {
        for (Ideas.Dish d : dishes) if (d.name.equalsIgnoreCase(name)) return d;
        return null;
    }

    private void askDay(final ArrayList<String> menu, final int i, final ArrayList<Ideas.Dish> dishes) {
        Ideas.Dish d = dish(dishes, menu.get(i));
        final Store.Recipe rec = d == null || d.recipeId == 0 ? null : Store.find(this, d.recipeId);
        String[] items = rec != null ? new String[]{"Tirer un autre plat", "Choisir le plat", "Voir la recette"} : new String[]{"Tirer un autre plat", "Choisir le plat"};
        new AlertDialog.Builder(this).setTitle(menu.get(i)).setItems(items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dlg, int w) {
                if (w == 0) {
                    int k = Ideas.pick(dishes, System.currentTimeMillis(), menu, new Random());
                    menu.set(i, dishes.get(k).name);
                    IdeasStore.saveWeek(WeekActivity.this, IdeasStore.weekStart(WeekActivity.this), menu);
                    build();
                } else if (w == 1) {
                    final String[] names = new String[dishes.size()];
                    for (int k = 0; k < names.length; k++) names[k] = dishes.get(k).name;
                    new AlertDialog.Builder(WeekActivity.this).setTitle("Plat du jour").setItems(names, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface x, int k) {
                            menu.set(i, names[k]);
                            IdeasStore.saveWeek(WeekActivity.this, IdeasStore.weekStart(WeekActivity.this), menu);
                            build();
                        }
                    }).setNegativeButton("Annuler", null).show();
                } else {
                    startActivity(new Intent(WeekActivity.this, RecipeActivity.class).putExtra("id", rec.id));
                }
            }
        }).show();
    }

    /** Ingrédients des plats liés à une recette (quantités de la recette), fusionnés dans la liste de courses. */
    private void toList(ArrayList<Ideas.Dish> dishes) {
        ArrayList<Qty.Ing> all = new ArrayList<>();
        int linked = 0, without = 0;
        for (String n : IdeasStore.week(this)) {
            Ideas.Dish d = dish(dishes, n);
            Store.Recipe r = d == null || d.recipeId == 0 ? null : Store.find(this, d.recipeId);
            if (r == null) { without++; continue; }
            linked++;
            all.addAll(r.ings);
        }
        if (linked == 0) {
            Toast.makeText(this, "Aucun plat du menu n'est lié à une recette : rien à ajouter.", Toast.LENGTH_LONG).show();
            return;
        }
        int added = Store.addToList(this, all);
        String msg = Ui.n(added, "ingrédient ajouté", "ingrédients ajoutés") + " aux courses pour " + Ui.n(linked, "plat.", "plats.");
        if (without > 0) msg += " " + without + (without > 1 ? " plats n'ont" : " plat n'a") + " pas de recette liée.";
        new AlertDialog.Builder(this).setMessage(msg).setPositiveButton("OK", null).show();
    }
}
