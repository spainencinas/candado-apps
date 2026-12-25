package es.candadoapps;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

final class QrView extends View {
    private final boolean[][] q;
    private final Paint negro = new Paint();

    QrView(Context c, String texto) {
        super(c);
        q = Qr.crear(texto);
        negro.setColor(Color.BLACK);
        setContentDescription("Código QR para la app Authenticator");
    }

    @Override
    protected void onMeasure(int w, int h) {
        int l = Math.min(MeasureSpec.getSize(w), Pinta.dp(getContext(), 260));
        setMeasuredDimension(l, l);
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(Color.WHITE);
        int p = getWidth() / (Qr.LADO + 8), o = (getWidth() - p * Qr.LADO) / 2;
        for (int f = 0; f < Qr.LADO; f++) {
            for (int k = 0; k < Qr.LADO; k++) {
                if (q[f][k]) c.drawRect(o + k * p, o + f * p, o + (k + 1) * p, o + (f + 1) * p, negro);
            }
        }
    }
}
