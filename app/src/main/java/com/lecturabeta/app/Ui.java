package com.lecturabeta.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Paleta de colores, temas, iconos vectoriales y ayudantes visuales compartidos,
 * sincronizados con TemaOscuro y estilos-oscuro.css de la versión de escritorio.
 */
public final class Ui {

    public static final int FONDO_PRINCIPAL = Color.parseColor("#101216");
    public static final int SUPERFICIE = Color.parseColor("#181B22");
    public static final int PANEL_AJUSTES = Color.parseColor("#151820");
    public static final int ELEVADO = Color.parseColor("#222631");
    public static final int PILL_BUSQUEDA = Color.parseColor("#1E222B");
    public static final int BORDE_SUTIL = Color.parseColor("#2D3340");

    public static final int TEXTO_PRIMARIO = Color.parseColor("#E6E9F0");
    public static final int TEXTO_SECUNDARIO = Color.parseColor("#9CA3AF");
    public static final int TEXTO_ATENUADO = Color.parseColor("#6B7280");

    public static final int VERDE_PRIORIDAD = Color.parseColor("#22C55E");
    public static final int ESTRELLA_ACTIVA = Color.parseColor("#FACC15");
    public static final int ESTRELLA_INACTIVA = Color.parseColor("#4B5563");
    public static final int CORAZON_FAVORITO = Color.parseColor("#F43F5E");
    public static final int ACENTO_SELECCION = Color.parseColor("#8B5CF6");

    // Los 4 temas de lectura
    public static final String HEX_OSCURO_CLASICO = "#121418";
    public static final String HEX_NEGRO_OLED = "#050608";
    public static final String HEX_SEPIA_NOCTURNO = "#1B1713";
    public static final String HEX_TEMA_CLARO = "#F5F6F8";

    // Paleta de subrayado (prioriza verde)
    public static final String[] PALETA_SUBRAYADO = {
            "#EF4444", "#FACC15", "#22C55E", "#3B82F6", "#8B5CF6"
    };

    public enum TipoIcono {
        LUPA, FILTRO, MENU_PUNTOS, CERRAR, MAS, FLECHA_ATRAS,
        LISTA_NOTAS, CORAZON_LLENO, CORAZON_BORDE, GUARDADO_LOCAL,
        ESTRELLA_LLENA, ESTRELLA_BORDE, COPIAR, BORRAR, NOTA_LAPIZ, MARCADOR, PALETA
    }

    private Ui() {
    }

    public static int dp(Context c, float valor) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, valor,
                c.getResources().getDisplayMetrics()));
    }

    public static float spPx(Context c, float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
                c.getResources().getDisplayMetrics());
    }

    public static boolean esTemaClaro(String hex) {
        return HEX_TEMA_CLARO.equalsIgnoreCase(hex);
    }

    public static int colorFondoTema(String hex) {
        try {
            return Color.parseColor(hex);
        } catch (Exception e) {
            return Color.parseColor(HEX_OSCURO_CLASICO);
        }
    }

    public static int colorTextoTema(String hex) {
        if (esTemaClaro(hex)) {
            return Color.parseColor("#1B1E24");
        }
        if (HEX_SEPIA_NOCTURNO.equalsIgnoreCase(hex)) {
            return Color.parseColor("#E2D5C1");
        }
        return Color.parseColor("#DCE0E8");
    }

    public static int colorSeguro(String hex, int respaldo) {
        if (hex == null || hex.trim().isEmpty()) {
            return respaldo;
        }
        try {
            return Color.parseColor(hex.trim());
        } catch (Exception e) {
            return respaldo;
        }
    }

    public static GradientDrawable cajaRedondeada(int colorFondo, float radioPx, int colorBorde, int anchoBordePx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(colorFondo);
        gd.setCornerRadius(radioPx);
        if (anchoBordePx > 0) {
            gd.setStroke(anchoBordePx, colorBorde);
        }
        return gd;
    }

    public static GradientDrawable cajaPunteada(Context c, int colorFondo, float radioDp, int colorBorde) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(colorFondo);
        gd.setCornerRadius(dp(c, radioDp));
        gd.setStroke(dp(c, 1.5f), colorBorde, dp(c, 6), dp(c, 5));
        return gd;
    }

    public static TextView texto(Context c, String t, float sp, int color) {
        TextView tv = new TextView(c);
        tv.setText(t);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        return tv;
    }

    public static TextView botonSecundario(Context c, String etiqueta) {
        TextView tv = texto(c, etiqueta, 12.5f, TEXTO_PRIMARIO);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        tv.setBackground(cajaRedondeada(ELEVADO, dp(c, 10), BORDE_SUTIL, dp(c, 1)));
        return tv;
    }

    public static TextView botonPrimario(Context c, String etiqueta) {
        TextView tv = texto(c, etiqueta, 13f, Color.parseColor("#0B120D"));
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 16), dp(c, 9), dp(c, 16), dp(c, 9));
        tv.setBackground(cajaRedondeada(VERDE_PRIORIDAD, dp(c, 10), 0, 0));
        return tv;
    }

    public static View crearVistaIcono(Context c, TipoIcono tipo, int tamDp, int color) {
        View v = new View(c);
        v.setBackground(new IconoDrawable(tipo, color));
        int px = dp(c, tamDp);
        v.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        return v;
    }

    public static Drawable iconoDrawable(TipoIcono tipo, int color) {
        return new IconoDrawable(tipo, color);
    }

    /**
     * Drawable vectorial ligero que dibuja los mismos iconos limpios de la versión de escritorio.
     */
    private static class IconoDrawable extends Drawable {
        private final TipoIcono tipo;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;

        IconoDrawable(TipoIcono tipo, int color) {
            this.tipo = tipo;
            this.color = color;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) {
                return;
            }
            float s = Math.min(b.width(), b.height()) / 24f;
            canvas.save();
            canvas.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f);
            canvas.scale(s, s);

            paint.setColor(color);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            switch (tipo) {
                case LUPA -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.2f);
                    canvas.drawCircle(10.5f, 10.5f, 5.8f, paint);
                    canvas.drawLine(15.0f, 15.0f, 20.0f, 20.0f, paint);
                }
                case FILTRO -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.2f);
                    canvas.drawLine(3f, 6.5f, 21f, 6.5f, paint);
                    canvas.drawLine(3f, 12f, 15.5f, 12f, paint);
                    canvas.drawLine(3f, 17.5f, 10f, 17.5f, paint);
                }
                case MENU_PUNTOS -> {
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(12f, 5.5f, 2.0f, paint);
                    canvas.drawCircle(12f, 12f, 2.0f, paint);
                    canvas.drawCircle(12f, 18.5f, 2.0f, paint);
                }
                case CERRAR -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.3f);
                    canvas.drawLine(6f, 6f, 18f, 18f, paint);
                    canvas.drawLine(18f, 6f, 6f, 18f, paint);
                }
                case MAS -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.3f);
                    canvas.drawLine(12f, 5f, 12f, 19f, paint);
                    canvas.drawLine(5f, 12f, 19f, 12f, paint);
                }
                case FLECHA_ATRAS -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.3f);
                    canvas.drawLine(19.5f, 12f, 5.5f, 12f, paint);
                    canvas.drawLine(11.5f, 6f, 5.5f, 12f, paint);
                    canvas.drawLine(11.5f, 18f, 5.5f, 12f, paint);
                }
                case LISTA_NOTAS -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.1f);
                    canvas.drawLine(8f, 7f, 20f, 7f, paint);
                    canvas.drawLine(8f, 12f, 20f, 12f, paint);
                    canvas.drawLine(8f, 17f, 20f, 17f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(4.2f, 7f, 1.4f, paint);
                    canvas.drawCircle(4.2f, 12f, 1.4f, paint);
                    canvas.drawCircle(4.2f, 17f, 1.4f, paint);
                }
                case CORAZON_LLENO, CORAZON_BORDE -> {
                    Path h = crearPathCorazon();
                    if (tipo == TipoIcono.CORAZON_LLENO) {
                        paint.setStyle(Paint.Style.FILL);
                        canvas.drawPath(h, paint);
                    } else {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(2.1f);
                        canvas.drawPath(h, paint);
                    }
                }
                case GUARDADO_LOCAL -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.0f);
                    canvas.drawLine(12f, 4f, 12f, 14.5f, paint);
                    canvas.drawLine(8f, 10.5f, 12f, 14.8f, paint);
                    canvas.drawLine(16f, 10.5f, 12f, 14.8f, paint);
                    canvas.drawLine(5f, 19f, 19f, 19f, paint);
                }
                case ESTRELLA_LLENA, ESTRELLA_BORDE -> {
                    Path st = crearPathEstrella();
                    if (tipo == TipoIcono.ESTRELLA_LLENA) {
                        paint.setStyle(Paint.Style.FILL);
                        canvas.drawPath(st, paint);
                    } else {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(1.9f);
                        canvas.drawPath(st, paint);
                    }
                }
                case COPIAR -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.9f);
                    canvas.drawRoundRect(new RectF(8.5f, 6.5f, 19.5f, 20.5f), 2f, 2f, paint);
                    Path back = new Path();
                    back.moveTo(15.5f, 6.5f);
                    back.lineTo(15.5f, 3.8f);
                    back.lineTo(4.8f, 3.8f);
                    back.lineTo(4.8f, 16.5f);
                    back.lineTo(8.5f, 16.5f);
                    canvas.drawPath(back, paint);
                }
                case BORRAR -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.0f);
                    canvas.drawLine(5f, 6.5f, 19f, 6.5f, paint);
                    canvas.drawLine(9.5f, 4f, 14.5f, 4f, paint);
                    canvas.drawRoundRect(new RectF(7f, 6.5f, 17f, 20f), 2f, 2f, paint);
                    canvas.drawLine(10.3f, 10.5f, 10.3f, 16.5f, paint);
                    canvas.drawLine(13.7f, 10.5f, 13.7f, 16.5f, paint);
                }
                case NOTA_LAPIZ -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.0f);
                    Path pen = new Path();
                    pen.moveTo(4f, 20f);
                    pen.lineTo(8.2f, 19.2f);
                    pen.lineTo(19.2f, 8.2f);
                    pen.lineTo(15.8f, 4.8f);
                    pen.lineTo(4.8f, 15.8f);
                    pen.close();
                    canvas.drawPath(pen, paint);
                }
                case MARCADOR -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.0f);
                    Path bm = new Path();
                    bm.moveTo(6.5f, 4f);
                    bm.lineTo(17.5f, 4f);
                    bm.lineTo(17.5f, 20f);
                    bm.lineTo(12f, 16f);
                    bm.lineTo(6.5f, 20f);
                    bm.close();
                    canvas.drawPath(bm, paint);
                }
                case PALETA -> {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.9f);
                    canvas.drawCircle(12f, 12f, 8.2f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(8.8f, 10.2f, 1.3f, paint);
                    canvas.drawCircle(12f, 7.8f, 1.3f, paint);
                    canvas.drawCircle(15.3f, 10.2f, 1.3f, paint);
                    canvas.drawCircle(14.5f, 14.5f, 1.5f, paint);
                }
            }
            canvas.restore();
        }

        private Path crearPathCorazon() {
            Path p = new Path();
            p.moveTo(12f, 20.4f);
            p.cubicTo(6.2f, 15.4f, 2.8f, 12.4f, 2.8f, 8.6f);
            p.cubicTo(2.8f, 5.6f, 5.1f, 3.5f, 8.0f, 3.5f);
            p.cubicTo(9.8f, 3.5f, 11.2f, 4.4f, 12f, 5.7f);
            p.cubicTo(12.8f, 4.4f, 14.2f, 3.5f, 16.0f, 3.5f);
            p.cubicTo(18.9f, 3.5f, 21.2f, 5.6f, 21.2f, 8.6f);
            p.cubicTo(21.2f, 12.4f, 17.8f, 15.4f, 12f, 20.4f);
            p.close();
            return p;
        }

        private Path crearPathEstrella() {
            Path p = new Path();
            double cx = 12.0, cy = 12.3, rOut = 9.2, rIn = 4.1;
            for (int i = 0; i < 10; i++) {
                double ang = Math.toRadians(-90 + i * 36);
                double r = (i % 2 == 0) ? rOut : rIn;
                float x = (float) (cx + Math.cos(ang) * r);
                float y = (float) (cy + Math.sin(ang) * r);
                if (i == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
            p.close();
            return p;
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
