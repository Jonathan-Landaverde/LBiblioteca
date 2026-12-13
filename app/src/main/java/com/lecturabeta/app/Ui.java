package com.lecturabeta.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.TextView;

/** Colores (los mismos de tu tema oscuro original) y ayudas para construir pantallas. */
final class Ui {

    static final int FONDO = Color.parseColor("#101216");
    static final int SUPERFICIE = Color.parseColor("#181B22");
    static final int ELEVADO = Color.parseColor("#222631");
    static final int TEXTO = Color.parseColor("#E6E9F0");
    static final int TEXTO_SUAVE = Color.parseColor("#9CA3AF");
    static final int ACENTO = Color.parseColor("#22C55E");
    static final int ESTRELLA = Color.parseColor("#FACC15");
    static final int ESTRELLA_VACIA = Color.parseColor("#4B5563");
    static final int CORAZON = Color.parseColor("#EF4444");

    private Ui() {
    }

    static int dp(Context c, int valor) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, valor,
                c.getResources().getDisplayMetrics()));
    }

    static Button boton(Context c, String texto) {
        Button b = new Button(c);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(TEXTO);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        return b;
    }

    static TextView texto(Context c, String t, float sp, int color) {
        TextView tv = new TextView(c);
        tv.setText(t);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        return tv;
    }

    // ------------------------------------------------------ Preferencias

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("lectura_beta", Context.MODE_PRIVATE);
    }

    /** Tema oscuro dentro de los lectores (por defecto activado). */
    static boolean oscuro(Context c) {
        return prefs(c).getBoolean("oscuro", true);
    }

    static void guardarOscuro(Context c, boolean valor) {
        prefs(c).edit().putBoolean("oscuro", valor).apply();
    }
}
