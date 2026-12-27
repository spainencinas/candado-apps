package es.candadoapps;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Primeros pasos y, después, la lista de apps para elegir cuáles se bloquean. */
public final class MainActivity extends Activity {
    private static final int[] MARGENES = {0, 30, 60, 300};
    private static final String[] MARGENES_TXT = {"Siempre, en cuanto se sale de la app", "Si han pasado 30 segundos",
            "Si ha pasado 1 minuto", "Si han pasado 5 minutos"};
    private static boolean abierta;

    static final class Fila {
        String app, nombre;
        Drawable icono;
    }

    private Datos datos;
    private byte[] nuevo;
    private List<Fila> todas;
    private final List<Fila> vistas = new ArrayList<>();
    private Set<String> bloqueadas = new HashSet<>();
    private BaseAdapter adaptador;
    private String busca = "";
    private String pantalla = "";
    private boolean eligiendo;
    private final List<Fila> mias = new ArrayList<>();
    private BaseAdapter adaptadorMias;

    static void abrir() {
        abierta = true;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        datos = new Datos(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        decidir();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pantalla.equals("permisos")) decidir(); // Al volver de dar un permiso.
    }

    private void decidir() {
        if (datos.configurado() && !Apps.permisos(this)) {
            // Sin permisos no hay nada que proteger todavía; aquí solo se ven los botones para darlos.
            nuevo = null;
            pantalla = "";
            paso("permisos");
            return;
        }
        VigilanteService.arrancar(this);
        if (datos.configurado() && !abierta) {
            pantalla = "";
            Pinta.poner(this, new View(this));
            startActivity(BloqueoActivity.para(this, getPackageName()));
            return;
        }
        pintar();
    }

    @Override
    protected void onStop() {
        super.onStop();
        abierta = false;
        eligiendo = false;
    }

    private void pintar() {
        if (!BloqueoActivity.hayHuella(this) && !datos.configurado()) paso("huella");
        else if (nuevo != null || !datos.configurado()) paso("codigo");
        else if (!Apps.permisos(this)) paso("permisos");
        else {
            if (eligiendo || datos.bloqueadas().isEmpty()) lista();
            else inicio();
            Actualizador.buscar(this, false);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (pantalla.equals("webs")) {
            eligiendo = true;
            lista();
        } else if (pantalla.equals("lista") && !datos.bloqueadas().isEmpty()) {
            eligiendo = false;
            inicio();
        } else {
            super.onBackPressed();
        }
    }

    // --- Tus apps: desde aquí se abren sin pedir la huella otra vez ---

    private void inicio() {
        bloqueadas = datos.bloqueadas();
        if (pantalla.equals("inicio") && !datos.descansa()) {
            cargar();
            return;
        }
        pantalla = "inicio";
        LinearLayout l = Pinta.columna(this);
        int m = Pinta.dp(this, 20);
        LinearLayout arriba = Pinta.columna(this);
        arriba.setPadding(m, m, m, Pinta.dp(this, 12));
        arriba.addView(Pinta.texto(this, "Tus apps", 26, Pinta.TEXTO, true));
        arriba.addView(Pinta.texto(this, "Toca una para abrirla.", 15, Pinta.SUAVE, false), Pinta.ancho(this, 4));
        l.addView(arriba);

        if (datos.descansa()) {
            LinearLayout d = Pinta.columna(this);
            d.setPadding(m, 0, m, Pinta.dp(this, 12));
            d.addView(Pinta.texto(this, "Candado está desactivado hasta " + finDescanso() + ". Las apps, las webs y los "
                    + "Ajustes se abren sin huella.", 16, Pinta.ERROR, true));
            d.addView(Pinta.boton(this, "Activar ahora", true, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    descansar(0);
                }
            }), Pinta.ancho(this, 10));
            l.addView(d);
        }

        GridView g = new GridView(this);
        g.setNumColumns(GridView.AUTO_FIT);
        g.setColumnWidth(Pinta.dp(this, 84));
        g.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        g.setVerticalSpacing(Pinta.dp(this, 8));
        g.setPadding(Pinta.dp(this, 12), 0, Pinta.dp(this, 12), 0);
        adaptadorMias = new AdaptadorMias();
        g.setAdapter(adaptadorMias);
        g.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> a, View f, int i, long id) {
                if (i < mias.size()) lanzar(mias.get(i).app);
            }
        });
        l.addView(g, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout abajo = Pinta.columna(this);
        abajo.setPadding(m, Pinta.dp(this, 8), m, m);
        abajo.addView(Pinta.boton(this, "Elegir apps y opciones", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eligiendo = true;
                lista();
            }
        }), Pinta.ancho(this, 0));
        if (!datos.descansa()) {
            abajo.addView(Pinta.boton(this, "Desactivar un rato", false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    elegirDescanso();
                }
            }), Pinta.ancho(this, 10));
        }
        abajo.addView(Pinta.boton(this, "Ocultarlas del escritorio", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ayudaOcultar();
            }
        }), Pinta.ancho(this, 10));
        l.addView(abajo);
        Pinta.poner(this, l);
        filtrar();
        cargar();
    }

    private static final long MINUTO = 60000;
    private static final long[] RATOS = {5 * MINUTO, 15 * MINUTO, 30 * MINUTO, 60 * MINUTO, 180 * MINUTO, 1440 * MINUTO};
    private static final String[] RATOS_TXT = {"5 minutos", "15 minutos", "30 minutos", "1 hora", "3 horas", "1 día"};

    private void elegirDescanso() {
        new AlertDialog.Builder(this).setTitle("¿Cuánto tiempo lo desactivo?")
                .setItems(RATOS_TXT, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int i) {
                        descansar(RATOS[i]);
                    }
                }).setNegativeButton("Cancelar", null).show();
    }

    /** Desactiva el candado ese tiempo; con 0 lo vuelve a activar. */
    private void descansar(long ms) {
        datos.descansar(ms);
        if (ms == 0) VigilanteService.REGLAS.cerrarTodo();
        WebService.refrescar();
        Toast.makeText(this, ms == 0 ? "Candado activado" : "Desactivado hasta " + finDescanso(), Toast.LENGTH_LONG).show();
        boolean enLista = pantalla.equals("lista");
        pantalla = "";
        if (enLista) lista();
        else inicio();
    }

    private String finDescanso() {
        java.util.Date f = new java.util.Date(datos.finDescanso());
        String h = android.text.format.DateFormat.getTimeFormat(this).format(f);
        return android.text.format.DateUtils.isToday(f.getTime()) ? "las " + h : "mañana a las " + h;
    }

    private void lanzar(String app) {
        Intent i = getPackageManager().getLaunchIntentForPackage(app);
        if (i == null) {
            Toast.makeText(this, "Esta app no se puede abrir", Toast.LENGTH_LONG).show();
            return;
        }
        // Ya se ha puesto la huella para entrar en Candado.
        VigilanteService.REGLAS.abrir(app);
        abrir(i);
    }

    private void ayudaOcultar() {
        new AlertDialog.Builder(this).setTitle("Ocultarlas del escritorio")
                .setMessage("Esto lo hace el propio Samsung:\n\n"
                        + "1. Mantén el dedo en un hueco vacío de la pantalla de inicio.\n"
                        + "2. Toca «Ajustes».\n"
                        + "3. Entra en «Ocultar aplicaciones en pantallas Inicio y Aplicaciones».\n"
                        + "4. Marca las mismas apps que ves aquí y confirma con el botón de abajo («Listo» u «OK»).\n\n"
                        + "Siguen instaladas y se abren desde Candado. No ocultes Candado.")
                .setPositiveButton("Ir a la pantalla de inicio", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int i) {
                        abrir(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    }
                }).setNegativeButton("Cerrar", null).show();
    }

    private final class AdaptadorMias extends BaseAdapter {
        @Override
        public int getCount() {
            return mias.size();
        }

        @Override
        public Object getItem(int i) {
            return mias.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View v, ViewGroup p) {
            MainActivity c = MainActivity.this;
            LinearLayout f = (LinearLayout) v;
            if (f == null) {
                f = Pinta.columna(c);
                f.setGravity(Gravity.CENTER_HORIZONTAL);
                f.setPadding(Pinta.dp(c, 4), Pinta.dp(c, 10), Pinta.dp(c, 4), Pinta.dp(c, 10));
                f.addView(new ImageView(c), new LinearLayout.LayoutParams(Pinta.dp(c, 56), Pinta.dp(c, 56)));
                TextView t = Pinta.texto(c, "", 13, Pinta.TEXTO, false);
                t.setGravity(Gravity.CENTER);
                t.setLines(2);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                f.addView(t, Pinta.ancho(c, 6));
            }
            Fila x = mias.get(i);
            ((ImageView) f.getChildAt(0)).setImageDrawable(x.icono);
            ((TextView) f.getChildAt(1)).setText(x.nombre);
            return f;
        }
    }

    // --- Primeros pasos ---

    private void paso(String cual) {
        if (pantalla.equals(cual)) return;
        pantalla = cual;
        LinearLayout l = Pinta.columna(this);
        int m = Pinta.dp(this, 24);
        l.setPadding(m, m, m, m);
        if (cual.equals("huella")) pasoHuella(l);
        else if (cual.equals("codigo")) pasoCodigo(l);
        else pasoPermisos(l);
        ScrollView s = new ScrollView(this);
        s.addView(l);
        Pinta.poner(this, s);
    }

    private void cabecera(LinearLayout l, String titulo, String texto) {
        l.addView(Pinta.texto(this, titulo, 26, Pinta.TEXTO, true));
        l.addView(Pinta.texto(this, texto, 16, Pinta.SUAVE, false), Pinta.ancho(this, 10));
    }

    private void pasoHuella(LinearLayout l) {
        cabecera(l, "Primero, tu huella", "Este móvil no tiene ninguna huella guardada. Añádela en Ajustes, "
                + "«Seguridad y privacidad», y vuelve aquí.");
        l.addView(Pinta.boton(this, "Abrir los ajustes de seguridad", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                abrir(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            }
        }), Pinta.ancho(this, 24));
    }

    private void pasoCodigo(LinearLayout l) {
        if (nuevo == null) nuevo = Totp.nuevoSecreto();
        final String enlace = Totp.enlace(nuevo, android.os.Build.MODEL);
        cabecera(l, "Tu código de respaldo", "Si la huella falla " + Datos.MAX_HUELLA + " veces, solo se entrará con el "
                + "código de Microsoft Authenticator o Google Authenticator.\n\nLo más seguro es guardarlo en otro móvil "
                + "de casa: abre allí la app, elige añadir una cuenta («Otra» en la de Microsoft) y lee este QR.");
        LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(Pinta.dp(this, 260), Pinta.dp(this, 260));
        q.gravity = Gravity.CENTER_HORIZONTAL;
        q.topMargin = Pinta.dp(this, 20);
        l.addView(new QrView(this, enlace), q);
        l.addView(Pinta.boton(this, "Guardarlo también en este móvil", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                abrir(new Intent(Intent.ACTION_VIEW, Uri.parse(enlace)));
            }
        }), Pinta.ancho(this, 20));
        String clave = Totp.base32(nuevo).replaceAll("(.{4})(?!$)", "$1 ");
        TextView t = Pinta.texto(this, "Clave para escribirla a mano:\n" + clave, 15, Pinta.SUAVE, false);
        t.setTextIsSelectable(true);
        l.addView(t, Pinta.ancho(this, 16));
        l.addView(Pinta.texto(this, "Escribe ahora el código de 6 cifras que sale en esa app:", 16, Pinta.TEXTO, true),
                Pinta.ancho(this, 24));
        final EditText e = Pinta.campo(this, "Código de 6 cifras");
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        l.addView(e, Pinta.ancho(this, 10));
        final TextView aviso = Pinta.texto(this, "", 15, Pinta.ERROR, false);
        l.addView(aviso, Pinta.ancho(this, 8));
        l.addView(Pinta.boton(this, "Comprobar y guardar", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long p = Totp.comprobar(nuevo, e.getText().toString().replace(" ", ""), System.currentTimeMillis(), 0);
                if (p < 0) {
                    aviso.setText("Ese código no vale. Comprueba que los dos móviles tengan la hora automática.");
                    return;
                }
                try {
                    datos.guardarSecreto(nuevo, p);
                } catch (Exception x) {
                    aviso.setText("El móvil no ha dejado guardar la clave: " + x.getMessage());
                    return;
                }
                nuevo = null;
                abierta = true;
                pintar();
            }
        }), Pinta.ancho(this, 8));
        if (datos.configurado()) {
            l.addView(Pinta.boton(this, "Dejar el que tenía", false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    nuevo = null;
                    pintar();
                }
            }), Pinta.ancho(this, 12));
        }
    }

    private void pasoPermisos(LinearLayout l) {
        cabecera(l, "Activa el candado", "Faltan estos permisos. Candado solo mira qué app se abre: no lee la pantalla "
                + "ni lo que escribes, y no manda nada a nadie.");
        Uri yo = Uri.fromParts("package", getPackageName(), null);
        permiso(l, "1. Datos de uso", "Para saber qué app se abre. Busca «Candado» en la lista y actívalo.",
                Apps.usoPermitido(this), new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        permiso(l, "2. Aparecer encima", "Para tapar la app hasta que pongas la huella. Busca «Candado» y actívalo.",
                Apps.encimaPermitido(this), new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, yo));
        permiso(l, "3. Batería sin límite", "Para que el móvil no lo apague. Pulsa «Permitir».",
                Apps.bateriaPermitida(this), new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, yo));
        l.addView(Pinta.texto(this, "¿Sale «Ajuste restringido» o no se puede tocar?", 18, Pinta.TEXTO, true),
                Pinta.ancho(this, 32));
        l.addView(Pinta.texto(this, "Es normal en apps instaladas fuera de Play Store. Abre la ficha de la app, toca los "
                + "tres puntos de arriba y elige «Permitir ajustes restringidos». Después vuelve aquí y repite el paso.",
                16, Pinta.SUAVE, false), Pinta.ancho(this, 8));
        l.addView(Pinta.boton(this, "Abrir la ficha de la app", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
            }
        }), Pinta.ancho(this, 16));
    }

    private void permiso(LinearLayout l, String titulo, String texto, boolean dado, final Intent i) {
        l.addView(Pinta.texto(this, titulo, 18, Pinta.TEXTO, true), Pinta.ancho(this, 26));
        l.addView(Pinta.texto(this, dado ? "✓ Hecho" : texto, 16, dado ? Pinta.ACENTO : Pinta.SUAVE, false),
                Pinta.ancho(this, 4));
        if (dado) return;
        l.addView(Pinta.boton(this, "Activar", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                abrir(i);
            }
        }), Pinta.ancho(this, 12));
    }

    private void abrir(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No hay ninguna app instalada para abrir esto", Toast.LENGTH_LONG).show();
        }
    }

    // --- Lista de apps ---

    private void lista() {
        bloqueadas = datos.bloqueadas();
        if (pantalla.equals("lista")) {
            cargar();
            return;
        }
        pantalla = "lista";
        eligiendo = true;
        busca = "";
        LinearLayout l = Pinta.columna(this);
        int m = Pinta.dp(this, 20);
        LinearLayout arriba = Pinta.columna(this);
        arriba.setPadding(m, m, m, Pinta.dp(this, 12));
        arriba.addView(Pinta.texto(this, "Candado", 26, Pinta.TEXTO, true));
        arriba.addView(Pinta.boton(this, "Ver tus apps", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (datos.bloqueadas().isEmpty()) {
                    Toast.makeText(MainActivity.this, "Marca primero alguna app", Toast.LENGTH_LONG).show();
                    return;
                }
                eligiendo = false;
                inicio();
            }
        }), Pinta.ancho(this, 12));
        EditText b = Pinta.campo(this, "Buscar una app");
        b.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {
            }

            @Override
            public void onTextChanged(CharSequence s, int x, int y, int z) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                busca = simple(e.toString());
                filtrar();
            }
        });
        arriba.addView(b, Pinta.ancho(this, 14));
        l.addView(arriba);

        final ListView v = new ListView(this);
        v.setDivider(null);
        v.setSelector(android.R.color.transparent);
        v.addHeaderView(opciones(), null, false);
        adaptador = new Adaptador();
        v.setAdapter(adaptador);
        v.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> a, View f, int i, long id) {
                int n = i - v.getHeaderViewsCount();
                if (n < 0 || n >= vistas.size()) return;
                String app = vistas.get(n).app;
                boolean si = !bloqueadas.contains(app);
                datos.bloquear(app, si);
                if (si) bloqueadas.add(app);
                else bloqueadas.remove(app);
                adaptador.notifyDataSetChanged();
            }
        });
        l.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        l.setFocusableInTouchMode(true); // Para que el teclado no salga solo.
        Pinta.poner(this, l);
        cargar();
    }

    private View opciones() {
        LinearLayout l = Pinta.columna(this);
        int m = Pinta.dp(this, 20);
        l.setPadding(m, 0, m, Pinta.dp(this, 8));

        final boolean parado = datos.descansa();
        l.addView(opcion(parado ? "Desactivado hasta " + finDescanso() : "Desactivar un rato", parado
                ? "Toca para activarlo ahora." : "Elige de 5 minutos a 1 día. Después se activa solo.", null,
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (parado) descansar(0);
                else elegirDescanso();
            }
        }));

        final Switch s = new Switch(this);
        s.setChecked(datos.proteger());
        s.setClickable(false);
        s.setFocusable(false);
        l.addView(opcion("Proteger el candado", "Pide la huella también en Ajustes, en las tiendas de apps y al instalar "
                + "o desinstalar. Sin esto, cualquiera podría quitarlo.", s, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                datos.proteger(!datos.proteger());
                s.setChecked(datos.proteger());
            }
        }));

        final TextView cada = Pinta.texto(this, "", 15, Pinta.SUAVE, false);
        cada.setText(MARGENES_TXT[margen()]);
        l.addView(opcion("Volver a pedir la huella", cada, null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Volver a pedir la huella")
                        .setSingleChoiceItems(MARGENES_TXT, margen(), new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int i) {
                                datos.margen(MARGENES[i]);
                                cada.setText(MARGENES_TXT[i]);
                                d.dismiss();
                            }
                        }).show();
            }
        }));

        int n = datos.webs().size();
        l.addView(opcion("Páginas web", n == 0 ? "Pide la huella para abrir webs como Family Link o Nintendo."
                : (n == 1 ? "1 web bloqueada." : n + " webs bloqueadas.") + (WebService.permitida(this) ? ""
                : " El filtro está apagado: entra para activarlo."), null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                webs();
            }
        }));

        l.addView(opcion("Cambiar el código de respaldo", "Crea un QR nuevo para el Authenticator. El anterior deja de valer.",
                null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                nuevo = Totp.nuevoSecreto();
                pintar();
            }
        }));
        l.addView(opcion("Versión " + Actualizador.instalada(this), "Se actualiza sola al abrirla. Toca para buscar ahora.",
                null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Actualizador.buscar(MainActivity.this, true);
            }
        }));
        l.addView(Pinta.texto(this, "Elige las apps que piden huella", 18, Pinta.TEXTO, true), Pinta.ancho(this, 20));
        l.addView(Pinta.texto(this, "No salen el teléfono, el teclado ni las apps Authenticator, para que siempre puedas "
                + "llamar y ver el código.", 14, Pinta.SUAVE, false), Pinta.ancho(this, 4));
        return l;
    }

    // --- Páginas web ---

    private static final String[][] CONOCIDAS = {
            {"Family Link", "familylink.google.com", "families.google.com"},
            {"Nintendo", "nintendo.com"}};

    private void webs() {
        pantalla = "webs";
        final Set<String> w = datos.webs();
        LinearLayout l = Pinta.columna(this);
        int m = Pinta.dp(this, 24);
        l.setPadding(m, m, m, m);
        cabecera(l, "Páginas web", "Al abrir una de estas webs en el navegador se pide la huella. Se abren todas durante "
                + "10 minutos o hasta que se apague la pantalla.");
        if (!w.isEmpty() && !WebService.permitida(this)) {
            l.addView(Pinta.texto(this, "El filtro está apagado. Android lo llama «VPN», pero no sale del móvil: solo "
                    + "mira qué web piden los navegadores.", 16, Pinta.ERROR, false), Pinta.ancho(this, 18));
            l.addView(Pinta.boton(this, "Activar el filtro", true, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activarWebs();
                }
            }), Pinta.ancho(this, 12));
        }
        if (WebService.dnsPrivado(this)) {
            l.addView(Pinta.texto(this, "Este móvil tiene un DNS privado y el filtro no funcionará. Ponlo en "
                    + "«Automático»: Ajustes > Conexiones > Más ajustes de conexión > DNS privado.", 16, Pinta.ERROR, false),
                    Pinta.ancho(this, 18));
        }
        LinearLayout t = Pinta.columna(this);
        l.addView(t, Pinta.ancho(this, 22));
        final Set<String> otras = new java.util.TreeSet<>(w);
        for (final String[] c : CONOCIDAS) {
            final List<String> dirs = java.util.Arrays.asList(c).subList(1, c.length);
            final boolean puesta = w.containsAll(dirs);
            otras.removeAll(dirs);
            Switch s = new Switch(this);
            s.setChecked(puesta);
            s.setClickable(false);
            s.setFocusable(false);
            t.addView(opcion(c[0], android.text.TextUtils.join(", ", dirs), s, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (puesta) w.removeAll(dirs);
                    else w.addAll(dirs);
                    guardarWebs(w);
                }
            }));
        }
        for (final String d : otras) {
            t.addView(opcion(d, "Toca para quitarla", null, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    w.remove(d);
                    guardarWebs(w);
                }
            }));
        }
        final EditText e = Pinta.campo(this, "Otra web, por ejemplo tiktok.com");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        l.addView(e, Pinta.ancho(this, 10));
        l.addView(Pinta.boton(this, "Añadir", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String d = Dns.limpiar(e.getText().toString());
                if (d == null) {
                    Toast.makeText(MainActivity.this, "Escribe una web, por ejemplo tiktok.com", Toast.LENGTH_LONG).show();
                    return;
                }
                w.add(d);
                guardarWebs(w);
            }
        }), Pinta.ancho(this, 10));
        l.addView(Pinta.boton(this, "Volver", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eligiendo = true;
                lista();
            }
        }), Pinta.ancho(this, 12));
        l.setFocusableInTouchMode(true);
        ScrollView s = new ScrollView(this);
        s.addView(l);
        Pinta.poner(this, s);
    }

    private void guardarWebs(Set<String> w) {
        datos.webs(w);
        WebService.actualizar(this);
        if (!w.isEmpty() && !WebService.permitida(this)) activarWebs();
        webs();
    }

    private void activarWebs() {
        Intent i = android.net.VpnService.prepare(this);
        if (i == null) {
            WebService.actualizar(this);
            return;
        }
        VigilanteService.REGLAS.abrir(Apps.VPN); // Es Candado quien abre esa ventana: no hay que taparla.
        try {
            startActivityForResult(i, 1);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Este móvil no permite el filtro de webs", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int que, int r, Intent i) {
        super.onActivityResult(que, r, i);
        if (que != 1) return;
        VigilanteService.REGLAS.cerrar(Apps.VPN);
        WebService.actualizar(this);
        if (pantalla.equals("webs")) webs();
    }

    private int margen() {
        for (int i = 0; i < MARGENES.length; i++) if (MARGENES[i] == datos.margen()) return i;
        return 0;
    }

    private View opcion(String titulo, String texto, View derecha, View.OnClickListener al) {
        return opcion(titulo, Pinta.texto(this, texto, 15, Pinta.SUAVE, false), derecha, al);
    }

    private View opcion(String titulo, TextView texto, View derecha, View.OnClickListener al) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        int m = Pinta.dp(this, 16);
        f.setPadding(m, m, m, m);
        f.setBackground(Pinta.caja(this, Pinta.TARJETA, 18));
        LinearLayout t = Pinta.columna(this);
        t.addView(Pinta.texto(this, titulo, 17, Pinta.TEXTO, true));
        t.addView(texto, Pinta.ancho(this, 2));
        f.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (derecha != null) f.addView(derecha);
        f.setOnClickListener(al);
        LinearLayout.LayoutParams p = Pinta.ancho(this, 0);
        p.bottomMargin = Pinta.dp(this, 10);
        f.setLayoutParams(p);
        return f;
    }

    private void cargar() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Fila> l = new ArrayList<>();
                PackageManager pm = getPackageManager();
                Set<String> fuera = Apps.intocables(MainActivity.this);
                for (ResolveInfo r : Apps.conIcono(MainActivity.this)) {
                    String app = r.activityInfo.packageName;
                    if (Apps.sensible(app) || !fuera.add(app)) continue;
                    Fila f = new Fila();
                    f.app = app;
                    f.nombre = Apps.nombre(MainActivity.this, app).toString();
                    f.icono = r.activityInfo.applicationInfo.loadIcon(pm);
                    l.add(f);
                }
                final Collator c = Collator.getInstance();
                final Set<String> antes = datos.bloqueadas();
                Collections.sort(l, new Comparator<Fila>() {
                    @Override
                    public int compare(Fila a, Fila b) {
                        boolean x = antes.contains(a.app), y = antes.contains(b.app);
                        return x != y ? (x ? -1 : 1) : c.compare(a.nombre, b.nombre);
                    }
                });
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        todas = l;
                        filtrar();
                    }
                });
            }
        }).start();
    }

    private void filtrar() {
        if (todas == null) return;
        mias.clear();
        for (Fila f : todas) if (bloqueadas.contains(f.app)) mias.add(f);
        if (adaptadorMias != null) adaptadorMias.notifyDataSetChanged();
        if (adaptador == null) return;
        vistas.clear();
        for (Fila f : todas) if (simple(f.nombre).contains(busca)) vistas.add(f);
        adaptador.notifyDataSetChanged();
    }

    private static String simple(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT).trim();
    }

    private final class Adaptador extends BaseAdapter {
        @Override
        public int getCount() {
            return vistas.size();
        }

        @Override
        public Object getItem(int i) {
            return vistas.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View v, ViewGroup p) {
            MainActivity c = MainActivity.this;
            LinearLayout f = (LinearLayout) v;
            if (f == null) {
                f = new LinearLayout(c);
                f.setGravity(Gravity.CENTER_VERTICAL);
                f.setMinimumHeight(Pinta.dp(c, 64));
                f.setPadding(Pinta.dp(c, 24), Pinta.dp(c, 8), Pinta.dp(c, 36), Pinta.dp(c, 8));
                f.addView(new ImageView(c), new LinearLayout.LayoutParams(Pinta.dp(c, 40), Pinta.dp(c, 40)));
                LinearLayout.LayoutParams t = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                t.leftMargin = Pinta.dp(c, 16);
                t.rightMargin = Pinta.dp(c, 12);
                f.addView(Pinta.texto(c, "", 17, Pinta.TEXTO, false), t);
                Switch s = new Switch(c);
                s.setClickable(false);
                s.setFocusable(false);
                f.addView(s);
            }
            Fila x = vistas.get(i);
            ((ImageView) f.getChildAt(0)).setImageDrawable(x.icono);
            ((TextView) f.getChildAt(1)).setText(x.nombre);
            ((Switch) f.getChildAt(2)).setChecked(bloqueadas.contains(x.app));
            return f;
        }
    }
}
