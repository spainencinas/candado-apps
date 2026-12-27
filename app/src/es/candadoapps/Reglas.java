package es.candadoapps;

import java.util.HashMap;
import java.util.Map;

/** Decide cuándo hay que pedir la huella. Sin nada de Android, para poder probarlo en el ordenador. */
final class Reglas {
    private static final long DENTRO = -1;
    /** Apps abiertas con huella: DENTRO mientras se usan, o el momento en que se salió de ellas. */
    private final Map<String, Long> abiertas = new HashMap<>();

    void abrir(String app) {
        abiertas.put(app, DENTRO);
    }

    /** Una app pasa a primer plano. Devuelve true si hay que taparla y pedir la huella. */
    boolean entra(String app, boolean bloqueada, long ahora, long margenMs) {
        for (Map.Entry<String, Long> e : abiertas.entrySet()) {
            if (e.getValue() == DENTRO && !e.getKey().equals(app)) e.setValue(ahora);
        }
        Long salida = abiertas.get(app);
        if (salida != null && salida != DENTRO && ahora - salida >= margenMs) {
            abiertas.remove(app);
            salida = null;
        }
        if (!bloqueada) return false;
        if (salida == null) return true;
        abiertas.put(app, DENTRO);
        return false;
    }

    boolean abierta(String app) {
        return abiertas.containsKey(app);
    }

    void cerrar(String app) {
        abiertas.remove(app);
    }

    void cerrarTodo() {
        abiertas.clear();
    }

    /**
     * ¿Sigue desactivado? «hora» es el reloj del móvil y «marcha» el tiempo desde que se encendió. Tienen que estar de
     * acuerdo los dos, para que atrasar la hora no alargue el descanso. Tras reiniciar solo queda la hora.
     */
    static boolean descansa(long desdeHora, long desdeMarcha, long duraMs, long hora, long marcha) {
        if (duraMs <= 0 || hora < desdeHora || hora >= desdeHora + duraMs) return false;
        return marcha < desdeMarcha || marcha < desdeMarcha + duraMs;
    }

    /** Segundos de espera según los códigos mal puestos: 5 intentos libres y luego 30 s, 1 min, 2 min... hasta 1 h. */
    static long esperaMs(int fallos) {
        if (fallos < 5) return 0;
        return Math.min(3600000L, 30000L << Math.min(10, fallos - 5));
    }
}
