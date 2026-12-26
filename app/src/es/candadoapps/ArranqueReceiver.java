package es.candadoapps;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Arranca la vigilancia al encender el móvil, al actualizar la app o si se había parado. */
public final class ArranqueReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        VigilanteService.arrancar(c);
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()) && new Datos(c).recienActualizada()) {
            try {
                c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                // Android no deja abrirla ahora; la abrirá el usuario.
            }
        }
    }
}
