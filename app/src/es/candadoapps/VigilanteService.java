package es.candadoapps;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Se entera de qué app se abre (solo su nombre, no lee la pantalla) y tapa las bloqueadas. */
public final class VigilanteService extends AccessibilityService {
    static final Reglas REGLAS = new Reglas();
    private static VigilanteService yo;

    private final Handler reloj = new Handler(Looper.getMainLooper());
    private final Map<String, Boolean> conIcono = new HashMap<>();
    private Datos datos;
    private Set<String> inicios = new HashSet<>(), teclados = new HashSet<>();
    private long listasDe = -1;
    private String ultima = "";
    private View tapa;

    private final Runnable rendirse = new Runnable() {
        @Override
        public void run() {
            // La pantalla de la huella no ha llegado a salir: mejor a la pantalla de inicio que dejar la app abierta.
            if (tapa == null) return;
            performGlobalAction(GLOBAL_ACTION_HOME);
            reloj.postDelayed(new Runnable() {
                @Override
                public void run() {
                    destapar();
                }
            }, 500);
        }
    };

    private final BroadcastReceiver pantalla = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                REGLAS.cerrarTodo();
                quitarTapa();
                // Se deja la pantalla de la huella puesta debajo del bloqueo del móvil.
                if (bloqueada(ultima)) pedir(ultima);
            } else if (bloqueada(ultima) && !REGLAS.abierta(ultima) && !BloqueoActivity.delante()) {
                tapar();
                pedir(ultima);
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        yo = this;
        datos = new Datos(this);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(pantalla, f);
    }

    @Override
    public boolean onUnbind(Intent i) {
        if (yo == this) {
            yo = null;
            quitarTapa();
            unregisterReceiver(pantalla);
        }
        return super.onUnbind(i);
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (datos == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || e.getPackageName() == null) return;
        String app = e.getPackageName().toString();
        if (app.equals(getPackageName())) return;
        boolean b = bloqueada(app);
        if (!b && !esApp(app)) return; // Teclado, avisos, permisos... no cuentan como cambiar de app.
        ultima = app;
        if (!REGLAS.entra(app, b, SystemClock.elapsedRealtime(), datos.margen() * 1000L)) {
            quitarTapa();
            return;
        }
        if (!BloqueoActivity.delante()) tapar();
        pedir(app);
    }

    private boolean bloqueada(String app) {
        if (!datos.configurado() || app.isEmpty()) return false;
        return datos.bloqueadas().contains(app) || datos.proteger() && Apps.sensible(app);
    }

    private boolean esApp(String app) {
        long ahora = SystemClock.elapsedRealtime();
        if (listasDe < 0 || ahora - listasDe > 60000) {
            inicios = Apps.inicios(this);
            teclados = Apps.teclados(this);
            conIcono.clear();
            listasDe = ahora;
        }
        if (inicios.contains(app)) return true;
        if (teclados.contains(app) || app.equals("com.android.systemui") || app.equals("android")) return false;
        Boolean x = conIcono.get(app);
        if (x == null) {
            x = getPackageManager().getLaunchIntentForPackage(app) != null;
            conIcono.put(app, x);
        }
        return x;
    }

    private void pedir(String app) {
        try {
            startActivity(BloqueoActivity.para(this, app));
        } catch (RuntimeException e) {
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }

    private void tapar() {
        reloj.removeCallbacks(rendirse);
        reloj.postDelayed(rendirse, 3000);
        if (tapa != null) return;
        View v = new View(this);
        v.setBackgroundColor(Pinta.FONDO);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        try {
            getSystemService(WindowManager.class).addView(v, lp);
            tapa = v;
        } catch (RuntimeException e) {
            tapa = null;
        }
    }

    private void quitarTapa() {
        reloj.removeCallbacks(rendirse);
        if (tapa == null) return;
        try {
            getSystemService(WindowManager.class).removeView(tapa);
        } catch (RuntimeException e) {
            // Ya no estaba.
        }
        tapa = null;
    }

    /** La pantalla de la huella ya se ve: la tapa sobra (y taparía el aviso de la huella). */
    static void destapar() {
        if (yo != null) yo.quitarTapa();
    }
}
