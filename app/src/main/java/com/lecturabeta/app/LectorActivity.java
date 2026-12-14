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
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.lecturabeta.app.PaginaLecturaView.SeleccionTexto;
import com.lecturabeta.app.datos.BibliotecaRepositorio;
import com.lecturabeta.app.datos.BibliotecaRepositorio.DatosAnotacionLibro;
import com.lecturabeta.app.datos.CacheContenidoLibro;
import com.lecturabeta.app.modelo.Anotacion;
import com.lecturabeta.app.modelo.Capitulo;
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
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Actividad de lectura unificada (EPUB y PDF) idéntica a LectorVista de escritorio:
 * - Paginación horizontal del tamaño exacto de la pantalla (~344 páginas en Hooked)
 * - Cambio de página tocando los laterales de la página o deslizando horizontalmente (sin botones Anterior/Siguiente)
 * - Barra superior con Atrás, Título/Capítulo, 5 estrellas, Buscar palabras (🔍) y Lista de notas/subrayados (☰)
 *   (sin botones Capítulos, A-, A+ ni Claro/Oscuro, que viven en el menú lateral de Ajustes)
 * - Barra contextual flotante al mantener pulsado texto con subrayado verde prioritario, resaltado, ondulado,
 *   notas vinculadas, copiar, borrar, marcador y búsqueda.
 *
 * Qué hace:
 *   Es la pantalla principal donde el usuario lee un libro (EPUB o PDF), pasa páginas,
 *   subraya texto, guarda notas o marcadores, busca palabras y cambia entre vista de texto
 *   y vista original de PDF.
 * Qué necesita para funcionar:
 *   Recibe el identificador del libro ("libroId") en el Intent, accede al repositorio
 *   BibliotecaRepositorio para cargar datos y preferencias, y usa los servicios de lectura
 *   y paginación junto con las vistas personalizadas PaginaLecturaView y BarraContextualView.
 */
public class LectorActivity extends Activity {

    // Datos principales del libro actual y acceso a la base de datos local
    private BibliotecaRepositorio repo;
    private Libro libro;
    private ContenidoLibro contenido;
    private DatosAnotacionLibro datosAnotacion;

    // Servicios encargados de leer archivos EPUB/PDF y dividir el texto en páginas
    private final EpubParserServicio epubParser = new EpubParserServicio();
    private final PdfParserServicio pdfParser = new PdfParserServicio();
    private final PaginadorAndroid paginador = new PaginadorAndroid();

    // Vistas que componen la pantalla del lector (barras, textos, lienzo y controles)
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

    // Estado de la paginación: lista de páginas generadas y página actual en texto o PDF
    private List<PaginaPaginada> paginas = Collections.emptyList();
    private int indicePaginaActual = 0;
    private int indicePaginaPdfOriginal = 0;

    // Estado de la interacción actual (texto seleccionado, resultado buscado, HUD y tamaño de pantalla)
    private SeleccionTexto seleccionActiva;
    private int busquedaResaltadaIni = -1;
    private int busquedaResaltadaFin = -1;
    private boolean hudVisible = true;
    private boolean actualizandoSlider = false;
    private int ultimoAnchoPaginado = -1;
    private int ultimoAltoPaginado = -1;

    // Hilo secundario para tareas pesadas (leer archivos, paginar o renderizar PDF) y puente al hilo visual
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    // Contador atómico para descartar resultados de paginaciones antiguas si el usuario rota la pantalla
    private final AtomicInteger generacionPaginacion = new AtomicInteger(0);
    // Tarea programada para ocultar automáticamente el mensaje flotante (toast)
    private final Runnable ocultarToastRunnable = () -> {
        if (toastView != null) toastView.setVisibility(View.GONE);
    };

    /**
     * Qué hace:
     *   Inicializa la pantalla del lector al abrir un libro: valida que el archivo exista,
     *   carga sus anotaciones, construye la interfaz, aplica el tema visual y lanza la carga
     *   del contenido en segundo plano.
     * Qué necesita para funcionar:
     *   El estado guardado de Android (Bundle), el extra "libroId" en el Intent y que el
     *   archivo local del libro exista en el almacenamiento.
     */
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

    /**
     * Qué hace:
     *   Se ejecuta cada vez que el usuario vuelve a esta pantalla. Reaplica el tema visual
     *   y fuerza una repaginación por si cambió el tamaño de letra o el tema en Ajustes.
     * Qué necesita para funcionar:
     *   El repositorio con las preferencias actualizadas y, si el contenido ya está cargado
     *   en modo texto, la vista paginaView lista para recalcular páginas.
     */
    @Override
    protected void onResume() {
        super.onResume();
        aplicarTemaGlobal();
        if (contenido != null && !libro.isModoPdfOriginal()) {
            ultimoAnchoPaginado = -1;
            repaginarSiListo();
        }
    }

    /**
     * Qué hace:
     *   Guarda el progreso actual del libro en el repositorio cuando la pantalla pasa a
     *   segundo plano o el usuario cambia de aplicación.
     * Qué necesita para funcionar:
     *   Que el objeto libro esté cargado y el repositorio repo inicializado.
     */
    @Override
    protected void onPause() {
        super.onPause();
        if (libro != null) {
            repo.guardar(libro);
        }
    }

    /**
     * Qué hace:
     *   Responde a cambios de configuración del dispositivo (como girar la pantalla):
     *   oculta la barra contextual, limpia cualquier selección y recalcula las páginas
     *   al nuevo ancho y alto de la pantalla.
     * Qué necesita para funcionar:
     *   La nueva configuración (newConfig) y las vistas paginaView y barraContextual.
     */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        ocultarBarraContextual();
        paginaView.limpiarSeleccion();
        ultimoAnchoPaginado = -1;
        // Se usa post() para esperar a que Android termine de medir la vista tras girar la pantalla
        paginaView.post(this::repaginarSiListo);
    }

    /**
     * Qué hace:
     *   Controla el botón físico o gesto de "Atrás". Si la barra contextual de subrayado
     *   está abierta, primero la cierra; si no, guarda el libro y sale de la pantalla.
     * Qué necesita para funcionar:
     *   Las vistas barraContextual y paginaView, el objeto libro y el repositorio repo.
     */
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

    /**
     * Qué hace:
     *   Detiene de inmediato el hilo en segundo plano cuando la actividad se destruye
     *   para evitar fugas de memoria o tareas colgadas.
     * Qué necesita para funcionar:
     *   El ExecutorService (hilo) creado en la actividad.
     */
    @Override
    protected void onDestroy() {
        super.onDestroy();
        hilo.shutdownNow();
    }

    // ---------------------------------------------------------- Construcción UI

    /**
     * Qué hace:
     *   Construye toda la interfaz visual del lector desde código Java sin usar XML:
     *   barra superior, lienzo de lectura central, barra inferior con deslizador de progreso,
     *   barra contextual flotante para subrayados y aviso tipo toast propio.
     * Qué necesita para funcionar:
     *   El objeto libro ya cargado (título, autor, calificación y formato), el repositorio repo
     *   y las clases auxiliares Ui, MainActivity, PaginaLecturaView y BarraContextualView.
     */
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

        // Selector de calificación de 1 a 5 estrellas que guarda el cambio al instante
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

        FrameLayout btnMenu = new FrameLayout(this);
        btnMenu.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
        iconoNotasView = Ui.crearVistaIcono(this, Ui.TipoIcono.MENU_PUNTOS, 19, Ui.TEXTO_PRIMARIO);
        btnMenu.addView(iconoNotasView);
        btnMenu.setOnClickListener(v -> mostrarMenuOpcionesLector(v));
        barraSuperior.addView(btnMenu);

        columnaPrincipal.addView(barraSuperior, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2. Lienzo central de página horizontal
        FrameLayout contenedorCentro = new FrameLayout(this);
        paginaView = new PaginaLecturaView(this);
        // Detecta cuando la vista obtiene o cambia su tamaño real en pantalla para recalcular las páginas
        paginaView.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
            int nw = right - left;
            int nh = bottom - top;
            if (nw > 0 && nh > 0 && (nw != ultimoAnchoPaginado || nh != ultimoAltoPaginado)) {
                repaginarSiListo();
            }
        });
        /*
         * Clase anónima que conecta los gestos sobre la página (toque lateral, deslizamiento,
         * toque central y selección prolongada de texto) con las acciones de LectorActivity.
         */
        paginaView.setListener(new PaginaLecturaView.ListenerInteraccion() {
            // Qué hace: cambia a la página anterior (-1) o siguiente (+1) tras un toque lateral o deslizamiento
            @Override
            public void alCambiarPagina(int delta) {
                navegarPagina(delta);
            }

            // Qué hace: muestra u oculta las barras superior e inferior al tocar el centro de la página
            @Override
            public void alAlternarHud() {
                alternarHud();
            }

            // Qué hace: recibe el texto seleccionado al mantener pulsado y abre la barra contextual
            @Override
            public void alSeleccionarTexto(SeleccionTexto seleccion) {
                alRecibirSeleccion(seleccion);
            }

            // Qué hace: oculta la barra contextual cuando se cancela la selección de texto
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
        // Escucha los movimientos manuales del deslizador para saltar directamente a otra página
        sliderProgreso.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            // Qué hace: salta a la página elegida solo cuando el movimiento lo hizo el usuario (no el código)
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

    /**
     * Qué hace:
     *   Conecta cada botón de la barra contextual flotante con su acción correspondiente:
     *   aplicar estilo/color de subrayado, guardar color favorito, copiar texto, borrar subrayado,
     *   crear nota vinculada, buscar el fragmento, guardar marcador o abrir la lista de notas.
     * Qué necesita para funcionar:
     *   La vista barraContextual ya creada, el repositorio repo y los métodos de acción de la actividad.
     */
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

    /**
     * Qué hace:
     *   Lee el archivo EPUB o PDF en un hilo secundario para no congelar la pantalla.
     *   Al terminar, regresa al hilo principal, migra el progreso si venía de una versión vieja,
     *   decide si mostrar el PDF en modo visual original o paginado en texto, y dibuja la página.
     * Qué necesita para funcionar:
     *   El objeto libro con su ruta local y formato, los parsers epubParser/pdfParser,
     *   el ExecutorService (hilo), el uiHandler y el indicador visual cargando.
     */
    private void cargarContenidoAsync() {
        cargando.setVisibility(View.VISIBLE);
        final File archivo = new File(libro.getRutaCopiaLocal());
        final String libroId = libro.getId();
        // Ejecuta la lectura (o recuperación desde caché) fuera del hilo principal de Android
        hilo.execute(() -> {
            try {
                // Primero busca en caché rápido (memoria RAM -> archivo binario en disco)
                ContenidoLibro cargado = CacheContenidoLibro.obtener(libroId, archivo);
                if (cargado == null) {
                    cargado = (libro.getFormato() == TipoFormato.EPUB)
                            ? epubParser.extraerContenido(archivo)
                            : pdfParser.extraerContenido(getApplicationContext(), archivo);
                    // Guarda el resultado procesado para que futuras aperturas sean casi instantáneas
                    CacheContenidoLibro.guardar(libroId, archivo, cargado);
                }
                final ContenidoLibro contenidoFinal = cargado;

                // Regresa al hilo principal (UI) porque solo desde aquí se pueden tocar vistas
                uiHandler.post(() -> {
                    if (isFinishing()) return;
                    contenido = contenidoFinal;

                    /*
                     * Migración de progreso desde versiones antiguas:
                     * Antes se guardaba solo el porcentaje leído; aquí se convierte ese porcentaje
                     * en una posición aproximada de carácter (posicionGlobal) para que el usuario
                     * no pierda su avance al cambiar al nuevo sistema de paginación.
                     */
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

                    // Si el PDF no tiene texto extraíble (ej. escaneado), obliga a usar la vista PDF Original
                    if (libro.getFormato() == TipoFormato.PDF
                            && (!contenido.isTieneTextoExtraible() || libro.isModoPdfOriginal())) {
                        libro.setModoPdfOriginal(true);
                    }
                    actualizarBotonModoPdf();

                    if (libro.isModoPdfOriginal() && libro.getFormato() == TipoFormato.PDF) {
                        cargando.setVisibility(View.GONE);
                        mostrarPaginaPdfOriginal();
                    } else {
                        repaginarSiListo();
                    }
                });
            } catch (Exception ex) {
                // Si ocurre cualquier error leyendo el archivo, avisa al usuario en el hilo principal y cierra
                uiHandler.post(() -> {
                    cargando.setVisibility(View.GONE);
                    Toast.makeText(this, "No se pudo abrir el libro.", Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        });
    }

    /**
     * Qué hace:
     *   Divide todo el texto del libro en páginas en un hilo secundario (sin congelar la interfaz)
     *   según el tamaño actual de la pantalla y la fuente elegida, luego ubica la página
     *   correspondiente a la última posición leída y la muestra en el hilo principal.
     * Qué necesita para funcionar:
     *   El contenido cargado, el libro en modo texto, que paginaView ya tenga ancho y alto > 0,
     *   las preferencias del usuario (repo), el ExecutorService (hilo) y el servicio paginador.
     */
    private void repaginarSiListo() {
        if (contenido == null || libro == null || libro.isModoPdfOriginal()) {
            return;
        }
        final int w = paginaView.getWidth();
        final int h = paginaView.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        ultimoAnchoPaginado = w;
        ultimoAltoPaginado = h;

        PreferenciasLector prefs = repo.obtenerPreferencias();
        float tamSp = (float) prefs.getTamanoFuentePredeterminado();
        int colorTxt = Ui.colorTextoTema(prefs.getFondoLecturaHex());
        final TextPaint tpBase = paginaView.configurarYObtenerTextPaint(tamSp, colorTxt);
        // Crea una copia independiente del TextPaint para medir con seguridad en el hilo secundario
        final TextPaint tpCopia = new TextPaint(tpBase);
        final int anchoTexto = paginaView.getAnchoTextoDisponible(w);
        final int altoTexto = paginaView.getAltoTextoDisponible(h);
        final int reservaCab = paginaView.getReservaCabeceraPx();
        final ContenidoLibro contenidoRef = contenido;
        final int gen = generacionPaginacion.incrementAndGet();

        hilo.execute(() -> {
            final List<PaginaPaginada> calculadas = paginador.paginarContenido(
                    contenidoRef, tpCopia, anchoTexto, altoTexto, reservaCab);

            uiHandler.post(() -> {
                // Descarta el cálculo si mientras tanto se solicitó una paginación más reciente
                if (isFinishing() || gen != generacionPaginacion.get()) {
                    return;
                }
                paginas = calculadas;
                cargando.setVisibility(View.GONE);

                // Recupera la página donde estaba el lector usando la posición exacta del texto
                if (libro.getPosicionGlobal() == 0 && libro.getPaginaActual() < paginas.size()) {
                    indicePaginaActual = libro.getPaginaActual();
                } else {
                    indicePaginaActual = paginador.encontrarIndicePagina(paginas, libro.getPosicionGlobal());
                }
                mostrarPaginaTextoActual(false, 0);
            });
        });
    }

    /**
     * Qué hace:
     *   Avanza o retrocede páginas según el valor de delta (+1 siguiente, -1 anterior),
     *   tanto en modo PDF original como en modo texto paginado, limpiando antes cualquier selección.
     * Qué necesita para funcionar:
     *   El desplazamiento delta, el contenido y libro cargados, y las vistas barraContextual y paginaView.
     */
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

    /**
     * Qué hace:
     *   Salta directamente a un número de página concreto (usado por el deslizador inferior,
     *   la búsqueda de texto o la lista de notas/marcadores), asegurando que el índice sea válido.
     * Qué necesita para funcionar:
     *   El nuevoIndice de destino, si debe animar el cambio (animar), el contenido y libro cargados.
     */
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

    /**
     * Qué hace:
     *   Dibuja en paginaView la página de texto correspondiente a indicePaginaActual con sus
     *   subrayados y resultados de búsqueda, actualiza el nombre del capítulo, guarda el
     *   progreso del libro en disco y refresca la barra inferior.
     * Qué necesita para funcionar:
     *   Si debe animar (animar), la direccion del deslizamiento, la lista paginas no vacía,
     *   datosAnotacion, preferencias de repo y las vistas paginaView y lblCapitulo.
     */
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

        // Calcula el porcentaje leído y guarda el progreso actual del libro en el repositorio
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

    /**
     * Qué hace:
     *   Renderiza como imagen (Bitmap) la página actual del PDF original en un hilo secundario
     *   (invirtiendo colores si está en tema oscuro), la muestra en pantalla y guarda el progreso.
     * Qué necesita para funcionar:
     *   El archivo PDF local, contenido con total de páginas, pdfParser (que usa PdfRenderer),
     *   el ExecutorService (hilo), uiHandler, paginaView y el repositorio repo.
     */
    private void mostrarPaginaPdfOriginal() {
        final int totalPags = Math.max(1, contenido.getTotalPaginasPdf());
        final int idx = Math.max(0, Math.min(totalPags - 1, indicePaginaPdfOriginal));
        final boolean modoOscuro = !Ui.esTemaClaro(repo.obtenerPreferencias().getFondoLecturaHex());
        final int anchoDest = Math.max(480, getResources().getDisplayMetrics().widthPixels);
        final File archivo = new File(libro.getRutaCopiaLocal());

        cargando.setVisibility(View.VISIBLE);
        // Renderizar una página PDF en imagen es pesado, por eso se hace en el hilo secundario
        hilo.execute(() -> {
            try {
                final Bitmap bmp = pdfParser.renderizarPagina(archivo, idx, anchoDest, modoOscuro);
                // Al terminar de generar el Bitmap, vuelve al hilo principal para dibujarlo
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

    /**
     * Qué hace:
     *   Actualiza los textos de "Página X de Y", el porcentaje leído y la posición del
     *   deslizador inferior (SeekBar) sin disparar un salto de página involuntario.
     * Qué necesita para funcionar:
     *   La página actual (base 1), el total de páginas, el porcentaje (pct) y las vistas
     *   lblPaginaEstado, lblPorcentajeEstado y sliderProgreso.
     */
    private void actualizarBarraProgreso(int actual, int total, double pct) {
        lblPaginaEstado.setText("Página " + actual + " de " + total);
        lblPorcentajeEstado.setText(Math.round(pct) + "%");
        // Bandera de protección para que el listener del SeekBar ignore este cambio hecho por código
        actualizandoSlider = true;
        sliderProgreso.setMax(Math.max(1, total - 1));
        sliderProgreso.setProgress(Math.max(0, actual - 1));
        actualizandoSlider = false;
    }

    /**
     * Qué hace:
     *   Aplica una animación corta de deslizamiento horizontal al pasar de una página a otra
     *   para dar sensación de movimiento natural.
     * Qué necesita para funcionar:
     *   La direccion del movimiento (> 0 hacia adelante, < 0 hacia atrás) y la vista paginaView.
     */
    private void animarDeslizamiento(int direccion) {
        float offset = Ui.dp(this, direccion > 0 ? 36 : -36);
        paginaView.setTranslationX(offset);
        paginaView.animate().translationX(0f).setDuration(165).start();
    }

    // ---------------------------------------------------------- Subrayados, notas y búsqueda

    /**
     * Qué hace:
     *   Guarda la selección de texto hecha por el usuario, sincroniza el estilo y color
     *   actuales en la barra contextual (usando la anotación existente o las preferencias)
     *   y coloca la barra flotante cerca del texto seleccionado.
     * Qué necesita para funcionar:
     *   El objeto sel (SeleccionTexto con el fragmento y sus coordenadas), barraContextual y repo.
     */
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

    /**
     * Qué hace:
     *   Muestra la barra contextual flotante y calcula su posición exacta (X, Y) para que
     *   quede centrada sobre el texto seleccionado, sin salirse de los bordes de la pantalla
     *   y pasándola debajo del texto si no hay espacio suficiente arriba.
     * Qué necesita para funcionar:
     *   El rectángulo limitesEnPagina del texto seleccionado y las vistas barraContextual,
     *   paginaView, barraSuperior y raiz.
     */
    private void posicionarBarraContextual(final RectF limitesEnPagina) {
        // Garantiza márgenes en 0 para que Android siempre mida la barra con el 100% del ancho de pantalla sin recortarla
        FrameLayout.LayoutParams lpReset = (FrameLayout.LayoutParams) barraContextual.getLayoutParams();
        lpReset.gravity = Gravity.TOP | Gravity.START;
        lpReset.leftMargin = 0;
        lpReset.topMargin = 0;
        lpReset.rightMargin = 0;
        lpReset.bottomMargin = 0;
        barraContextual.setLayoutParams(lpReset);
        barraContextual.setVisibility(View.VISIBLE);
        barraContextual.bringToFront();

        // Se usa post() para asegurar que raiz ya tenga sus dimensiones y medir la barra con ancho completo
        barraContextual.post(() -> {
            int wRaiz = raiz.getWidth();
            int hRaiz = raiz.getHeight();
            if (wRaiz <= 0 || hRaiz <= 0) return;

            int margen = Ui.dp(this, 8);
            int maxW = Math.max(100, wRaiz - margen * 2);
            barraContextual.measure(
                    View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(hRaiz, View.MeasureSpec.AT_MOST)
            );
            int wBarra = barraContextual.getMeasuredWidth();
            int hBarra = barraContextual.getMeasuredHeight();
            if (wBarra <= 0 || hBarra <= 0) return;

            /*
             * Conversión de coordenadas:
             * limitesEnPagina está medido dentro de paginaView, pero barraContextual vive
             * dentro de raiz. Aquí se calcula la diferencia de posición entre ambas vistas.
             */
            int[] locPag = new int[2];
            int[] locRaiz = new int[2];
            paginaView.getLocationInWindow(locPag);
            raiz.getLocationInWindow(locRaiz);
            float offsetPagY = locPag[1] - locRaiz[1];
            float offsetPagX = locPag[0] - locRaiz[0];

            // Posición por defecto centrada si no hubiera rectángulo de selección
            float x = (wRaiz - wBarra) / 2f;
            float y = hRaiz * 0.28f;

            if (limitesEnPagina != null) {
                // Centra horizontalmente la barra respecto al texto sin salirse de los márgenes
                float cx = offsetPagX + limitesEnPagina.centerX();
                x = Math.max(margen, Math.min(wRaiz - wBarra - margen, cx - wBarra / 2f));
                // Intenta colocarla arriba de la selección respetando la barra superior; si no cabe, va abajo
                float arriba = offsetPagY + limitesEnPagina.top - hBarra - Ui.dp(this, 12);
                float topeMin = barraSuperior.getVisibility() == View.VISIBLE
                        ? barraSuperior.getHeight() + Ui.dp(this, 6) : Ui.dp(this, 8);
                if (arriba >= topeMin) {
                    y = arriba;
                } else {
                    float limiteAbajo = Math.max(topeMin, hRaiz - hBarra - Ui.dp(this, 70));
                    y = Math.min(limiteAbajo, offsetPagY + limitesEnPagina.bottom + Ui.dp(this, 14));
                }
            }

            // Usa translationX/translationY en lugar de leftMargin para evitar que Android recorte el ancho de la barra
            barraContextual.setTranslationX(Math.round(x));
            barraContextual.setTranslationY(Math.max(Ui.dp(this, 6), Math.round(y)));
            barraContextual.bringToFront();
        });
    }

    /**
     * Qué hace:
     *   Oculta la barra contextual flotante y borra la referencia a la selección activa.
     * Qué necesita para funcionar:
     *   La vista barraContextual (si ya fue inicializada).
     */
    private void ocultarBarraContextual() {
        if (barraContextual != null) {
            barraContextual.setVisibility(View.GONE);
        }
        seleccionActiva = null;
    }

    /**
     * Qué hace:
     *   Crea un nuevo subrayado o actualiza el estilo y color del subrayado ya existente
     *   sobre el texto seleccionado, opcionalmente guarda la preferencia como predeterminada,
     *   persiste las anotaciones y redibuja la página.
     * Qué necesita para funcionar:
     *   El estilo (EstiloSubrayado), colorHex, si guarda preferencia (guardarPref),
     *   seleccionActiva, libro, datosAnotacion, repo y paginaView.
     */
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
            // Actualiza seleccionActiva para que apunte a la anotación recién creada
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

    /**
     * Qué hace:
     *   Copia el fragmento de texto actualmente seleccionado al portapapeles de Android,
     *   avisa al usuario con un mensaje y cierra la selección.
     * Qué necesita para funcionar:
     *   seleccionActiva con texto no nulo, el servicio del sistema ClipboardManager y paginaView.
     */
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

    /**
     * Qué hace:
     *   Elimina todas las anotaciones/subrayados que se superponen con el rango de texto
     *   seleccionado, guarda los cambios en el repositorio y actualiza la vista.
     * Qué necesita para funcionar:
     *   seleccionActiva, libro, datosAnotacion, repo y paginaView.
     */
    private void borrarAnotacionDeSeleccion() {
        if (seleccionActiva == null || libro == null) return;
        int ini = seleccionActiva.inicioGlobal;
        int fin = seleccionActiva.finGlobal;
        List<Anotacion> lista = datosAnotacion.getAnotaciones();
        boolean borrado = false;
        // Se recorre la lista de atrás hacia adelante para poder eliminar elementos sin alterar los índices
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

    /**
     * Qué hace:
     *   Abre un cuadro de diálogo para escribir o editar una nota personal vinculada al texto
     *   seleccionado. Si el fragmento aún no tenía subrayado, crea uno automáticamente antes.
     * Qué necesita para funcionar:
     *   seleccionActiva, libro, barraContextual, datosAnotacion, repo y paginaView.
     */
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

    /**
     * Qué hace:
     *   Abre un cuadro de diálogo para buscar palabras o frases dentro de todo el libro,
     *   muestra la lista de coincidencias con su capítulo y porcentaje, y al tocar un resultado
     *   salta a esa página resaltando la coincidencia.
     * Qué necesita para funcionar:
     *   Una consultaInicial opcional (puede estar vacía), contenido con texto extraíble,
     *   el servicio paginador, la lista paginas y el objeto libro.
     */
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
        /*
         * Adaptador anónimo para el ListView de resultados de búsqueda:
         * Qué hace: convierte cada ResultadoBusqueda en una fila con el fragmento encontrado,
         * el capítulo y el porcentaje de ubicación en el libro.
         */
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

        // Ejecuta la búsqueda en el contenido y actualiza el contador y la lista visual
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

        // Al tocar un resultado, guarda el rango a resaltar y salta a la página en modo texto
        lista.setOnItemClickListener((parent, view, position, id) -> {
            ResultadoBusqueda sel = resultados.get(position);
            busquedaResaltadaIni = sel.getInicioGlobal();
            busquedaResaltadaFin = sel.getFinGlobal();
            if (libro.isModoPdfOriginal()) {
                libro.setModoPdfOriginal(false);
                libro.setPosicionGlobal(sel.getInicioGlobal());
                actualizarBotonModoPdf();
                repaginarSiListo();
                dialogo.dismiss();
                return;
            }
            int pag = paginador.encontrarIndicePagina(paginas, sel.getInicioGlobal());
            saltarAPagina(pag, true);
            dialogo.dismiss();
        });

        dialogo.show();
    }

    /**
     * Qué hace:
     *   Despliega un menú sencillo anclado al botón de tres puntos (⋮) junto a la lupa con dos opciones:
     *   1) "Subrayados": abre el apartado actual de subrayados, notas y marcadores sin cambios.
     *   2) "Capítulos": abre la lista completa de capítulos del libro con su página inicial y porcentaje.
     * Qué necesita para funcionar:
     *   La vista ancla (botón de 3 puntos) y los métodos abrirDialogoNotas() y abrirDialogoCapitulos().
     */
    private void mostrarMenuOpcionesLector(View ancla) {
        PopupMenu menu = new PopupMenu(this, ancla);
        menu.getMenu().add(0, 1, 0, "Subrayados");
        menu.getMenu().add(0, 2, 1, "Capítulos");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                abrirDialogoNotas();
                return true;
            } else if (item.getItemId() == 2) {
                abrirDialogoCapitulos();
                return true;
            }
            return false;
        });
        menu.show();
    }

    /**
     * Qué hace:
     *   Abre un diálogo con la lista completa de todos los capítulos del libro (soportando desde pocos
     *   hasta cientos de capítulos de forma fluida mediante ListView), mostrando en cada fila el título,
     *   el número de página donde comienza y el porcentaje en el que se encuentra. Al tocar un capítulo,
     *   salta directamente a esa página.
     * Qué necesita para funcionar:
     *   El contenido cargado (contenido), la lista de páginas paginadas (paginas) o el total de páginas PDF,
     *   el paginador y el método saltarAPagina().
     */
    private void abrirDialogoCapitulos() {
        if (contenido == null) {
            mostrarToast("Espera a que termine de cargar el libro");
            return;
        }
        final List<Capitulo> capitulos = contenido.getCapitulos();
        if (capitulos == null || capitulos.isEmpty()) {
            mostrarToast("Este libro no tiene capítulos registrados");
            return;
        }

        final boolean esModoPdfVisual = (libro.isModoPdfOriginal() && libro.getFormato() == TipoFormato.PDF);
        final int totalPags = esModoPdfVisual
                ? Math.max(1, contenido.getTotalPaginasPdf())
                : Math.max(1, paginas.size());
        final int totalChars = Math.max(1, contenido.getTextoCompleto().length());

        // Precalcula la página inicial y el porcentaje de cada capítulo una sola vez (muy rápido incluso con 500+ capítulos)
        final int totalCaps = capitulos.size();
        final int[] paginasInicio = new int[totalCaps];
        final int[] porcentajes = new int[totalCaps];
        int capActualIdx = 0;

        for (int i = 0; i < totalCaps; i++) {
            Capitulo c = capitulos.get(i);
            int idxPag;
            if (esModoPdfVisual) {
                idxPag = Math.min(totalPags - 1, i);
            } else if (!paginas.isEmpty()) {
                idxPag = paginador.encontrarIndicePagina(paginas, c.getInicioGlobal());
            } else {
                idxPag = 0;
            }
            paginasInicio[i] = idxPag;

            double pct;
            if (totalPags > 1) {
                pct = (idxPag * 100.0) / Math.max(1, totalPags - 1);
            } else {
                pct = (c.getInicioGlobal() * 100.0) / totalChars;
            }
            porcentajes[i] = (int) Math.max(0, Math.min(100, Math.round(pct)));

            int pagActual = esModoPdfVisual ? indicePaginaPdfOriginal : indicePaginaActual;
            if (idxPag <= pagActual) {
                capActualIdx = i;
            }
        }
        final int indiceCapituloActual = capActualIdx;

        LinearLayout cont = new LinearLayout(this);
        cont.setOrientation(LinearLayout.VERTICAL);
        cont.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        cont.setBackgroundColor(Ui.PANEL_AJUSTES);

        TextView lblResumen = Ui.texto(this,
                totalCaps + (totalCaps == 1 ? " capítulo" : " capítulos") + " · " + totalPags + " páginas",
                12f, Ui.TEXTO_SECUNDARIO);
        lblResumen.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 2), Ui.dp(this, 8));
        cont.addView(lblResumen);

        ListView lista = new ListView(this);
        lista.setDividerHeight(Ui.dp(this, 1));

        final AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Capítulos")
                .setView(cont)
                .setNegativeButton("Cerrar", null)
                .create();

        /*
         * Adaptador eficiente que recicla vistas para listar cualquier cantidad de capítulos
         * (20, 500 o más) mostrando título, página de inicio y porcentaje.
         */
        BaseAdapter adaptador = new BaseAdapter() {
            @Override public int getCount() { return totalCaps; }
            @Override public Object getItem(int i) { return capitulos.get(i); }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                Capitulo cap = capitulos.get(pos);
                boolean esActual = (pos == indiceCapituloActual);
                int numPagina = paginasInicio[pos] + 1;
                int pct = porcentajes[pos];

                LinearLayout fila = new LinearLayout(LectorActivity.this);
                fila.setOrientation(LinearLayout.HORIZONTAL);
                fila.setGravity(Gravity.CENTER_VERTICAL);
                fila.setPadding(Ui.dp(LectorActivity.this, 10), Ui.dp(LectorActivity.this, 10),
                        Ui.dp(LectorActivity.this, 10), Ui.dp(LectorActivity.this, 10));
                if (esActual) {
                    fila.setBackgroundColor(Color.argb(35, 34, 197, 94));
                }

                String tituloTexto = (cap.getTitulo() != null && !cap.getTitulo().trim().isEmpty())
                        ? cap.getTitulo().trim()
                        : ("Capítulo " + (pos + 1));

                TextView tvTitulo = Ui.texto(LectorActivity.this, tituloTexto, 13f,
                        esActual ? Ui.VERDE_PRIORIDAD : Ui.TEXTO_PRIMARIO);
                if (esActual) {
                    tvTitulo.setTypeface(null, Typeface.BOLD);
                }
                tvTitulo.setMaxLines(2);
                tvTitulo.setEllipsize(TextUtils.TruncateAt.END);
                fila.addView(tvTitulo, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                LinearLayout colMeta = new LinearLayout(LectorActivity.this);
                colMeta.setOrientation(LinearLayout.VERTICAL);
                colMeta.setGravity(Gravity.END);
                colMeta.setPadding(Ui.dp(LectorActivity.this, 10), 0, 0, 0);

                TextView tvPag = Ui.texto(LectorActivity.this, "Pág. " + numPagina, 11.5f,
                        esActual ? Ui.VERDE_PRIORIDAD : Ui.TEXTO_PRIMARIO);
                tvPag.setTypeface(null, Typeface.BOLD);
                TextView tvPct = Ui.texto(LectorActivity.this, pct + "%", 11f, Ui.TEXTO_SECUNDARIO);

                colMeta.addView(tvPag);
                colMeta.addView(tvPct);
                fila.addView(colMeta, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return fila;
            }
        };

        lista.setAdapter(adaptador);
        // Posiciona automáticamente la lista cerca del capítulo que el usuario está leyendo
        if (indiceCapituloActual > 2) {
            lista.setSelection(Math.max(0, indiceCapituloActual - 2));
        }
        lista.setOnItemClickListener((p, v, pos, id) -> {
            dlg.dismiss();
            saltarAPagina(paginasInicio[pos], false);
        });

        cont.addView(lista, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 380)));
        dlg.show();
    }

    /**
     * Qué hace:
     *   Muestra un cuadro de diálogo con todos los subrayados, notas vinculadas y marcadores
     *   guardados en este libro. Al tocar cualquiera, lleva al lector directamente a esa posición.
     * Qué necesita para funcionar:
     *   El objeto libro, datosAnotacion (con las listas de anotaciones y marcadores),
     *   el servicio paginador y la lista paginas.
     */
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
        /*
         * Adaptador anónimo que dibuja dos tipos de elementos en la misma lista:
         * - Anotacion: muestra un punto de color, el estilo, capítulo, cita y nota (si existe).
         * - Marcador: muestra el icono de marcador con su etiqueta y porcentaje.
         */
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

        // Al pulsar una anotación o marcador, cambia a modo texto si era PDF visual y salta a su página
        lista.setOnItemClickListener((parent, view, position, id) -> {
            Object sel = items.get(position);
            int posObjetivo = (sel instanceof Anotacion a)
                    ? a.getInicioGlobal()
                    : ((Marcador) sel).getPosicionGlobal();
            if (libro.isModoPdfOriginal()) {
                libro.setModoPdfOriginal(false);
                libro.setPosicionGlobal(posObjetivo);
                actualizarBotonModoPdf();
                repaginarSiListo();
                dialogo.dismiss();
                return;
            }
            int pag = paginador.encontrarIndicePagina(paginas, posObjetivo);
            saltarAPagina(pag, true);
            dialogo.dismiss();
        });

        dialogo.show();
    }

    /**
     * Qué hace:
     *   Guarda un marcador (separador de página) en la posición y porcentaje actuales del libro,
     *   usando el número de página y el capítulo como etiqueta, y cierra la selección.
     * Qué necesita para funcionar:
     *   libro, datosAnotacion, repo y las etiquetas lblCapitulo y lblPaginaEstado.
     */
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

    /**
     * Qué hace:
     *   Cambia en libros PDF entre el modo "PDF Original" (páginas renderizadas como imagen)
     *   y el "Modo Texto" (texto extraído y repaginado), siempre que el PDF tenga texto extraíble.
     * Qué necesita para funcionar:
     *   libro de formato PDF, contenido cargado y los métodos mostrarPaginaPdfOriginal() y repaginarSiListo().
     */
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

    /**
     * Qué hace:
     *   Muestra u oculta el botón de cambio de modo PDF en la barra superior y actualiza su texto
     *   entre "Modo Texto" y "PDF Original".
     * Qué necesita para funcionar:
     *   El objeto libro y el botón btnModoPdf.
     */
    private void actualizarBotonModoPdf() {
        if (libro.getFormato() != TipoFormato.PDF) {
            btnModoPdf.setVisibility(View.GONE);
            return;
        }
        btnModoPdf.setVisibility(View.VISIBLE);
        btnModoPdf.setText(libro.isModoPdfOriginal() ? "Modo Texto" : "PDF Original");
    }

    /**
     * Qué hace:
     *   Aplica los colores del tema elegido por el usuario (claro, sepia u oscuro) al fondo
     *   del lector, las barras superior e inferior, los textos y los iconos de la barra superior.
     * Qué necesita para funcionar:
     *   Las preferencias del repositorio repo, la clase auxiliar Ui y las vistas principales
     *   (raiz, paginaView, barraSuperior, barraInferior, etiquetas e iconos).
     */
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
        iconoNotasView.setBackground(Ui.iconoDrawable(Ui.TipoIcono.MENU_PUNTOS, txtPri));
    }

    /**
     * Qué hace:
     *   Muestra u oculta simultáneamente las barras superior e inferior (modo lectura inmersiva)
     *   cuando el usuario toca el centro de la pantalla.
     * Qué necesita para funcionar:
     *   La bandera hudVisible y las vistas barraSuperior y barraInferior.
     */
    private void alternarHud() {
        hudVisible = !hudVisible;
        int vis = hudVisible ? View.VISIBLE : View.GONE;
        barraSuperior.setVisibility(vis);
        barraInferior.setVisibility(vis);
    }

    /**
     * Qué hace:
     *   Muestra un aviso breve flotante personalizado en la parte inferior de la pantalla
     *   y programa su ocultamiento automático después de 2.2 segundos.
     * Qué necesita para funcionar:
     *   El texto mensaje, la vista toastView, el uiHandler y el runnable ocultarToastRunnable.
     */
    private void mostrarToast(String mensaje) {
        if (toastView == null) return;
        uiHandler.removeCallbacks(ocultarToastRunnable);
        toastView.setText(mensaje);
        toastView.setVisibility(View.VISIBLE);
        toastView.bringToFront();
        uiHandler.postDelayed(ocultarToastRunnable, 2200);
    }

    /**
     * Qué hace:
     *   Limpia saltos de línea de un texto y lo acorta a una longitud máxima agregando "..."
     *   para mostrar citas resumidas en diálogos y listas.
     * Qué necesita para funcionar:
     *   El texto original y la cantidad máxima de caracteres permitida (max).
     */
    private String recortar(String texto, int max) {
        if (texto == null) return "";
        String limpio = texto.replace('\n', ' ').trim();
        return limpio.length() > max ? limpio.substring(0, max - 3) + "..." : limpio;
    }
}
