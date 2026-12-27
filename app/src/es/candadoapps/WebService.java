package es.candadoapps;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;

import java.io.FileDescriptor;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Filtro de webs. Es una VPN que no sale del móvil: solo recibe las búsquedas de direcciones (DNS) de los navegadores,
 * contesta «no existe» a las bloqueadas y pasa las demás al DNS de siempre. El resto del tráfico ni lo toca.
 */
public final class WebService extends VpnService {
    static final long ABIERTAS_MS = 10 * 60000;
    private static final String YO = "10.111.222.1", DNS = "10.111.222.2";
    /** DNS cifrados de los navegadores: con ellos se saltarían el filtro, así que tienen que usar el del móvil. */
    private static final List<String> ATAJOS = Arrays.asList("use-application-dns.net", "dns.google", "dns.google.com",
            "cloudflare-dns.com", "one.one.one.one", "dns.quad9.net", "dns.nextdns.io", "doh.opendns.com",
            "dns.adguard.com", "dns.adguard-dns.com", "doh.cleanbrowsing.org", "dns0.eu", "mozilla.cloudflare-dns.com");

    private static WebService yo;
    private static volatile long abiertasHasta;

    private final Handler reloj = new Handler(Looper.getMainLooper());
    private Tunel tunel;
    private Set<String> montadoCon = new HashSet<>();

    // --- Desde fuera ---

    /** Pone, cambia o quita el filtro según lo que haya guardado. */
    static void actualizar(Context c) {
        if (yo == null && new Datos(c).webs().isEmpty()) return;
        if (!permitida(c)) return;
        try {
            c.startService(new Intent(c, WebService.class));
        } catch (RuntimeException e) {
            // Ahora no se puede; lo repite el despertador del vigilante.
        }
    }

    static boolean permitida(Context c) {
        return VpnService.prepare(c) == null;
    }

    static boolean activa() {
        return yo != null && yo.tunel != null;
    }

    static boolean abiertas() {
        return SystemClock.elapsedRealtime() < abiertasHasta;
    }

    static void abrir() {
        abiertasHasta = SystemClock.elapsedRealtime() + ABIERTAS_MS;
        if (yo == null) return;
        yo.reloj.removeCallbacks(yo.caducar);
        yo.reloj.postDelayed(yo.caducar, ABIERTAS_MS);
        yo.montar(true);
    }

    /** Al desactivar o reactivar Candado: que los navegadores olviden lo que tuvieran apuntado. */
    static void refrescar() {
        if (yo != null) yo.montar(true);
    }

    static void cerrar() {
        if (abiertasHasta == 0) return;
        abiertasHasta = 0;
        if (yo != null) {
            yo.reloj.removeCallbacks(yo.caducar);
            yo.montar(true);
        }
    }

    /** true si el móvil tiene puesto a mano un DNS privado, que dejaría el filtro sin efecto. */
    static boolean dnsPrivado(Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        LinkProperties l = cm.getLinkProperties(cm.getActiveNetwork());
        return l != null && l.getPrivateDnsServerName() != null;
    }

    private final Runnable caducar = new Runnable() {
        @Override
        public void run() {
            cerrar();
        }
    };

    // --- Servicio ---

    @Override
    public void onCreate() {
        super.onCreate();
        yo = this;
    }

    @Override
    public int onStartCommand(Intent i, int marcas, int id) {
        if (new Datos(this).webs().isEmpty()) {
            quitar();
            stopSelf();
            return START_NOT_STICKY;
        }
        montar(false);
        return START_STICKY;
    }

    @Override
    public void onRevoke() {
        // Lo han desconectado o se ha encendido otra VPN. El despertador lo intentará de nuevo si aún hay permiso.
        quitar();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        quitar();
        reloj.removeCallbacksAndMessages(null);
        if (yo == this) yo = null;
        super.onDestroy();
    }

    private void quitar() {
        if (tunel != null) tunel.cerrar();
        tunel = null;
    }

    /** Volver a montarlo hace que los navegadores olviden las direcciones que tuvieran apuntadas. */
    private void montar(boolean deNuevo) {
        Set<String> webs = new Datos(this).webs(), navegadores = Apps.navegadores(this);
        if (webs.isEmpty() || navegadores.isEmpty()) {
            quitar();
            return;
        }
        Set<String> con = new HashSet<>(navegadores);
        for (String w : webs) con.add("web:" + w);
        if (!deNuevo && tunel != null && tunel.vivo && con.equals(montadoCon)) return;
        try {
            Builder b = new Builder().setSession("Candado").setMtu(4096).addAddress(YO, 32).addDnsServer(DNS)
                    .addRoute(DNS, 32).allowFamily(OsConstants.AF_INET).allowFamily(OsConstants.AF_INET6)
                    .setBlocking(false).setConfigureIntent(PendingIntent.getActivity(this, 0,
                            new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
            for (String n : navegadores) b.addAllowedApplication(n);
            if (Build.VERSION.SDK_INT >= 29) b.setMetered(false);
            ParcelFileDescriptor f = b.establish();
            if (f == null) return;
            Tunel nuevo = new Tunel(f, webs);
            quitar();
            tunel = nuevo;
            montadoCon = con;
            nuevo.start();
        } catch (Exception e) {
            // Se queda el que hubiera; el despertador lo reintenta.
        }
    }

    private List<InetAddress> servidores() {
        List<InetAddress> l = new ArrayList<>();
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        Network n = cm.getActiveNetwork();
        LinkProperties p = n == null ? null : cm.getLinkProperties(n);
        if (p != null) {
            for (InetAddress a : p.getDnsServers()) {
                if (a.getHostAddress().equals(DNS)) continue;
                if (a instanceof Inet4Address) l.add(0, a);
                else l.add(a);
            }
        }
        return l;
    }

    private final class Tunel extends Thread {
        private final ParcelFileDescriptor f;
        private final Set<String> webs;
        private final Datos datos = new Datos(WebService.this);
        private final FileDescriptor[] aviso;
        private final ThreadPoolExecutor equipo = new ThreadPoolExecutor(12, 12, 20, TimeUnit.SECONDS,
                new LinkedBlockingQueue<Runnable>(200), new ThreadPoolExecutor.DiscardOldestPolicy());
        volatile boolean vivo = true;

        Tunel(ParcelFileDescriptor f, Set<String> webs) throws Exception {
            super("webs");
            this.f = f;
            this.webs = webs;
            aviso = Os.pipe();
            equipo.allowCoreThreadTimeOut(true);
        }

        synchronized void cerrar() {
            if (!vivo) return;
            vivo = false;
            try {
                Os.write(aviso[1], new byte[]{1}, 0, 1);
            } catch (Exception e) {
                // El hilo ya había terminado.
            }
        }

        @Override
        public void run() {
            StructPollfd t = new StructPollfd(), a = new StructPollfd();
            t.fd = f.getFileDescriptor();
            a.fd = aviso[0];
            t.events = a.events = (short) OsConstants.POLLIN;
            byte[] b = new byte[4096];
            try {
                while (vivo) {
                    Os.poll(new StructPollfd[]{t, a}, -1);
                    if (!vivo || (t.revents & (OsConstants.POLLERR | OsConstants.POLLHUP | OsConstants.POLLNVAL)) != 0) break;
                    if ((t.revents & OsConstants.POLLIN) == 0) continue;
                    int n = Os.read(t.fd, b, 0, b.length);
                    if (n > 0) atender(Arrays.copyOf(b, n));
                }
            } catch (Exception e) {
                // Se cierra abajo y el despertador lo vuelve a montar.
            }
            equipo.shutdownNow();
            synchronized (this) {
                vivo = false;
                try {
                    f.close();
                    Os.close(aviso[0]);
                    Os.close(aviso[1]);
                } catch (Exception e) {
                    // Ya estaba cerrado.
                }
            }
        }

        private void atender(final byte[] p) {
            int i = Dns.inicio(p, p.length);
            if (i < 0) return;
            final byte[] d = Arrays.copyOfRange(p, i, p.length);
            String nombre = Dns.nombre(d);
            if (Dns.regla(nombre, ATAJOS) != null) {
                escribir(Dns.vuelta(p, Dns.noExiste(d)));
                return;
            }
            final String web = Dns.regla(nombre, webs);
            if (web != null && !abiertas() && !datos.descansa()) {
                escribir(Dns.vuelta(p, Dns.noExiste(d)));
                reloj.post(new Runnable() {
                    @Override
                    public void run() {
                        VigilanteService.webPedida(web);
                    }
                });
                return;
            }
            equipo.execute(new Runnable() {
                @Override
                public void run() {
                    byte[] r = preguntar(d);
                    if (r != null) escribir(Dns.vuelta(p, r));
                }
            });
        }

        private byte[] preguntar(byte[] d) {
            for (InetAddress s : servidores()) {
                try (DatagramSocket x = new DatagramSocket()) {
                    x.setSoTimeout(2500);
                    x.connect(s, 53);
                    x.send(new DatagramPacket(d, d.length));
                    DatagramPacket r = new DatagramPacket(new byte[4000], 4000);
                    x.receive(r);
                    if (r.getLength() > 12 && r.getData()[0] == d[0] && r.getData()[1] == d[1]) {
                        return Arrays.copyOf(r.getData(), r.getLength());
                    }
                } catch (Exception e) {
                    // Se prueba con el siguiente.
                }
            }
            return null;
        }

        private synchronized void escribir(byte[] p) {
            if (!vivo) return;
            try {
                Os.write(f.getFileDescriptor(), p, 0, p.length);
            } catch (Exception e) {
                // El navegador volverá a preguntar.
            }
        }
    }
}
