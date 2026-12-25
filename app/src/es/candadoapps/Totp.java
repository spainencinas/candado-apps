package es.candadoapps;

import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Códigos de 6 cifras como los de Microsoft Authenticator y Google Authenticator (RFC 6238). */
final class Totp {
    private static final String LETRAS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Totp() {
    }

    static byte[] nuevoSecreto() {
        byte[] b = new byte[20];
        new SecureRandom().nextBytes(b);
        return b;
    }

    static String base32(byte[] datos) {
        StringBuilder s = new StringBuilder();
        int resto = 0, bits = 0;
        for (byte d : datos) {
            resto = (resto << 8) | (d & 0xff);
            bits += 8;
            while (bits >= 5) {
                bits -= 5;
                s.append(LETRAS.charAt((resto >> bits) & 31));
            }
            resto &= (1 << bits) - 1;
        }
        if (bits > 0) s.append(LETRAS.charAt((resto << (5 - bits)) & 31));
        return s.toString();
    }

    static String codigo(byte[] secreto, long paso) {
        try {
            byte[] m = new byte[8];
            for (int i = 7; i >= 0; i--) {
                m[i] = (byte) paso;
                paso >>= 8;
            }
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secreto, "HmacSHA1"));
            byte[] h = mac.doFinal(m);
            int o = h[h.length - 1] & 15;
            int n = ((h[o] & 127) << 24) | ((h[o + 1] & 255) << 16) | ((h[o + 2] & 255) << 8) | (h[o + 3] & 255);
            String s = String.valueOf(n % 1000000);
            while (s.length() < 6) s = "0" + s;
            return s;
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Devuelve el paso de 30 s al que corresponde el código, o -1. Un código ya usado no vale otra vez. */
    static long comprobar(byte[] secreto, String codigo, long ahoraMs, long ultimoPaso) {
        long paso = ahoraMs / 30000;
        for (long p = paso - 1; p <= paso + 1; p++) {
            if (p > ultimoPaso && codigo(secreto, p).equals(codigo)) return p;
        }
        return -1;
    }

    static String enlace(byte[] secreto, String movil) {
        String m = movil.replaceAll("[^A-Za-z0-9-]", "");
        if (m.length() > 18) m = m.substring(0, 18);
        return "otpauth://totp/Candado:" + (m.isEmpty() ? "movil" : m) + "?secret=" + base32(secreto) + "&issuer=Candado";
    }
}
