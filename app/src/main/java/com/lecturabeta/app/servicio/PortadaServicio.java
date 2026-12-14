package com.lecturabeta.app.servicio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import com.lecturabeta.app.datos.Almacenamiento;
import com.lecturabeta.app.modelo.TipoFormato;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Qué hace:
 * Servicio utilitario que guarda en disco las portadas extraídas de los libros o dibuja portadas
 * oscuras estilizadas (idénticas a la versión de escritorio) cuando un libro no tiene imagen propia.
 *
 * Qué necesita para funcionar:
 * - Clases gráficas nativas de Android ({@link Bitmap}, {@link Canvas}, {@link Paint}).
 * - {@link Almacenamiento#dirPortadas()} para saber en qué carpeta guardar los archivos {@code .jpg}.
 * - El enumerado {@link TipoFormato} para mostrar la etiqueta "PDF" o "EPUB" en la portada generada.
 */
public final class PortadaServicio {

    public static final int ANCHO = 300;
    public static final int ALTO = 450;

    /**
     * Qué hace:
     * Constructor privado vacío para evitar que se creen instancias de esta clase utilitaria.
     *
     * Qué necesita para funcionar:
     * No recibe parámetros ni recursos externos.
     */
    private PortadaServicio() {
    }

    /**
     * Qué hace:
     * Reduce el tamaño de una imagen de portada si es más ancha que {@link #ANCHO} (300 px) y la
     * guarda comprimida en formato JPEG dentro de la carpeta de portadas de la app.
     *
     * Qué necesita para funcionar:
     * - {@code libroId}: identificador único del libro (se usa como nombre del archivo {@code <id>.jpg}).
     * - {@code bmp}: imagen {@link Bitmap} de la portada a guardar.
     */
    public static String guardar(String libroId, Bitmap bmp) {
        if (bmp == null) {
            return null;
        }
        // Si la imagen es más grande que 300 px de ancho, la escala proporcionalmente para ahorrar espacio
        Bitmap esc = bmp;
        if (bmp.getWidth() > ANCHO) {
            int h = Math.max(1, Math.round(bmp.getHeight() * (ANCHO / (float) bmp.getWidth())));
            esc = Bitmap.createScaledBitmap(bmp, ANCHO, h, true);
        }
        File f = new File(Almacenamiento.dirPortadas(), libroId + ".jpg");
        try (FileOutputStream os = new FileOutputStream(f)) {
            esc.compress(Bitmap.CompressFormat.JPEG, 88, os);
        } catch (IOException e) {
            return null;
        }
        return f.getAbsolutePath();
    }

    /**
     * Qué hace:
     * Dibuja desde cero una portada minimalista oscura (300x450 px) con un color de acento elegido
     * según el título, una insignia con el formato, el título ajustado en varias líneas y el autor.
     *
     * Qué necesita para funcionar:
     * - {@code titulo}: título del libro a mostrar en la portada.
     * - {@code autor}: nombre del autor a mostrar en la parte inferior.
     * - {@code formato}: formato del libro ({@link TipoFormato#PDF} o {@link TipoFormato#EPUB}).
     */
    public static Bitmap generar(String titulo, String autor, TipoFormato formato) {
        Bitmap bmp = Bitmap.createBitmap(ANCHO, ALTO, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Elige un color de acento fijo a partir del hash del título (siempre el mismo color para el mismo libro)
        int[] acentos = {
            Color.rgb(34, 197, 94),
            Color.rgb(59, 130, 246),
            Color.rgb(139, 92, 246),
            Color.rgb(234, 179, 8),
            Color.rgb(239, 68, 68)
        };
        int hash = Math.abs((titulo != null ? titulo : "Libro").hashCode());
        int acento = acentos[hash % acentos.length];

        // 1. Fondo con degradado oscuro en diagonal
        p.setShader(new LinearGradient(0, 0, ANCHO, ALTO,
                Color.rgb(24, 28, 38), Color.rgb(14, 16, 22), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, ANCHO, ALTO, p);
        p.setShader(null);

        // 2. Franja vertical de color (lomo) en el borde izquierdo
        p.setColor(acento);
        c.drawRect(0, 0, 12, ALTO, p);

        // 3. Borde interior semitransparente decorativo
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(Color.argb(32, 255, 255, 255));
        c.drawRect(22, 20, ANCHO - 20, ALTO - 20, p);
        p.setStyle(Paint.Style.FILL);

        // 4. Etiqueta redondeada arriba a la izquierda con el formato ("PDF", "EPUB" o "LIBRO")
        String tag = formato != null ? formato.name() : "LIBRO";
        p.setColor(Color.argb(45, Color.red(acento), Color.green(acento), Color.blue(acento)));
        c.drawRoundRect(new RectF(34, 34, 108, 60), 12, 12, p);
        p.setColor(acento);
        p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        p.setTextSize(13f);
        c.drawText(tag, 49, 52, p);

        // 5. Título del libro dividido en un máximo de 6 líneas (agrega "..." si no cabe completo)
        p.setColor(Color.rgb(235, 238, 245));
        p.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        p.setTextSize(24f);
        List<String> lineas = envolver(titulo != null ? titulo : "Sin título", p, ANCHO - 68);
        float y = 135f;
        int maxL = Math.min(6, lineas.size());
        for (int i = 0; i < maxL; i++) {
            String l = lineas.get(i);
            if (i == maxL - 1 && lineas.size() > maxL && l.length() > 3) {
                l = l.substring(0, l.length() - 3) + "...";
            }
            c.drawText(l, 34, y, p);
            y += 32f;
        }

        // 6. Pequeña barra divisoria de acento encima del nombre del autor
        p.setColor(acento);
        c.drawRect(34, ALTO - 92, 94, ALTO - 89, p);

        // 7. Nombre del autor en la parte inferior (recortado a 28 caracteres como máximo)
        p.setColor(Color.rgb(160, 168, 184));
        p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        p.setTextSize(14f);
        String autorTxt = (autor != null && !autor.trim().isEmpty()) ? autor.trim() : "Biblioteca Personal";
        if (autorTxt.length() > 28) {
            autorTxt = autorTxt.substring(0, 25) + "...";
        }
        c.drawText(autorTxt, 34, ALTO - 58, p);

        return bmp;
    }

    /**
     * Qué hace:
     * Divide un texto largo (como el título del libro) en varias líneas que no superen el ancho
     * máximo permitido en píxeles, cortando entre palabras.
     *
     * Qué necesita para funcionar:
     * - {@code texto}: texto a dividir.
     * - {@code p}: objeto {@link Paint} con la fuente y tamaño ya configurados para medir el ancho.
     * - {@code anchoMax}: ancho máximo en píxeles que puede ocupar cada línea.
     */
    private static List<String> envolver(String texto, Paint p, int anchoMax) {
        List<String> lineas = new ArrayList<>();
        String[] palabras = texto.trim().split("\\s+");
        StringBuilder actual = new StringBuilder();
        // Agrega palabras a la línea actual mientras quepan; si una palabra se pasa del ancho, inicia una nueva línea
        for (String palabra : palabras) {
            String prueba = actual.length() == 0 ? palabra : actual + " " + palabra;
            if (p.measureText(prueba) <= anchoMax) {
                actual = new StringBuilder(prueba);
            } else {
                if (actual.length() > 0) {
                    lineas.add(actual.toString());
                }
                actual = new StringBuilder(palabra);
            }
        }
        if (actual.length() > 0) {
            lineas.add(actual.toString());
        }
        return lineas;
    }
}
