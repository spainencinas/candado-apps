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

        String[] textos = {Totp.enlace(s, "SM-A546B/DS"), Totp.enlace(Totp.nuevoSecreto(), "Un movil con nombre larguisimo de verdad"),
                Totp.enlace(Totp.nuevoSecreto(), "")};
        for (String x : textos) {
            System.out.println("QR " + x);
            StringBuilder b = new StringBuilder();
            for (boolean[] f : Qr.crear(x)) for (boolean v : f) b.append(v ? '1' : '0');
            System.out.println(b);
        }
        System.err.println(n + " pruebas bien");
    }
}
