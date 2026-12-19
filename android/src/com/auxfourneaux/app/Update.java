package com.auxfourneaux.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;

/**
 * Mise à jour de l'appli depuis le site du Zima : le site garde la dernière version (mise par GitHub),
 * l'appli la voit, la télécharge, vérifie qu'elle est signée par la même clé, puis Android demande « Installer ».
 */
final class Update {
    private static final long CHECK_EVERY = 3 * 3600 * 1000L;
    private static volatile boolean busy = false;

    private Update() { }

    static int myCode(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }

    /** Au démarrage : au plus toutes les 3 heures ; manual = bouton « Vérifier les mises à jour ». */
    static void check(final Activity a, final boolean manual) {
        final Context c = a.getApplicationContext();
        if (!Sync.configured(c) || busy) { if (manual) toast(a, "Connectez d'abord l'appli au site (Paramètres > Compte)."); return; }
        long now = System.currentTimeMillis();
        if (!manual && now - Sync.prefs(c).getLong("updChecked", 0) < CHECK_EVERY) return;
        Sync.prefs(c).edit().putLong("updChecked", now).apply();
        busy = true;
        new Thread(new Runnable() {
            public void run() {
                int code = 0; String name = "";
                try {
                    String addr = Sync.cleanAddress(Sync.address(c), new String[1]);
                    if (addr != null) {
                        Sync.Http r = Sync.httpGet(addr + "/api/etat", Secret.get(c), 8192);
                        if (r.status == 200) {
                            JSONObject e = new JSONObject(new String(r.body, "UTF-8"));
                            code = e.optInt("appliCode", 0);
                            name = e.optString("appli", "");
                        }
                    }
                } catch (Exception ignored) { }
                busy = false;
                final int fCode = code; final String fName = name;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        if (a.isFinishing()) return;
                        if (fCode > myCode(c)) offer(a, fCode, fName);
                        else if (manual) toast(a, fCode == 0 ? "Le site ne propose pas encore d'appli." : "Vous avez déjà la dernière version.");
                    }
                });
            }
        }).start();
    }

    private static void offer(final Activity a, final int code, String name) {
        new AlertDialog.Builder(a).setTitle("Nouvelle version " + name)
                .setMessage("Une nouvelle version d'Aux Fourneaux est sur votre Zima. Vos recettes restent en place.")
                .setPositiveButton("Installer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { download(a, code); }
                })
                .setNegativeButton("Plus tard", null).show();
    }

    private static void download(final Activity a, final int code) {
        final Context c = a.getApplicationContext();
        toast(a, "Téléchargement de la nouvelle version…");
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                File apk = new File(new File(c.getCacheDir(), "maj"), "Aux-Fourneaux.apk");
                try {
                    String addr = Sync.cleanAddress(Sync.address(c), new String[1]);
                    Sync.Http r = Sync.httpGet(addr + "/telecharger/Aux-Fourneaux.apk", Secret.get(c), 60 * 1024 * 1024);
                    if (r.status != 200) err = "Téléchargement impossible (" + r.status + ").";
                    else {
                        apk.getParentFile().mkdirs();
                        FileOutputStream out = new FileOutputStream(apk);
                        out.write(r.body);
                        out.close();
                        err = verify(c, apk, code);
                    }
                } catch (Exception e) { err = "Téléchargement impossible : Tailscale est-il allumé ?"; }
                final String fErr = err;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        if (fErr != null) { toast(a, fErr); return; }
                        install(a);
                    }
                });
            }
        }).start();
    }

    /** Même appli, version plus récente, et surtout même clé de signature que l'appli installée. */
    @SuppressWarnings("deprecation")
    static String verify(Context c, File apk, int code) {
        PackageManager pm = c.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo p = pm.getPackageArchiveInfo(apk.getPath(), flags);
        if (p == null || !c.getPackageName().equals(p.packageName)) return "Fichier reçu incorrect : installation annulée.";
        if (p.versionCode <= myCode(c)) return "Vous avez déjà cette version.";
        try {
            PackageInfo mine = pm.getPackageInfo(c.getPackageName(), flags);
            if (!Arrays.equals(signers(mine), signers(p))) return "La nouvelle version n'est pas signée par la même clé : installation annulée.";
        } catch (Exception e) { return "Vérification impossible : installation annulée."; }
        return null;
    }

    @SuppressWarnings("deprecation")
    private static Signature[] signers(PackageInfo p) {
        if (Build.VERSION.SDK_INT >= 28 && p.signingInfo != null) return p.signingInfo.getApkContentsSigners();
        return p.signatures;
    }

    private static void install(Activity a) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            toast(a, "Autorisez Aux Fourneaux à installer ses mises à jour, puis touchez à nouveau « Installer ».");
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            Sync.prefs(a).edit().putLong("updChecked", 0).apply(); // reproposer au retour
            return;
        }
        File apk = new File(new File(a.getCacheDir(), "maj"), "Aux-Fourneaux.apk");
        Intent i = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(FilesProvider.uriFor(a, apk), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startActivity(i);
    }

    private static void toast(Activity a, String s) { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }
}
