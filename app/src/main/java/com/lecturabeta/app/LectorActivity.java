package com.lecturabeta.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.lecturabeta.app.PaginaLecturaView.SeleccionTexto;
import com.lecturabeta.app.datos.BibliotecaRepositorio;
import com.lecturabeta.app.datos.BibliotecaRepositorio.DatosAnotacionLibro;
import com.lecturabeta.app.modelo.Anotacion;
import com.lecturabeta.app.modelo.ContenidoLibro;
import com.lecturabeta.app.modelo.EstiloSubrayado;
import com.lecturabeta.app.modelo.Libro;
import com.lecturabeta.app.modelo.Marcador;
import com.lecturabeta.app.modelo.PreferenciasLector;
import com.lecturabeta.app.modelo.ResultadoBusqueda;
import com.lecturabeta.app.modelo.TipoFormato;
import com.lecturabeta.app.servicio.EpubParserServicio;
import com.lecturabeta.app.servicio.PaginadorAndroid;
import com.lecturabeta.app.servicio.PaginadorAndroid.PaginaPaginada;
import com.lecturabeta.app.servicio.PdfParserServicio;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Actividad de lectura unificada (EPUB y PDF) idéntica a LectorVista de escritorio:
 * - Paginación horizontal del tamaño exacto de la pantalla (~344 páginas en Hooked)
 * - Cambio de página tocando los laterales de la página o deslizando horizontalmente (sin botones Anterior/Siguiente)
 * - Barra superior con Atrás, Título/Capítulo, 5 estrellas, Buscar palabras (🔍) y Lista de notas/subrayados (☰)
 *   (sin botones Capítulos, A-, A+ ni Claro/Oscuro, que viven en el menú lateral de Ajustes)
 * - Barra contextual flotante al mantener pulsado texto con subrayado verde prioritario, resaltado, ondulado,
 *   notas vinculadas, copiar, borrar, marcador y búsqueda.
 */
public class LectorActivity extends Activity {

    private BibliotecaRepositorio repo;
    private Libro libro;
    private ContenidoLibro contenido;
    private DatosAnotacionLibro datosAnotacion;

    private final EpubParserServicio epubParser = new EpubParserServicio();
    private final PdfParserServicio pdfParser = new PdfParserServicio();
    private final PaginadorAndroid paginador = new PaginadorAndroid();

    private FrameLayout raiz;
    private LinearLayout barraSuperior;
    private LinearLayout barraInferior;
    private View iconoAtrasView;
    private View iconoBuscarView;
    private View iconoNotasView;
    private TextView lblTitulo;
    private TextView lblCapitulo;
    private TextView btnModoPdf;
    private TextView lblPaginaEstado;
    private TextView lblPorcentajeEstado;
    private SeekBar sliderProgreso;
    private PaginaLecturaView paginaView;
    private BarraContextualView barraContextual;
    private ProgressBar cargando;
    private TextView toastView;

    private List<PaginaPaginada> paginas = Collections.emptyList();
    private int indicePaginaActual = 0;
    private int indicePaginaPdfOriginal = 0;

    private SeleccionTexto seleccionActiva;
    private int busquedaResaltadaIni = -1;
    private int busquedaResaltadaFin = -1;
    private boolean hudVisible = true;
    private boolean actualizandoSlider = false;
    private int ultimoAnchoPaginado = -1;
    private int ultimoAltoPaginado = -1;

    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable ocultarToastRunnable = () -> {
        if (toastView != null) toastView.setVisibility(View.GONE);
    };

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        repo = BibliotecaRepositorio.obtener(this);
        libro = repo.buscar(getIntent().getStringExtra("libroId"));
        if (libro == null || libro.getRutaCopiaLocal() == null || !new File(libro.getRutaCopiaLocal()).exists()) {
            Toast.makeText(this, "No se encontró el archivo del libro.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        datosAnotacion = repo.cargarAnotacionesLibro(libro.getId());
        indicePaginaPdfOriginal = libro.getPaginaActual();

        setContentView(construirUi());
        aplicarTemaGlobal();

        PreferenciasLector prefs = repo.obtenerPreferencias();
        barraContextual.configurarEstado(prefs.getEstiloPredeterminado(), prefs.getColorSubrayadoPredeterminado());

        cargarContenidoAsync();
    }

    @Override
    protected void onResume() {
        super.onResume();
        aplicarTemaGlobal();
        if (contenido != null && !libro.isModoPdfOriginal()) {
            ultimoAnchoPaginado = -1;
            repaginarSiListo();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (libro != null) {
            repo.guardar(libro);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        ocultarBarraContextual();
        paginaView.limpiarSeleccion();
        ultimoAnchoPaginado = -1;
        paginaView.post(this::repaginarSiListo);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (barraContextual != null && barraContextual.getVisibility() == View.VISIBLE) {
            ocultarBarraContextual();
            paginaView.limpiarSeleccion();
            return;
        }
        if (libro != null) {
            repo.guardar(libro);
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        hilo.shutdownNow();
    }

    // ---------------------------------------------------------- Construcción UI

    private View construirUi() {
        raiz = new FrameLayout(this);

        LinearLayout columnaPrincipal = new LinearLayout(this);
        columnaPrincipal.setOrientation(LinearLayout.VERTICAL);

        // 1. Barra superior (Atrás, Título+Capítulo, Estrellas, PDF Original opcional, Buscar 🔍, Notas ☰)
        barraSuperior = new LinearLayout(this);
        barraSuperior.setOrientation(LinearLayout.HORIZONTAL);
        barraSuperior.setGravity(Gravity.CENTER_VERTICAL);
        barraSuperior.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));

        FrameLayout btnAtras = new FrameLayout(this);
        btnAtras.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        iconoAtrasView = Ui.crearVistaIcono(this, Ui.TipoIcono.FLECHA_ATRAS, 20, Ui.TEXTO_PRIMARIO);
        btnAtras.addView(iconoAtrasView);
        btnAtras.setOnClickListener(v -> {
            if (libro != null) repo.guardar(libro);
            finish();
        });
        barraSuperior.addView(btnAtras);

        LinearLayout infoTitulo = new LinearLayout(this);
        infoTitulo.setOrientation(LinearLayout.VERTICAL);
        infoTitulo.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 6), 0);
        lblTitulo = Ui.texto(this, libro.getTitulo(), 13f, Ui.TEXTO_PRIMARIO);
        lblTitulo.setTypeface(null, Typeface.BOLD);
        lblTitulo.setSingleLine(true);
        lblTitulo.setEllipsize(TextUtils.TruncateAt.END);
        lblCapitulo = Ui.texto(this, libro.getAutor(), 11f, Ui.TEXTO_SECUNDARIO);
        lblCapitulo.setSingleLine(true);
        lblCapitulo.setEllipsize(TextUtils.TruncateAt.END);
        infoTitulo.addView(lblTitulo);
        infoTitulo.addView(lblCapitulo);
        barraSuperior.addView(infoTitulo, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout estrellasBarra = MainActivity.crearSelectorEstrellas(
                this, libro.getCalificacion(), 13, nuevaCal -> {
                    libro.setCalificacion(nuevaCal);
                    repo.actualizarCalificacion(libro.getId(), nuevaCal);
                    mostrarToast("Calificación: " + nuevaCal + "/5 ★");
                });
        barraSuperior.addView(estrellasBarra);

        btnModoPdf = Ui.botonSecundario(this, "PDF Original");
        btnModoPdf.setTextSize(10.5f);
        btnModoPdf.setPadding(Ui.dp(this, 8), Ui.dp(this, 5), Ui.dp(this, 8), Ui.dp(this, 5));
        btnModoPdf.setVisibility(libro.getFormato() == TipoFormato.PDF ? View.VISIBLE : View.GONE);
        btnModoPdf.setOnClickListener(v -> alternarModoPdf());
        LinearLayout.LayoutParams lpPdfBtn = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpPdfBtn.leftMargin = Ui.dp(this, 6);
        barraSuperior.addView(btnModoPdf, lpPdfBtn);

        FrameLayout btnBuscar = new FrameLayout(this);
        btnBuscar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
        iconoBuscarView = Ui.crearVistaIcono(this, Ui.TipoIcono.LUPA, 19, Ui.TEXTO_PRIMARIO);
        btnBuscar.addView(iconoBuscarView);
        btnBuscar.setOnClickListener(v -> abrirDialogoBusqueda(""));
        barraSuperior.addView(btnBuscar);

        FrameLayout btnNotas = new FrameLayout(this);
        btnNotas.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
        iconoNotasView = Ui.crearVistaIcono(this, Ui.TipoIcono.LISTA_NOTAS, 19, Ui.TEXTO_PRIMARIO);
        btnNotas.addView(iconoNotasView);
        btnNotas.setOnClickListener(v -> abrirDialogoNotas());
        barraSuperior.addView(btnNotas);

        columnaPrincipal.addView(barraSuperior, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2. Lienzo central de página horizontal
        FrameLayout contenedorCentro = new FrameLayout(this);
        paginaView = new PaginaLecturaView(this);
        paginaView.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
            int nw = right - left;
            int nh = bottom - top;
            if (nw > 0 && nh > 0 && (nw != ultimoAnchoPaginado || nh != ultimoAltoPaginado)) {
                repaginarSiListo();
            }
        });
        paginaView.setListener(new PaginaLecturaView.ListenerInteraccion() {
            @Override
            public void alCambiarPagina(int delta) {
                navegarPagina(delta);
            }

            @Override
            public void alAlternarHud() {
                alternarHud();
            }

            @Override
            public void alSeleccionarTexto(SeleccionTexto seleccion) {
                alRecibirSeleccion(seleccion);
            }

            @Override
            public void alLimpiarSeleccion() {
                ocultarBarraContextual();
            }
        });
        contenedorCentro.addView(paginaView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        cargando = new ProgressBar(this);
        cargando.setVisibility(View.GONE);
        contenedorCentro.addView(cargando, new FrameLayout.LayoutParams(
                Ui.dp(this, 42), Ui.dp(this, 42), Gravity.CENTER));

        columnaPrincipal.addView(contenedorCentro, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 3. Barra inferior (Página X de Y + XX% + SeekBar deslizable, SIN botones Anterior/Siguiente)
        barraInferior = new LinearLayout(this);
        barraInferior.setOrientation(LinearLayout.VERTICAL);
        barraInferior.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 10));

        LinearLayout filaEstado = new LinearLayout(this);
        filaEstado.setOrientation(LinearLayout.HORIZONTAL);
        filaEstado.setGravity(Gravity.CENTER_VERTICAL);

        lblPaginaEstado = Ui.texto(this, "", 11f, Ui.TEXTO_SECUNDARIO);
        lblPorcentajeEstado = Ui.texto(this, "", 11f, Ui.VERDE_PRIORIDAD);
        lblPorcentajeEstado.setTypeface(null, Typeface.BOLD);

        filaEstado.addView(lblPaginaEstado, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        filaEstado.addView(lblPorcentajeEstado);
        barraInferior.addView(filaEstado);

        sliderProgreso = new SeekBar(this);
        sliderProgreso.setMax(1);
        sliderProgreso.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && !actualizandoSlider) {
                    saltarAPagina(progress, false);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        barraInferior.addView(sliderProgreso, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        columnaPrincipal.addView(barraInferior, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        raiz.addView(columnaPrincipal, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 4. Barra contextual flotante
        barraContextual = new BarraContextualView(this);
        barraContextual.setVisibility(View.GONE);
        configurarAccionesBarraContextual();
        raiz.addView(barraContextual, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 5. Toast propio
        toastView = Ui.texto(this, "", 12f, Ui.TEXTO_PRIMARIO);
        toastView.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        toastView.setBackground(Ui.cajaRedondeada(Ui.ELEVADO, Ui.dp(this, 999), Ui.VERDE_PRIORIDAD, Ui.dp(this, 1)));
        toastView.setVisibility(View.GONE);
        FrameLayout.LayoutParams lpToast = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lpToast.setMargins(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 68));
        raiz.addView(toastView, lpToast);

        return raiz;
    }

    private void configurarAccionesBarraContextual() {
        barraContextual.setAlAplicarEstilo((estilo, colorHex) -> aplicarEstiloASeleccion(estilo, colorHex, true));
        barraContextual.setAlElegirColorPersonalizado(colorHex -> {
            PreferenciasLector prefs = repo.obtenerPreferencias();
            prefs.setColorSubrayadoPredeterminado(colorHex);
            repo.guardarPreferencias(prefs);
        });
        barraContextual.setAlCopiar(this::copiarSeleccion);
        barraContextual.setAlBorrar(this::borrarAnotacionDeSeleccion);
        barraContextual.setAlCrearNota(this::abrirDialogoNotaVinculada);
        barraContextual.setAlBuscar(() -> {
            String q = seleccionActiva != null ? seleccionActiva.texto : "";
            ocultarBarraContextual();
            paginaView.limpiarSeleccion();
            abrirDialogoBusqueda(q);
        });
        barraContextual.setAlAgregarMarcador(this::guardarMarcadorActual);
        barraContextual.setAlAbrirListaNotas(() -> {
            ocultarBarraContextual();
            paginaView.limpiarSeleccion();
            abrirDialogoNotas();
        });
    }

    // ---------------------------------------------------------- Carga y paginación

    private void cargarContenidoAsync() {
        cargando.setVisibility(View.VISIBLE);
        final File archivo = new File(libro.getRutaCopiaLocal());
        hilo.execute(() -> {
            try {
                final ContenidoLibro cargado = (libro.getFormato() == TipoFormato.EPUB)
                        ? epubParser.extraerContenido(archivo)
                        : pdfParser.extraerContenido(getApplicationContext(), archivo);

                uiHandler.post(() -> {
                    cargando.setVisibility(View.GONE);
                    contenido = cargado;

                    // Si proviene del APK antiguo de 66 capítulos, migrar su % a posicionGlobal
                    if (!libro.isMigradoPaginacion()) {
                        if (libro.getProgresoPorcentaje() > 1.0 && contenido.getTextoCompleto().length() > 0) {
                            int estPos = (int) Math.round(
                                    (libro.getProgresoPorcentaje() / 100.0) * contenido.getTextoCompleto().length());
                            libro.setPosicionGlobal(Math.min(contenido.getTextoCompleto().length() - 1, Math.max(0, estPos)));
                        } else {
                            libro.setPaginaActual(0);
                            libro.setPosicionGlobal(0);
                        }
                        libro.setMigradoPaginacion(true);
                    }

                    if (libro.getFormato() == TipoFormato.PDF
                            && (!contenido.isTieneTextoExtraible() || libro.isModoPdfOriginal())) {
                        libro.setModoPdfOriginal(true);
                    }
                    actualizarBotonModoPdf();

                    if (libro.isModoPdfOriginal() && libro.getFormato() == TipoFormato.PDF) {
                        mostrarPaginaPdfOriginal();
                    } else {
                        repaginarSiListo();
                    }
                });
            } catch (Exception ex) {
                uiHandler.post(() -> {
                    cargando.setVisibility(View.GONE);
                    Toast.makeText(this, "No se pudo abrir el libro.", Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        });
    }

    private void repaginarSiListo() {
        if (contenido == null || libro == null || libro.isModoPdfOriginal()) {
            return;
        }
        int w = paginaView.getWidth();
        int h = paginaView.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        ultimoAnchoPaginado = w;
        ultimoAltoPaginado = h;

        PreferenciasLector prefs = repo.obtenerPreferencias();
        float tamSp = (float) prefs.getTamanoFuentePredeterminado();
        int colorTxt = Ui.colorTextoTema(prefs.getFondoLecturaHex());
        TextPaint tp = paginaView.configurarYObtenerTextPaint(tamSp, colorTxt);

        paginas = paginador.paginarContenido(
                contenido,
                tp,
                paginaView.getAnchoTextoDisponible(w),
                paginaView.getAltoTextoDisponible(h),
                paginaView.getReservaCabeceraPx()
        );

        if (libro.getPosicionGlobal() == 0 && libro.getPaginaActual() < paginas.size()) {
            indicePaginaActual = libro.getPaginaActual();
        } else {
            indicePaginaActual = paginador.encontrarIndicePagina(paginas, libro.getPosicionGlobal());
        }
        mostrarPaginaTextoActual(false, 0);
    }

    private void navegarPagina(int delta) {
        if (contenido == null || libro == null) return;
        ocultarBarraContextual();
        paginaView.limpiarSeleccion();

        if (libro.isModoPdfOriginal() && libro.getFormato() == TipoFormato.PDF) {
            int total = Math.max(1, contenido.getTotalPaginasPdf());
            int nuevo = indicePaginaPdfOriginal + delta;
            if (nuevo >= 0 && nuevo < total) {
                indicePaginaPdfOriginal = nuevo;
                animarDeslizamiento(delta);
                mostrarPaginaPdfOriginal();
            }
            return;
        }

        if (paginas.isEmpty()) return;
        int nueva = indicePaginaActual + delta;
        if (nueva >= 0 && nueva < paginas.size()) {
            indicePaginaActual = nueva;
            mostrarPaginaTextoActual(true, delta);
        }
    }

    private void saltarAPagina(int nuevoIndice, boolean animar) {
        if (contenido == null || libro == null) return;
        ocultarBarraContextual();
        paginaView.limpiarSeleccion();

        if (libro.isModoPdfOriginal() && libro.getFormato() == TipoFormato.PDF) {
            int total = Math.max(1, contenido.getTotalPaginasPdf());
            indicePaginaPdfOriginal = Math.max(0, Math.min(total - 1, nuevoIndice));
            mostrarPaginaPdfOriginal();
            return;
        }
        if (paginas.isEmpty()) return;
        int anterior = indicePaginaActual;
        indicePaginaActual = Math.max(0, Math.min(paginas.size() - 1, nuevoIndice));
        mostrarPaginaTextoActual(animar, indicePaginaActual >= anterior ? 1 : -1);
    }

    private void mostrarPaginaTextoActual(boolean animar, int direccion) {
        if (paginas.isEmpty()) return;
        PaginaPaginada pag = paginas.get(indicePaginaActual);
        if (animar && direccion != 0) {
            animarDeslizamiento(direccion);
        }

        PreferenciasLector prefs = repo.obtenerPreferencias();
        float tamSp = (float) prefs.getTamanoFuentePredeterminado();
        int colorTxt = Ui.colorTextoTema(prefs.getFondoLecturaHex());

        paginaView.mostrarPaginaTexto(
                pag,
                datosAnotacion.getAnotaciones(),
                tamSp,
                colorTxt,
                busquedaResaltadaIni,
                busquedaResaltadaFin
        );

        String cap = !pag.getTituloSeccion().isEmpty()
                ? pag.getTituloSeccion()
                : contenido.obtenerCapituloEnPosicion(pag.getInicioGlobal());
        lblCapitulo.setText(cap.isEmpty() ? libro.getAutor() : cap);

        int totalPags = paginas.size();
        double pct = totalPags <= 1 ? 100.0 : ((indicePaginaActual + 1) * 100.0) / totalPags;
        if (totalPags > 1 && indicePaginaActual == 0 && libro.getPosicionGlobal() == 0) {
            pct = Math.max(1.0, pct);
        }

        libro.setPosicionGlobal(pag.getInicioGlobal());
        libro.setPaginaActual(indicePaginaActual);
        libro.setTotalPaginas(totalPags);
        libro.setProgresoPorcentaje(pct);
        libro.setUltimaLectura(System.currentTimeMillis());
        repo.guardar(libro);

        actualizarBarraProgreso(indicePaginaActual + 1, totalPags, pct);
    }

    private void mostrarPaginaPdfOriginal() {
        final int totalPags = Math.max(1, contenido.getTotalPaginasPdf());
        final int idx = Math.max(0, Math.min(totalPags - 1, indicePaginaPdfOriginal));
        final boolean modoOscuro = !Ui.esTemaClaro(repo.obtenerPreferencias().getFondoLecturaHex());
        final int anchoDest = Math.max(480, getResources().getDisplayMetrics().widthPixels);
        final File archivo = new File(libro.getRutaCopiaLocal());

        cargando.setVisibility(View.VISIBLE);
        hilo.execute(() -> {
            try {
                final Bitmap bmp = pdfParser.renderizarPagina(archivo, idx, anchoDest, modoOscuro);
                uiHandler.post(() -> {
                    cargando.setVisibility(View.GONE);
                    paginaView.mostrarImagenPdfVisual(bmp);
                });
            } catch (Exception e) {
                uiHandler.post(() -> cargando.setVisibility(View.GONE));
            }
        });

        double pct = ((idx + 1) * 100.0) / totalPags;
        libro.setPaginaActual(idx);
        libro.setTotalPaginas(totalPags);
        libro.setProgresoPorcentaje(pct);
        libro.setUltimaLectura(System.currentTimeMillis());
        repo.guardar(libro);

        lblCapitulo.setText((modoOscuro ? "PDF Modo Oscuro" : "PDF Tema Claro") + " • Página " + (idx + 1));
        actualizarBarraProgreso(idx + 1, totalPags, pct);
    }

    private void actualizarBarraProgreso(int actual, int total, double pct) {
        lblPaginaEstado.setText("Página " + actual + " de " + total);
        lblPorcentajeEstado.setText(Math.round(pct) + "%");
        actualizandoSlider = true;
        sliderProgreso.setMax(Math.max(1, total - 1));
        sliderProgreso.setProgress(Math.max(0, actual - 1));
        actualizandoSlider = false;
    }

    private void animarDeslizamiento(int direccion) {
        float offset = Ui.dp(this, direccion > 0 ? 36 : -36);
        paginaView.setTranslationX(offset);
        paginaView.animate().translationX(0f).setDuration(165).start();
    }

    // ---------------------------------------------------------- Subrayados, notas y búsqueda

    private void alRecibirSeleccion(SeleccionTexto sel) {
        this.seleccionActiva = sel;
        if (sel.anotacionExistente != null) {
            barraContextual.configurarEstado(
                    sel.anotacionExistente.getEstilo(), sel.anotacionExistente.getColorHex());
        } else {
            PreferenciasLector prefs = repo.obtenerPreferencias();
            barraContextual.configurarEstado(
                    prefs.getEstiloPredeterminado(), prefs.getColorSubrayadoPredeterminado());
        }
        posicionarBarraContextual(sel.limitesEnVista);
    }

    private void posicionarBarraContextual(final RectF limitesEnPagina) {
        barraContextual.setVisibility(View.VISIBLE);
        barraContextual.post(() -> {
            int wBarra = barraContextual.getWidth();
            int hBarra = barraContextual.getHeight();
            int wRaiz = raiz.getWidth();
            int hRaiz = raiz.getHeight();
            if (wBarra <= 0 || wRaiz <= 0) return;

            int[] locPag = new int[2];
            int[] locRaiz = new int[2];
            paginaView.getLocationInWindow(locPag);
            raiz.getLocationInWindow(locRaiz);
            float offsetPagY = locPag[1] - locRaiz[1];
            float offsetPagX = locPag[0] - locRaiz[0];

            float x = (wRaiz - wBarra) / 2f;
            float y = hRaiz * 0.32f;

            if (limitesEnPagina != null) {
                float cx = offsetPagX + limitesEnPagina.centerX();
                x = Math.max(Ui.dp(this, 6), Math.min(wRaiz - wBarra - Ui.dp(this, 6), cx - wBarra / 2f));
                float arriba = offsetPagY + limitesEnPagina.top - hBarra - Ui.dp(this, 14);
                float topeMin = barraSuperior.getVisibility() == View.VISIBLE
                        ? barraSuperior.getHeight() + Ui.dp(this, 6) : Ui.dp(this, 8);
                if (arriba >= topeMin) {
                    y = arriba;
                } else {
                    float limiteAbajo = hRaiz - hBarra - Ui.dp(this, 70);
                    y = Math.min(limiteAbajo, offsetPagY + limitesEnPagina.bottom + Ui.dp(this, 16));
                }
            }

            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) barraContextual.getLayoutParams();
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.leftMargin = Math.round(x);
            lp.topMargin = Math.max(Ui.dp(this, 6), Math.round(y));
            barraContextual.setLayoutParams(lp);
            barraContextual.bringToFront();
        });
    }

    private void ocultarBarraContextual() {
        if (barraContextual != null) {
            barraContextual.setVisibility(View.GONE);
        }
        seleccionActiva = null;
    }

    private void aplicarEstiloASeleccion(EstiloSubrayado estilo, String colorHex, boolean guardarPref) {
        if (seleccionActiva == null || libro == null) return;
        if (guardarPref) {
            PreferenciasLector prefs = repo.obtenerPreferencias();
            prefs.setEstiloPredeterminado(estilo);
            prefs.setColorSubrayadoPredeterminado(colorHex);
            repo.guardarPreferencias(prefs);
        }

        Anotacion obj = seleccionActiva.anotacionExistente;
        if (obj == null) {
            obj = new Anotacion(
                    libro.getId(),
                    seleccionActiva.inicioGlobal,
                    seleccionActiva.finGlobal,
                    seleccionActiva.texto,
                    estilo,
                    colorHex
            );
            if (contenido != null) {
                obj.setCapituloTitulo(contenido.obtenerCapituloEnPosicion(seleccionActiva.inicioGlobal));
            }
            datosAnotacion.getAnotaciones().add(obj);
            seleccionActiva = new SeleccionTexto(
                    seleccionActiva.inicioGlobal,
                    seleccionActiva.finGlobal,
                    seleccionActiva.texto,
                    obj,
                    seleccionActiva.limitesEnVista
            );
        } else {
            obj.setEstilo(estilo);
            obj.setColorHex(colorHex);
        }

        repo.guardarAnotacionesLibro(libro.getId(), datosAnotacion);
        paginaView.actualizarAnotaciones(datosAnotacion.getAnotaciones());
        mostrarToast("Subrayado guardado");
    }

    private void copiarSeleccion() {
        if (seleccionActiva == null || seleccionActiva.texto == null) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Lectura Beta", seleccionActiva.texto));
        }
        mostrarToast("Texto copiado al portapapeles");
        ocultarBarraContextual();
        paginaView.limpiarSeleccion();
    }

    private void borrarAnotacionDeSeleccion() {
        if (seleccionActiva == null || libro == null) return;
        int ini = seleccionActiva.inicioGlobal;
        int fin = seleccionActiva.finGlobal;
        List<Anotacion> lista = datosAnotacion.getAnotaciones();
        boolean borrado = false;
        for (int i = lista.size() - 1; i >= 0; i--) {
            Anotacion a = lista.get(i);
            if (a.getFinGlobal() > ini && a.getInicioGlobal() < fin) {
                lista.remove(i);
                borrado = true;
            }
        }
        if (borrado) {
            repo.guardarAnotacionesLibro(libro.getId(), datosAnotacion);
            paginaView.actualizarAnotaciones(lista);
            mostrarToast("Subrayado eliminado");
        } else {
            mostrarToast("No había subrayado en esta selección");
        }
        ocultarBarraContextual();
        paginaView.limpiarSeleccion();
    }

    private void abrirDialogoNotaVinculada() {
        if (seleccionActiva == null || libro == null) return;
        if (seleccionActiva.anotacionExistente == null) {
            aplicarEstiloASeleccion(
                    barraContextual.getEstiloActual(), barraContextual.getColorActualHex(), false);
        }
        final Anotacion anot = seleccionActiva.anotacionExistente;
        if (anot == null) return;

        LinearLayout cuerpo = new LinearLayout(this);
        cuerpo.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        cuerpo.setPadding(p, Ui.dp(this, 10), p, Ui.dp(this, 6));

        TextView cita = Ui.texto(this, "“" + recortar(anot.getTextoSeleccionado(), 120) + "”",
                12f, Ui.colorSeguro(anot.getColorHex(), Ui.VERDE_PRIORIDAD));
        cita.setTypeface(null, Typeface.ITALIC);
        cuerpo.addView(cita);

        final EditText campoNota = new EditText(this);
        campoNota.setText(anot.getNota() != null ? anot.getNota() : "");
        campoNota.setHint("Escribe tu nota o comentario sobre este fragmento...");
        campoNota.setTextColor(Ui.TEXTO_PRIMARIO);
        campoNota.setHintTextColor(Ui.TEXTO_ATENUADO);
        campoNota.setMinLines(3);
        campoNota.setGravity(Gravity.TOP | Gravity.START);
        int pIn = Ui.dp(this, 10);
        campoNota.setPadding(pIn, pIn, pIn, pIn);
        campoNota.setBackground(Ui.cajaRedondeada(Ui.FONDO_PRINCIPAL, Ui.dp(this, 8), Ui.BORDE_SUTIL, Ui.dp(this, 1)));
        LinearLayout.LayoutParams lpEd = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpEd.topMargin = Ui.dp(this, 10);
        cuerpo.addView(campoNota, lpEd);

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Nota vinculada")
                .setView(cuerpo)
                .setPositiveButton("Guardar nota", (d, w) -> {
                    String txt = campoNota.getText().toString().trim();
                    anot.setNota(txt);
                    repo.guardarAnotacionesLibro(libro.getId(), datosAnotacion);
                    paginaView.actualizarAnotaciones(datosAnotacion.getAnotaciones());
                    mostrarToast(txt.isEmpty() ? "Nota vaciada" : "Nota guardada");
                    ocultarBarraContextual();
                    paginaView.limpiarSeleccion();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void abrirDialogoBusqueda(String consultaInicial) {
        if (contenido == null || !contenido.isTieneTextoExtraible()) {
            mostrarToast("Este documento no contiene texto buscable");
            return;
        }

        LinearLayout cuerpo = new LinearLayout(this);
        cuerpo.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 14);
        cuerpo.setPadding(p, Ui.dp(this, 10), p, p);

        LinearLayout filaInput = new LinearLayout(this);
        filaInput.setOrientation(LinearLayout.HORIZONTAL);
        filaInput.setGravity(Gravity.CENTER_VERTICAL);

        final EditText campo = new EditText(this);
        campo.setText(consultaInicial != null ? consultaInicial : "");
        campo.setHint("Palabra o frase a buscar...");
        campo.setSingleLine(true);
        campo.setTextColor(Ui.TEXTO_PRIMARIO);
        campo.setHintTextColor(Ui.TEXTO_ATENUADO);
        campo.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        campo.setBackground(Ui.cajaRedondeada(Ui.FONDO_PRINCIPAL, Ui.dp(this, 8), Ui.BORDE_SUTIL, Ui.dp(this, 1)));
        filaInput.addView(campo, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnIr = Ui.botonPrimario(this, "Buscar");
        LinearLayout.LayoutParams lpIr = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpIr.leftMargin = Ui.dp(this, 8);
        filaInput.addView(btnIr, lpIr);
        cuerpo.addView(filaInput);

        final TextView lblConteo = Ui.texto(this, "Escribe para buscar dentro del libro", 11.5f, Ui.TEXTO_SECUNDARIO);
        lblConteo.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
        cuerpo.addView(lblConteo);

        final List<ResultadoBusqueda> resultados = new ArrayList<>();
        ListView lista = new ListView(this);
        final BaseAdapter adaptador = new BaseAdapter() {
            @Override public int getCount() { return resultados.size(); }
            @Override public Object getItem(int pos) { return resultados.get(pos); }
            @Override public long getItemId(int pos) { return pos; }
            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                ResultadoBusqueda r = resultados.get(pos);
                LinearLayout item = new LinearLayout(LectorActivity.this);
                item.setOrientation(LinearLayout.VERTICAL);
                int pad = Ui.dp(LectorActivity.this, 8);
                item.setPadding(pad, pad, pad, pad);

                TextView frag = Ui.texto(LectorActivity.this, r.getFragmento(), 12f, Ui.TEXTO_PRIMARIO);
                item.addView(frag);

                String metaTxt = (r.getCapitulo().isEmpty() ? "Texto" : r.getCapitulo())
                        + " • " + Math.round(r.getPorcentaje()) + "%";
                TextView meta = Ui.texto(LectorActivity.this, metaTxt, 10.5f, Ui.VERDE_PRIORIDAD);
                meta.setPadding(0, Ui.dp(LectorActivity.this, 2), 0, 0);
                item.addView(meta);
                return item;
            }
        };
        lista.setAdapter(adaptador);
        cuerpo.addView(lista, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 280)));

        final AlertDialog dialogo = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Buscar en el libro")
                .setView(cuerpo)
                .setNegativeButton("Cerrar", null)
                .create();

        Runnable ejecutar = () -> {
            resultados.clear();
            resultados.addAll(paginador.buscarEnContenido(contenido, campo.getText().toString()));
            lblConteo.setText(resultados.size()
                    + (resultados.size() == 1 ? " coincidencia encontrada" : " coincidencias encontradas"));
            adaptador.notifyDataSetChanged();
        };

        btnIr.setOnClickListener(v -> ejecutar.run());
        if (consultaInicial != null && !consultaInicial.trim().isEmpty()) {
            ejecutar.run();
        }

        lista.setOnItemClickListener((parent, view, position, id) -> {
            ResultadoBusqueda sel = resultados.get(position);
            busquedaResaltadaIni = sel.getInicioGlobal();
            busquedaResaltadaFin = sel.getFinGlobal();
            if (libro.isModoPdfOriginal()) {
                libro.setModoPdfOriginal(false);
                actualizarBotonModoPdf();
                repaginarSiListo();
            }
            int pag = paginador.encontrarIndicePagina(paginas, sel.getInicioGlobal());
            saltarAPagina(pag, true);
            dialogo.dismiss();
        });

        dialogo.show();
    }

    private void abrirDialogoNotas() {
        if (libro == null || datosAnotacion == null) return;

        final List<Object> items = new ArrayList<>();
        items.addAll(datosAnotacion.getAnotaciones());
        items.addAll(datosAnotacion.getMarcadores());

        LinearLayout cuerpo = new LinearLayout(this);
        cuerpo.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 14);
        cuerpo.setPadding(p, Ui.dp(this, 10), p, p);

        if (items.isEmpty()) {
            TextView vacio = Ui.texto(this,
                    "Aún no tienes subrayados ni marcadores en este libro.\nMantén pulsada cualquier palabra para subrayar o tomar notas.",
                    12.5f, Ui.TEXTO_SECUNDARIO);
            cuerpo.addView(vacio);
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Subrayados, notas y marcadores")
                    .setView(cuerpo)
                    .setPositiveButton("Cerrar", null)
                    .show();
            return;
        }

        ListView lista = new ListView(this);
        lista.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int pos) { return items.get(pos); }
            @Override public long getItemId(int pos) { return pos; }
            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                Object obj = items.get(pos);
                LinearLayout box = new LinearLayout(LectorActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                int pad = Ui.dp(LectorActivity.this, 9);
                box.setPadding(pad, pad, pad, pad);

                if (obj instanceof Anotacion a) {
                    LinearLayout head = new LinearLayout(LectorActivity.this);
                    head.setOrientation(LinearLayout.HORIZONTAL);
                    head.setGravity(Gravity.CENTER_VERTICAL);

                    View dot = new View(LectorActivity.this);
                    int dTam = Ui.dp(LectorActivity.this, 9);
                    dot.setBackground(Ui.cajaRedondeada(
                            Ui.colorSeguro(a.getColorHex(), Ui.VERDE_PRIORIDAD), dTam, 0, 0));
                    head.addView(dot, new LinearLayout.LayoutParams(dTam, dTam));

                    String meta = a.getEstilo().getEtiqueta()
                            + (!a.getCapituloTitulo().isEmpty() ? " • " + a.getCapituloTitulo() : "");
                    TextView tvTipo = Ui.texto(LectorActivity.this, meta, 10.5f, Ui.TEXTO_SECUNDARIO);
                    tvTipo.setPadding(Ui.dp(LectorActivity.this, 6), 0, 0, 0);
                    head.addView(tvTipo);
                    box.addView(head);

                    TextView tvCita = Ui.texto(LectorActivity.this,
                            "“" + recortar(a.getTextoSeleccionado(), 120) + "”", 12f, Ui.TEXTO_PRIMARIO);
                    tvCita.setPadding(0, Ui.dp(LectorActivity.this, 3), 0, 0);
                    box.addView(tvCita);

                    if (a.tieneNota()) {
                        TextView tvNota = Ui.texto(LectorActivity.this,
                                "Nota: " + a.getNota(), 11.5f, Ui.VERDE_PRIORIDAD);
                        tvNota.setPadding(0, Ui.dp(LectorActivity.this, 3), 0, 0);
                        box.addView(tvNota);
                    }
                } else if (obj instanceof Marcador m) {
                    TextView tvM = Ui.texto(LectorActivity.this,
                            "🔖 " + m.getEtiqueta() + " (" + Math.round(m.getPorcentaje()) + "%)",
                            12f, Ui.TEXTO_PRIMARIO);
                    tvM.setTypeface(null, Typeface.BOLD);
                    box.addView(tvM);
                }
                return box;
            }
        });
        cuerpo.addView(lista, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 320)));

        final AlertDialog dialogo = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Subrayados, notas y marcadores")
                .setView(cuerpo)
                .setNegativeButton("Cerrar", null)
                .create();

        lista.setOnItemClickListener((parent, view, position, id) -> {
            Object sel = items.get(position);
            int posObjetivo = (sel instanceof Anotacion a)
                    ? a.getInicioGlobal()
                    : ((Marcador) sel).getPosicionGlobal();
            if (libro.isModoPdfOriginal()) {
                libro.setModoPdfOriginal(false);
                actualizarBotonModoPdf();
                repaginarSiListo();
            }
            int pag = paginador.encontrarIndicePagina(paginas, posObjetivo);
            saltarAPagina(pag, true);
            dialogo.dismiss();
        });

        dialogo.show();
    }

    private void guardarMarcadorActual() {
        if (libro == null || datosAnotacion == null) return;
        int pos = libro.getPosicionGlobal();
        double pct = libro.getProgresoPorcentaje();
        String cap = lblCapitulo.getText().toString();
        String etiq = lblPaginaEstado.getText().toString() + (cap.isEmpty() ? "" : " • " + cap);
        datosAnotacion.getMarcadores().add(new Marcador(libro.getId(), pos, pct, etiq));
        repo.guardarAnotacionesLibro(libro.getId(), datosAnotacion);
        mostrarToast("Marcador guardado");
        ocultarBarraContextual();
        paginaView.limpiarSeleccion();
    }

    private void alternarModoPdf() {
        if (libro == null || contenido == null || libro.getFormato() != TipoFormato.PDF) return;
        if (!contenido.isTieneTextoExtraible()) {
            mostrarToast("Este PDF es de imágenes/escaneado y se muestra en vista visual");
            return;
        }
        libro.setModoPdfOriginal(!libro.isModoPdfOriginal());
        actualizarBotonModoPdf();
        ocultarBarraContextual();
        paginaView.limpiarSeleccion();
        if (libro.isModoPdfOriginal()) {
            mostrarPaginaPdfOriginal();
        } else {
            ultimoAnchoPaginado = -1;
            repaginarSiListo();
        }
    }

    private void actualizarBotonModoPdf() {
        if (libro.getFormato() != TipoFormato.PDF) {
            btnModoPdf.setVisibility(View.GONE);
            return;
        }
        btnModoPdf.setVisibility(View.VISIBLE);
        btnModoPdf.setText(libro.isModoPdfOriginal() ? "Modo Texto" : "PDF Original");
    }

    private void aplicarTemaGlobal() {
        String hex = repo.obtenerPreferencias().getFondoLecturaHex();
        boolean esClaro = Ui.esTemaClaro(hex);
        int fondo = Ui.colorFondoTema(hex);

        raiz.setBackgroundColor(fondo);
        paginaView.setBackgroundColor(fondo);

        int bgBarra = esClaro ? Color.parseColor("#F0F2F5") : Color.argb(238, 16, 18, 22);
        int txtPri = esClaro ? Color.parseColor("#1B1E24") : Ui.TEXTO_PRIMARIO;
        int txtSec = esClaro ? Color.parseColor("#4B5563") : Ui.TEXTO_SECUNDARIO;

        barraSuperior.setBackgroundColor(bgBarra);
        barraInferior.setBackgroundColor(bgBarra);
        lblTitulo.setTextColor(txtPri);
        lblCapitulo.setTextColor(txtSec);
        lblPaginaEstado.setTextColor(txtSec);

        iconoAtrasView.setBackground(Ui.iconoDrawable(Ui.TipoIcono.FLECHA_ATRAS, txtPri));
        iconoBuscarView.setBackground(Ui.iconoDrawable(Ui.TipoIcono.LUPA, txtPri));
        iconoNotasView.setBackground(Ui.iconoDrawable(Ui.TipoIcono.LISTA_NOTAS, txtPri));
    }

    private void alternarHud() {
        hudVisible = !hudVisible;
        int vis = hudVisible ? View.VISIBLE : View.GONE;
        barraSuperior.setVisibility(vis);
        barraInferior.setVisibility(vis);
    }

    private void mostrarToast(String mensaje) {
        if (toastView == null) return;
        uiHandler.removeCallbacks(ocultarToastRunnable);
        toastView.setText(mensaje);
        toastView.setVisibility(View.VISIBLE);
        toastView.bringToFront();
        uiHandler.postDelayed(ocultarToastRunnable, 2200);
    }

    private String recortar(String texto, int max) {
        if (texto == null) return "";
        String limpio = texto.replace('\n', ' ').trim();
        return limpio.length() > max ? limpio.substring(0, max - 3) + "..." : limpio;
    }
}
