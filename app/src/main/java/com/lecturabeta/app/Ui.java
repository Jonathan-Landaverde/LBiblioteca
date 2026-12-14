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
 * Clase de utilidades visuales compartidas en toda la aplicación.
 *
 * Qué hace:
 * Centraliza la paleta de colores oscuros, los 4 temas de lectura, la conversión de
 * medidas (dp y sp a píxeles), la creación de fondos redondeados/punteados, textos,
 * botones y los iconos vectoriales dibujados por código (sincronizados con la versión de escritorio).
 *
 * Qué necesita para funcionar:
 * No necesita instanciarse porque todos sus métodos y constantes son estáticos.
 * Los métodos que crean vistas o convierten medidas necesitan un {@link Context} de Android.
 */
public final class Ui {

    // Colores base de la interfaz oscura (fondos, tarjetas, paneles y bordes)
    public static final int FONDO_PRINCIPAL = Color.parseColor("#101216");
    public static final int SUPERFICIE = Color.parseColor("#181B22");
    public static final int PANEL_AJUSTES = Color.parseColor("#151820");
    public static final int ELEVADO = Color.parseColor("#222631");
    public static final int PILL_BUSQUEDA = Color.parseColor("#1E222B");
    public static final int BORDE_SUTIL = Color.parseColor("#2D3340");

    // Colores para textos según su nivel de importancia
    public static final int TEXTO_PRIMARIO = Color.parseColor("#E6E9F0");
    public static final int TEXTO_SECUNDARIO = Color.parseColor("#9CA3AF");
    public static final int TEXTO_ATENUADO = Color.parseColor("#6B7280");

    // Colores de acento para acciones, favoritos, estrellas y selección de texto
    public static final int VERDE_PRIORIDAD = Color.parseColor("#22C55E");
    public static final int ESTRELLA_ACTIVA = Color.parseColor("#FACC15");
    public static final int ESTRELLA_INACTIVA = Color.parseColor("#4B5563");
    public static final int CORAZON_FAVORITO = Color.parseColor("#F43F5E");
    public static final int ACENTO_SELECCION = Color.parseColor("#8B5CF6");

    // Los 4 temas de lectura disponibles (guardados como texto hexadecimal)
    public static final String HEX_OSCURO_CLASICO = "#121418";
    public static final String HEX_NEGRO_OLED = "#050608";
    public static final String HEX_SEPIA_NOCTURNO = "#1B1713";
    public static final String HEX_TEMA_CLARO = "#F5F6F8";

    // Paleta de 5 colores predefinidos para subrayar texto (el verde es el prioritario)
    public static final String[] PALETA_SUBRAYADO = {
            "#EF4444", "#FACC15", "#22C55E", "#3B82F6", "#8B5CF6"
    };

    /**
     * Lista cerrada de todos los iconos vectoriales que la app sabe dibujar por código.
     *
     * Qué hace:
     * Permite pedir un icono por nombre (sin usar archivos PNG o XML externos).
     *
     * Qué necesita para funcionar:
     * Nada adicional; se pasa como parámetro a {@link #crearVistaIcono} o {@link #iconoDrawable}.
     */
    public enum TipoIcono {
        LUPA, FILTRO, MENU_PUNTOS, CERRAR, MAS, FLECHA_ATRAS,
        LISTA_NOTAS, CORAZON_LLENO, CORAZON_BORDE, GUARDADO_LOCAL,
        ESTRELLA_LLENA, ESTRELLA_BORDE, COPIAR, BORRAR, NOTA_LAPIZ, MARCADOR, PALETA
    }

    /**
     * Qué hace:
     * Constructor privado que impide crear objetos de la clase Ui, ya que
     * solo contiene constantes y métodos estáticos.
     *
     * Qué necesita para funcionar:
     * No recibe parámetros y nunca se llama desde fuera.
     */
    private Ui() {
    }

    /**
     * Qué hace:
     * Convierte una medida en dp (píxeles independientes de densidad) a píxeles reales
     * de la pantalla del teléfono, redondeados al entero más cercano.
     *
     * Qué necesita para funcionar:
     * - c: Context de Android para consultar la densidad de la pantalla (DisplayMetrics).
     * - valor: cantidad en dp que se desea convertir.
     */
    public static int dp(Context c, float valor) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, valor,
                c.getResources().getDisplayMetrics()));
    }

    /**
     * Qué hace:
     * Convierte un tamaño de letra en sp (píxeles escalables según preferencia de fuente
     * del usuario) a píxeles reales en formato decimal (float).
     *
     * Qué necesita para funcionar:
     * - c: Context de Android para leer la configuración de pantalla y escala de fuente.
     * - sp: tamaño de texto en unidades sp.
     */
    public static float spPx(Context c, float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
                c.getResources().getDisplayMetrics());
    }

    /**
     * Qué hace:
     * Comprueba si el color de tema recibido corresponde al tema claro.
     *
     * Qué necesita para funcionar:
     * - hex: código hexadecimal del tema de lectura (por ejemplo "#F5F6F8").
     */
    public static boolean esTemaClaro(String hex) {
        return HEX_TEMA_CLARO.equalsIgnoreCase(hex);
    }

    /**
     * Qué hace:
     * Convierte el código hexadecimal de un tema de lectura en un color entero de Android
     * para usarlo como fondo. Si el texto es inválido o falla, devuelve el tema oscuro clásico.
     *
     * Qué necesita para funcionar:
     * - hex: cadena con el color hexadecimal del fondo del tema.
     */
    public static int colorFondoTema(String hex) {
        try {
            return Color.parseColor(hex);
        } catch (Exception e) {
            return Color.parseColor(HEX_OSCURO_CLASICO);
        }
    }

    /**
     * Qué hace:
     * Elige automáticamente el color de letra adecuado para que contraste bien con el
     * tema de lectura activo (texto oscuro sobre tema claro, crema sobre sepia, gris claro sobre oscuro).
     *
     * Qué necesita para funcionar:
     * - hex: código hexadecimal del tema de lectura actual.
     */
    public static int colorTextoTema(String hex) {
        if (esTemaClaro(hex)) {
            return Color.parseColor("#1B1E24");
        }
        if (HEX_SEPIA_NOCTURNO.equalsIgnoreCase(hex)) {
            return Color.parseColor("#E2D5C1");
        }
        return Color.parseColor("#DCE0E8");
    }

    /**
     * Qué hace:
     * Convierte un texto hexadecimal en un color entero de Android de forma segura,
     * evitando errores si el texto viene vacío, nulo o mal escrito.
     *
     * Qué necesita para funcionar:
     * - hex: cadena con el color hexadecimal (ej. "#22C55E").
     * - respaldo: color entero por defecto que se devuelve si hex no es válido.
     */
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

    /**
     * Qué hace:
     * Crea un fondo rectangular con esquinas redondeadas y borde opcional, listo para
     * asignarse con setBackground() a botones, tarjetas o cápsulas.
     *
     * Qué necesita para funcionar:
     * - colorFondo: color de relleno interior.
     * - radioPx: radio de las esquinas redondeadas en píxeles (un número muy alto crea una cápsula/círculo).
     * - colorBorde: color del borde exterior.
     * - anchoBordePx: grosor del borde en píxeles (si es 0 o menor, no dibuja borde).
     */
    public static GradientDrawable cajaRedondeada(int colorFondo, float radioPx, int colorBorde, int anchoBordePx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(colorFondo);
        gd.setCornerRadius(radioPx);
        if (anchoBordePx > 0) {
            gd.setStroke(anchoBordePx, colorBorde);
        }
        return gd;
    }

    /**
     * Qué hace:
     * Crea un fondo rectangular con esquinas redondeadas y un borde con línea discontinua
     * (guiones de 6 dp separados por espacios de 5 dp).
     *
     * Qué necesita para funcionar:
     * - c: Context de Android para convertir las medidas de dp a píxeles.
     * - colorFondo: color interior de la caja.
     * - radioDp: radio de redondeo de las esquinas en dp.
     * - colorBorde: color de los guiones del borde.
     */
    public static GradientDrawable cajaPunteada(Context c, int colorFondo, float radioDp, int colorBorde) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(colorFondo);
        gd.setCornerRadius(dp(c, radioDp));
        // setStroke(grosor, color, largoDelGuion, espacioEntreGuiones)
        gd.setStroke(dp(c, 1.5f), colorBorde, dp(c, 6), dp(c, 5));
        return gd;
    }

    /**
     * Qué hace:
     * Crea rápidamente un TextView ya configurado con su texto, tamaño en sp y color.
     *
     * Qué necesita para funcionar:
     * - c: Context de Android para construir la vista.
     * - t: texto que se mostrará.
     * - sp: tamaño de la fuente en unidades sp.
     * - color: color entero del texto.
     */
    public static TextView texto(Context c, String t, float sp, int color) {
        TextView tv = new TextView(c);
        tv.setText(t);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        return tv;
    }

    /**
     * Qué hace:
     * Crea un botón de estilo secundario (fondo gris oscuro elevado, borde sutil,
     * esquinas redondeadas y texto claro centrado).
     *
     * Qué necesita para funcionar:
     * - c: Context de Android para crear el TextView y calcular rellenos en dp.
     * - etiqueta: texto que aparecerá dentro del botón.
     */
    public static TextView botonSecundario(Context c, String etiqueta) {
        TextView tv = texto(c, etiqueta, 12.5f, TEXTO_PRIMARIO);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        tv.setBackground(cajaRedondeada(ELEVADO, dp(c, 10), BORDE_SUTIL, dp(c, 1)));
        return tv;
    }

    /**
     * Qué hace:
     * Crea un botón de acción principal destacado (fondo verde prioritario, texto oscuro
     * en negrita centrado y esquinas redondeadas).
     *
     * Qué necesita para funcionar:
     * - c: Context de Android para crear el TextView y convertir medidas dp.
     * - etiqueta: texto que aparecerá dentro del botón.
     */
    public static TextView botonPrimario(Context c, String etiqueta) {
        TextView tv = texto(c, etiqueta, 13f, Color.parseColor("#0B120D"));
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 16), dp(c, 9), dp(c, 16), dp(c, 9));
        tv.setBackground(cajaRedondeada(VERDE_PRIORIDAD, dp(c, 10), 0, 0));
        return tv;
    }

    /**
     * Qué hace:
     * Crea una vista cuadrada que muestra uno de los iconos vectoriales dibujados por código.
     *
     * Qué necesita para funcionar:
     * - c: Context de Android para crear la View y convertir el tamaño de dp a píxeles.
     * - tipo: qué icono dibujar (del enum {@link TipoIcono}).
     * - tamDp: ancho y alto del icono en dp.
     * - color: color con el que se pintará el icono.
     */
    public static View crearVistaIcono(Context c, TipoIcono tipo, int tamDp, int color) {
        View v = new View(c);
        v.setBackground(new IconoDrawable(tipo, color));
        int px = dp(c, tamDp);
        v.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        return v;
    }

    /**
     * Qué hace:
     * Devuelve directamente el objeto {@link Drawable} de un icono vectorial, útil cuando
     * se quiere poner en un ImageView o como icono compuesto sin crear una View nueva.
     *
     * Qué necesita para funcionar:
     * - tipo: icono elegido del enum {@link TipoIcono}.
     * - color: color entero con el que se dibujará.
     */
    public static Drawable iconoDrawable(TipoIcono tipo, int color) {
        return new IconoDrawable(tipo, color);
    }

    /**
     * Drawable vectorial ligero que dibuja los iconos de la app directamente en un Canvas,
     * manteniendo el mismo diseño limpio de la versión de escritorio sin depender de imágenes.
     *
     * Qué hace:
     * Dibuja trazos y figuras geométricas sobre una cuadrícula virtual de 24x24 unidades
     * y la escala automáticamente al tamaño real del área disponible.
     *
     * Qué necesita para funcionar:
     * Un {@link TipoIcono} que indica qué figura dibujar y un color entero para el pincel.
     */
    private static class IconoDrawable extends Drawable {
        private final TipoIcono tipo;
        // Pincel con suavizado de bordes (anti-aliasing) para que las líneas no se vean pixeladas
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;

        /**
         * Qué hace:
         * Guarda el tipo de icono y el color que se usarán cada vez que Android pida dibujarlo.
         *
         * Qué necesita para funcionar:
         * - tipo: icono del enum {@link TipoIcono}.
         * - color: color entero ARGB.
         */
        IconoDrawable(TipoIcono tipo, int color) {
            this.tipo = tipo;
            this.color = color;
        }

        /**
         * Qué hace:
         * Dibuja el icono elegido sobre el lienzo (Canvas) escalándolo proporcionalmente
         * desde un sistema de coordenadas fijo de 24x24 al rectángulo real del Drawable.
         *
         * Qué necesita para funcionar:
         * - canvas: lienzo proporcionado por Android donde se pinta el icono.
         * - getBounds(): límites reales (ancho y alto) asignados a este Drawable.
         */
        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) {
                return;
            }
            // Calculamos la escala para que un dibujo diseñado en 24x24 quepa centrado sin deformarse
            float s = Math.min(b.width(), b.height()) / 24f;
            canvas.save();
            // Movemos el origen para centrar el cuadrado de 24x24 dentro de los límites reales
            canvas.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f);
            // Escalamos el Canvas para poder dibujar usando coordenadas sencillas de 0 a 24
            canvas.scale(s, s);

            paint.setColor(color);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            // Según el tipo de icono, dibujamos sus líneas, círculos o figuras (Path)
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
                    // Hoja delantera (rectángulo redondeado) + borde de la hoja trasera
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
                    // Icono de bote de basura: tapa, manija, cuerpo y dos líneas internas
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.0f);
                    canvas.drawLine(5f, 6.5f, 19f, 6.5f, paint);
                    canvas.drawLine(9.5f, 4f, 14.5f, 4f, paint);
                    canvas.drawRoundRect(new RectF(7f, 6.5f, 17f, 20f), 2f, 2f, paint);
                    canvas.drawLine(10.3f, 10.5f, 10.3f, 16.5f, paint);
                    canvas.drawLine(13.7f, 10.5f, 13.7f, 16.5f, paint);
                }
                case NOTA_LAPIZ -> {
                    // Silueta diagonal de un lápiz usando un polígono cerrado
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
                    // Cinta de marcador de libro con muesca triangular en la parte inferior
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
                    // Círculo exterior y 4 puntos que representan manchas de pintura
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
            // Restauramos el estado del Canvas para no afectar a otros dibujos
            canvas.restore();
        }

        /**
         * Qué hace:
         * Construye la silueta (Path) de un corazón en la cuadrícula de 24x24 usando
         * curvas suaves de Bézier cúbicas (cubicTo) desde la punta inferior hacia ambos lados.
         *
         * Qué necesita para funcionar:
         * No requiere parámetros; devuelve el Path listo para rellenar o delinear.
         */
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

        /**
         * Qué hace:
         * Construye la silueta (Path) de una estrella de 5 puntas en la cuadrícula de 24x24.
         * Calcula 10 vértices alrededor del centro alternando un radio exterior (punta)
         * y un radio interior (valle) cada 36 grados.
         *
         * Qué necesita para funcionar:
         * No requiere parámetros; devuelve el Path cerrado de la estrella.
         */
        private Path crearPathEstrella() {
            Path p = new Path();
            double cx = 12.0, cy = 12.3, rOut = 9.2, rIn = 4.1;
            for (int i = 0; i < 10; i++) {
                // Empezamos en -90 grados para que la primera punta apunte hacia arriba
                double ang = Math.toRadians(-90 + i * 36);
                // Índices pares = puntas externas; índices impares = esquinas internas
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

        /**
         * Qué hace:
         * Ajusta la transparencia del pincel con el que se dibuja el icono.
         *
         * Qué necesita para funcionar:
         * - alpha: nivel de opacidad entre 0 (invisible) y 255 (opaco).
         */
        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        /**
         * Qué hace:
         * Permite aplicar un filtro de color (tinte) encima del icono si Android lo solicita.
         *
         * Qué necesita para funcionar:
         * - colorFilter: objeto {@link ColorFilter} o null para quitar el filtro.
         */
        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        /**
         * Qué hace:
         * Informa a Android que este Drawable tiene zonas transparentes (translúcido)
         * para que se mezcle correctamente con el fondo que hay detrás.
         *
         * Qué necesita para funcionar:
         * No requiere parámetros; método obligatorio de la clase {@link Drawable}.
         */
        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
