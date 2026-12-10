package com.auxfourneaux.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/** Ouvre l'application de navigation par défaut sur une recherche de magasin autour de soi (pas besoin de la position). */
final class Nav {
    static void findShop(Activity a, String shop) {
        String q = shop == null || shop.trim().isEmpty() ? "supermarché" : shop.trim();
        Intent geo = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)));
        try { a.startActivity(geo); return; } catch (Exception ignored) { }
        // pas d'appli de cartes : recherche Google Maps dans le navigateur
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(q))));
        } catch (Exception e) {
            Toast.makeText(a, "Aucune application de cartes ni de navigateur trouvée.", Toast.LENGTH_LONG).show();
        }
    }
}
