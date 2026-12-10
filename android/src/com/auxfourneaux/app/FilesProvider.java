package com.auxfourneaux.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Donne accès à deux dossiers privés, par lien temporaire :
 *  - content://com.auxfourneaux.app.files/photos/… : photos des recettes (lecture, pour WhatsApp)
 *  - content://com.auxfourneaux.app.files/camera/…  : photo en cours de prise (écriture par l'appareil photo)
 *  - content://com.auxfourneaux.app.files/maj/…     : nouvelle version de l'appli, lue par l'installateur d'Android
 */
public class FilesProvider extends ContentProvider {
    static final String AUTH = "com.auxfourneaux.app.files";

    static Uri uriFor(Context c, File f) {
        String dir = f.getParentFile().getName();
        return Uri.parse("content://" + AUTH + "/" + dir + "/" + f.getName());
    }

    static File cameraFile(Context c) {
        File d = new File(c.getCacheDir(), "camera");
        d.mkdirs();
        return new File(d, "photo.jpg");
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        if (uri.getPathSegments().size() != 2) throw new FileNotFoundException();
        String dir = uri.getPathSegments().get(0), name = uri.getPathSegments().get(1);
        File base;
        if (dir.equals("photos")) base = new File(getContext().getFilesDir(), "photos");
        else if (dir.equals("camera")) base = new File(getContext().getCacheDir(), "camera");
        else if (dir.equals("maj")) base = new File(getContext().getCacheDir(), "maj");
        else throw new FileNotFoundException();
        File f = new File(base, name);
        if (name.contains("/") || name.contains("..")) throw new FileNotFoundException();
        return f;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolve(uri);
        boolean write = mode.contains("w");
        if (write && !uri.getPathSegments().get(0).equals("camera")) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(f, write
                ? ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE
                : ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] proj, String sel, String[] args, String sort) {
        File f;
        try { f = resolve(uri); } catch (FileNotFoundException e) { return null; }
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    @Override public String getType(Uri uri) {
        return uri.getPathSegments().size() > 0 && uri.getPathSegments().get(0).equals("maj") ? "application/vnd.android.package-archive" : "image/jpeg";
    }
    @Override public boolean onCreate() { return true; }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
