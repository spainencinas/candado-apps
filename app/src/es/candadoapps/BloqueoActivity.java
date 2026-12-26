package es.candadoapps;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import javax.crypto.Cipher;

/** La pantalla que tapa una app hasta que se pone la huella, o el código si ha habido demasiados errores. */
public final class BloqueoActivity extends Activity {
    /** Delante de una dirección, indica que lo bloqueado es una web y no una app. */
    static final String WEB = "web:";
    private static final String APP = "app";
    private static boolean delante;

    private final Handler reloj = new Handler(Looper.getMainLooper());
    private Datos datos;
    private String app = "";
    private ImageView icono;
    private TextView titulo, texto, aviso, usarHuella;
    private EditText codigo;
    private CancellationSignal pidiendo;
    private int turno;
    private boolean preguntado;

    static boolean delante() {
        return delante;
    }

    static Intent para(Context c, String app) {
        return new Intent(c, BloqueoActivity.class).putExtra(APP, app)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        datos = new Datos(this);

        LinearLayout l = Pinta.columna(this);
        l.setGravity(Gravity.CENTER);
        int m = Pinta.dp(this, 28);
        l.setPadding(m, m, m, m);
        icono = new ImageView(this);
        l.addView(icono, new LinearLayout.LayoutParams(Pinta.dp(this, 76), Pinta.dp(this, 76)));
        titulo = Pinta.texto(this, "", 24, Pinta.TEXTO, true);
        titulo.setGravity(Gravity.CENTER);
        l.addView(titulo, Pinta.ancho(this, 20));
        texto = Pinta.texto(this, "", 16, Pinta.SUAVE, false);
        texto.setGravity(Gravity.CENTER);
        l.addView(texto, Pinta.ancho(this, 8));

        codigo = Pinta.campo(this, "Código de 6 cifras");
        codigo.setInputType(InputType.TYPE_CLASS_NUMBER);
        codigo.setGravity(Gravity.CENTER);
        codigo.setTextSize(24);
        codigo.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
        codigo.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int c, int d) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                if (e.length() == 6) probar(e.toString());
            }
        });
        l.addView(codigo, Pinta.ancho(this, 24));
        aviso = Pinta.texto(this, "", 15, Pinta.ERROR, false);
        aviso.setGravity(Gravity.CENTER);
        aviso.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(aviso, Pinta.ancho(this, 12));

        usarHuella = Pinta.boton(this, "Usar la huella", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pedirHuella();
            }
        });
        l.addView(usarHuella, Pinta.ancho(this, 24));
        l.addView(Pinta.boton(this, "Salir", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                salir();
            }
        }), Pinta.ancho(this, 12));

        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.addView(l);
        Pinta.poner(this, s);
        cambiar(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        cambiar(i);
        if (delante) seguir();
    }

    private void cambiar(Intent i) {
        String nueva = i.getStringExtra(APP);
        if (nueva == null) nueva = getPackageName();
        if (nueva.equals(app)) return;
        app = nueva;
        cancelar();
        preguntado = false;
        boolean web = app.startsWith(WEB);
        titulo.setText(web ? app.substring(WEB.length()) : Apps.nombre(this, app));
        try {
            icono.setImageDrawable(getPackageManager().getApplicationIcon(web ? getPackageName() : app));
        } catch (PackageManager.NameNotFoundException e) {
            icono.setImageDrawable(null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        delante = true;
        VigilanteService.destapar();
        seguir();
    }

    @Override
    protected void onPause() {
        delante = false;
        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        cancelar();
        preguntado = false;
        codigo.setText("");
        aviso.setText("");
        reloj.removeCallbacksAndMessages(null);
    }

    @Override
    protected void onDestroy() {
        reloj.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void seguir() {
        if (getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            // El móvil aún está bloqueado: se espera a que lo desbloqueen.
            reloj.removeCallbacksAndMessages(null);
            reloj.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (delante) seguir();
                }
            }, 400);
            return;
        }
        mostrar();
        if (!datos.pideCodigo() && !preguntado) pedirHuella();
    }

    private void mostrar() {
        boolean c = datos.pideCodigo();
        codigo.setVisibility(c ? View.VISIBLE : View.GONE);
        usarHuella.setVisibility(c ? View.GONE : View.VISIBLE);
        texto.setText(c ? "La huella está desactivada. Escribe el código de tu app Authenticator (cuenta «Candado»)."
                : "Pon la huella para entrar.");
        if (c) contarEspera();
    }

    private void contarEspera() {
        long ms = datos.esperaMs();
        codigo.setEnabled(ms == 0);
        if (ms == 0) {
            if (aviso.getText().toString().startsWith("Demasiados")) aviso.setText("");
            codigo.requestFocus();
            getSystemService(InputMethodManager.class).showSoftInput(codigo, 0);
            return;
        }
        long s = (ms + 999) / 1000;
        aviso.setText("Demasiados códigos malos. Espera " + (s >= 60 ? s / 60 + " min " + s % 60 + " s" : s + " s"));
        reloj.postDelayed(new Runnable() {
            @Override
            public void run() {
                contarEspera();
            }
        }, 1000);
    }

    private void probar(String c) {
        if (!datos.pideCodigo()) return;
        if (datos.probarCodigo(c)) {
            datos.olvidarLlaveHuella(); // Se crea otra con las huellas que haya ahora.
            abrir();
            return;
        }
        codigo.setText("");
        aviso.setText("Ese código no vale. Mira que la hora del móvil esté bien y espera al siguiente.");
        contarEspera();
    }

    private void aCodigo(String motivo) {
        datos.exigirCodigo();
        cancelar();
        aviso.setText(motivo);
        mostrar();
    }

    private void pedirHuella() {
        if (pidiendo != null || datos.pideCodigo()) return;
        preguntado = true;
        Cipher llave;
        try {
            if (!hayHuella()) {
                aCodigo("Este móvil no tiene ninguna huella que se pueda usar.");
                return;
            }
            llave = datos.llaveHuella();
        } catch (KeyPermanentlyInvalidatedException e) {
            aCodigo("Han cambiado las huellas guardadas en el móvil.");
            return;
        }
        aviso.setText("");
        final int mio = ++turno;
        final CancellationSignal senal = new CancellationSignal();
        pidiendo = senal;
        BiometricPrompt.Builder b = new BiometricPrompt.Builder(this).setTitle(titulo.getText())
                .setDescription("Pon la huella para entrar")
                .setNegativeButton("Salir", getMainExecutor(), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int i) {
                        salir();
                    }
                });
        if (Build.VERSION.SDK_INT >= 29) b.setConfirmationRequired(false);
        if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG);
        BiometricPrompt.AuthenticationCallback r = new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult x) {
                if (mio != turno) return;
                pidiendo = null;
                datos.huellaBuena();
                abrir();
            }

            @Override
            public void onAuthenticationFailed() {
                // Se cuenta aunque el aviso ya se esté cerrando.
                if (datos.falloHuella() && mio == turno) aCodigo("Demasiadas huellas malas.");
            }

            @Override
            public void onAuthenticationError(int e, CharSequence t) {
                if (mio != turno) return;
                pidiendo = null;
                if (e == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT && !datos.hayFallosHuella()) {
                    // El lector sigue en pausa por errores de antes (por ejemplo, ya resueltos con el código).
                    aviso.setText("El lector de huellas está en pausa. Espera 30 segundos y vuelve a probar.");
                } else if (e == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT
                        || e == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT) {
                    aCodigo("Demasiadas huellas malas.");
                } else if (e == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS
                        || e == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT) {
                    aCodigo("Este móvil no tiene ninguna huella que se pueda usar.");
                } else if (e != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                        && e != BiometricPrompt.BIOMETRIC_ERROR_CANCELED && t != null) {
                    aviso.setText(t);
                }
            }
        };
        if (llave != null) {
            b.build().authenticate(new BiometricPrompt.CryptoObject(llave), senal, getMainExecutor(), r);
        } else {
            b.build().authenticate(senal, getMainExecutor(), r);
        }
    }

    private boolean hayHuella() {
        return hayHuella(this);
    }

    @SuppressWarnings("deprecation")
    static boolean hayHuella(Context c) {
        if (Build.VERSION.SDK_INT >= 30) {
            int r = c.getSystemService(BiometricManager.class)
                    .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG);
            // Un fallo pasajero del lector no es lo mismo que no tener huella.
            return r != BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED && r != BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE;
        }
        android.hardware.fingerprint.FingerprintManager f =
                c.getSystemService(android.hardware.fingerprint.FingerprintManager.class);
        return f != null && f.isHardwareDetected() && f.hasEnrolledFingerprints();
    }

    private void cancelar() {
        turno++;
        if (pidiendo != null) {
            CancellationSignal s = pidiendo;
            pidiendo = null;
            s.cancel();
        }
    }

    private void abrir() {
        if (app.equals(getPackageName())) MainActivity.abrir();
        else if (app.startsWith(WEB)) {
            WebService.abrir();
            android.widget.Toast.makeText(getApplicationContext(),
                    "Webs abiertas 10 minutos. Recarga la página.", android.widget.Toast.LENGTH_LONG).show();
        } else VigilanteService.REGLAS.abrir(app);
        finishAndRemoveTask();
        overridePendingTransition(0, 0);
    }

    private void salir() {
        cancelar();
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        salir();
    }
}
