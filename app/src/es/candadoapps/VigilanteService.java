package es.candadoapps;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pregunta a Android varias veces por segundo qué app se ha abierto (solo el nombre) y tapa las bloqueadas. */
public final class VigilanteService extends Service {
    static final Reglas REGLAS = new Reglas();
    private static final long CADA_MS = 250, REPASO_MS = 3000;
    private static VigilanteService yo;

    private final Handler reloj = new Handler(Looper.getMainLooper());
    private final Map<String, Boolean> conIcono = new HashMap<>();
    private Datos datos;
    private Set<String> inicios = new HashSet<>();
    private Set<String> teclados = new HashSet<>();
    private long listasDe = -1;
    private String ultima = "";
    private View tapa;
    private long ultimaWeb = -10000;

    // Solo las usa el hilo que mira.
    private HandlerThread hilo;
    private Handler mirar;
    private Set<String> vistos = new HashSet<>();
    private long desde;
    private volatile boolean mirando;
    private boolean descansaba;

    static void arrancar(Context c) {
        if (!Apps.permisos(c) || !new Datos(c).configurado()) return;
        try {
            c.startForegroundService(new Intent(c, VigilanteService.class));
        } catch (RuntimeException e) {
            // Android no deja arrancarlo ahora mismo; lo intentará el siguiente aviso.
        }
    }

    private final Runnable ronda = new Runnable() {
        @Override
        public void run() {
            if (!mirando) return;
            try {
                boolean d = datos.descansa();
                if (descansaba && !d) reloj.post(finDescanso);
                descansaba = d;
                leer();
            } catch (RuntimeException e) {
                // Un fallo suelto no debe parar la vigilancia.
            }
            mirar.postDelayed(this, CADA_MS);
        }
    };

    /** Se acabó el rato desactivado: todo vuelve a pedir la huella, también la app que esté abierta ahora. */
    private final Runnable finDescanso = new Runnable() {
        @Override
        public void run() {
            REGLAS.cerrarTodo();
            WebService.refrescar();
            if (bloqueada(ultima) && !BloqueoActivity.delante()) {
                tapar();
                pedir(ultima);
            }
        }
    };

    /** Los datos pueden llegar con retraso: se repasan siempre los últimos segundos y se saltan los ya vistos. */
    private void leer() {
        long ahora = System.currentTimeMillis();
        if (desde > ahora) desde = ahora - REPASO_MS; // Han cambiado la hora del móvil.
        UsageEvents es = getSystemService(UsageStatsManager.class).queryEvents(desde, ahora + 1000);
        if (es == null) return;
        Set<String> ahoraVistos = new HashSet<>();
        final List<String[]> nuevos = new ArrayList<>();
        UsageEvents.Event e = new UsageEvents.Event();
        while (es.hasNextEvent()) {
            es.getNextEvent(e);
            if (e.getEventType() != UsageEvents.Event.MOVE_TO_FOREGROUND || e.getPackageName() == null) continue;
            String clave = e.getTimeStamp() + "/" + e.getPackageName() + "/" + e.getClassName();
            ahoraVistos.add(clave);
            if (!vistos.contains(clave)) nuevos.add(new String[]{e.getPackageName(), String.valueOf(e.getClassName())});
        }
        vistos = ahoraVistos;
        desde = Math.max(desde, ahora - REPASO_MS);
        if (nuevos.isEmpty()) return;
        reloj.post(new Runnable() {
            @Override
            public void run() {
                atender(nuevos);
            }
        });
    }

    private void atender(List<String[]> abiertas) {
        String pendiente = null;
        for (String[] x : abiertas) {
            String app = x[0];
            if (app.equals(getPackageName())) {
                if (x[1].endsWith("MainActivity")) {
                    ultima = "";
                    pendiente = null;
                }
                continue;
            }
            boolean b = bloqueada(app);
            if (!b && !esApp(app)) continue; // Permisos, menús de compartir... no cuentan como cambiar de app.
            ultima = app;
            pendiente = REGLAS.entra(app, b, SystemClock.elapsedRealtime(), datos.margen() * 1000L) ? app : null;
        }
        if (pendiente == null) {
            quitarTapa();
            return;
        }
        if (!BloqueoActivity.delante()) tapar();
        pedir(pendiente);
    }

    private final Runnable rendirse = new Runnable() {
        @Override
        public void run() {
            // La pantalla de la huella no ha llegado a salir: mejor al escritorio que dejar la app abierta.
            if (tapa == null) return;
            alInicio();
            reloj.postDelayed(new Runnable() {
                @Override
                public void run() {
                    quitarTapa();
                }
            }, 700);
        }
    };

    private final BroadcastReceiver pantalla = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                REGLAS.cerrarTodo();
                WebService.cerrar();
                quitarTapa();
                parar();
                // Se deja la pantalla de la huella puesta debajo del bloqueo del móvil.
                if (bloqueada(ultima)) pedir(ultima);
                return;
            }
            seguir();
            if (Intent.ACTION_USER_PRESENT.equals(a) && bloqueada(ultima) && !REGLAS.abierta(ultima)
                    && !BloqueoActivity.delante()) {
                tapar();
                pedir(ultima);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        yo = this;
        datos = new Datos(this);
        desde = System.currentTimeMillis() - 60000;
        hilo = new HandlerThread("vigilante");
        hilo.start();
        mirar = new Handler(hilo.getLooper());
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(pantalla, f);
    }

    @Override
    public int onStartCommand(Intent i, int marcas, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel canal = new NotificationChannel("activo", "Candado activo", NotificationManager.IMPORTANCE_MIN);
        canal.setShowBadge(false);
        nm.createNotificationChannel(canal);
        Notification n = new Notification.Builder(this, "activo").setSmallIcon(R.drawable.ic_candado)
                .setContentTitle("Candado está activo")
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE)).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        despertador();
        WebService.actualizar(this);
        if (getSystemService(PowerManager.class).isInteractive()) seguir();
        return START_STICKY;
    }

    /** Si algo para el servicio, se vuelve a arrancar solo al cabo de un minuto o dos. */
    private void despertador() {
        PendingIntent p = PendingIntent.getBroadcast(this, 0, new Intent(this, ArranqueReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        getSystemService(AlarmManager.class).set(AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + 60000, p);
    }

    private void seguir() {
        if (mirando) return;
        mirando = true;
        mirar.removeCallbacks(ronda);
        mirar.post(ronda);
    }

    private void parar() {
        mirando = false;
        mirar.removeCallbacks(ronda);
    }

    @Override
    public void onDestroy() {
        parar();
        hilo.quitSafely();
        quitarTapa();
        unregisterReceiver(pantalla);
        if (yo == this) yo = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    private boolean bloqueada(String app) {
        if (!datos.configurado() || app.isEmpty() || datos.descansa()) return false;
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
            alInicio();
        }
    }

    private void alInicio() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void tapar() {
        reloj.removeCallbacks(rendirse);
        reloj.postDelayed(rendirse, 3000);
        if (tapa != null) return;
        View v = new View(this);
        v.setBackgroundColor(Pinta.FONDO);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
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

    /** Un navegador ha intentado abrir una web bloqueada. Solo se pide la huella si se está usando ese navegador. */
    static void webPedida(String web) {
        if (yo == null || BloqueoActivity.delante() || WebService.abiertas() || yo.datos.descansa()) return;
        long ahora = SystemClock.elapsedRealtime();
        if (ahora - yo.ultimaWeb < 3000 || !yo.mirando || !Apps.navegadores(yo).contains(yo.ultima)) return;
        yo.ultimaWeb = ahora;
        yo.pedir(BloqueoActivity.WEB + web);
    }

    /** La pantalla de la huella ya se ve: la tapa sobra (y taparía el aviso de la huella). */
    static void destapar() {
        if (yo != null) yo.quitarTapa();
    }
}
