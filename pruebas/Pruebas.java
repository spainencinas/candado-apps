package es.candadoapps;

public class Pruebas {
    static int n;

    static void ok(boolean b, String que) {
        if (!b) throw new AssertionError(que);
        n++;
    }

    public static void main(String[] a) {
        byte[] s = "12345678901234567890".getBytes();
        long[] t = {59, 1111111109L, 1111111111L, 1234567890L, 2000000000L, 20000000000L};
        String[] c = {"287082", "081804", "050471", "005924", "279037", "353130"};
        for (int i = 0; i < t.length; i++) ok(Totp.codigo(s, t[i] / 30).equals(c[i]), "RFC 6238 " + t[i]);
        ok(Totp.base32(s).equals("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"), "base32");
        long p = Totp.comprobar(s, "287082", 59000, 0);
        ok(p == 1, "vale");
        ok(Totp.comprobar(s, "287082", 59000, p) == -1, "no vale dos veces");
        ok(Totp.comprobar(s, "287082", 89000, 0) == 1, "vale 30 s tarde");
        ok(Totp.comprobar(s, "287082", 125000, 0) == -1, "caducado");

        Reglas r = new Reglas();
        ok(r.entra("banco", true, 0, 0), "pide al entrar");
        ok(r.entra("banco", true, 1, 0), "sigue pidiendo si no hay huella");
        r.abrir("banco");
        ok(!r.entra("banco", true, 2, 0), "abierta");
        ok(!r.entra("banco", true, 900000, 0), "sigue abierta mientras se usa");
        ok(!r.entra("inicio", false, 900001, 0), "inicio libre");
        ok(r.entra("banco", true, 900001, 0), "al volver pide otra vez, aun en el mismo instante");
        r.abrir("banco");
        r.entra("inicio", false, 1000, 60000);
        r.entra("correo", false, 50000, 60000);
        ok(!r.entra("banco", true, 60000, 60000), "dentro del margen");
        r.entra("inicio", false, 70000, 60000);
        ok(r.entra("banco", true, 130000, 60000), "pasado el margen");
        r.abrir("banco");
        ok(r.entra("fotos", true, 130001, 60000), "abrir una no abre otra");
        r.cerrarTodo();
        ok(r.entra("banco", true, 130002, 60000), "al apagar la pantalla se cierra todo");
        ok(Reglas.esperaMs(4) == 0 && Reglas.esperaMs(5) == 30000 && Reglas.esperaMs(6) == 60000
                && Reglas.esperaMs(500) == 3600000, "esperas");

        ok(!Reglas.descansa(0, 0, 0, 5000, 5000), "sin descanso");
        ok(Reglas.descansa(1000000, 5000, 300000, 1299999, 304999), "descansa");
        ok(!Reglas.descansa(1000000, 5000, 300000, 1300000, 305000), "se acaba");
        ok(!Reglas.descansa(1000000, 5000, 300000, 1100000, 400000), "atrasar la hora no lo alarga");
        ok(!Reglas.descansa(1000000, 5000, 300000, 900000, 6000), "hora anterior al inicio");
        ok(Reglas.descansa(1000000, 500000, 86400000, 2000000, 1000), "sigue tras reiniciar");

        // Pregunta de verdad por www.Nintendo.com dentro de un paquete IPv4/UDP.
        byte[] d = {0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 3, 'w', 'w', 'w', 8, 'N', 'i', 'n', 't', 'e', 'n', 'd', 'o',
                3, 'c', 'o', 'm', 0, 0, 1, 0, 1};
        byte[] q = new byte[28 + d.length];
        q[0] = 0x45;
        q[9] = 17;
        byte[] dir = {10, 1, 1, 1, 10, 1, 1, 2, (byte) 0xC0, 1, 0, 53};
        System.arraycopy(dir, 0, q, 12, 12);
        System.arraycopy(d, 0, q, 28, d.length);
        ok(Dns.inicio(q, q.length) == 28, "paquete DNS");
        q[23] = 80;
        ok(Dns.inicio(q, q.length) == -1, "otro puerto");
        q[23] = 53;
        ok(Dns.nombre(d).equals("www.nintendo.com"), "nombre");
        ok(Dns.nombre(new byte[]{0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 60, 1, 1, 1, 1, 1}).isEmpty(), "nombre roto");
        byte[] no = Dns.noExiste(d);
        ok(no.length == d.length && (no[2] & 0x80) != 0 && (no[3] & 15) == 3 && no[0] == 0x12, "no existe");
        byte[] v = Dns.vuelta(q, no);
        int suma = 0;
        for (int i = 0; i < 20; i += 2) suma += (v[i] & 255) << 8 | v[i + 1] & 255;
        ok((suma & 0xffff) + (suma >> 16) == 0xffff, "suma IP");
        ok(v[12] == 10 && v[15] == 2 && v[19] == 1 && v[21] == 53 && v[22] == (byte) 0xC0, "de vuelta");
        java.util.List<String> w = java.util.Arrays.asList("nintendo.com", "familylink.google.com");
        ok("nintendo.com".equals(Dns.regla("accounts.nintendo.com", w)), "subdominio");
        ok(Dns.regla("minintendo.com", w) == null && Dns.regla("www.google.com", w) == null, "otras webs");
        ok("algo.com".equals(Dns.limpiar(" https://www.Algo.com/cosas?x=1")), "limpiar");
        ok("algo.es".equals(Dns.limpiar("algo.es:8080")) && Dns.limpiar("hola") == null
                && Dns.limpiar("hola que tal.com") == null && Dns.limpiar("") == null, "limpiar raras");

        String[] textos = {Totp.enlace(s, "SM-A546B/DS"), Totp.enlace(Totp.nuevoSecreto(), "Un movil con nombre larguisimo de verdad"),
                Totp.enlace(Totp.nuevoSecreto(), "")};
        for (String x : textos) {
            System.out.println("QR " + x);
            StringBuilder b = new StringBuilder();
            for (boolean[] f : Qr.crear(x)) for (boolean k : f) b.append(k ? '1' : '0');
            System.out.println(b);
        }
        System.err.println(n + " pruebas bien");
    }
}
