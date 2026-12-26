package es.candadoapps;

import java.util.Collection;

/** Lo justo para leer y contestar preguntas de DNS dentro de paquetes IPv4/UDP. Sin nada de Android, para probarlo. */
final class Dns {
    private Dns() {
    }

    private static int u16(byte[] p, int i) {
        return (p[i] & 255) << 8 | (p[i + 1] & 255);
    }

    /** Sitio donde empieza la pregunta DNS, o -1 si no es un paquete IPv4/UDP al puerto 53. */
    static int inicio(byte[] p, int n) {
        if (n < 28 || (p[0] >> 4 & 15) != 4 || p[9] != 17) return -1;
        int ip = (p[0] & 15) * 4;
        if (ip < 20 || n < ip + 8 + 12 || (u16(p, 6) & 0x3fff) != 0) return -1;
        return u16(p, ip + 2) == 53 ? ip + 8 : -1;
    }

    /** Nombre por el que se pregunta, en minúsculas, o "" si no se entiende. */
    static String nombre(byte[] d) {
        if (d.length < 17 || u16(d, 4) < 1) return "";
        StringBuilder s = new StringBuilder();
        int i = 12;
        while (i < d.length) {
            int l = d[i++] & 255;
            if (l == 0) return s.toString().toLowerCase(java.util.Locale.ROOT);
            if (l > 63 || i + l > d.length) return "";
            if (s.length() > 0) s.append('.');
            for (int k = 0; k < l; k++) s.append((char) (d[i + k] & 255));
            i += l;
        }
        return "";
    }

    /** Respuesta «esa página no existe» para la pregunta dada. */
    static byte[] noExiste(byte[] d) {
        int i = 12;
        while (i < d.length && d[i] != 0) i += (d[i] & 255) + 1;
        int fin = Math.min(d.length, i + 5);
        byte[] r = java.util.Arrays.copyOf(d, fin);
        r[2] = (byte) (0x80 | d[2] & 0x79);
        r[3] = (byte) 0x83;
        r[4] = 0;
        r[5] = 1;
        for (int k = 6; k < 12; k++) r[k] = 0;
        return r;
    }

    /** Mete la respuesta en un paquete de vuelta para quien preguntó. */
    static byte[] vuelta(byte[] pregunta, byte[] respuesta) {
        int ip = (pregunta[0] & 15) * 4, n = 28 + respuesta.length;
        byte[] r = new byte[n];
        r[0] = 0x45;
        r[2] = (byte) (n >> 8);
        r[3] = (byte) n;
        r[8] = 64;
        r[9] = 17;
        System.arraycopy(pregunta, 16, r, 12, 4);
        System.arraycopy(pregunta, 12, r, 16, 4);
        int s = 0;
        for (int i = 0; i < 20; i += 2) s += u16(r, i);
        while (s >> 16 != 0) s = (s & 0xffff) + (s >> 16);
        s = ~s;
        r[10] = (byte) (s >> 8);
        r[11] = (byte) s;
        System.arraycopy(pregunta, ip + 2, r, 20, 2);
        System.arraycopy(pregunta, ip, r, 22, 2);
        r[24] = (byte) (n - 20 >> 8);
        r[25] = (byte) (n - 20);
        System.arraycopy(respuesta, 0, r, 28, respuesta.length);
        return r; // La suma de UDP a cero es válida en IPv4.
    }

    /** La web bloqueada a la que pertenece ese nombre (ella misma o algo.ella), o null. */
    static String regla(String nombre, Collection<String> webs) {
        for (String w : webs) if (nombre.equals(w) || nombre.endsWith("." + w)) return w;
        return null;
    }

    /** De lo que escriba el usuario («https://www.Algo.com/cosas») saca «algo.com»; null si no es una web. */
    static String limpiar(String t) {
        t = t.trim().toLowerCase(java.util.Locale.ROOT).replaceFirst("^[a-z]+://", "").replaceFirst("[/?#:].*$", "")
                .replaceFirst("^www\\.", "").replaceFirst("\\.$", "");
        try {
            t = java.net.IDN.toASCII(t);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return t.matches("([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z][a-z0-9-]+") ? t : null;
    }
}
