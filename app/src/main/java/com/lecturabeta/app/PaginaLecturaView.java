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
 * Lienzo de página de lectura horizontal sin scroll vertical:
 * - Renderiza páginas paginadas con {@link StaticLayout}, páginas de portada/imagen o PDF visual
 * - Dibuja subrayados de línea recta (priorizando verde), resaltados sólidos, líneas onduladas y puntos de nota
 * - Permite cambiar de página tocando el lado izquierdo/derecho o deslizando horizontalmente
 * - Permite seleccionar texto manteniendo pulsado o arrastrando los tiradores morados
 */
public class PaginaLecturaView extends View {

    public static class SeleccionTexto {
        public final int inicioGlobal;
        public final int finGlobal;
        public final String texto;
        public final Anotacion anotacionExistente;
        public final RectF limitesEnVista;

        public SeleccionTexto(int inicioGlobal, int finGlobal, String texto,
                              Anotacion anotacionExistente, RectF limitesEnVista) {
            this.inicioGlobal = inicioGlobal;
            this.finGlobal = finGlobal;
            this.texto = texto;
            this.anotacionExistente = anotacionExistente;
            this.limitesEnVista = limitesEnVista;
        }
    }

    public interface ListenerInteraccion {
        void alCambiarPagina(int delta);
        void alAlternarHud();
        void alSeleccionarTexto(SeleccionTexto seleccion);
        void alLimpiarSeleccion();
    }

    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintAnotacion = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintImagen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());

    private PaginaPaginada paginaActual;
    private Bitmap bitmapPaginaCompleta;
    private Bitmap bitmapCabecera;
    private StaticLayout layoutTexto;
    private List<Anotacion> anotacionesPagina = new ArrayList<>();

    private int padHorizontalPx;
    private int padVerticalPx;
    private int altoCabeceraMaxPx;
    private float textoOffsetY;

    private int selLocalInicio = -1;
    private int selLocalFin = -1;
    private int busquedaGlobalIni = -1;
    private int busquedaGlobalFin = -1;

    // Coordenadas de tiradores morados para permitir re-arrastrarlos
    private float tiradorIniX = -1, tiradorIniY = -1;
    private float tiradorFinX = -1, tiradorFinY = -1;

    // Estado táctil
    private float downX, downY;
    private long downTimeMs;
    private boolean seleccionandoPorArrastre = false;
    private int modoTirador = 0; // 0 = nuevo ancla, 1 = moviendo inicio, 2 = moviendo fin
    private int anclaChar = -1;
    private final int touchSlop;

    private ListenerInteraccion listener;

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

    public PaginaLecturaView(Context context) {
        super(context);
        padHorizontalPx = Ui.dp(context, 18);
        padVerticalPx = Ui.dp(context, 10);
        altoCabeceraMaxPx = Ui.dp(context, 78);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    public void setListener(ListenerInteraccion listener) {
        this.listener = listener;
    }

    public int getAnchoTextoDisponible(int anchoVista) {
        return Math.max(180, anchoVista - padHorizontalPx * 2);
    }

    public int getAltoTextoDisponible(int altoVista) {
        return Math.max(180, altoVista - padVerticalPx * 2);
    }

    public int getReservaCabeceraPx() {
        return altoCabeceraMaxPx + Ui.dp(getContext(), 12);
    }

    public TextPaint configurarYObtenerTextPaint(float tamanoSp, int colorTexto) {
        textPaint.setTextSize(Ui.spPx(getContext(), tamanoSp));
        textPaint.setColor(colorTexto);
        return textPaint;
    }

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

    public void actualizarAnotaciones(List<Anotacion> todasAnotaciones) {
        filtrarAnotaciones(todasAnotaciones);
        invalidate();
    }

    public void limpiarSeleccion() {
        selLocalInicio = -1;
        selLocalFin = -1;
        tiradorIniX = tiradorFinX = -1;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        reconstruirLayoutTexto();
    }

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

    private void filtrarAnotaciones(List<Anotacion> todas) {
        anotacionesPagina = new ArrayList<>();
        if (paginaActual == null || todas == null) {
            return;
        }
        int pIni = paginaActual.getInicioGlobal();
        int pFin = paginaActual.getFinGlobal();
        for (Anotacion a : todas) {
            if (a.getFinGlobal() > pIni && a.getInicioGlobal() < pFin) {
                anotacionesPagina.add(a);
            }
        }
    }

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

        textoOffsetY = padVerticalPx;
        if (bitmapCabecera != null && !bitmapCabecera.isRecycled()) {
            dibujarBitmapCentrado(canvas, bitmapCabecera,
                    padHorizontalPx, padVerticalPx,
                    w - padHorizontalPx * 2, altoCabeceraMaxPx);
            textoOffsetY += getReservaCabeceraPx();
        }

        if (layoutTexto == null) {
            reconstruirLayoutTexto();
        }
        if (layoutTexto == null) {
            return;
        }

        int len = paginaActual.getTexto().length();

        // 2. Resaltado de coincidencia de búsqueda activa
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

        // 3. Resaltados de fondo (antes del texto)
        for (Anotacion a : anotacionesPagina) {
            if (a.getEstilo() != EstiloSubrayado.RESALTADO) {
                continue;
            }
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

        // 4. Fondo morado de selección activa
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

        // 5. Texto de la página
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
                if (i == cajas.size() - 1 && a.tieneNota()) {
                    paintAnotacion.setStyle(Paint.Style.FILL);
                    paintAnotacion.setColor(col);
                    canvas.drawCircle(r.right + Ui.dp(getContext(), 4),
                            r.top + Ui.dp(getContext(), 5), Ui.dp(getContext(), 3.5f), paintAnotacion);
                }
            }
        }

        // 7. Tiradores morados de selección activa (estilo imagen 3)
        if (cajasSel != null && !cajasSel.isEmpty()) {
            RectF primera = cajasSel.get(0);
            RectF ultima = cajasSel.get(cajasSel.size() - 1);
            paintAnotacion.setColor(Ui.ACENTO_SELECCION);
            paintAnotacion.setStrokeWidth(Ui.dp(getContext(), 2f));
            float rBola = Ui.dp(getContext(), 5.8f);

            paintAnotacion.setStyle(Paint.Style.STROKE);
            canvas.drawLine(primera.left, primera.top, primera.left, primera.bottom, paintAnotacion);
            canvas.drawLine(ultima.right, ultima.top, ultima.right, ultima.bottom, paintAnotacion);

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

    private void dibujarOnda(Canvas canvas, float x, float y, float ancho, int color) {
        if (ancho <= 2f) return;
        Path path = new Path();
        float paso = Ui.dp(getContext(), 4f);
        float amp = Ui.dp(getContext(), 1.6f);
        path.moveTo(x, y);
        boolean arriba = true;
        float cx = x + paso;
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

    private void dibujarBitmapCentrado(Canvas canvas, Bitmap bmp, int areaX, int areaY, int areaW, int areaH) {
        if (areaW <= 0 || areaH <= 0) return;
        float escala = Math.min(areaW / (float) bmp.getWidth(), areaH / (float) bmp.getHeight());
        int dw = Math.max(1, Math.round(bmp.getWidth() * escala));
        int dh = Math.max(1, Math.round(bmp.getHeight() * escala));
        int dx = areaX + (areaW - dw) / 2;
        int dy = areaY + (areaH - dh) / 2;
        canvas.drawBitmap(bmp, null, new Rect(dx, dy, dx + dw, dy + dh), paintImagen);
    }

    // ---------------------------------------------------------- Gestos táctiles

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

                // ¿Tocó uno de los tiradores morados de una selección ya abierta?
                float radioHit = Ui.dp(getContext(), 24);
                if (selLocalInicio >= 0 && selLocalFin > selLocalInicio) {
                    if (tiradorIniX >= 0 && Math.hypot(x - tiradorIniX, y - tiradorIniY) <= radioHit) {
                        seleccionandoPorArrastre = true;
                        modoTirador = 1;
                        anclaChar = selLocalFin;
                        if (listener != null) listener.alLimpiarSeleccion();
                        return true;
                    }
                    if (tiradorFinX >= 0 && Math.hypot(x - tiradorFinX, y - tiradorFinY) <= radioHit) {
                        seleccionandoPorArrastre = true;
                        modoTirador = 2;
                        anclaChar = selLocalInicio;
                        if (listener != null) listener.alLimpiarSeleccion();
                        return true;
                    }
                }

                if (paginaActual != null && !paginaActual.isSoloImagen() && layoutTexto != null) {
                    handler.postDelayed(activarLongPress, 290);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx = x - downX;
                float dy = y - downY;
                if (!seleccionandoPorArrastre && Math.hypot(dx, dy) > touchSlop) {
                    handler.removeCallbacks(activarLongPress);
                }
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

                // 1. Deslizamiento horizontal para cambiar de página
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

                // 2. Toque simple
                if (Math.hypot(dx, dy) <= touchSlop * 1.5f) {
                    // ¿Tocó un subrayado/resaltado existente?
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

                    // Si había una selección abierta, un toque fuera la cierra
                    if (selLocalInicio >= 0) {
                        limpiarSeleccion();
                        if (listener != null) listener.alLimpiarSeleccion();
                        return true;
                    }

                    // Toque en el lado izquierdo -> página anterior; lado derecho -> página siguiente; centro -> HUD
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

    private void notificarConAnotacion(Anotacion a) {
        if (paginaActual == null || a == null || listener == null) {
            return;
        }
        listener.alSeleccionarTexto(new SeleccionTexto(
                a.getInicioGlobal(), a.getFinGlobal(), a.getTextoSeleccionado(),
                a, calcularCajaEnvolvente(selLocalInicio, selLocalFin)));
    }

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

    private Anotacion buscarAnotacionSolapada(int gIni, int gFin) {
        for (Anotacion a : anotacionesPagina) {
            if (a.getFinGlobal() > gIni && a.getInicioGlobal() < gFin) {
                return a;
            }
        }
        return null;
    }

    private int obtenerIndiceCaracter(float touchX, float touchY) {
        if (layoutTexto == null || paginaActual == null) return -1;
        String txt = paginaActual.getTexto();
        if (txt.isEmpty()) return -1;

        int lx = Math.round(touchX - padHorizontalPx);
        int ly = Math.round(touchY - textoOffsetY);
        int linea = layoutTexto.getLineForVertical(Math.max(0, ly));
        linea = Math.max(0, Math.min(layoutTexto.getLineCount() - 1, linea));
        int off = layoutTexto.getOffsetForHorizontal(linea, Math.max(0, lx));
        return Math.max(0, Math.min(txt.length(), off));
    }

    private void seleccionarPalabraEn(int idx) {
        String txt = paginaActual.getTexto();
        if (txt.isEmpty()) return;
        int pos = Math.min(idx, txt.length() - 1);
        while (pos > 0 && Character.isWhitespace(txt.charAt(pos))) {
            pos--;
        }
        int ini = pos;
        int fin = pos;
        while (ini > 0 && !Character.isWhitespace(txt.charAt(ini - 1))) {
            ini--;
        }
        while (fin < txt.length() && !Character.isWhitespace(txt.charAt(fin))) {
            fin++;
        }
        if (fin > ini) {
            selLocalInicio = ini;
            selLocalFin = fin;
        }
    }

    private List<RectF> calcularCajasRango(int ini, int fin) {
        List<RectF> res = new ArrayList<>();
        if (layoutTexto == null || fin <= ini) return res;

        int lineaIni = layoutTexto.getLineForOffset(ini);
        int lineaFin = layoutTexto.getLineForOffset(Math.max(ini, fin - 1));

        for (int l = lineaIni; l <= lineaFin; l++) {
            int segIni = (l == lineaIni) ? ini : layoutTexto.getLineStart(l);
            int segFin = (l == lineaFin) ? fin : layoutTexto.getLineVisibleEnd(l);
            if (segFin <= segIni) continue;

            float x1 = (l == lineaIni) ? layoutTexto.getPrimaryHorizontal(segIni) : layoutTexto.getLineLeft(l);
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

    private RectF calcularCajaEnvolvente(int ini, int fin) {
        List<RectF> cajas = calcularCajasRango(ini, fin);
        if (cajas.isEmpty()) return null;
        RectF env = new RectF(cajas.get(0));
        for (int i = 1; i < cajas.size(); i++) {
            env.union(cajas.get(i));
        }
        return env;
    }

    private Bitmap decodificarSeguro(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return null;
        try {
            BitmapFactory.Options lim = new BitmapFactory.Options();
            lim.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, lim);
            int maxDim = Math.max(1080, getResources().getDisplayMetrics().heightPixels);
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inSampleSize = Math.max(1, Math.max(lim.outWidth, lim.outHeight) / maxDim);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, op);
        } catch (Throwable t) {
            return null;
        }
    }
}
