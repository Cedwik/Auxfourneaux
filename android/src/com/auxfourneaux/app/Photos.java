package com.auxfourneaux.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Enregistre une photo (galerie, appareil photo ou téléchargée), réduite à 1280 px et remise à l'endroit. */
final class Photos {
    interface Opener { InputStream open() throws Exception; }

    static String fromUri(final Context c, final Uri uri) {
        return save(c, new Opener() {
            public InputStream open() throws Exception { return c.getContentResolver().openInputStream(uri); }
        });
    }

    static String fromBytes(Context c, final byte[] data) {
        return save(c, new Opener() {
            public InputStream open() { return new ByteArrayInputStream(data); }
        });
    }

    private static String save(Context c, Opener src) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = src.open();
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            if (o.outWidth <= 0) return null;
            int s = 1;
            while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 1280) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            in = src.open();
            Bitmap bmp = BitmapFactory.decodeStream(in, null, o2);
            in.close();
            if (bmp == null) return null;

            int rot = 0;
            try {
                in = src.open();
                int or = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                in.close();
                if (or == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
                else if (or == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
                else if (or == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
            } catch (Exception ignored) { }

            float k = 1280f / Math.max(bmp.getWidth(), bmp.getHeight());
            Matrix m = new Matrix();
            if (k < 1) m.postScale(k, k);
            if (rot != 0) m.postRotate(rot);
            if (!m.isIdentity()) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);

            File dir = new File(c.getFilesDir(), "photos");
            dir.mkdirs();
            File f = new File(dir, "p" + Store.nextId() + ".jpg");
            FileOutputStream out = new FileOutputStream(f);
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out);
            out.close();
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }
}
