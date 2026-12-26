package es.candadoapps;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Qué es cada app del móvil: pantalla de inicio, teclado, Ajustes... */
final class Apps {
    /** La ventana de Android desde la que se puede desconectar el filtro de webs. */
    static final String VPN = "com.android.vpndialogs";
    static final Set<String> AUTENTICADORES = new HashSet<>(Arrays.asList(
            "com.azure.authenticator", "com.google.android.apps.authenticator2"));
    /** Sitios desde los que se puede desactivar o desinstalar el candado. */
    private static final Set<String> SENSIBLES = new HashSet<>(Arrays.asList(
            "com.android.settings", "com.samsung.accessibility", VPN,
            "com.google.android.packageinstaller", "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.android.vending", "com.sec.android.app.samsungapps"));

    private Apps() {
    }

    static boolean sensible(String app) {
        return SENSIBLES.contains(app);
    }

    static void dejarInstalador() {
        for (String s : SENSIBLES) if (s.endsWith("packageinstaller")) VigilanteService.REGLAS.abrir(s);
    }

    static Set<String> inicios(Context c) {
        Set<String> s = new HashSet<>();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(i, 0)) s.add(r.activityInfo.packageName);
        // Ajustes se declara como pantalla de inicio de emergencia, pero no lo es.
        s.removeAll(SENSIBLES);
        return s;
    }

    static Set<String> teclados(Context c) {
        Set<String> s = new HashSet<>();
        InputMethodManager m = c.getSystemService(InputMethodManager.class);
        for (InputMethodInfo i : m.getEnabledInputMethodList()) s.add(i.getPackageName());
        return s;
    }

    /** Las que nunca se bloquean: sin ellas no se podría usar el móvil, llamar o entrar con el código. */
    static Set<String> intocables(Context c) {
        Set<String> s = inicios(c);
        s.addAll(teclados(c));
        s.addAll(AUTENTICADORES);
        s.add(c.getPackageName());
        s.add("com.android.systemui");
        s.add("android");
        TelecomManager t = c.getSystemService(TelecomManager.class);
        if (t != null && t.getDefaultDialerPackage() != null) s.add(t.getDefaultDialerPackage());
        s.add("com.samsung.android.incallui");
        return s;
    }

    /** Las apps con las que se pueden abrir webs, más la de Google, que tiene su propio navegador dentro. */
    static Set<String> navegadores(Context c) {
        Set<String> s = new HashSet<>();
        PackageManager pm = c.getPackageManager();
        for (String u : new String[]{"https://ejemplo.invalid", "http://ejemplo.invalid"}) {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE);
            for (ResolveInfo r : pm.queryIntentActivities(i, PackageManager.MATCH_ALL)) s.add(r.activityInfo.packageName);
        }
        for (String x : new String[]{"com.android.chrome", "com.sec.android.app.sbrowser",
                "com.google.android.googlequicksearchbox"}) {
            if (pm.getLaunchIntentForPackage(x) != null) s.add(x);
        }
        s.remove(c.getPackageName());
        return s;
    }

    static List<ResolveInfo> conIcono(Context c) {
        return c.getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
    }

    static CharSequence nombre(Context c, String app) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(app, 0));
        } catch (PackageManager.NameNotFoundException e) {
            return "Esta app";
        }
    }

    @SuppressWarnings("deprecation")
    static boolean usoPermitido(Context c) {
        return c.getSystemService(AppOpsManager.class).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    static boolean encimaPermitido(Context c) {
        return Settings.canDrawOverlays(c);
    }

    static boolean bateriaPermitida(Context c) {
        return c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName());
    }

    static boolean permisos(Context c) {
        return usoPermitido(c) && encimaPermitido(c) && bateriaPermitida(c);
    }
}
