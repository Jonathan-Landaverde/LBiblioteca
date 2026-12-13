package com.lecturabeta.app.servicio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;

import com.lecturabeta.app.datos.Almacenamiento;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

/** Guarda portadas reducidas y genera una portada de color cuando el libro no trae una. */
public final class PortadaServicio {

    public static final int ANCHO = 300;

    private PortadaServicio() {
    }

    /** Guarda la portada (reducida) y devuelve su ruta, o null si falla. */
    public static String guardar(String libroId, Bitmap bmp) {
        Bitmap esc = bmp;
        if (bmp.getWidth() > ANCHO) {
            int h = Math.round(bmp.getHeight() * (ANCHO / (float) bmp.getWidth()));
            esc = Bitmap.createScaledBitmap(bmp, ANCHO, Math.max(1, h), true);
        }
        File f = new File(Almacenamiento.dirPortadas(), libroId + ".jpg");
        try (FileOutputStream os = new FileOutputStream(f)) {
            esc.compress(Bitmap.CompressFormat.JPEG, 85, os);
        } catch (IOException e) {
            return null;
        }
        return f.getAbsolutePath();
    }

    /** Portada de color con la inicial del título. */
    public static Bitmap generar(String titulo) {
        int w = ANCHO;
        int h = 450;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        int tono = (titulo.hashCode() & 0x7fffffff) % 360;
        c.drawColor(Color.HSVToColor(new float[]{tono, 0.45f, 0.45f}));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(160);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        String inicial = "?";
        if (!titulo.isEmpty()) {
            inicial = new String(Character.toChars(titulo.codePointAt(0))).toUpperCase(Locale.ROOT);
        }
        c.drawText(inicial, w / 2f, h / 2f + 55, p);
        return bmp;
    }
}
