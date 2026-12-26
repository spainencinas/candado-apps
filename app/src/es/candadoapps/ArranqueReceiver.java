package es.candadoapps;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Arranca la vigilancia al encender el móvil, al actualizar la app o si se había parado. */
public final class ArranqueReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        VigilanteService.arrancar(c);
    }
}
