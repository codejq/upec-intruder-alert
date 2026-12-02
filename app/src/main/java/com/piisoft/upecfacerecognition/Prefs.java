package com.piisoft.upecfacerecognition;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Settings. The email password is encrypted with a key kept in the Android Keystore. */
public final class Prefs {
    private static final String FILE = "settings";
    private static final String KEY_ALIAS = "intruder_password_key";

    public static final String SEC_SSL = "ssl", SEC_STARTTLS = "starttls", SEC_NONE = "none";

    private final SharedPreferences sp;

    public Prefs(Context c) { sp = c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE); }

    public boolean enabled() { return sp.getBoolean("enabled", false); }
    public void setEnabled(boolean v) { sp.edit().putBoolean("enabled", v).apply(); }

    /** Wrong unlock attempts in a row before a photo is taken. */
    public int threshold() { return sp.getInt("threshold", 2); }
    public void setThreshold(int v) { sp.edit().putInt("threshold", v).apply(); }

    /** Don't raise an alert when the photo shows an enrolled (trusted) face. */
    public boolean ignoreKnown() { return sp.getBoolean("ignore_known", true); }
    public void setIgnoreKnown(boolean v) { sp.edit().putBoolean("ignore_known", v).apply(); }

    public boolean sendEmail() { return sp.getBoolean("send_email", true); }
    public void setSendEmail(boolean v) { sp.edit().putBoolean("send_email", v).apply(); }

    public boolean disclosureAccepted() { return sp.getBoolean("disclosure", false); }
    public void setDisclosureAccepted() { sp.edit().putBoolean("disclosure", true).apply(); }

    public String provider() { return sp.getString("provider", "gmail"); }
    public String host() { return sp.getString("host", ""); }
    public int port() { return sp.getInt("port", 465); }
    public String security() { return sp.getString("security", SEC_SSL); }
    public String user() { return sp.getString("user", ""); }
    public String to() { return sp.getString("to", ""); }

    public boolean configured() { return !host().isEmpty() && !user().isEmpty() && !to().isEmpty() && !password().isEmpty(); }

    public void saveAccount(String provider, String host, int port, String security, String user, String password, String to) {
        SharedPreferences.Editor e = sp.edit()
                .putString("provider", provider).putString("host", host).putInt("port", port)
                .putString("security", security).putString("user", user).putString("to", to);
        if (password != null) e.putString("password", encrypt(password));
        e.apply();
    }

    public String password() {
        String enc = sp.getString("password", "");
        return enc.isEmpty() ? "" : decrypt(enc);
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(KEY_ALIAS)) {
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build());
            return g.generateKey();
        }
        return ((KeyStore.SecretKeyEntry) ks.getEntry(KEY_ALIAS, null)).getSecretKey();
    }

    private static String encrypt(String plain) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String decrypt(String enc) {
        try {
            String[] p = enc.split(":");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }
}
