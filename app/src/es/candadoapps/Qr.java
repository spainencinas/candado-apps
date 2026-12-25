package es.candadoapps;

/** Código QR de versión 5, corrección L: hasta 106 letras, de sobra para el enlace del Authenticator. */
final class Qr {
    static final int LADO = 37;
    private static final int DATOS = 108, CORRECCION = 26;
    private final boolean[][] negro = new boolean[LADO][LADO];
    private final boolean[][] fijo = new boolean[LADO][LADO];

    private Qr() {
    }

    /** Casillas [fila][columna]; true es negro. */
    static boolean[][] crear(String texto) {
        byte[] t = texto.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (t.length > DATOS - 2) throw new IllegalArgumentException("Texto demasiado largo");
        byte[] d = new byte[DATOS + CORRECCION];
        // Modo byte (0100), longitud de 8 bits y después el texto, todo desplazado 4 bits.
        d[0] = (byte) (0x40 | (t.length >> 4));
        d[1] = (byte) (t.length << 4);
        for (int i = 0; i < t.length; i++) {
            d[i + 1] |= (byte) ((t[i] & 255) >> 4);
            d[i + 2] = (byte) (t[i] << 4);
        }
        for (int i = t.length + 2, k = 0; i < DATOS; i++, k++) d[i] = (byte) (k % 2 == 0 ? 0xEC : 0x11);
        corregir(d);
        Qr q = new Qr();
        q.patrones();
        q.colocar(d);
        return q.negro;
    }

    private static int por(int a, int b) {
        int r = 0;
        for (int i = 7; i >= 0; i--) {
            r = (r << 1) ^ ((r >> 7) * 0x11D);
            r ^= ((b >> i) & 1) * a;
        }
        return r;
    }

    private static void corregir(byte[] d) {
        int[] g = new int[CORRECCION];
        g[CORRECCION - 1] = 1;
        int raiz = 1;
        for (int i = 0; i < CORRECCION; i++) {
            for (int j = 0; j < CORRECCION; j++) {
                g[j] = por(g[j], raiz);
                if (j + 1 < CORRECCION) g[j] ^= g[j + 1];
            }
            raiz = por(raiz, 2);
        }
        int[] r = new int[CORRECCION];
        for (int i = 0; i < DATOS; i++) {
            int f = (d[i] & 255) ^ r[0];
            System.arraycopy(r, 1, r, 0, CORRECCION - 1);
            r[CORRECCION - 1] = 0;
            for (int j = 0; j < CORRECCION; j++) r[j] ^= por(g[j], f);
        }
        for (int i = 0; i < CORRECCION; i++) d[DATOS + i] = (byte) r[i];
    }

    private void poner(int f, int c, boolean n) {
        if (f < 0 || c < 0 || f >= LADO || c >= LADO) return;
        negro[f][c] = n;
        fijo[f][c] = true;
    }

    private void patrones() {
        for (int i = 0; i < LADO; i++) {
            poner(6, i, i % 2 == 0);
            poner(i, 6, i % 2 == 0);
        }
        int[][] esquinas = {{3, 3}, {3, LADO - 4}, {LADO - 4, 3}};
        for (int[] e : esquinas) {
            for (int f = -4; f <= 4; f++) {
                for (int c = -4; c <= 4; c++) {
                    int a = Math.max(Math.abs(f), Math.abs(c));
                    poner(e[0] + f, e[1] + c, a != 2 && a != 4);
                }
            }
        }
        for (int f = -2; f <= 2; f++) {
            for (int c = -2; c <= 2; c++) poner(30 + f, 30 + c, Math.max(Math.abs(f), Math.abs(c)) != 1);
        }
        // Formato: corrección L (01) y máscara 0.
        int dato = 1 << 3, resto = dato;
        for (int i = 0; i < 10; i++) resto = (resto << 1) ^ ((resto >> 9) * 0x537);
        int bits = (dato << 10 | resto) ^ 0x5412;
        for (int i = 0; i <= 5; i++) poner(i, 8, bit(bits, i));
        poner(7, 8, bit(bits, 6));
        poner(8, 8, bit(bits, 7));
        poner(8, 7, bit(bits, 8));
        for (int i = 9; i < 15; i++) poner(8, 14 - i, bit(bits, i));
        for (int i = 0; i < 8; i++) poner(8, LADO - 1 - i, bit(bits, i));
        for (int i = 8; i < 15; i++) poner(LADO - 15 + i, 8, bit(bits, i));
        poner(LADO - 8, 8, true);
    }

    private static boolean bit(int v, int i) {
        return ((v >> i) & 1) != 0;
    }

    private void colocar(byte[] d) {
        int i = 0;
        for (int der = LADO - 1; der >= 1; der -= 2) {
            if (der == 6) der = 5;
            for (int v = 0; v < LADO; v++) {
                for (int j = 0; j < 2; j++) {
                    int c = der - j;
                    boolean sube = ((der + 1) & 2) == 0;
                    int f = sube ? LADO - 1 - v : v;
                    if (fijo[f][c]) continue;
                    boolean n = i < d.length * 8 && bit(d[i >> 3], 7 - (i & 7));
                    i++;
                    negro[f][c] = n ^ ((f + c) % 2 == 0);
                }
            }
        }
    }
}
