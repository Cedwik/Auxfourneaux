package com.auxfourneaux.app;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Code d'accès du site, chiffré par une clé de l'Android Keystore (la clé ne quitte jamais le téléphone). */
final class Secret {
    private static final String ALIAS = "auxfourneaux_site";
    private static final String PREFS = "sync", KEY = "code";

    private Secret() { }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return ((KeyStore.SecretKeyEntry) ks.getEntry(ALIAS, null)).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return g.generateKey();
    }

    static boolean put(Context c, String value) {
        if (value == null || value.isEmpty()) {
            c.getSharedPreferences(PREFS, 0).edit().remove(KEY).apply();
            return true;
        }
        try {
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.ENCRYPT_MODE, key());
            byte[] ct = ci.doFinal(value.getBytes("UTF-8"));
            String s = Base64.encodeToString(ci.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
            c.getSharedPreferences(PREFS, 0).edit().putString(KEY, s).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** "" si aucun code, ou s'il ne peut plus être déchiffré (téléphone restauré, clé effacée). */
    static String get(Context c) {
        String s = c.getSharedPreferences(PREFS, 0).getString(KEY, "");
        int p = s.indexOf(':');
        if (p <= 0) return "";
        try {
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(s.substring(0, p), Base64.NO_WRAP)));
            return new String(ci.doFinal(Base64.decode(s.substring(p + 1), Base64.NO_WRAP)), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }
}
