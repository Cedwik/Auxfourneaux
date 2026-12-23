package com.auxfourneaux.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Mes plats habituels : simples noms, avec une recette liée si on veut (pour voir les ingrédients). */
public class DishesActivity extends Screen {

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private void build() {
        frame("Mes plats habituels");
        final ArrayList<Ideas.Dish> dishes = IdeasStore.dishes(this);
        hint("Le tirage au sort et le menu de la semaine piochent dans cette liste. Touchez un plat pour le lier à une recette ou le retirer.");
        addButton("+ Ajouter un plat", true, new View.OnClickListener() {
            public void onClick(View v) { askName(); }
        });
        addButton("Ajouter une de mes recettes", false, new View.OnClickListener() {
            public void onClick(View v) { pickRecipe(); }
        });
        addButton("Ajouter mes recettes de plats", false, new View.OnClickListener() {
            public void onClick(View v) { addRecipePlats(); }
        });
        if (dishes.isEmpty()) {
            TextView e = Ui.text(this, "Aucun plat pour l'instant.", 16, Ui.SUB, false);
            e.setGravity(Gravity.CENTER);
            body.addView(e, Ui.margins(this, -1, -2, 0, 32, 0, 0));
            return;
        }
        body.addView(Ui.section(this, dishes.size() + (dishes.size() > 1 ? " plats" : " plat")));
        // Tri : A → Z, choisis récemment, pas faits depuis longtemps (mémorisé)
        final int sort = getSharedPreferences("ui", 0).getInt("dish_sort", 0);
        LinearLayout chips = Ui.chipRow(this, body, 20);
        String[] sorts = {"A → Z", "Choisis récemment", "Pas faits depuis longtemps"};
        for (int k = 0; k < sorts.length; k++) {
            final int kk = k;
            TextView c = Ui.chip(this, sorts[k], k == sort);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { getSharedPreferences("ui", 0).edit().putInt("dish_sort", kk).apply(); build(); }
            });
            chips.addView(c);
        }
        Ideas.sortDishes(dishes, sort);
        for (int i = 0; i < dishes.size(); i++) body.addView(row(dishes, i));
    }

    private View row(final ArrayList<Ideas.Dish> dishes, final int i) {
        final Ideas.Dish d = dishes.get(i);
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 64));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        r.setBackground(Ui.touch(Ui.round(this, Ui.CARD, 12, Ui.LINE)));
        r.addView(Ui.text(this, d.name, 17, Ui.TXT, true));
        Store.Recipe rec = d.recipeId == 0 ? null : Store.find(this, d.recipeId);
        r.addView(Ui.text(this, rec != null ? "Recette : " + rec.name : "Sans recette liée", 14, rec != null ? Ui.ACC : Ui.SUB, false));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { askAction(dishes, i); }
        });
        r.setLayoutParams(Ui.margins(this, -1, -2, 0, 0, 0, 8));
        return r;
    }

    private void askAction(final ArrayList<Ideas.Dish> dishes, final int i) {
        final Ideas.Dish d = dishes.get(i);
        final Store.Recipe rec = d.recipeId == 0 ? null : Store.find(this, d.recipeId);
        final ArrayList<String> items = new ArrayList<>();
        if (rec != null) items.add("Voir la recette");
        items.add(rec != null ? "Changer la recette liée" : "Lier à une recette");
        if (rec != null) items.add("Retirer le lien");
        items.add("Renommer");
        items.add("Retirer de la liste");
        new AlertDialog.Builder(this).setTitle(d.name).setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dlg, int w) {
                String a = items.get(w);
                if (a.equals("Voir la recette")) startActivity(new Intent(DishesActivity.this, RecipeActivity.class).putExtra("id", rec.id));
                else if (a.startsWith("Lier") || a.startsWith("Changer")) askRecipe(dishes, i);
                else if (a.equals("Retirer le lien")) { d.recipeId = 0; IdeasStore.saveDishes(DishesActivity.this, dishes); build(); }
                else if (a.equals("Renommer")) askRename(dishes, i);
                else {
                    new AlertDialog.Builder(DishesActivity.this).setMessage("Retirer « " + d.name + " » de vos plats habituels ? La recette liée, s'il y en a une, n'est pas supprimée.")
                            .setPositiveButton("Retirer", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface x, int y) { dishes.remove(i); IdeasStore.saveDishes(DishesActivity.this, dishes); build(); }
                            }).setNegativeButton("Annuler", null).show();
                }
            }
        }).show();
    }

    /** Choisir la recette liée, triée par ordre alphabétique. */
    private void askRecipe(final ArrayList<Ideas.Dish> dishes, final int i) {
        final ArrayList<Store.Recipe> rs = Store.recipes(this);
        if (rs.isEmpty()) { Toast.makeText(this, "Aucune recette dans l'application.", Toast.LENGTH_SHORT).show(); return; }
        final java.text.Collator col = java.text.Collator.getInstance(java.util.Locale.FRENCH);
        col.setStrength(java.text.Collator.PRIMARY);
        java.util.Collections.sort(rs, new java.util.Comparator<Store.Recipe>() {
            public int compare(Store.Recipe a, Store.Recipe b) { return col.compare(a.name, b.name); }
        });
        String[] names = new String[rs.size()];
        for (int k = 0; k < rs.size(); k++) names[k] = rs.get(k).name;
        new AlertDialog.Builder(this).setTitle("Recette pour « " + dishes.get(i).name + " »").setItems(names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dlg, int w) {
                dishes.get(i).recipeId = rs.get(w).id;
                IdeasStore.saveDishes(DishesActivity.this, dishes);
                build();
            }
        }).setNegativeButton("Annuler", null).show();
    }

    private EditText field(String value) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setText(value);
        e.setSelection(e.getText().length());
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        wrap.addView(e, new LinearLayout.LayoutParams(-1, -2));
        e.setTag(wrap);
        return e;
    }

    private void askName() {
        final EditText e = field("");
        e.setHint("Ex. : Spaghetti bolo");
        new AlertDialog.Builder(this).setTitle("Ajouter un plat").setView((View) e.getTag())
                .setPositiveButton("Ajouter", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = e.getText().toString().trim();
                        if (n.isEmpty()) return;
                        ArrayList<Ideas.Dish> l = IdeasStore.dishes(DishesActivity.this);
                        for (Ideas.Dish x : l) if (x.name.equalsIgnoreCase(n)) {
                            Toast.makeText(DishesActivity.this, "« " + n + " » est déjà dans la liste.", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        l.add(new Ideas.Dish(n, IdeasStore.findRecipe(DishesActivity.this, n), 0));
                        IdeasStore.saveDishes(DishesActivity.this, l);
                        build();
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    private void askRename(final ArrayList<Ideas.Dish> dishes, final int i) {
        final EditText e = field(dishes.get(i).name);
        new AlertDialog.Builder(this).setTitle("Renommer").setView((View) e.getTag())
                .setPositiveButton("Enregistrer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = e.getText().toString().trim();
                        if (n.isEmpty()) return;
                        dishes.get(i).name = n;
                        IdeasStore.saveDishes(DishesActivity.this, dishes);
                        build();
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    /** Choisir une recette (pas encore dans la liste) et l'ajouter au tirage au sort. */
    private void pickRecipe() {
        final ArrayList<Ideas.Dish> l = IdeasStore.dishes(this);
        final ArrayList<Store.Recipe> rs = new ArrayList<>();
        for (Store.Recipe r : Store.recipes(this)) if (IdeasStore.drawIndex(l, r) < 0) rs.add(r);
        if (rs.isEmpty()) {
            Toast.makeText(this, Store.recipes(this).isEmpty() ? "Aucune recette dans l'application." : "Toutes vos recettes sont déjà dans la liste.", Toast.LENGTH_SHORT).show();
            return;
        }
        final java.text.Collator col = java.text.Collator.getInstance(java.util.Locale.FRENCH);
        col.setStrength(java.text.Collator.PRIMARY);
        java.util.Collections.sort(rs, new java.util.Comparator<Store.Recipe>() {
            public int compare(Store.Recipe a, Store.Recipe b) { return col.compare(a.name, b.name); }
        });
        String[] names = new String[rs.size()];
        for (int k = 0; k < rs.size(); k++) names[k] = rs.get(k).name;
        new AlertDialog.Builder(this).setTitle("Ajouter une de mes recettes").setItems(names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dlg, int w) {
                Store.Recipe r = rs.get(w);
                l.add(new Ideas.Dish(r.name, r.id, 0));
                IdeasStore.saveDishes(DishesActivity.this, l);
                build();
            }
        }).setNegativeButton("Annuler", null).show();
    }

    /** Ajoute (liées) les recettes de la rubrique Plats qui ne sont pas encore dans la liste. */
    private void addRecipePlats() {
        ArrayList<Ideas.Dish> l = IdeasStore.dishes(this);
        int n = 0;
        for (Store.Recipe r : Store.recipes(this)) {
            if (!Ideas.category(r.group).equals(Ideas.PLAT)) continue;
            boolean found = false;
            for (Ideas.Dish d : l) {
                if (d.recipeId == r.id) found = true;
                else if (d.name.equalsIgnoreCase(r.name)) { found = true; if (d.recipeId == 0) d.recipeId = r.id; }
            }
            if (!found) { l.add(new Ideas.Dish(r.name, r.id, 0)); n++; }
        }
        IdeasStore.saveDishes(this, l);
        Toast.makeText(this, n == 0 ? "Toutes vos recettes de plats sont déjà dans la liste." : n + (n > 1 ? " plats ajoutés." : " plat ajouté."), Toast.LENGTH_SHORT).show();
        build();
    }
}
