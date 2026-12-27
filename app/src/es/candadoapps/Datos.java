package es.candadoapps;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.Key;
import java.security.KeyStore;
import java.util.HashSet;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;

/** Lo que se guarda. Todo queda en el móvil; el secreto del Authenticator, cifrado con el almacén de claves. */
final class Datos {
    static final int MAX_HUELLA = 5;
    private static final String ALMACEN = "AndroidKeyStore", K_SECRETO = "secreto", K_HUELLA = "huella";
    private final SharedPreferences p;

    Datos(Context c) {
        p = c.getApplicationContext().getSharedPreferences("candado", Context.MODE_PRIVATE);
    }

    Set<String> bloqueadas() {
        return new HashSet<>(p.getStringSet("bloqueadas", new HashSet<String>()));
    }

    void bloquear(String app, boolean si) {
        Set<String> s = bloqueadas();
        if (si) s.add(app);
        else s.remove(app);
        p.edit().putStringSet("bloqueadas", s).commit();
    }

    Set<String> webs() {
        return new HashSet<>(p.getStringSet("webs", new HashSet<String>()));
    }

    void webs(Set<String> s) {
        p.edit().putStringSet("webs", new HashSet<>(s)).commit();
    }

    boolean proteger() {
        return p.getBoolean("proteger", true);
    }

    void proteger(boolean si) {
        p.edit().putBoolean("proteger", si).commit();
    }

    int margen() {
        return p.getInt("margen", 0);
    }

    void margen(int segundos) {
        p.edit().putInt("margen", segundos).commit();
    }

    /** Si una versión no se pudo instalar, no se insiste con ella hasta pasada una hora. */
    boolean tocaActualizar(long version) {
        return p.getLong("versionIntentada", 0) != version
                || Math.abs(System.currentTimeMillis() - p.getLong("intento", 0)) > 3600000;
    }

    void actualizando(long version) {
        p.edit().putLong("versionIntentada", version).putLong("intento", System.currentTimeMillis()).commit();
    }

    boolean recienActualizada() {
        return Math.abs(System.currentTimeMillis() - p.getLong("intento", 0)) < 300000;
    }

    // --- Desactivado un rato ---

    void descansar(long ms) {
        p.edit().putLong("descansoHora", System.currentTimeMillis())
                .putLong("descansoMarcha", SystemClock.elapsedRealtime()).putLong("descansoMs", ms).commit();
    }

    boolean descansa() {
        return Reglas.descansa(p.getLong("descansoHora", 0), p.getLong("descansoMarcha", 0), p.getLong("descansoMs", 0),
                System.currentTimeMillis(), SystemClock.elapsedRealtime());
    }

    long finDescanso() {
        return p.getLong("descansoHora", 0) + p.getLong("descansoMs", 0);
    }

    // --- Authenticator ---

    boolean configurado() {
        return p.contains("secreto");
    }

    void guardarSecreto(byte[] s, long paso) throws Exception {
        KeyStore ks = almacen();
        if (!ks.containsAlias(K_SECRETO)) {
            generar(new KeyGenParameterSpec.Builder(K_SECRETO,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, ks.getKey(K_SECRETO, null));
        String v = Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(c.doFinal(s), Base64.NO_WRAP);
        p.edit().putString("secreto", v).putLong("paso", paso).commit();
    }

    byte[] secreto() {
        try {
            String[] v = p.getString("secreto", "").split(":");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, almacen().getKey(K_SECRETO, null),
                    new GCMParameterSpec(128, Base64.decode(v[0], Base64.NO_WRAP)));
            return c.doFinal(Base64.decode(v[1], Base64.NO_WRAP));
        } catch (Exception e) {
            return null;
        }
    }

    /** true si el código es bueno; entonces vuelve a valer la huella. */
    boolean probarCodigo(String codigo) {
        if (esperaMs() > 0) return false;
        byte[] s = secreto();
        long paso = s == null ? -1 : Totp.comprobar(s, codigo, System.currentTimeMillis(), p.getLong("paso", 0));
        if (paso >= 0) {
            p.edit().putLong("paso", paso).putInt("fallosCodigo", 0).putLong("espera", 0)
                    .putInt("fallosHuella", 0).putBoolean("pideCodigo", false).commit();
            return true;
        }
        int f = p.getInt("fallosCodigo", 0) + 1;
        p.edit().putInt("fallosCodigo", f).putLong("espera", Reglas.esperaMs(f))
                .putLong("desde", SystemClock.elapsedRealtime()).commit();
        return false;
    }

    /** Cuenta con el reloj interno, así que cambiar la hora no la acorta. Al reiniciar el móvil empieza de nuevo. */
    long esperaMs() {
        long espera = p.getLong("espera", 0);
        if (espera == 0) return 0;
        long ahora = SystemClock.elapsedRealtime(), desde = p.getLong("desde", 0);
        if (ahora < desde) {
            p.edit().putLong("desde", ahora).commit();
            desde = ahora;
        }
        return Math.max(0, desde + espera - ahora);
    }

    // --- Huella ---

    boolean pideCodigo() {
        return p.getBoolean("pideCodigo", false);
    }

    void exigirCodigo() {
        p.edit().putBoolean("pideCodigo", true).commit();
    }

    /** Apunta una huella mala. Devuelve true si ya toca pasar al código. */
    boolean falloHuella() {
        int f = p.getInt("fallosHuella", 0) + 1;
        p.edit().putInt("fallosHuella", f).putBoolean("pideCodigo", pideCodigo() || f >= MAX_HUELLA).commit();
        return f >= MAX_HUELLA;
    }

    boolean hayFallosHuella() {
        return p.getInt("fallosHuella", 0) > 0;
    }

    void huellaBuena() {
        p.edit().putInt("fallosHuella", 0).commit();
    }

    /**
     * Llave ligada a las huellas de ahora. Si alguien añade otra huella al móvil, Android la anula:
     * salta KeyPermanentlyInvalidatedException y se pide el código.
     */
    Cipher llaveHuella() throws KeyPermanentlyInvalidatedException {
        try {
            KeyStore ks = almacen();
            if (!ks.containsAlias(K_HUELLA)) {
                generar(new KeyGenParameterSpec.Builder(K_HUELLA, KeyProperties.PURPOSE_ENCRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
                        .setUserAuthenticationRequired(true)
                        .setInvalidatedByBiometricEnrollment(true).build());
            }
            Key k = ks.getKey(K_HUELLA, null);
            Cipher c = Cipher.getInstance("AES/CBC/PKCS7Padding");
            c.init(Cipher.ENCRYPT_MODE, k);
            return c;
        } catch (KeyPermanentlyInvalidatedException e) {
            throw e;
        } catch (Exception e) {
            return null; // Móvil con un almacén de claves raro: se pide la huella sin esta comprobación.
        }
    }

    void olvidarLlaveHuella() {
        try {
            almacen().deleteEntry(K_HUELLA);
        } catch (Exception e) {
            // Se volverá a intentar la próxima vez.
        }
    }

    private static KeyStore almacen() throws Exception {
        KeyStore ks = KeyStore.getInstance(ALMACEN);
        ks.load(null);
        return ks;
    }

    private static void generar(KeyGenParameterSpec e) throws Exception {
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ALMACEN);
        g.init(e);
        g.generateKey();
    }
}
