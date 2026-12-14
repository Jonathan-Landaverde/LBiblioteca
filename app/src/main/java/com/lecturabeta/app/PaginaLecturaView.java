package com.lecturabeta.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.lecturabeta.app.modelo.Anotacion;
import com.lecturabeta.app.modelo.EstiloSubrayado;
import com.lecturabeta.app.servicio.PaginadorAndroid;
import com.lecturabeta.app.servicio.PaginadorAndroid.PaginaPaginada;

import java.util.ArrayList;
import java.util.List;

/**
 * Vista personalizada que dibuja una página completa de lectura horizontal (sin scroll vertical).
 *
 * Qué hace:
 * - Renderiza páginas de texto paginado usando {@link StaticLayout}, páginas con imagen de portada
 *   o páginas visuales de un PDF.
 * - Dibuja encima y debajo del texto los resaltados sólidos, subrayados de línea recta,
 *   subrayados ondulados, coincidencias de búsqueda, puntos indicadores de notas y los tiradores
 *   morados de selección.
 * - Detecta gestos táctiles: cambiar de página tocando los bordes o deslizando horizontalmente,
 *   mostrar/ocultar controles tocando el centro, y seleccionar texto manteniendo pulsado o
 *   arrastrando los tiradores morados.
 *
 * Qué necesita para funcionar:
 * Un {@link Context} de Android, las páginas calculadas por {@link PaginadorAndroid} (o un Bitmap
 * si es modo PDF visual), la lista de {@link Anotacion} del libro y un {@link ListenerInteraccion}
 * para avisar a la Activity cuando el usuario cambia de página o selecciona texto.
 */
public class PaginaLecturaView extends View {

    /**
     * Contenedor inmutable con toda la información de un fragmento de texto seleccionado por el usuario.
     *
     * Qué hace:
     * Agrupa los índices globales dentro del libro, el texto seleccionado, la anotación existente
     * (si la selección coincide con una) y el rectángulo en pantalla que ocupa esa selección para
     * posicionar la barra contextual flotante cerca de ella.
     *
     * Qué necesita para funcionar:
     * Los cinco datos recibidos en su constructor al finalizar una selección o tocar una anotación.
     */
    public static class SeleccionTexto {
        public final int inicioGlobal;
        public final int finGlobal;
        public final String texto;
        public final Anotacion anotacionExistente;
        public final RectF limitesEnVista;

        /**
         * Qué hace:
         * Crea el objeto de selección guardando sus posiciones globales, texto y área visual.
         *
         * Qué necesita para funcionar:
         * - inicioGlobal / finGlobal: rango de caracteres respecto al texto completo del libro.
         * - texto: fragmento de texto seleccionado.
         * - anotacionExistente: anotación que se solapa o fue tocada (puede ser null si es nueva).
         * - limitesEnVista: rectángulo envolvente en coordenadas de esta vista para ubicar la barra flotante.
         */
        public SeleccionTexto(int inicioGlobal, int finGlobal, String texto,
                              Anotacion anotacionExistente, RectF limitesEnVista) {
            this.inicioGlobal = inicioGlobal;
            this.finGlobal = finGlobal;
            this.texto = texto;
            this.anotacionExistente = anotacionExistente;
            this.limitesEnVista = limitesEnVista;
        }
    }

    /**
     * Interfaz de comunicación desde esta vista hacia la pantalla del lector (Activity).
     *
     * Qué hace:
     * Define los 4 eventos que el lector debe atender: pasar página, alternar la barra superior/inferior
     * (HUD), abrir acciones sobre texto seleccionado y limpiar la selección.
     *
     * Qué necesita para funcionar:
     * Ser implementada por la Activity y registrada mediante {@link #setListener(ListenerInteraccion)}.
     */
    public interface ListenerInteraccion {
        /** Avisa que el usuario pidió cambiar de página (delta = +1 siguiente, -1 anterior). */
        void alCambiarPagina(int delta);
        /** Avisa que el usuario tocó el centro de la página para mostrar u ocultar los controles. */
        void alAlternarHud();
        /** Avisa que el usuario terminó de seleccionar texto o tocó una anotación existente. */
        void alSeleccionarTexto(SeleccionTexto seleccion);
        /** Avisa que se limpió la selección activa para ocultar la barra contextual. */
        void alLimpiarSeleccion();
    }

    // Pinceles reutilizables para dibujar texto, anotaciones/subrayados e imágenes sin crear objetos en onDraw
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintAnotacion = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintImagen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    // Handler en el hilo principal para programar la detección de pulsación larga (long press)
    private final Handler handler = new Handler(Looper.getMainLooper());

    // Datos de la página que se está mostrando actualmente
    private PaginaPaginada paginaActual;
    private Bitmap bitmapPaginaCompleta;
    private Bitmap bitmapCabecera;
    private StaticLayout layoutTexto;
    private List<Anotacion> anotacionesPagina = new ArrayList<>();

    // Márgenes internos y posición vertical donde empieza el bloque de texto
    private int padHorizontalPx;
    private int padVerticalPx;
    private int altoCabeceraMaxPx;
    private float textoOffsetY;

    // Rangos activos: selección local dentro de esta página y coincidencia global de búsqueda
    private int selLocalInicio = -1;
    private int selLocalFin = -1;
    private int busquedaGlobalIni = -1;
    private int busquedaGlobalFin = -1;

    // Coordenadas de tiradores morados para permitir re-arrastrarlos
    private float tiradorIniX = -1, tiradorIniY = -1;
    private float tiradorFinX = -1, tiradorFinY = -1;

    // Estado táctil para distinguir entre toque simple, deslizamiento y arrastre de selección
    private float downX, downY;
    private long downTimeMs;
    private boolean seleccionandoPorArrastre = false;
    private int modoTirador = 0; // 0 = nuevo ancla, 1 = moviendo inicio, 2 = moviendo fin
    private int anclaChar = -1;
    private final int touchSlop;

    private ListenerInteraccion listener;

    /**
     * Tarea diferida que se ejecuta si el usuario mantiene el dedo quieto 290 ms sobre texto.
     * Selecciona automáticamente la palabra tocada, vibra suavemente (háptico) y activa el modo
     * de arrastre para extender la selección sin soltar el dedo.
     */
    private final Runnable activarLongPress = new Runnable() {
        @Override
        public void run() {
            if (paginaActual == null || paginaActual.isSoloImagen() || layoutTexto == null) {
                return;
            }
            int idx = obtenerIndiceCaracter(downX, downY);
            if (idx >= 0) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                seleccionarPalabraEn(idx);
                anclaChar = selLocalInicio;
                seleccionandoPorArrastre = true;
                modoTirador = 2;
                if (listener != null) {
                    listener.alLimpiarSeleccion();
                }
                invalidate();
            }
        }
    };

    /**
     * Qué hace:
     * Inicializa la vista calculando sus márgenes en píxeles (horizontal, vertical y altura máxima
     * de imagen de cabecera) y obtiene el umbral táctil del sistema (touchSlop) para saber cuándo
     * un dedo se ha movido lo suficiente como para considerarse arrastre.
     *
     * Qué necesita para funcionar:
     * - context: Context de Android para convertir dp a píxeles y leer ViewConfiguration.
     */
    public PaginaLecturaView(Context context) {
        super(context);
        padHorizontalPx = Ui.dp(context, 18);
        padVerticalPx = Ui.dp(context, 10);
        altoCabeceraMaxPx = Ui.dp(context, 78);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    /**
     * Qué hace:
     * Conecta el listener que recibirá los eventos táctiles (cambio de página, HUD y selección).
     *
     * Qué necesita para funcionar:
     * - listener: implementación de {@link ListenerInteraccion} (normalmente la Activity del lector).
     */
    public void setListener(ListenerInteraccion listener) {
        this.listener = listener;
    }

    /**
     * Qué hace:
     * Calcula el ancho útil en píxeles donde se acomodará el texto, descontando los márgenes
     * izquierdo y derecho (con un mínimo seguro de 180 px).
     *
     * Qué necesita para funcionar:
     * - anchoVista: ancho total de esta vista en píxeles.
     */
    public int getAnchoTextoDisponible(int anchoVista) {
        return Math.max(180, anchoVista - padHorizontalPx * 2);
    }

    /**
     * Qué hace:
     * Calcula el alto útil en píxeles disponible para el texto, descontando los márgenes
     * superior e inferior (con un mínimo seguro de 180 px).
     *
     * Qué necesita para funcionar:
     * - altoVista: alto total de esta vista en píxeles.
     */
    public int getAltoTextoDisponible(int altoVista) {
        return Math.max(180, altoVista - padVerticalPx * 2);
    }

    /**
     * Qué hace:
     * Devuelve cuántos píxeles verticales reserva una página cuando incluye una imagen de cabecera
     * encima del texto (altura de la imagen más un pequeño respiro de 12 dp).
     *
     * Qué necesita para funcionar:
     * El Context de la vista para convertir los 12 dp a píxeles.
     */
    public int getReservaCabeceraPx() {
        return altoCabeceraMaxPx + Ui.dp(getContext(), 12);
    }

    /**
     * Qué hace:
     * Configura el tamaño de letra y color del pincel principal de texto (textPaint) y lo devuelve
     * para que el paginador pueda medir exactamente cuántas líneas caben en pantalla.
     *
     * Qué necesita para funcionar:
     * - tamanoSp: tamaño de fuente elegido por el usuario en sp.
     * - colorTexto: color entero del texto según el tema actual.
     */
    public TextPaint configurarYObtenerTextPaint(float tamanoSp, int colorTexto) {
        textPaint.setTextSize(Ui.spPx(getContext(), tamanoSp));
        textPaint.setColor(colorTexto);
        return textPaint;
    }

    /**
     * Qué hace:
     * Cambia la vista al modo de imagen de página completa (usado cuando el usuario ve un PDF
     * renderizado como imagen), limpiando cualquier texto, selección o anotación previa y
     * pidiendo a Android que redibuje la vista.
     *
     * Qué necesita para funcionar:
     * - bmp: Bitmap de la página del PDF ya renderizada.
     */
    public void mostrarImagenPdfVisual(Bitmap bmp) {
        this.paginaActual = null;
        this.layoutTexto = null;
        this.bitmapCabecera = null;
        this.bitmapPaginaCompleta = bmp;
        this.anotacionesPagina = new ArrayList<>();
        this.selLocalInicio = -1;
        this.selLocalFin = -1;
        invalidate();
    }

    /**
     * Qué hace:
     * Carga una página de texto paginado (o de solo imagen/portada), configura su fuente y color,
     * decodifica la imagen si la página trae una, filtra las anotaciones que caen en esta página,
     * construye el {@link StaticLayout} del texto y redibuja la vista.
     *
     * Qué necesita para funcionar:
     * - pagina: objeto {@link PaginaPaginada} con el texto y rango global de la página actual.
     * - todasAnotaciones: lista completa de anotaciones del libro.
     * - tamanoSp y colorTexto: estilo tipográfico actual.
     * - busquedaIni / busquedaFin: rango global de una coincidencia de búsqueda a resaltar (o -1 si no hay).
     */
    public void mostrarPaginaTexto(PaginaPaginada pagina, List<Anotacion> todasAnotaciones,
                                   float tamanoSp, int colorTexto,
                                   int busquedaIni, int busquedaFin) {
        this.paginaActual = pagina;
        this.busquedaGlobalIni = busquedaIni;
        this.busquedaGlobalFin = busquedaFin;
        this.selLocalInicio = -1;
        this.selLocalFin = -1;
        this.bitmapPaginaCompleta = null;
        this.bitmapCabecera = null;

        configurarYObtenerTextPaint(tamanoSp, colorTexto);

        // Si la página trae bytes de imagen, decidimos si ocupa toda la pantalla o solo la cabecera
        if (pagina != null && pagina.getImagenBytes() != null) {
            Bitmap dec = decodificarSeguro(pagina.getImagenBytes());
            if (pagina.isSoloImagen()) {
                this.bitmapPaginaCompleta = dec;
            } else {
                this.bitmapCabecera = dec;
            }
        }

        filtrarAnotaciones(todasAnotaciones);
        reconstruirLayoutTexto();
        invalidate();
    }

    /**
     * Qué hace:
     * Refresca únicamente las anotaciones dibujadas en la página actual (por ejemplo, tras crear,
     * cambiar de color o borrar un subrayado) sin tener que recargar la página completa.
     *
     * Qué necesita para funcionar:
     * - todasAnotaciones: lista actualizada de anotaciones del libro.
     */
    public void actualizarAnotaciones(List<Anotacion> todasAnotaciones) {
        filtrarAnotaciones(todasAnotaciones);
        invalidate();
    }

    /**
     * Qué hace:
     * Quita la selección morada y oculta los tiradores morados de la página, solicitando redibujado.
     *
     * Qué necesita para funcionar:
     * No requiere parámetros.
     */
    public void limpiarSeleccion() {
        selLocalInicio = -1;
        selLocalFin = -1;
        tiradorIniX = tiradorFinX = -1;
        invalidate();
    }

    /**
     * Qué hace:
     * Se ejecuta automáticamente cuando la vista cambia de tamaño (por ejemplo, al aparecer por
     * primera vez o al rotar la pantalla) y recalcula el acomodo del texto al nuevo ancho.
     *
     * Qué necesita para funcionar:
     * Parámetros de dimensiones nuevas y anteriores proporcionados por Android.
     */
    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        reconstruirLayoutTexto();
    }

    /**
     * Qué hace:
     * Construye el objeto {@link StaticLayout} que divide el texto de la página actual en líneas
     * ajustadas al ancho disponible, usando el mismo interlineado del paginador.
     *
     * Qué necesita para funcionar:
     * Que paginaActual tenga texto, que textPaint esté configurado y que la vista ya tenga un ancho > 0.
     */
    private void reconstruirLayoutTexto() {
        if (paginaActual == null || paginaActual.isSoloImagen() || paginaActual.getTexto().isEmpty() || getWidth() <= 0) {
            layoutTexto = null;
            return;
        }
        int anchoTxt = getAnchoTextoDisponible(getWidth());
        String txt = paginaActual.getTexto();
        layoutTexto = StaticLayout.Builder
                .obtain(txt, 0, txt.length(), textPaint, anchoTxt)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, PaginadorAndroid.MULTIPLICADOR_INTERLINEADO)
                .setIncludePad(false)
                .build();
    }

    /**
     * Qué hace:
     * Filtra la lista global de anotaciones del libro para quedarse únicamente con las que se
     * cruzan con el rango de caracteres [inicioGlobal, finGlobal] de la página visible, haciendo
     * mucho más rápido el dibujo en onDraw().
     *
     * Qué necesita para funcionar:
     * - todas: lista completa de anotaciones del libro.
     * - paginaActual: página actualmente cargada con sus índices globales.
     */
    private void filtrarAnotaciones(List<Anotacion> todas) {
        anotacionesPagina = new ArrayList<>();
        if (paginaActual == null || todas == null) {
            return;
        }
        int pIni = paginaActual.getInicioGlobal();
        int pFin = paginaActual.getFinGlobal();
        for (Anotacion a : todas) {
            // Hay solapamiento si la anotación termina después del inicio de la página y empieza antes de su fin
            if (a.getFinGlobal() > pIni && a.getInicioGlobal() < pFin) {
                anotacionesPagina.add(a);
            }
        }
    }

    /**
     * Qué hace:
     * Dibuja toda la página en capas ordenadas sobre el lienzo (Canvas):
     * 1) Si es página de solo imagen/PDF, dibuja el Bitmap centrado y termina.
     * 2) Si hay imagen de cabecera, la dibuja arriba y desplaza textoOffsetY hacia abajo.
     * 3) Dibuja cajas amarillas para coincidencias de búsqueda.
     * 4) Dibuja fondos semitransparentes de anotaciones tipo RESALTADO (detrás del texto).
     * 5) Dibuja el fondo morado de la selección activa (detrás del texto).
     * 6) Dibuja el texto principal con layoutTexto.draw().
     * 7) Dibuja subrayados de línea recta, líneas onduladas y el punto indicador de nota (encima del texto).
     * 8) Dibuja las barras y bolitas (tiradores morados) al inicio y fin de la selección activa.
     *
     * Qué necesita para funcionar:
     * - canvas: lienzo proporcionado por Android en cada refresco visual.
     * - layoutTexto, anotacionesPagina, textPaint y paintAnotacion previamente configurados.
     */
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        // 1. Modo imagen de página completa (portada, portadilla o PDF original)
        if (bitmapPaginaCompleta != null && !bitmapPaginaCompleta.isRecycled()) {
            dibujarBitmapCentrado(canvas, bitmapPaginaCompleta,
                    padHorizontalPx / 2, padVerticalPx,
                    w - padHorizontalPx, h - padVerticalPx * 2);
            return;
        }

        if (paginaActual == null || paginaActual.isPaginaEnBlanco()) {
            return;
        }

        // Calculamos desde qué altura vertical comienza el texto (encabezado de capítulo y/o imagen)
        textoOffsetY = padVerticalPx;
        int anchoUtil = Math.max(120, w - padHorizontalPx * 2);

        if (paginaActual.tieneEncabezadoCapitulo()) {
            // Estructura fiel al orden original del archivo EPUB:
            // 1) Primera línea original (ej. "9", "CAPÍTULO 5", "CAPÍTULO 2") alineada a la izquierda
            // 2) Segunda línea original (ej. "Aly", "Wendy", "La sombra") debajo alineada a la izquierda
            // 3) Imagen del capítulo (si existe) debajo del título/subtítulo, antes del primer párrafo
            textoOffsetY += Ui.dp(getContext(), 10);

            String linea1 = paginaActual.getEncabezadoNumero();
            if (!linea1.isEmpty()) {
                TextPaint pL1 = new TextPaint(textPaint);
                boolean soloDigitos = linea1.length() <= 4;
                if (soloDigitos) {
                    pL1.setTypeface(Typeface.create(textPaint.getTypeface(), Typeface.BOLD));
                    pL1.setTextSize(textPaint.getTextSize() * 1.65f);
                } else {
                    pL1.setTextSize(textPaint.getTextSize() * 1.15f);
                }
                StaticLayout sl1 = StaticLayout.Builder
                        .obtain(linea1, 0, linea1.length(), pL1, anchoUtil)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setIncludePad(false)
                        .build();
                canvas.save();
                canvas.translate(padHorizontalPx, textoOffsetY);
                sl1.draw(canvas);
                canvas.restore();
                textoOffsetY += sl1.getHeight() + Ui.dp(getContext(), 14);
            }

            String linea2 = paginaActual.getEncabezadoSubtitulo();
            if (!linea2.isEmpty()) {
                TextPaint pL2 = new TextPaint(textPaint);
                pL2.setTextSize(textPaint.getTextSize() * 1.05f);
                StaticLayout sl2 = StaticLayout.Builder
                        .obtain(linea2, 0, linea2.length(), pL2, anchoUtil)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setIncludePad(false)
                        .build();
                canvas.save();
                canvas.translate(padHorizontalPx, textoOffsetY);
                sl2.draw(canvas);
                canvas.restore();
                textoOffsetY += sl2.getHeight() + Ui.dp(getContext(), 14);
            }

            // Si el capítulo incluye imagen (ej. orla decorativa), se dibuja debajo del encabezado original
            if (bitmapCabecera != null && !bitmapCabecera.isRecycled()) {
                int altoImg = Math.min(altoCabeceraMaxPx, Ui.dp(getContext(), 110));
                dibujarBitmapCentrado(canvas, bitmapCabecera,
                        padHorizontalPx, Math.round(textoOffsetY),
                        anchoUtil, altoImg);
                textoOffsetY += altoImg + Ui.dp(getContext(), 14);
            } else {
                textoOffsetY += Ui.dp(getContext(), 6);
            }
        } else if (bitmapCabecera != null && !bitmapCabecera.isRecycled()) {
            dibujarBitmapCentrado(canvas, bitmapCabecera,
                    padHorizontalPx, padVerticalPx,
                    anchoUtil, altoCabeceraMaxPx);
            textoOffsetY += getReservaCabeceraPx();
        }

        if (layoutTexto == null) {
            reconstruirLayoutTexto();
        }
        if (layoutTexto == null) {
            return;
        }

        int len = paginaActual.getTexto().length();

        // 2. Resaltado de coincidencia de búsqueda activa (relleno amarillo suave + borde amarillo fuerte)
        if (busquedaGlobalFin > busquedaGlobalIni
                && busquedaGlobalFin > paginaActual.getInicioGlobal()
                && busquedaGlobalIni < paginaActual.getFinGlobal()) {
            int bIni = Math.max(0, busquedaGlobalIni - paginaActual.getInicioGlobal());
            int bFin = Math.min(len, busquedaGlobalFin - paginaActual.getInicioGlobal());
            for (RectF r : calcularCajasRango(bIni, bFin)) {
                paintAnotacion.setStyle(Paint.Style.FILL);
                paintAnotacion.setColor(Color.argb(85, 250, 204, 21));
                canvas.drawRoundRect(r, Ui.dp(getContext(), 4), Ui.dp(getContext(), 4), paintAnotacion);
                paintAnotacion.setStyle(Paint.Style.STROKE);
                paintAnotacion.setStrokeWidth(Ui.dp(getContext(), 1.2f));
                paintAnotacion.setColor(Color.argb(215, 250, 204, 21));
                canvas.drawRoundRect(r, Ui.dp(getContext(), 4), Ui.dp(getContext(), 4), paintAnotacion);
            }
        }

        // 3. Resaltados de fondo (se dibujan antes del texto para no tapar las letras)
        for (Anotacion a : anotacionesPagina) {
            if (a.getEstilo() != EstiloSubrayado.RESALTADO) {
                continue;
            }
            // Convertimos los índices globales de la anotación a índices locales dentro de esta página
            int lIni = Math.max(0, a.getInicioGlobal() - paginaActual.getInicioGlobal());
            int lFin = Math.min(len, a.getFinGlobal() - paginaActual.getInicioGlobal());
            if (lFin <= lIni) continue;
            int col = Ui.colorSeguro(a.getColorHex(), Ui.VERDE_PRIORIDAD);
            paintAnotacion.setStyle(Paint.Style.FILL);
            paintAnotacion.setColor(Color.argb(88, Color.red(col), Color.green(col), Color.blue(col)));
            float rad = Ui.dp(getContext(), 4);
            for (RectF r : calcularCajasRango(lIni, lFin)) {
                canvas.drawRoundRect(r, rad, rad, paintAnotacion);
            }
        }

        // 4. Fondo morado semitransparente de la selección activa
        List<RectF> cajasSel = null;
        if (selLocalInicio >= 0 && selLocalFin > selLocalInicio && selLocalFin <= len) {
            cajasSel = calcularCajasRango(selLocalInicio, selLocalFin);
            paintAnotacion.setStyle(Paint.Style.FILL);
            paintAnotacion.setColor(Color.argb(72,
                    Color.red(Ui.ACENTO_SELECCION),
                    Color.green(Ui.ACENTO_SELECCION),
                    Color.blue(Ui.ACENTO_SELECCION)));
            float rad = Ui.dp(getContext(), 3);
            for (RectF r : cajasSel) {
                canvas.drawRoundRect(r, rad, rad, paintAnotacion);
            }
        }

        // 5. Texto de la página (trasladamos el Canvas al origen del área de texto y restauramos al acabar)
        canvas.save();
        canvas.translate(padHorizontalPx, textoOffsetY);
        layoutTexto.draw(canvas);
        canvas.restore();

        // 6. Subrayados (línea recta verde prioritaria y línea ondulada) + indicador de nota
        for (Anotacion a : anotacionesPagina) {
            int lIni = Math.max(0, a.getInicioGlobal() - paginaActual.getInicioGlobal());
            int lFin = Math.min(len, a.getFinGlobal() - paginaActual.getInicioGlobal());
            if (lFin <= lIni) continue;
            int col = Ui.colorSeguro(a.getColorHex(), Ui.VERDE_PRIORIDAD);
            List<RectF> cajas = calcularCajasRango(lIni, lFin);

            for (int i = 0; i < cajas.size(); i++) {
                RectF r = cajas.get(i);
                float yBase = r.bottom - Ui.dp(getContext(), 1.5f);
                if (a.getEstilo() == EstiloSubrayado.LINEA_RECTA) {
                    paintAnotacion.setStyle(Paint.Style.STROKE);
                    paintAnotacion.setStrokeWidth(Ui.dp(getContext(), 2.3f));
                    paintAnotacion.setColor(col);
                    canvas.drawLine(r.left, yBase, r.right, yBase, paintAnotacion);
                } else if (a.getEstilo() == EstiloSubrayado.ONDULADO) {
                    dibujarOnda(canvas, r.left, yBase, r.right - r.left, col);
                }
                // Si la anotación tiene texto de nota, pintamos un puntito al final de su última línea
                if (i == cajas.size() - 1 && a.tieneNota()) {
                    paintAnotacion.setStyle(Paint.Style.FILL);
                    paintAnotacion.setColor(col);
                    canvas.drawCircle(r.right + Ui.dp(getContext(), 4),
                            r.top + Ui.dp(getContext(), 5), Ui.dp(getContext(), 3.5f), paintAnotacion);
                }
            }
        }

        // 7. Tiradores morados de selección activa (barras verticales + bolitas arrastrables arriba/abajo)
        if (cajasSel != null && !cajasSel.isEmpty()) {
            RectF primera = cajasSel.get(0);
            RectF ultima = cajasSel.get(cajasSel.size() - 1);
            paintAnotacion.setColor(Ui.ACENTO_SELECCION);
            paintAnotacion.setStrokeWidth(Ui.dp(getContext(), 2f));
            float rBola = Ui.dp(getContext(), 5.8f);

            paintAnotacion.setStyle(Paint.Style.STROKE);
            canvas.drawLine(primera.left, primera.top, primera.left, primera.bottom, paintAnotacion);
            canvas.drawLine(ultima.right, ultima.top, ultima.right, ultima.bottom, paintAnotacion);

            // Guardamos la posición exacta de cada bolita para poder detectar si el usuario las toca después
            paintAnotacion.setStyle(Paint.Style.FILL);
            tiradorIniX = primera.left;
            tiradorIniY = primera.top - rBola;
            tiradorFinX = ultima.right;
            tiradorFinY = ultima.bottom + rBola;

            canvas.drawCircle(tiradorIniX, tiradorIniY, rBola, paintAnotacion);
            canvas.drawCircle(tiradorFinX, tiradorFinY, rBola, paintAnotacion);
        } else {
            tiradorIniX = tiradorFinX = -1;
        }
    }

    /**
     * Qué hace:
     * Dibuja un subrayado en zigzag/ondulado horizontal construyendo un {@link Path} que sube
     * y baja alternadamente cada 4 dp a lo largo del ancho indicado.
     *
     * Qué necesita para funcionar:
     * - canvas: lienzo donde dibujar.
     * - x, y: punto inicial izquierdo y altura base del subrayado.
     * - ancho: longitud horizontal de la línea ondulada en píxeles.
     * - color: color entero de la onda.
     */
    private void dibujarOnda(Canvas canvas, float x, float y, float ancho, int color) {
        if (ancho <= 2f) return;
        Path path = new Path();
        float paso = Ui.dp(getContext(), 4f);
        float amp = Ui.dp(getContext(), 1.6f);
        path.moveTo(x, y);
        boolean arriba = true;
        float cx = x + paso;
        // Avanzamos en pasos horizontales alternando picos hacia arriba y hacia abajo
        while (cx < x + ancho) {
            path.lineTo(cx, arriba ? y - amp : y + amp);
            arriba = !arriba;
            cx += paso;
        }
        path.lineTo(x + ancho, y);
        paintAnotacion.setStyle(Paint.Style.STROKE);
        paintAnotacion.setStrokeWidth(Ui.dp(getContext(), 1.7f));
        paintAnotacion.setColor(color);
        canvas.drawPath(path, paintAnotacion);
    }

    /**
     * Qué hace:
     * Dibuja un Bitmap ajustado proporcionalmente (sin estirarlo ni deformarlo) y centrado
     * dentro de un rectángulo destino.
     *
     * Qué necesita para funcionar:
     * - canvas: lienzo donde pintar la imagen.
     * - bmp: imagen decodificada.
     * - areaX, areaY, areaW, areaH: coordenadas y dimensiones máximas del espacio disponible.
     */
    private void dibujarBitmapCentrado(Canvas canvas, Bitmap bmp, int areaX, int areaY, int areaW, int areaH) {
        if (areaW <= 0 || areaH <= 0) return;
        // Elegimos la menor escala entre ancho y alto para que la imagen quepa completa sin recortarse
        float escala = Math.min(areaW / (float) bmp.getWidth(), areaH / (float) bmp.getHeight());
        int dw = Math.max(1, Math.round(bmp.getWidth() * escala));
        int dh = Math.max(1, Math.round(bmp.getHeight() * escala));
        // Centramos el rectángulo resultante dentro del área disponible
        int dx = areaX + (areaW - dw) / 2;
        int dy = areaY + (areaH - dh) / 2;
        canvas.drawBitmap(bmp, null, new Rect(dx, dy, dx + dw, dy + dh), paintImagen);
    }

    // ---------------------------------------------------------- Gestos táctiles

    /**
     * Qué hace:
     * Gestiona todos los toques y gestos del usuario sobre la página:
     * - ACTION_DOWN: detecta si el usuario agarró uno de los tiradores morados de selección; si no,
     *   inicia el temporizador de 290 ms para pulsación larga (long press).
     * - ACTION_MOVE: si el dedo se mueve mucho antes del long press, lo cancela; si ya está
     *   arrastrando una selección o un tirador, actualiza el rango seleccionado en tiempo real.
     * - ACTION_UP: si estaba arrastrando selección, la confirma; si fue un deslizamiento horizontal
     *   rápido, cambia de página; si fue un toque simple, revisa en orden si tocó una anotación,
     *   si debe cerrar una selección abierta, o si tocó izquierda/derecha/centro de la pantalla.
     * - ACTION_CANCEL: cancela el temporizador y el estado de arrastre si el sistema interrumpe el gesto.
     *
     * Qué necesita para funcionar:
     * - event: evento táctil {@link MotionEvent} entregado por Android.
     * - layoutTexto, paginaActual y listener para traducir coordenadas a texto o acciones.
     */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                downX = x;
                downY = y;
                downTimeMs = System.currentTimeMillis();
                seleccionandoPorArrastre = false;
                modoTirador = 0;

                // ¿Tocó uno de los tiradores morados de una selección ya abierta? (zona generosa de 24 dp)
                float radioHit = Ui.dp(getContext(), 24);
                if (selLocalInicio >= 0 && selLocalFin > selLocalInicio) {
                    if (tiradorIniX >= 0 && Math.hypot(x - tiradorIniX, y - tiradorIniY) <= radioHit) {
                        // Al arrastrar el tirador inicial, dejamos fijo el final como ancla
                        seleccionandoPorArrastre = true;
                        modoTirador = 1;
                        anclaChar = selLocalFin;
                        if (listener != null) listener.alLimpiarSeleccion();
                        return true;
                    }
                    if (tiradorFinX >= 0 && Math.hypot(x - tiradorFinX, y - tiradorFinY) <= radioHit) {
                        // Al arrastrar el tirador final, dejamos fijo el inicio como ancla
                        seleccionandoPorArrastre = true;
                        modoTirador = 2;
                        anclaChar = selLocalInicio;
                        if (listener != null) listener.alLimpiarSeleccion();
                        return true;
                    }
                }

                // Programamos la detección de pulsación larga solo si la página tiene texto seleccionable
                if (paginaActual != null && !paginaActual.isSoloImagen() && layoutTexto != null) {
                    handler.postDelayed(activarLongPress, 290);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx = x - downX;
                float dy = y - downY;
                // Si el usuario desliza el dedo antes de que se dispare el long press, lo cancelamos
                if (!seleccionandoPorArrastre && Math.hypot(dx, dy) > touchSlop) {
                    handler.removeCallbacks(activarLongPress);
                }
                // Si estamos seleccionando por arrastre, recalculamos inicio y fin entre el ancla y el dedo
                if (seleccionandoPorArrastre && layoutTexto != null && paginaActual != null) {
                    int idx = obtenerIndiceCaracter(x, y);
                    if (idx >= 0 && idx != anclaChar) {
                        selLocalInicio = Math.min(anclaChar, idx);
                        selLocalFin = Math.max(anclaChar, idx);
                        invalidate();
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(activarLongPress);
                if (seleccionandoPorArrastre) {
                    seleccionandoPorArrastre = false;
                    notificarSeleccionActual();
                    return true;
                }

                float dx = x - downX;
                float dy = y - downY;
                long dt = Math.max(1, System.currentTimeMillis() - downTimeMs);

                // 1. Deslizamiento horizontal rápido para cambiar de página (más de 45 dp y claramente horizontal)
                if (Math.abs(dx) > Ui.dp(getContext(), 45) && Math.abs(dx) > Math.abs(dy) * 1.5f && dt < 600) {
                    if (selLocalInicio >= 0) {
                        limpiarSeleccion();
                        if (listener != null) listener.alLimpiarSeleccion();
                    }
                    if (listener != null) {
                        listener.alCambiarPagina(dx < 0 ? 1 : -1);
                    }
                    return true;
                }

                // 2. Toque simple (el dedo apenas se movió)
                if (Math.hypot(dx, dy) <= touchSlop * 1.5f) {
                    // ¿Tocó un subrayado/resaltado existente? Lo seleccionamos y abrimos la barra contextual
                    if (paginaActual != null && layoutTexto != null) {
                        int idx = obtenerIndiceCaracter(x, y);
                        Anotacion tocada = buscarAnotacionEnIndiceLocal(idx);
                        if (tocada != null) {
                            selLocalInicio = Math.max(0, tocada.getInicioGlobal() - paginaActual.getInicioGlobal());
                            selLocalFin = Math.min(paginaActual.getTexto().length(),
                                    tocada.getFinGlobal() - paginaActual.getInicioGlobal());
                            invalidate();
                            notificarConAnotacion(tocada);
                            return true;
                        }
                    }

                    // Si había una selección abierta, un toque fuera simplemente la cierra
                    if (selLocalInicio >= 0) {
                        limpiarSeleccion();
                        if (listener != null) listener.alLimpiarSeleccion();
                        return true;
                    }

                    // Toque en el lado izquierdo (24%) -> página anterior; lado derecho (24%) -> siguiente; centro -> HUD
                    int w = getWidth();
                    if (w > 0 && listener != null) {
                        if (x < w * 0.24f) {
                            listener.alCambiarPagina(-1);
                        } else if (x > w * 0.76f) {
                            listener.alCambiarPagina(1);
                        } else {
                            listener.alAlternarHud();
                        }
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(activarLongPress);
                seleccionandoPorArrastre = false;
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    /**
     * Qué hace:
     * Toma el rango local seleccionado (selLocalInicio..selLocalFin), extrae el texto limpio,
     * lo traduce a índices globales del libro, comprueba si se cruza con alguna anotación existente
     * y avisa al listener enviándole un objeto {@link SeleccionTexto}.
     *
     * Qué necesita para funcionar:
     * Que paginaActual exista, que haya un rango válido seleccionado y que listener esté asignado.
     */
    private void notificarSeleccionActual() {
        if (paginaActual == null || selLocalInicio < 0 || selLocalFin <= selLocalInicio) {
            return;
        }
        String txt = paginaActual.getTexto().substring(selLocalInicio, selLocalFin).trim();
        if (txt.isEmpty()) {
            limpiarSeleccion();
            return;
        }
        int gIni = paginaActual.getInicioGlobal() + selLocalInicio;
        int gFin = paginaActual.getInicioGlobal() + selLocalFin;
        Anotacion solapada = buscarAnotacionSolapada(gIni, gFin);
        if (listener != null) {
            listener.alSeleccionarTexto(new SeleccionTexto(
                    gIni, gFin, txt, solapada, calcularCajaEnvolvente(selLocalInicio, selLocalFin)));
        }
    }

    /**
     * Qué hace:
     * Notifica al listener que el usuario tocó una anotación existente, enviando sus datos
     * y el rectángulo visual que ocupa en la página actual.
     *
     * Qué necesita para funcionar:
     * - a: la {@link Anotacion} tocada por el usuario.
     * - paginaActual y listener no nulos.
     */
    private void notificarConAnotacion(Anotacion a) {
        if (paginaActual == null || a == null || listener == null) {
            return;
        }
        listener.alSeleccionarTexto(new SeleccionTexto(
                a.getInicioGlobal(), a.getFinGlobal(), a.getTextoSeleccionado(),
                a, calcularCajaEnvolvente(selLocalInicio, selLocalFin)));
    }

    /**
     * Qué hace:
     * Busca si existe alguna anotación en esta página que cubra la posición de carácter tocada.
     *
     * Qué necesita para funcionar:
     * - idxLocal: índice del carácter dentro del texto de paginaActual.
     * - anotacionesPagina: lista filtrada de anotaciones visibles en esta página.
     */
    private Anotacion buscarAnotacionEnIndiceLocal(int idxLocal) {
        if (paginaActual == null || idxLocal < 0) return null;
        int g = paginaActual.getInicioGlobal() + idxLocal;
        for (Anotacion a : anotacionesPagina) {
            if (g >= a.getInicioGlobal() && g <= a.getFinGlobal()) {
                return a;
            }
        }
        return null;
    }

    /**
     * Qué hace:
     * Busca la primera anotación de esta página cuyo rango global se solape con el rango indicado.
     *
     * Qué necesita para funcionar:
     * - gIni / gFin: inicio y fin globales del texto seleccionado.
     * - anotacionesPagina: anotaciones presentes en la página actual.
     */
    private Anotacion buscarAnotacionSolapada(int gIni, int gFin) {
        for (Anotacion a : anotacionesPagina) {
            if (a.getFinGlobal() > gIni && a.getInicioGlobal() < gFin) {
                return a;
            }
        }
        return null;
    }

    /**
     * Qué hace:
     * Convierte una coordenada táctil (touchX, touchY) de la pantalla en el índice exacto del
     * carácter más cercano dentro del texto de la página, usando {@link StaticLayout}.
     *
     * Qué necesita para funcionar:
     * - touchX, touchY: posición del dedo en píxeles respecto a esta vista.
     * - layoutTexto, padHorizontalPx y textoOffsetY para restar márgenes y consultar línea y columna.
     */
    private int obtenerIndiceCaracter(float touchX, float touchY) {
        if (layoutTexto == null || paginaActual == null) return -1;
        String txt = paginaActual.getTexto();
        if (txt.isEmpty()) return -1;

        // Restamos los márgenes para pasar de coordenadas de la vista a coordenadas internas del StaticLayout
        int lx = Math.round(touchX - padHorizontalPx);
        int ly = Math.round(touchY - textoOffsetY);
        // Primero hallamos qué línea de texto está en esa altura vertical
        int linea = layoutTexto.getLineForVertical(Math.max(0, ly));
        linea = Math.max(0, Math.min(layoutTexto.getLineCount() - 1, linea));
        // Luego hallamos qué carácter dentro de esa línea está en la posición horizontal lx
        int off = layoutTexto.getOffsetForHorizontal(linea, Math.max(0, lx));
        return Math.max(0, Math.min(txt.length(), off));
    }

    /**
     * Qué hace:
     * Expande un índice de carácter hacia la izquierda y hacia la derecha hasta encontrar espacios
     * en blanco, seleccionando así la palabra completa donde el usuario mantuvo pulsado.
     *
     * Qué necesita para funcionar:
     * - idx: índice local inicial donde cayó el toque.
     * - paginaActual con su texto cargado.
     */
    private void seleccionarPalabraEn(int idx) {
        String txt = paginaActual.getTexto();
        if (txt.isEmpty()) return;
        int pos = Math.min(idx, txt.length() - 1);
        // Si el toque cayó sobre un espacio, retrocedemos hasta la letra anterior
        while (pos > 0 && Character.isWhitespace(txt.charAt(pos))) {
            pos--;
        }
        int ini = pos;
        int fin = pos;
        // Buscamos el comienzo de la palabra hacia atrás
        while (ini > 0 && !Character.isWhitespace(txt.charAt(ini - 1))) {
            ini--;
        }
        // Buscamos el final de la palabra hacia adelante
        while (fin < txt.length() && !Character.isWhitespace(txt.charAt(fin))) {
            fin++;
        }
        if (fin > ini) {
            selLocalInicio = ini;
            selLocalFin = fin;
        }
    }

    /**
     * Qué hace:
     * Calcula una lista de rectángulos (uno por cada línea que atraviesa el rango de caracteres
     * ini..fin) en coordenadas reales de esta vista. Sirve tanto para dibujar resaltados/subrayados
     * como para dibujar la selección morada y sus tiradores.
     *
     * Qué necesita para funcionar:
     * - ini / fin: índices locales de inicio y fin dentro del texto de la página.
     * - layoutTexto, padHorizontalPx y textoOffsetY para convertir posiciones de línea a RectF en pantalla.
     */
    private List<RectF> calcularCajasRango(int ini, int fin) {
        List<RectF> res = new ArrayList<>();
        if (layoutTexto == null || fin <= ini) return res;

        int lineaIni = layoutTexto.getLineForOffset(ini);
        int lineaFin = layoutTexto.getLineForOffset(Math.max(ini, fin - 1));

        // Recorremos cada línea cubierta por el rango y construimos su rectángulo exacto
        for (int l = lineaIni; l <= lineaFin; l++) {
            int segIni = (l == lineaIni) ? ini : layoutTexto.getLineStart(l);
            int segFin = (l == lineaFin) ? fin : layoutTexto.getLineVisibleEnd(l);
            if (segFin <= segIni) continue;

            // En la primera línea empezamos en el carácter exacto; en las siguientes desde el borde izquierdo
            float x1 = (l == lineaIni) ? layoutTexto.getPrimaryHorizontal(segIni) : layoutTexto.getLineLeft(l);
            // En la última línea terminamos en el carácter exacto (si no llega al final); si no, en el borde derecho visible
            float x2 = (l == lineaFin && segFin < layoutTexto.getLineEnd(l))
                    ? layoutTexto.getPrimaryHorizontal(segFin)
                    : layoutTexto.getLineMax(l) + layoutTexto.getLineLeft(l);
            float minX = Math.min(x1, x2);
            float maxX = Math.max(x1, x2);
            if (maxX <= minX + 1f) continue;

            float top = textoOffsetY + layoutTexto.getLineTop(l);
            float bottom = textoOffsetY + layoutTexto.getLineBottom(l);
            res.add(new RectF(padHorizontalPx + minX, top, padHorizontalPx + maxX, bottom));
        }
        return res;
    }

    /**
     * Qué hace:
     * Combina todas las cajas de línea de un rango de texto en un único rectángulo grande que
     * las envuelve a todas, útil para saber en qué zona de la pantalla colocar la barra flotante.
     *
     * Qué necesita para funcionar:
     * - ini / fin: índices locales del rango seleccionado.
     */
    private RectF calcularCajaEnvolvente(int ini, int fin) {
        List<RectF> cajas = calcularCajasRango(ini, fin);
        if (cajas.isEmpty()) return null;
        RectF env = new RectF(cajas.get(0));
        for (int i = 1; i < cajas.size(); i++) {
            env.union(cajas.get(i));
        }
        return env;
    }

    /**
     * Qué hace:
     * Decodifica una imagen desde un arreglo de bytes evitando quedarse sin memoria (OutOfMemoryError):
     * primero lee solo sus dimensiones sin cargarla en RAM y luego calcula un factor de reducción
     * (inSampleSize) acorde a la altura de la pantalla antes de decodificar el Bitmap definitivo.
     *
     * Qué necesita para funcionar:
     * - bytes: contenido binario de la imagen (JPG, PNG, etc.).
     * - getResources().getDisplayMetrics(): altura de la pantalla para decidir el tamaño máximo.
     */
    private Bitmap decodificarSeguro(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return null;
        try {
            // Pasada 1: leer solo el ancho y alto originales sin reservar memoria para los píxeles
            BitmapFactory.Options lim = new BitmapFactory.Options();
            lim.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, lim);
            int maxDim = Math.max(1080, getResources().getDisplayMetrics().heightPixels);
            // Pasada 2: decodificar reduciendo la resolución si la imagen es más grande que la pantalla
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inSampleSize = Math.max(1, Math.max(lim.outWidth, lim.outHeight) / maxDim);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, op);
        } catch (Throwable t) {
            return null;
        }
    }
}
