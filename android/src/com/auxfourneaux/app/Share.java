package com.auxfourneaux.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;

import java.io.File;
import java.util.List;

/** Partage d'une recette ou de la liste de courses, en priorité vers WhatsApp. */
final class Share {
    private static final String[] WHATSAPP = {"com.whatsapp", "com.whatsapp.w4b"};

    static String recipeText(Store.Recipe r, int serv) {
        boolean us = Qty.US;
        Qty.US = false; // le texte partagé reste en métrique : c'est aussi le format d'import de l'application
        try { return recipeText0(r, serv); } finally { Qty.US = us; }
    }

    private static String recipeText0(Store.Recipe r, int serv) {
        StringBuilder sb = new StringBuilder();
        sb.append("🍽 *").append(r.name).append("*\nPour ").append(Store.yieldText(serv, r.yieldUnit)).append('\n');
        if (!r.group.isEmpty()) sb.append("Groupe : ").append(r.group).append('\n');
        if (r.prep > 0) sb.append("Préparation : ").append(Times.fmt(r.prep)).append('\n');
        if (r.cook > 0) sb.append("Cuisson : ").append(Times.fmt(r.cook)).append('\n');
        if (r.rest > 0) sb.append("Repos : ").append(Times.fmt(r.rest)).append('\n');
        if (!r.tags.isEmpty()) sb.append("Tags : ").append(android.text.TextUtils.join(", ", r.tags)).append('\n');
        sb.append('\n');
        sb.append("*Ingrédients*\n");
        for (Qty.Ing g : r.ings) sb.append("• ").append(Qty.display(Qty.scaled(g, r.servings, serv))).append('\n');
        if (!r.steps.isEmpty()) {
            sb.append("\n*Préparation*\n");
            for (int i = 0; i < r.steps.size(); i++) sb.append(i + 1).append(". ").append(r.steps.get(i)).append('\n');
        }
        if (!r.notes.isEmpty()) sb.append("\n*Notes*\n").append(r.notes).append('\n');
        if (!r.video.isEmpty()) sb.append("\nVidéo : ").append(r.video).append('\n');
        if (!r.source.isEmpty()) sb.append("\nSource : ").append(r.source).append('\n');
        return sb.toString().trim();
    }

    static String listText(List<Store.Item> items) {
        boolean us = Qty.US;
        Qty.US = false;
        StringBuilder sb = new StringBuilder("🛒 *Liste de courses*\n");
        for (Store.Item it : items) if (!it.done) sb.append("• ").append(Qty.display(it.ing)).append('\n');
        Qty.US = us;
        return sb.toString().trim();
    }

    /** Ouvre WhatsApp (ou, s'il n'est pas installé, le menu de partage d'Android). */
    static void send(Activity a, String text, String photoPath) {
        Intent i = new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text);
        File photo = photoPath == null || photoPath.isEmpty() ? null : new File(photoPath);
        if (photo != null && photo.exists()) {
            Uri u = FilesProvider.uriFor(a, photo);
            i.setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("", u));
        } else {
            i.setType("text/plain");
        }
        for (String pkg : WHATSAPP) {
            try { a.startActivity(new Intent(i).setPackage(pkg)); return; }
            catch (Exception ignored) { }
        }
        a.startActivity(Intent.createChooser(i, "Partager"));
    }
}
