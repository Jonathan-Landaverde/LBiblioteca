package com.lecturabeta.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.lecturabeta.app.datos.BibliotecaRepositorio;
import com.lecturabeta.app.modelo.Libro;
import com.lecturabeta.app.modelo.PreferenciasLector;
import com.lecturabeta.app.modelo.TipoFormato;
import com.lecturabeta.app.servicio.ImportadorLibros;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pantalla principal de la aplicación LBiblioteca en Android.
 *
 * Qué hace:
 * - Muestra una pantalla de carga animada de 4 segundos con el logo al iniciar la app.
 * - Muestra una barra superior tipo cápsula con buscador, menú de filtro/orden y botón ⋮ de Ajustes.
 * - Muestra un subtítulo con el total de libros guardados ("X libros guardados").
 * - Dibuja una cuadrícula adaptable de tarjetas de libros (3 columnas en vertical, 4 o 5 en pantallas anchas)
 *   más la tarjeta "Añadir PDF / EPUB" para importar archivos.
 * - Incluye un panel lateral desplegable de Ajustes con "Temas de lectura" y lista de "Favoritos".
 *
 * Qué necesita para funcionar:
 * - BibliotecaRepositorio para leer, guardar, filtrar y eliminar libros y preferencias.
 * - La clase auxiliar Ui para colores, medidas en dp, iconos y fondos redondeados.
 * - ImportadorLibros para importar archivos PDF/EPUB o crear el libro de muestra.
 */
public class MainActivity extends Activity {

    // Código numérico para identificar el resultado cuando el usuario elige archivos PDF/EPUB
    private static final int REQ_AGREGAR = 100;
    // Bandera estática para mostrar la pantalla de carga solo la primera vez que se abre la app en esta sesión
    private static boolean splashMostradoEnSesion = false;

    /** Opciones disponibles para filtrar qué libros se muestran en la cuadrícula. */
    private enum FiltroFormato { TODOS, EPUB, PDF, MEJOR_VALORADOS }
    /** Opciones disponibles para ordenar la lista de libros mostrados. */
    private enum OrdenBiblioteca { RECIENTE, TITULO, PROGRESO, ESTRELLAS }

    // Acceso a la base de datos/almacenamiento local de libros y preferencias
    private BibliotecaRepositorio repo;
    // Campo de texto de la barra superior donde el usuario escribe para buscar
    private EditText campoBuscar;
    // Botón del icono de filtro dentro de la barra de búsqueda (sirve de ancla para el menú emergente)
    private View btnFiltrar;
    // Etiqueta debajo de la barra superior que indica cuántos libros hay guardados
    private TextView lblEstadoSub;
    // Contenedor vertical donde se agregan las filas de tarjetas de la cuadrícula
    private LinearLayout contenedorFilasCuadricula;

    // Vistas y estado del panel lateral desplegable de Ajustes
    private FrameLayout capaAjustes;
    private View fondoOscurecido;
    private LinearLayout panelAjustes;
    private LinearLayout contenidoAjustes;
    private int anchoPanelPx;
    private boolean panelAbierto = false;

    // Mensaje flotante propio estilo cápsula verde en la parte inferior de la pantalla
    private TextView toastView;
    // Acción programada que oculta el mensaje flotante automáticamente después de unos segundos
    private final Runnable ocultarToastRunnable = () -> {
        if (toastView != null) {
            toastView.setVisibility(View.GONE);
        }
    };

    // Estado actual del filtro y del orden seleccionados por el usuario
    private FiltroFormato filtroActual = FiltroFormato.TODOS;
    private OrdenBiblioteca ordenActual = OrdenBiblioteca.RECIENTE;

    // Hilo secundario único para tareas pesadas (importar libros, crear muestra) sin congelar la pantalla
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    // Manejador conectado al hilo principal de Android para actualizar vistas y lanzar animaciones/temporizadores
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    // Caché en memoria para portadas de libros (usa hasta 1/12 de la memoria máxima) para evitar releer imágenes del disco
    private final LruCache<String, Bitmap> cachePortadas =
            new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 12)) {
                /**
                 * Qué hace: Informa a la caché cuántos bytes ocupa cada imagen de portada guardada.
                 * Qué necesita: La clave (ruta del archivo) y el Bitmap cargado.
                 */
                @Override
                protected int sizeOf(String clave, Bitmap b) {
                    return b.getByteCount();
                }
            };

    /**
     * Qué hace: Se ejecuta al crear la pantalla principal. Inicializa el repositorio, decide si mostrar
     * la pantalla de carga inicial, construye toda la interfaz y carga los libros guardados.
     * Qué necesita: El parámetro estado (Bundle que entrega Android; es null si es una apertura nueva)
     * y el repositorio BibliotecaRepositorio.
     */
    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        repo = BibliotecaRepositorio.obtener(this);

        // Solo muestra el splash si la actividad no fue recreada por rotación y aún no se mostró en esta sesión
        boolean mostrarSplash = (estado == null && !splashMostradoEnSesion);
        splashMostradoEnSesion = true;

        setContentView(construirUi(mostrarSplash));
        refrescar();
    }

    /**
     * Qué hace: Se ejecuta cada vez que el usuario vuelve a esta pantalla (por ejemplo, al salir del lector).
     * Actualiza la lista de libros, el progreso leído y, si el panel de Ajustes está abierto, lo redibuja.
     * Qué necesita: Que repo y las vistas principales ya estén inicializados.
     */
    @Override
    protected void onResume() {
        super.onResume();
        refrescar();
        if (panelAbierto) {
            reconstruirContenidoAjustes();
        }
    }

    /**
     * Qué hace: Responde cuando cambia la orientación o tamaño de pantalla (por ejemplo, girar el teléfono).
     * Recalcula el ancho del panel lateral y vuelve a acomodar la cuadrícula de libros.
     * Qué necesita: El objeto newConfig de Android y uiHandler para redibujar una vez aplicado el nuevo tamaño.
     */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        uiHandler.post(() -> {
            ajustarAnchoPanel();
            renderizarCuadricula();
            if (panelAbierto) {
                reconstruirContenidoAjustes();
            }
        });
    }

    /**
     * Qué hace: Intercepta el botón "Atrás" del teléfono. Si el panel lateral de Ajustes está abierto,
     * primero lo cierra en lugar de salir de la aplicación.
     * Qué necesita: La bandera panelAbierto para saber si el menú lateral está visible.
     */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (panelAbierto) {
            cerrarPanelAjustes();
            return;
        }
        super.onBackPressed();
    }

    /**
     * Qué hace: Se ejecuta al cerrar definitivamente la pantalla y detiene el hilo secundario de trabajo
     * para liberar recursos.
     * Qué necesita: La instancia hilo (ExecutorService).
     */
    @Override
    protected void onDestroy() {
        super.onDestroy();
        hilo.shutdown();
    }

    // ---------------------------------------------------------- Construcción UI

    /**
     * Qué hace: Construye por código toda la estructura visual de la pantalla principal apilando 4 capas:
     * 1) Biblioteca (barra superior + cuadrícula con scroll), 2) Panel lateral de Ajustes,
     * 3) Toast flotante inferior y 4) Pantalla de carga inicial (si corresponde).
     * Qué necesita: El parámetro incluirSplash (true para añadir la pantalla de carga encima de todo)
     * y los métodos constructores de cada sección.
     */
    private View construirUi(boolean incluirSplash) {
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Ui.FONDO_PRINCIPAL);

        // 1. Capa principal de biblioteca
        LinearLayout layoutBib = new LinearLayout(this);
        layoutBib.setOrientation(LinearLayout.VERTICAL);
        layoutBib.addView(crearBarraSuperior(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        contenedorFilasCuadricula = new LinearLayout(this);
        contenedorFilasCuadricula.setOrientation(LinearLayout.VERTICAL);
        contenedorFilasCuadricula.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 24));
        scroll.addView(contenedorFilasCuadricula, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        layoutBib.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        raiz.addView(layoutBib, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 2. Capa del panel lateral desplegable "Ajustes" (derecha)
        construirPanelAjustes();
        raiz.addView(capaAjustes, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 3. Toast estilo cápsula verde
        toastView = Ui.texto(this, "", 12f, Ui.TEXTO_PRIMARIO);
        toastView.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        toastView.setBackground(Ui.cajaRedondeada(Ui.ELEVADO, Ui.dp(this, 999), Ui.VERDE_PRIORIDAD, Ui.dp(this, 1)));
        toastView.setVisibility(View.GONE);
        FrameLayout.LayoutParams lpToast = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lpToast.setMargins(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 22));
        raiz.addView(toastView, lpToast);

        // 4. Pantalla de carga inicial (4 segundos exactos: 3.7 s + 0.3 s fade)
        if (incluirSplash) {
            raiz.addView(crearPantallaCarga4Segundos(), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        return raiz;
    }

    /**
     * Qué hace: Crea la pantalla de bienvenida/carga de 4 segundos con el logo redondeado,
     * el nombre de la app, una barra de progreso verde animada y un desvanecimiento suave al final.
     * Qué necesita: El recurso de imagen R.drawable.splash_logo, la clase Ui y uiHandler para
     * programar el desvanecimiento tras 3.7 segundos.
     */
    private View crearPantallaCarga4Segundos() {
        final FrameLayout splash = new FrameLayout(this);
        splash.setBackgroundColor(Color.parseColor("#0D1523"));
        // clickable = true evita que los toques traspasen a la biblioteca mientras carga
        splash.setClickable(true);

        LinearLayout centro = new LinearLayout(this);
        centro.setOrientation(LinearLayout.VERTICAL);
        centro.setGravity(Gravity.CENTER);
        centro.setPadding(Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24));

        // Logo centrado con esquinas redondeadas mediante ViewOutlineProvider
        int tamLogo = Ui.dp(this, 210);
        final int radioLogo = Ui.dp(this, 36);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.splash_logo);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setClipToOutline(true);
        logo.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radioLogo);
            }
        });
        logo.setElevation(Ui.dp(this, 10));
        centro.addView(logo, new LinearLayout.LayoutParams(tamLogo, tamLogo));

        TextView nombre = Ui.texto(this, "Lectura Beta", 24f, Ui.TEXTO_PRIMARIO);
        nombre.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lpNom = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpNom.topMargin = Ui.dp(this, 16);
        centro.addView(nombre, lpNom);

        // Barra de progreso animada verde (3.7 s)
        int anchoBarra = Ui.dp(this, 190);
        int altoBarra = Ui.dp(this, 5);
        FrameLayout riel = new FrameLayout(this);
        riel.setBackground(Ui.cajaRedondeada(Color.parseColor("#1C2538"), altoBarra, 0, 0));
        final View relleno = new View(this);
        relleno.setBackground(Ui.cajaRedondeada(Ui.VERDE_PRIORIDAD, altoBarra, 0, 0));
        riel.addView(relleno, new FrameLayout.LayoutParams(Math.round(anchoBarra * 0.08f), altoBarra));

        LinearLayout.LayoutParams lpBarra = new LinearLayout.LayoutParams(anchoBarra, altoBarra);
        lpBarra.topMargin = Ui.dp(this, 14);
        centro.addView(riel, lpBarra);

        TextView sub = Ui.texto(this, "Preparando tu biblioteca...", 12.5f, Ui.TEXTO_SECUNDARIO);
        LinearLayout.LayoutParams lpSub = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpSub.topMargin = Ui.dp(this, 12);
        centro.addView(sub, lpSub);

        splash.addView(centro, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Animación de la barra: crece del 8% al 100% de ancho de forma continua durante 3.7 segundos
        ValueAnimator anim = ValueAnimator.ofFloat(0.08f, 1.0f);
        anim.setDuration(3700);
        anim.addUpdateListener(a -> {
            float f = (Float) a.getAnimatedValue();
            ViewGroup.LayoutParams lp = relleno.getLayoutParams();
            lp.width = Math.max(1, Math.round(anchoBarra * f));
            relleno.setLayoutParams(lp);
        });
        anim.start();

        // Al cumplirse los 3.7 segundos, desvanece la pantalla de carga durante 0.3 s y la oculta (4 s en total)
        uiHandler.postDelayed(() -> splash.animate()
                .alpha(0f)
                .setDuration(300)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        splash.setVisibility(View.GONE);
                    }
                })
                .start(), 3700);

        return splash;
    }

    /**
     * Qué hace: Construye la barra superior de la biblioteca con:
     * - Cápsula de búsqueda (lupa, campo de texto en vivo y botón de filtro/orden).
     * - Botón de tres puntos (⋮) para abrir el panel lateral de Ajustes.
     * - Subtítulo inferior con la cantidad de libros guardados.
     * Qué necesita: Los campos campoBuscar, btnFiltrar y lblEstadoSub para guardar las referencias
     * y actualizarlas luego, además de los métodos renderizarCuadricula(), mostrarMenuFiltro() y abrirPanelAjustes().
     */
    private View crearBarraSuperior() {
        LinearLayout contenedor = new LinearLayout(this);
        contenedor.setOrientation(LinearLayout.VERTICAL);
        contenedor.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 6));

        LinearLayout filaSuperior = new LinearLayout(this);
        filaSuperior.setOrientation(LinearLayout.HORIZONTAL);
        filaSuperior.setGravity(Gravity.CENTER_VERTICAL);

        // Barra de búsqueda cápsula
        LinearLayout pillBusqueda = new LinearLayout(this);
        pillBusqueda.setOrientation(LinearLayout.HORIZONTAL);
        pillBusqueda.setGravity(Gravity.CENTER_VERTICAL);
        pillBusqueda.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        pillBusqueda.setBackground(Ui.cajaRedondeada(
                Ui.PILL_BUSQUEDA, Ui.dp(this, 999), Ui.BORDE_SUTIL, Ui.dp(this, 1)));

        View iconoLupa = Ui.crearVistaIcono(this, Ui.TipoIcono.LUPA, 18, Ui.TEXTO_SECUNDARIO);
        pillBusqueda.addView(iconoLupa);

        campoBuscar = new EditText(this);
        campoBuscar.setSingleLine(true);
        campoBuscar.setBackground(null);
        campoBuscar.setTextColor(Ui.TEXTO_PRIMARIO);
        campoBuscar.setHintTextColor(Ui.TEXTO_ATENUADO);
        campoBuscar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        campoBuscar.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        // Escucha cada cambio de texto para filtrar la cuadrícula en tiempo real mientras se escribe
        campoBuscar.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { renderizarCuadricula(); }
        });
        pillBusqueda.addView(campoBuscar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout wrapFiltro = new FrameLayout(this);
        wrapFiltro.setPadding(Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7));
        wrapFiltro.addView(Ui.crearVistaIcono(this, Ui.TipoIcono.FILTRO, 18, Ui.TEXTO_SECUNDARIO));
        wrapFiltro.setOnClickListener(v -> mostrarMenuFiltro());
        btnFiltrar = wrapFiltro;
        pillBusqueda.addView(wrapFiltro);

        filaSuperior.addView(pillBusqueda, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Botón de 3 puntitos (⋮) que despliega el menú lateral de Ajustes
        FrameLayout btnMenu = new FrameLayout(this);
        btnMenu.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
        btnMenu.addView(Ui.crearVistaIcono(this, Ui.TipoIcono.MENU_PUNTOS, 21, Ui.TEXTO_PRIMARIO));
        btnMenu.setOnClickListener(v -> abrirPanelAjustes());
        LinearLayout.LayoutParams lpMenu = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpMenu.leftMargin = Ui.dp(this, 6);
        filaSuperior.addView(btnMenu, lpMenu);

        contenedor.addView(filaSuperior);

        // Subtítulo único: "X libros guardados"
        lblEstadoSub = Ui.texto(this, "0 libros guardados", 11.5f, Ui.TEXTO_SECUNDARIO);
        LinearLayout.LayoutParams lpSub = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpSub.topMargin = Ui.dp(this, 6);
        contenedor.addView(lblEstadoSub, lpSub);

        return contenedor;
    }

    // ---------------------------------------------------------- Cuadrícula de libros

    /**
     * Qué hace: Actualiza el texto de ayuda del buscador, el contador de libros guardados
     * y vuelve a dibujar toda la cuadrícula de tarjetas.
     * Qué necesita: El repositorio repo y las vistas campoBuscar y lblEstadoSub ya creadas.
     */
    private void refrescar() {
        int total = repo.obtenerLibros().size();
        campoBuscar.setHint("Buscar en " + total + (total == 1 ? " libro..." : " libros..."));
        lblEstadoSub.setText(total + (total == 1 ? " libro guardado" : " libros guardados"));
        renderizarCuadricula();
    }

    /**
     * Qué hace: Borra las filas anteriores y dibuja la cuadrícula de libros según el ancho de pantalla
     * (3 columnas en teléfono vertical, 4 en pantallas medianas y 5 en tablets/horizontal),
     * agregando al final la tarjeta "Añadir PDF / EPUB" y, si no hay libros, el banner de bienvenida.
     * Qué necesita: contenedorFilasCuadricula, las métricas de pantalla de Android, los libros
     * devueltos por obtenerLibrosFiltradosYOrdenados() y repo para verificar si la biblioteca está vacía.
     */
    private void renderizarCuadricula() {
        contenedorFilasCuadricula.removeAllViews();

        // Calcula cuántas columnas caben según el ancho real de la pantalla convertido a dp
        int anchoPantallaPx = getResources().getDisplayMetrics().widthPixels;
        float anchoDp = anchoPantallaPx / getResources().getDisplayMetrics().density;
        int columnas = anchoDp < 520f ? 3 : (anchoDp < 780f ? 4 : 5);

        // Calcula el ancho exacto de cada tarjeta restando márgenes laterales y espacios entre columnas
        int paddingHorizontal = Ui.dp(this, 24);
        int hgap = Ui.dp(this, 10);
        int vgap = Ui.dp(this, 14);
        int anchoTarjetaPx = (anchoPantallaPx - paddingHorizontal - hgap * (columnas - 1)) / columnas;

        List<View> tarjetas = new ArrayList<>();
        for (Libro libro : obtenerLibrosFiltradosYOrdenados()) {
            tarjetas.add(crearTarjetaLibro(libro, anchoTarjetaPx));
        }
        // Tarjeta "Añadir PDF / EPUB" con la misma forma de libro
        tarjetas.add(crearTarjetaAgregar(anchoTarjetaPx));

        // Agrupa las tarjetas en filas horizontales del tamaño indicado por "columnas"
        LinearLayout filaActual = null;
        for (int i = 0; i < tarjetas.size(); i++) {
            if (i % columnas == 0) {
                filaActual = new LinearLayout(this);
                filaActual.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams lpFila = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    lpFila.topMargin = vgap;
                }
                contenedorFilasCuadricula.addView(filaActual, lpFila);
            }
            LinearLayout.LayoutParams lpItem = new LinearLayout.LayoutParams(
                    anchoTarjetaPx, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i % columnas > 0) {
                lpItem.leftMargin = hgap;
            }
            filaActual.addView(tarjetas.get(i), lpItem);
        }

        // Si el usuario aún no tiene ningún libro, muestra la tarjeta de bienvenida con libro de muestra
        if (repo.obtenerLibros().isEmpty()) {
            LinearLayout.LayoutParams lpBienvenida = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpBienvenida.topMargin = Ui.dp(this, 18);
            contenedorFilasCuadricula.addView(crearBannerBienvenida(), lpBienvenida);
        }
    }

    /**
     * Qué hace: Construye la tarjeta visual de un libro con su portada redondeada, botón de favorito (corazón),
     * etiqueta de formato (EPUB/PDF), título, porcentaje de lectura y selector interactivo de 5 estrellas.
     * También configura el toque normal para abrir el libro y la pulsación larga para mostrar opciones.
     * Qué necesita: El objeto libro con sus datos, el ancho anchoTarjetaPx en píxeles, repo para guardar
     * cambios de favorito/calificación y cargarPortada() para mostrar la imagen.
     */
    private View crearTarjetaLibro(final Libro libro, int anchoTarjetaPx) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 4);
        card.setPadding(pad, pad, pad, pad);

        // Proporción vertical clásica de portada de libro (alto = 1.48 veces el ancho)
        int anchoPortada = Math.max(Ui.dp(this, 80), anchoTarjetaPx - pad * 2);
        int altoPortada = Math.round(anchoPortada * 1.48f);
        final int radioPortada = Ui.dp(this, 8);

        FrameLayout contenedorPortada = new FrameLayout(this);
        contenedorPortada.setBackground(Ui.cajaRedondeada(
                Ui.SUPERFICIE, radioPortada, Ui.BORDE_SUTIL, Ui.dp(this, 1)));
        // Recorta la imagen de portada para que respete las esquinas redondeadas del contenedor
        contenedorPortada.setClipToOutline(true);
        contenedorPortada.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radioPortada);
            }
        });

        ImageView imgPortada = new ImageView(this);
        imgPortada.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap bmp = cargarPortada(libro.getRutaPortada());
        if (bmp != null) {
            imgPortada.setImageBitmap(bmp);
        }
        contenedorPortada.addView(imgPortada, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Botón de Favoritos (corazón arriba a la izquierda)
        int tamBtnFav = Ui.dp(this, 28);
        FrameLayout btnFav = new FrameLayout(this);
        btnFav.setBackground(Ui.cajaRedondeada(Color.argb(200, 16, 18, 22), tamBtnFav, 0, 0));
        final View iconoCorazon = new View(this);
        actualizarIconoCorazon(iconoCorazon, libro.isFavorito());
        FrameLayout.LayoutParams lpCor = new FrameLayout.LayoutParams(
                Ui.dp(this, 16), Ui.dp(this, 16), Gravity.CENTER);
        btnFav.addView(iconoCorazon, lpCor);
        btnFav.setOnClickListener(v -> {
            boolean nuevo = !libro.isFavorito();
            libro.setFavorito(nuevo);
            repo.actualizarFavorito(libro.getId(), nuevo);
            actualizarIconoCorazon(iconoCorazon, nuevo);
            mostrarToast(nuevo ? "Añadido a Favoritos ♥" : "Quitado de Favoritos");
        });
        FrameLayout.LayoutParams lpBtnFav = new FrameLayout.LayoutParams(
                tamBtnFav, tamBtnFav, Gravity.TOP | Gravity.START);
        int mFav = Ui.dp(this, 5);
        lpBtnFav.setMargins(mFav, mFav, mFav, mFav);
        contenedorPortada.addView(btnFav, lpBtnFav);

        // Etiqueta de formato (EPUB / PDF arriba a la derecha)
        TextView badge = Ui.texto(this,
                libro.getFormato() != null ? libro.getFormato().name() : "", 8.5f, Ui.VERDE_PRIORIDAD);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setPadding(Ui.dp(this, 5), Ui.dp(this, 2), Ui.dp(this, 5), Ui.dp(this, 2));
        badge.setBackground(Ui.cajaRedondeada(
                Color.argb(210, 16, 18, 22), Ui.dp(this, 5),
                Color.argb(110, 34, 197, 94), Ui.dp(this, 1)));
        FrameLayout.LayoutParams lpBadge = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        int mBadge = Ui.dp(this, 5);
        lpBadge.setMargins(mBadge, mBadge, mBadge, mBadge);
        contenedorPortada.addView(badge, lpBadge);

        card.addView(contenedorPortada, new LinearLayout.LayoutParams(anchoPortada, altoPortada));

        // Título (máx. 2 líneas)
        TextView titulo = Ui.texto(this, libro.getTitulo(), 12f, Ui.TEXTO_PRIMARIO);
        titulo.setTypeface(null, Typeface.BOLD);
        titulo.setMaxLines(2);
        titulo.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpTit = new LinearLayout.LayoutParams(
                anchoPortada, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpTit.topMargin = Ui.dp(this, 5);
        card.addView(titulo, lpTit);

        // Fila progreso % + icono guardado local
        LinearLayout filaProg = new LinearLayout(this);
        filaProg.setOrientation(LinearLayout.HORIZONTAL);
        filaProg.setGravity(Gravity.CENTER_VERTICAL);
        TextView tvPct = Ui.texto(this, libro.getProgresoFormateado(), 11f, Ui.TEXTO_SECUNDARIO);
        filaProg.addView(tvPct, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        filaProg.addView(Ui.crearVistaIcono(this, Ui.TipoIcono.GUARDADO_LOCAL, 13, Ui.TEXTO_ATENUADO));
        LinearLayout.LayoutParams lpProg = new LinearLayout.LayoutParams(
                anchoPortada, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpProg.topMargin = Ui.dp(this, 2);
        card.addView(filaProg, lpProg);

        // Selector interactivo de 5 estrellas
        LinearLayout filaEstrellas = crearSelectorEstrellas(libro.getCalificacion(), 14, nuevaCal -> {
            libro.setCalificacion(nuevaCal);
            repo.actualizarCalificacion(libro.getId(), nuevaCal);
            mostrarToast("Calificación guardada: " + nuevaCal + "/5 ★");
        });
        LinearLayout.LayoutParams lpEst = new LinearLayout.LayoutParams(
                anchoPortada, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpEst.topMargin = Ui.dp(this, 3);
        card.addView(filaEstrellas, lpEst);

        // Al tocar la portada o el título se abre el lector
        View.OnClickListener abrirClick = v -> abrirLibro(libro);
        contenedorPortada.setOnClickListener(abrirClick);
        titulo.setOnClickListener(abrirClick);

        // Al mantener presionada la tarjeta se abre el menú de opciones (Abrir / Eliminar)
        View.OnLongClickListener menuLargo = v -> {
            mostrarOpcionesLibro(libro);
            return true;
        };
        contenedorPortada.setOnLongClickListener(menuLargo);
        card.setOnLongClickListener(menuLargo);

        return card;
    }

    /**
     * Qué hace: Crea la tarjeta con borde punteado e icono "+" ("Añadir PDF / EPUB") que aparece al final
     * de la cuadrícula y abre el selector de archivos del teléfono al tocarla.
     * Qué necesita: anchoTarjetaPx para mantener exactamente las mismas dimensiones que las portadas de libros,
     * y el método elegirArchivos().
     */
    private View crearTarjetaAgregar(int anchoTarjetaPx) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(this, 4);
        card.setPadding(pad, pad, pad, pad);

        int anchoPortada = Math.max(Ui.dp(this, 80), anchoTarjetaPx - pad * 2);
        int altoPortada = Math.round(anchoPortada * 1.48f);

        FrameLayout cuadroMas = new FrameLayout(this);
        cuadroMas.setBackground(Ui.cajaPunteada(this, Ui.SUPERFICIE, 10f, Ui.BORDE_SUTIL));
        View iconoMas = Ui.crearVistaIcono(this, Ui.TipoIcono.MAS, 30, Ui.TEXTO_SECUNDARIO);
        cuadroMas.addView(iconoMas, new FrameLayout.LayoutParams(
                Ui.dp(this, 30), Ui.dp(this, 30), Gravity.CENTER));

        card.addView(cuadroMas, new LinearLayout.LayoutParams(anchoPortada, altoPortada));

        TextView lbl = Ui.texto(this, "Añadir PDF / EPUB", 11f, Ui.TEXTO_SECUNDARIO);
        lbl.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpLbl = new LinearLayout.LayoutParams(
                anchoPortada, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpLbl.topMargin = Ui.dp(this, 6);
        card.addView(lbl, lpLbl);

        card.setOnClickListener(v -> elegirArchivos());
        return card;
    }

    /**
     * Qué hace: Crea un recuadro de bienvenida que solo se muestra cuando la biblioteca está vacía,
     * explicando cómo añadir libros y ofreciendo un botón para generar un EPUB de muestra.
     * Qué necesita: La clase Ui para estilos y el método cargarLibroDeMuestra().
     */
    private View crearBannerBienvenida() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 14);
        box.setPadding(p, p, p, p);
        box.setBackground(Ui.cajaRedondeada(Ui.SUPERFICIE, Ui.dp(this, 12), Ui.BORDE_SUTIL, Ui.dp(this, 1)));

        TextView t = Ui.texto(this, "Tu biblioteca está lista", 14f, Ui.TEXTO_PRIMARIO);
        t.setTypeface(null, Typeface.BOLD);
        box.addView(t);

        TextView d = Ui.texto(this,
                "Toca \"Añadir PDF / EPUB\" para elegir tus libros.\nTambién puedes cargar un libro interactivo de muestra:",
                12f, Ui.TEXTO_SECUNDARIO);
        LinearLayout.LayoutParams lpD = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpD.topMargin = Ui.dp(this, 6);
        box.addView(d, lpD);

        TextView btnMuestra = Ui.botonPrimario(this, "Cargar libro EPUB de muestra");
        btnMuestra.setOnClickListener(v -> cargarLibroDeMuestra());
        LinearLayout.LayoutParams lpB = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpB.topMargin = Ui.dp(this, 10);
        box.addView(btnMuestra, lpB);

        return box;
    }

    /**
     * Qué hace: Crea una fila reutilizable de 5 estrellas clicables (de 1 a 5). Cuando el usuario toca
     * una estrella, se pintan todas hasta esa posición y se notifica la nueva calificación.
     * Qué necesita: El contexto ctx, la calificacionInicial (0 a 5), el tamaño del icono en dp (tamIconoDp)
     * y el callback alCambiar que recibe el nuevo puntaje elegido.
     */
    public static LinearLayout crearSelectorEstrellas(Context ctx, int calificacionInicial,
                                                      int tamIconoDp,
                                                      final java.util.function.IntConsumer alCambiar) {
        LinearLayout fila = new LinearLayout(ctx);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER_VERTICAL);

        // Arreglo con las 5 vistas de estrella para poder repintarlas al instante al tocar cualquiera
        final View[] vistas = new View[5];
        int px = Ui.dp(ctx, tamIconoDp);
        int sep = Ui.dp(ctx, 2);

        for (int i = 0; i < 5; i++) {
            final int valor = i + 1;
            View estrella = new View(ctx);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px, px);
            if (i > 0) {
                lp.leftMargin = sep;
            }
            // Cada estrella actualiza el dibujo de las 5 y avisa al llamador con su número (1..5)
            estrella.setOnClickListener(v -> {
                pintarEstrellas(vistas, valor);
                if (alCambiar != null) {
                    alCambiar.accept(valor);
                }
            });
            vistas[i] = estrella;
            fila.addView(estrella, lp);
        }
        pintarEstrellas(vistas, calificacionInicial);
        return fila;
    }

    /**
     * Qué hace: Atajo interno para crear el selector de 5 estrellas usando esta propia Activity como contexto.
     * Qué necesita: La calificación inicial, el tamaño en dp y la acción alCambiar.
     */
    private LinearLayout crearSelectorEstrellas(int calInicial, int tamIconoDp,
                                                java.util.function.IntConsumer alCambiar) {
        return crearSelectorEstrellas(this, calInicial, tamIconoDp, alCambiar);
    }

    /**
     * Qué hace: Actualiza el dibujo de las 5 estrellas: pinta rellenas y doradas las primeras "activas",
     * y con borde gris las restantes.
     * Qué necesita: El arreglo vistas con las 5 estrellas y el número activas (0 a 5).
     */
    private static void pintarEstrellas(View[] vistas, int activas) {
        for (int i = 0; i < vistas.length; i++) {
            boolean llena = (i + 1) <= activas;
            vistas[i].setBackground(Ui.iconoDrawable(
                    llena ? Ui.TipoIcono.ESTRELLA_LLENA : Ui.TipoIcono.ESTRELLA_BORDE,
                    llena ? Ui.ESTRELLA_ACTIVA : Ui.ESTRELLA_INACTIVA));
        }
    }

    /**
     * Qué hace: Cambia el icono del botón de favorito entre corazón relleno (rojo/favorito)
     * y corazón solo con borde (no favorito).
     * Qué necesita: La vista del icono y el booleano favorito.
     */
    private void actualizarIconoCorazon(View vista, boolean favorito) {
        vista.setBackground(Ui.iconoDrawable(
                favorito ? Ui.TipoIcono.CORAZON_LLENO : Ui.TipoIcono.CORAZON_BORDE,
                favorito ? Ui.CORAZON_FAVORITO : Ui.TEXTO_PRIMARIO));
    }

    // ---------------------------------------------------------- Menú de filtro / orden

    /**
     * Qué hace: Abre un menú emergente (PopupMenu) anclado al botón de filtro para elegir qué libros mostrar
     * (Todos, EPUB, PDF o 4★ o más) y cómo ordenarlos (Reciente, Título, Progreso o Calificación).
     * Al seleccionar una opción, actualiza el estado y redibuja la cuadrícula.
     * Qué necesita: La vista ancla btnFiltrar, los estados filtroActual y ordenActual, y renderizarCuadricula().
     */
    private void mostrarMenuFiltro() {
        PopupMenu popup = new PopupMenu(this, btnFiltrar);
        popup.getMenu().add(0, 1, 0, marca(filtroActual == FiltroFormato.TODOS) + "Todos los formatos");
        popup.getMenu().add(0, 2, 1, marca(filtroActual == FiltroFormato.EPUB) + "Solo EPUB");
        popup.getMenu().add(0, 3, 2, marca(filtroActual == FiltroFormato.PDF) + "Solo PDF");
        popup.getMenu().add(0, 4, 3, marca(filtroActual == FiltroFormato.MEJOR_VALORADOS) + "4★ o más");

        popup.getMenu().add(1, 10, 10, marca(ordenActual == OrdenBiblioteca.RECIENTE) + "Ordenar: Lectura reciente");
        popup.getMenu().add(1, 11, 11, marca(ordenActual == OrdenBiblioteca.TITULO) + "Ordenar: Título (A-Z)");
        popup.getMenu().add(1, 12, 12, marca(ordenActual == OrdenBiblioteca.PROGRESO) + "Ordenar: Mayor progreso %");
        popup.getMenu().add(1, 13, 13, marca(ordenActual == OrdenBiblioteca.ESTRELLAS) + "Ordenar: Calificación ★");

        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1 -> filtroActual = FiltroFormato.TODOS;
                case 2 -> filtroActual = FiltroFormato.EPUB;
                case 3 -> filtroActual = FiltroFormato.PDF;
                case 4 -> filtroActual = FiltroFormato.MEJOR_VALORADOS;
                case 10 -> ordenActual = OrdenBiblioteca.RECIENTE;
                case 11 -> ordenActual = OrdenBiblioteca.TITULO;
                case 12 -> ordenActual = OrdenBiblioteca.PROGRESO;
                case 13 -> ordenActual = OrdenBiblioteca.ESTRELLAS;
            }
            renderizarCuadricula();
            return true;
        });
        popup.show();
    }

    /**
     * Qué hace: Devuelve una palomita ("✓  ") si la opción está seleccionada o espacios para alinear el texto.
     * Qué necesita: El booleano activo.
     */
    private String marca(boolean activo) {
        return activo ? "✓  " : "    ";
    }

    /**
     * Qué hace: Toma todos los libros del repositorio, descarta los que no cumplen con el filtro activo
     * ni con el texto escrito en el buscador (por título o autor), y ordena el resultado según ordenActual.
     * Qué necesita: repo, campoBuscar, filtroActual y ordenActual.
     */
    private List<Libro> obtenerLibrosFiltradosYOrdenados() {
        String consulta = campoBuscar != null
                ? campoBuscar.getText().toString().trim().toLowerCase(Locale.ROOT)
                : "";
        // Paso 1: Filtrado por formato, calificación mínima y texto de búsqueda
        List<Libro> res = new ArrayList<>();
        for (Libro l : repo.obtenerLibros()) {
            if (filtroActual == FiltroFormato.EPUB && l.getFormato() != TipoFormato.EPUB) continue;
            if (filtroActual == FiltroFormato.PDF && l.getFormato() != TipoFormato.PDF) continue;
            if (filtroActual == FiltroFormato.MEJOR_VALORADOS && l.getCalificacion() < 4) continue;
            if (!consulta.isEmpty()) {
                boolean okT = l.getTitulo().toLowerCase(Locale.ROOT).contains(consulta);
                boolean okA = l.getAutor().toLowerCase(Locale.ROOT).contains(consulta);
                if (!okT && !okA) continue;
            }
            res.add(l);
        }

        // Paso 2: Ordenamiento de la lista resultante según el criterio seleccionado
        Collections.sort(res, new Comparator<Libro>() {
            @Override
            public int compare(Libro a, Libro b) {
                return switch (ordenActual) {
                    case TITULO -> a.getTitulo().compareToIgnoreCase(b.getTitulo());
                    case PROGRESO -> Double.compare(b.getProgresoPorcentaje(), a.getProgresoPorcentaje());
                    case ESTRELLAS -> Integer.compare(b.getCalificacion(), a.getCalificacion());
                    case RECIENTE -> Long.compare(b.getUltimaLectura(), a.getUltimaLectura());
                };
            }
        });
        return res;
    }

    // ---------------------------------------------------------- Panel lateral Ajustes

    /**
     * Qué hace: Crea la estructura base del panel lateral derecho de Ajustes (oculto inicialmente):
     * un fondo oscuro semitransparente que cierra el panel al tocarlo, el encabezado con el botón "X"
     * y un área desplazable donde luego se insertan los Temas de lectura y los Favoritos.
     * Qué necesita: Los campos capaAjustes, fondoOscurecido, panelAjustes, contenidoAjustes y ajustarAnchoPanel().
     */
    private void construirPanelAjustes() {
        capaAjustes = new FrameLayout(this);
        capaAjustes.setVisibility(View.GONE);

        // Fondo oscuro detrás del panel: si el usuario toca fuera del panel, este se cierra
        fondoOscurecido = new View(this);
        fondoOscurecido.setBackgroundColor(Color.argb(145, 0, 0, 0));
        fondoOscurecido.setOnClickListener(v -> cerrarPanelAjustes());
        capaAjustes.addView(fondoOscurecido, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        panelAjustes = new LinearLayout(this);
        panelAjustes.setOrientation(LinearLayout.VERTICAL);
        panelAjustes.setBackgroundColor(Ui.PANEL_AJUSTES);
        // clickable = true impide que los toques dentro del panel lleguen al fondoOscurecido y lo cierren
        panelAjustes.setClickable(true);
        panelAjustes.setElevation(Ui.dp(this, 16));

        // Encabezado "Ajustes"
        LinearLayout encabezado = new LinearLayout(this);
        encabezado.setOrientation(LinearLayout.HORIZONTAL);
        encabezado.setGravity(Gravity.CENTER_VERTICAL);
        encabezado.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 14));

        TextView tvAjustes = Ui.texto(this, "Ajustes", 20f, Ui.TEXTO_PRIMARIO);
        tvAjustes.setTypeface(null, Typeface.BOLD);
        encabezado.addView(tvAjustes, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout btnCerrar = new FrameLayout(this);
        btnCerrar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        btnCerrar.addView(Ui.crearVistaIcono(this, Ui.TipoIcono.CERRAR, 20, Ui.TEXTO_PRIMARIO));
        btnCerrar.setOnClickListener(v -> cerrarPanelAjustes());
        encabezado.addView(btnCerrar);

        panelAjustes.addView(encabezado);

        View lineaHeader = new View(this);
        lineaHeader.setBackgroundColor(Ui.BORDE_SUTIL);
        panelAjustes.addView(lineaHeader, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        contenidoAjustes = new LinearLayout(this);
        contenidoAjustes.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        contenidoAjustes.setPadding(pad, pad, pad, Ui.dp(this, 28));
        scroll.addView(contenidoAjustes, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panelAjustes.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        ajustarAnchoPanel();
        FrameLayout.LayoutParams lpPanel = new FrameLayout.LayoutParams(
                anchoPanelPx, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        capaAjustes.addView(panelAjustes, lpPanel);
    }

    /**
     * Qué hace: Calcula y aplica el ancho del panel lateral de Ajustes (86% del ancho de pantalla,
     * limitado entre 260 dp y 360 dp para que se vea bien tanto en teléfonos pequeños como en tablets).
     * Qué necesita: Las métricas de pantalla de Android, anchoPanelPx y panelAjustes.
     */
    private void ajustarAnchoPanel() {
        int wPantalla = getResources().getDisplayMetrics().widthPixels;
        anchoPanelPx = Math.min(Ui.dp(this, 360), Math.max(Ui.dp(this, 260), Math.round(wPantalla * 0.86f)));
        if (panelAjustes != null && panelAjustes.getLayoutParams() != null) {
            panelAjustes.getLayoutParams().width = anchoPanelPx;
            panelAjustes.requestLayout();
        }
    }

    /**
     * Qué hace: Abre el panel lateral de Ajustes con una animación suave de entrada desde el borde derecho
     * mientras oscurece gradualmente el fondo (250 ms).
     * Qué necesita: panelAbierto, capaAjustes, fondoOscurecido, panelAjustes y anchoPanelPx.
     */
    private void abrirPanelAjustes() {
        if (panelAbierto) return;
        panelAbierto = true;
        ajustarAnchoPanel();
        reconstruirContenidoAjustes();

        // Posiciona el panel fuera de la pantalla (a la derecha) y transparente el fondo antes de animar
        capaAjustes.setVisibility(View.VISIBLE);
        fondoOscurecido.setAlpha(0f);
        panelAjustes.setTranslationX(anchoPanelPx);

        // Desliza el panel hacia adentro (translationX = 0) y aparece el fondo oscuro
        fondoOscurecido.animate().alpha(1f).setDuration(250).setListener(null).start();
        panelAjustes.animate().translationX(0f).setDuration(250).setListener(null).start();
    }

    /**
     * Qué hace: Cierra el panel lateral deslizándolo nuevamente hacia la derecha y aclarando el fondo (210 ms);
     * cuando la animación termina, oculta toda la capa para no bloquear toques en la biblioteca.
     * Qué necesita: panelAbierto, fondoOscurecido, panelAjustes, anchoPanelPx y capaAjustes.
     */
    private void cerrarPanelAjustes() {
        if (!panelAbierto) return;
        panelAbierto = false;
        fondoOscurecido.animate().alpha(0f).setDuration(210).start();
        panelAjustes.animate().translationX(anchoPanelPx).setDuration(210)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        // Verifica que no se haya vuelto a abrir durante la animación antes de ocultarlo
                        if (!panelAbierto) {
                            capaAjustes.setVisibility(View.GONE);
                        }
                    }
                }).start();
    }

    /**
     * Qué hace: Vacía y vuelve a construir todo el interior del panel de Ajustes:
     * primero la sección "Temas de lectura", luego una línea divisoria y finalmente "Favoritos".
     * Qué necesita: contenidoAjustes, crearSeccionTemasLectura() y crearSeccionFavoritos().
     */
    private void reconstruirContenidoAjustes() {
        contenidoAjustes.removeAllViews();

        contenidoAjustes.addView(crearSeccionTemasLectura());

        View sep = new View(this);
        sep.setBackgroundColor(Ui.BORDE_SUTIL);
        LinearLayout.LayoutParams lpSep = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
        lpSep.topMargin = Ui.dp(this, 20);
        lpSep.bottomMargin = Ui.dp(this, 20);
        contenidoAjustes.addView(sep, lpSep);

        contenidoAjustes.addView(crearSeccionFavoritos());
    }

    /**
     * Qué hace: Construye la sección "Temas de lectura" del panel lateral:
     * 4 tarjetas de colores en 2 filas, botones A− y A+ para ajustar el tamaño global de letra (12 a 28 px)
     * y un recuadro de vista previa en vivo que muestra cómo se verá el texto al leer.
     * Qué necesita: repo para leer y guardar PreferenciasLector, anchoPanelPx y crearTarjetaTema().
     */
    private View crearSeccionTemasLectura() {
        final PreferenciasLector prefs = repo.obtenerPreferencias();
        String temaActual = prefs.getFondoLecturaHex();

        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);

        LinearLayout filaTit = new LinearLayout(this);
        filaTit.setOrientation(LinearLayout.HORIZONTAL);
        filaTit.setGravity(Gravity.CENTER_VERTICAL);
        filaTit.addView(Ui.crearVistaIcono(this, Ui.TipoIcono.PALETA, 18, Ui.VERDE_PRIORIDAD));
        TextView tvTit = Ui.texto(this, "Temas de lectura", 15.5f, Ui.TEXTO_PRIMARIO);
        tvTit.setTypeface(null, Typeface.BOLD);
        tvTit.setPadding(Ui.dp(this, 7), 0, 0, 0);
        filaTit.addView(tvTit);
        sec.addView(filaTit);

        TextView desc = Ui.texto(this, "Se aplica al abrir cualquier libro.", 11.5f, Ui.TEXTO_SECUNDARIO);
        desc.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 10));
        sec.addView(desc);

        // Calcula el ancho de cada tarjeta para que quepan exactamente 2 por fila dentro del panel
        int gap = Ui.dp(this, 10);
        int anchoTarjetaTema = (anchoPanelPx - Ui.dp(this, 36) - gap) / 2;

        LinearLayout fila1 = new LinearLayout(this);
        fila1.setOrientation(LinearLayout.HORIZONTAL);
        fila1.addView(crearTarjetaTema("Oscuro clásico", Ui.HEX_OSCURO_CLASICO, temaActual, anchoTarjetaTema, prefs));
        View esp1 = new View(this);
        fila1.addView(esp1, new LinearLayout.LayoutParams(gap, 1));
        fila1.addView(crearTarjetaTema("Negro OLED", Ui.HEX_NEGRO_OLED, temaActual, anchoTarjetaTema, prefs));
        sec.addView(fila1);

        LinearLayout fila2 = new LinearLayout(this);
        fila2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpF2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpF2.topMargin = gap;
        fila2.addView(crearTarjetaTema("Sepia nocturno", Ui.HEX_SEPIA_NOCTURNO, temaActual, anchoTarjetaTema, prefs));
        View esp2 = new View(this);
        fila2.addView(esp2, new LinearLayout.LayoutParams(gap, 1));
        fila2.addView(crearTarjetaTema("Tema claro", Ui.HEX_TEMA_CLARO, temaActual, anchoTarjetaTema, prefs));
        sec.addView(fila2, lpF2);

        // Tamaño de letra global
        final double tam = prefs.getTamanoFuentePredeterminado();
        TextView lblTamTit = Ui.texto(this, "Tamaño de letra", 12.5f, Ui.TEXTO_PRIMARIO);
        lblTamTit.setTypeface(null, Typeface.BOLD);
        lblTamTit.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 8));
        sec.addView(lblTamTit);

        LinearLayout filaTam = new LinearLayout(this);
        filaTam.setOrientation(LinearLayout.HORIZONTAL);
        filaTam.setGravity(Gravity.CENTER_VERTICAL);

        TextView btnMenos = Ui.botonSecundario(this, "A−");
        btnMenos.setAlpha(tam <= 12.0 ? 0.4f : 1f);
        btnMenos.setOnClickListener(v -> {
            if (tam > 12.0) {
                prefs.setTamanoFuentePredeterminado(tam - 1.0);
                repo.guardarPreferencias(prefs);
                reconstruirContenidoAjustes();
            }
        });

        TextView lblPx = Ui.texto(this, Math.round(tam) + " px", 13f, Ui.TEXTO_PRIMARIO);
        lblPx.setGravity(Gravity.CENTER);
        lblPx.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);

        TextView btnMas = Ui.botonSecundario(this, "A+");
        btnMas.setAlpha(tam >= 28.0 ? 0.4f : 1f);
        btnMas.setOnClickListener(v -> {
            if (tam < 28.0) {
                prefs.setTamanoFuentePredeterminado(tam + 1.0);
                repo.guardarPreferencias(prefs);
                reconstruirContenidoAjustes();
            }
        });

        filaTam.addView(btnMenos);
        filaTam.addView(lblPx);
        filaTam.addView(btnMas);
        sec.addView(filaTam);

        // Vista previa en vivo
        TextView previa = Ui.texto(this,
                "Así se verá el texto mientras lees tus libros.",
                (float) tam, Ui.colorTextoTema(temaActual));
        int pPrev = Ui.dp(this, 12);
        previa.setPadding(pPrev, pPrev, pPrev, pPrev);
        int bordePrev = Ui.esTemaClaro(temaActual) ? Color.parseColor("#CBD5E1") : Ui.BORDE_SUTIL;
        previa.setBackground(Ui.cajaRedondeada(
                Ui.colorFondoTema(temaActual), Ui.dp(this, 10), bordePrev, Ui.dp(this, 1)));
        LinearLayout.LayoutParams lpPrev = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpPrev.topMargin = Ui.dp(this, 12);
        sec.addView(previa, lpPrev);

        return sec;
    }

    /**
     * Qué hace: Crea una tarjeta de vista previa para un tema de lectura individual (muestra "Aa" con los colores
     * del tema, una palomita verde si está activo y su nombre). Al tocarla guarda el tema elegido.
     * Qué necesita: El nombre visible, el color hexadecimal fondoHex, el temaActual para saber si está seleccionado,
     * el anchoPx y el objeto prefs para guardar el cambio en repo.
     */
    private View crearTarjetaTema(final String nombre, final String fondoHex, String temaActual,
                                  int anchoPx, final PreferenciasLector prefs) {
        boolean sel = fondoHex.equalsIgnoreCase(temaActual);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setLayoutParams(new LinearLayout.LayoutParams(anchoPx, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout muestra = new FrameLayout(this);
        int colorBorde = sel ? Ui.VERDE_PRIORIDAD
                : (Ui.esTemaClaro(fondoHex) ? Color.parseColor("#CBD5E1") : Ui.BORDE_SUTIL);
        muestra.setBackground(Ui.cajaRedondeada(
                Ui.colorFondoTema(fondoHex), Ui.dp(this, 10), colorBorde, Ui.dp(this, sel ? 2.2f : 1f)));

        TextView aa = Ui.texto(this, "Aa", 20f, Ui.colorTextoTema(fondoHex));
        aa.setTypeface(Typeface.SERIF, Typeface.BOLD);
        muestra.addView(aa, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        if (sel) {
            TextView check = Ui.texto(this, "✓", 10f, Color.parseColor("#0B120D"));
            check.setTypeface(null, Typeface.BOLD);
            check.setPadding(Ui.dp(this, 5), Ui.dp(this, 1), Ui.dp(this, 5), Ui.dp(this, 1));
            check.setBackground(Ui.cajaRedondeada(Ui.VERDE_PRIORIDAD, Ui.dp(this, 999), 0, 0));
            FrameLayout.LayoutParams lpC = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.END);
            int m = Ui.dp(this, 5);
            lpC.setMargins(m, m, m, m);
            muestra.addView(check, lpC);
        }

        box.addView(muestra, new LinearLayout.LayoutParams(anchoPx, Ui.dp(this, 60)));

        TextView lbl = Ui.texto(this, nombre, 11.5f, sel ? Ui.VERDE_PRIORIDAD : Ui.TEXTO_SECUNDARIO);
        if (sel) {
            lbl.setTypeface(null, Typeface.BOLD);
        }
        lbl.setPadding(0, Ui.dp(this, 5), 0, 0);
        box.addView(lbl);

        box.setOnClickListener(v -> {
            prefs.setFondoLecturaHex(fondoHex);
            repo.guardarPreferencias(prefs);
            reconstruirContenidoAjustes();
            mostrarToast("Tema de lectura: " + nombre);
        });
        return box;
    }

    /**
     * Qué hace: Construye la sección "Favoritos" del panel lateral, mostrando cuántos libros favoritos hay
     * y listando cada uno; si no hay ninguno, muestra un mensaje indicando cómo agregar favoritos.
     * Qué necesita: repo.obtenerFavoritos() y crearFilaFavorito().
     */
    private View crearSeccionFavoritos() {
        List<Libro> favoritos = repo.obtenerFavoritos();

        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);

        LinearLayout filaTit = new LinearLayout(this);
        filaTit.setOrientation(LinearLayout.HORIZONTAL);
        filaTit.setGravity(Gravity.CENTER_VERTICAL);
        filaTit.addView(Ui.crearVistaIcono(this, Ui.TipoIcono.CORAZON_LLENO, 18, Ui.CORAZON_FAVORITO));
        TextView tvTit = Ui.texto(this, "Favoritos", 15.5f, Ui.TEXTO_PRIMARIO);
        tvTit.setTypeface(null, Typeface.BOLD);
        tvTit.setPadding(Ui.dp(this, 7), 0, 0, 0);
        filaTit.addView(tvTit);
        sec.addView(filaTit);

        TextView contador = Ui.texto(this,
                favoritos.size() + (favoritos.size() == 1 ? " libro" : " libros"),
                11.5f, Ui.TEXTO_SECUNDARIO);
        contador.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 10));
        sec.addView(contador);

        if (favoritos.isEmpty()) {
            TextView vacio = Ui.texto(this,
                    "Aún no tienes libros favoritos.\nToca el corazón ♡ en la portada de un libro para guardarlo aquí.",
                    12f, Ui.TEXTO_SECUNDARIO);
            int p = Ui.dp(this, 14);
            vacio.setPadding(p, p, p, p);
            vacio.setBackground(Ui.cajaRedondeada(Ui.SUPERFICIE, Ui.dp(this, 10), 0, 0));
            sec.addView(vacio, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            for (int i = 0; i < favoritos.size(); i++) {
                View fila = crearFilaFavorito(favoritos.get(i));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    lp.topMargin = Ui.dp(this, 8);
                }
                sec.addView(fila, lp);
            }
        }
        return sec;
    }

    /**
     * Qué hace: Construye una fila compacta para un libro dentro de la lista de Favoritos, con su miniatura
     * redondeada, título, autor, progreso leído, un botón de corazón para quitarlo de favoritos y clic para abrirlo.
     * Qué necesita: El objeto libro, cargarPortada(), repo para quitar el favorito y abrirLibro().
     */
    private View crearFilaFavorito(final Libro libro) {
        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 8);
        fila.setPadding(p, p, p, p);
        fila.setBackground(Ui.cajaRedondeada(Ui.SUPERFICIE, Ui.dp(this, 10), 0, 0));

        // Miniatura de portada con esquinas redondeadas
        final int radMini = Ui.dp(this, 6);
        ImageView mini = new ImageView(this);
        mini.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mini.setBackgroundColor(Ui.ELEVADO);
        mini.setClipToOutline(true);
        mini.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radMini);
            }
        });
        Bitmap bmp = cargarPortada(libro.getRutaPortada());
        if (bmp != null) {
            mini.setImageBitmap(bmp);
        }
        fila.addView(mini, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 62)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 6), 0);

        TextView tit = Ui.texto(this, libro.getTitulo(), 12.5f, Ui.TEXTO_PRIMARIO);
        tit.setTypeface(null, Typeface.BOLD);
        tit.setMaxLines(2);
        tit.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(tit);

        TextView aut = Ui.texto(this, libro.getAutor(), 11f, Ui.TEXTO_SECUNDARIO);
        aut.setSingleLine(true);
        aut.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(aut);

        TextView prog = Ui.texto(this, libro.getProgresoFormateado() + " leído", 10.5f, Ui.VERDE_PRIORIDAD);
        info.addView(prog);

        fila.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Botón para quitar de favoritos y refrescar tanto el panel como la cuadrícula principal
        FrameLayout btnQuitar = new FrameLayout(this);
        btnQuitar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        btnQuitar.addView(Ui.crearVistaIcono(this, Ui.TipoIcono.CORAZON_LLENO, 18, Ui.CORAZON_FAVORITO));
        btnQuitar.setOnClickListener(v -> {
            repo.actualizarFavorito(libro.getId(), false);
            reconstruirContenidoAjustes();
            renderizarCuadricula();
            mostrarToast("Quitado de Favoritos");
        });
        fila.addView(btnQuitar);

        fila.setOnClickListener(v -> {
            cerrarPanelAjustes();
            abrirLibro(libro);
        });
        return fila;
    }

    // ---------------------------------------------------------- Acciones de libros

    /**
     * Qué hace: Comprueba que el archivo local del libro exista y abre la pantalla de lectura (LectorActivity)
     * pasándole el identificador del libro. Si falta el archivo, avisa al usuario con un Toast.
     * Qué necesita: El objeto libro (con su rutaCopiaLocal e id) y la clase LectorActivity.
     */
    private void abrirLibro(Libro libro) {
        if (libro.getRutaCopiaLocal() == null || !new File(libro.getRutaCopiaLocal()).exists()) {
            Toast.makeText(this, "No se encontró el archivo del libro.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(this, LectorActivity.class);
        i.putExtra("libroId", libro.getId());
        startActivity(i);
    }

    /**
     * Qué hace: Muestra un cuadro de diálogo con acciones rápidas para un libro (Abrir lectura o Quitar de la biblioteca)
     * cuando el usuario mantiene presionada su tarjeta.
     * Qué necesita: El objeto libro, abrirLibro() y confirmarEliminar().
     */
    private void mostrarOpcionesLibro(final Libro libro) {
        String[] opciones = {"Abrir lectura", "Quitar de la biblioteca"};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(libro.getTitulo())
                .setItems(opciones, (d, idx) -> {
                    if (idx == 0) {
                        abrirLibro(libro);
                    } else {
                        confirmarEliminar(libro);
                    }
                })
                .show();
    }

    /**
     * Qué hace: Muestra un diálogo de confirmación antes de borrar un libro junto con sus subrayados,
     * notas y copia local. Si el usuario confirma, lo elimina del repositorio y refresca la pantalla.
     * Qué necesita: El objeto libro, repo.eliminar(), refrescar() y mostrarToast().
     */
    private void confirmarEliminar(final Libro libro) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Quitar libro")
                .setMessage("¿Eliminar \"" + libro.getTitulo() + "\" de la biblioteca?\nTambién se eliminarán sus subrayados, notas y copia local.")
                .setPositiveButton("Eliminar", (d, w) -> {
                    repo.eliminar(libro.getId());
                    refrescar();
                    mostrarToast("Libro eliminado");
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /**
     * Qué hace: Abre el selector de archivos nativo de Android permitiendo elegir uno o varios documentos
     * en formato PDF o EPUB. El resultado llega luego al método onActivityResult().
     * Qué necesita: La constante REQ_AGREGAR para identificar la respuesta al regresar del selector.
     */
    private void elegirArchivos() {
        // ACTION_OPEN_DOCUMENT abre el explorador oficial de Android con permisos de lectura seguros
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/pdf", "application/epub+zip", "application/octet-stream"});
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_AGREGAR);
    }

    /**
     * Qué hace: Genera e importa un libro EPUB de ejemplo en segundo plano para que el usuario pueda probar
     * la app de inmediato, y luego actualiza la pantalla principal.
     * Qué necesita: El hilo secundario hilo, ImportadorLibros.crearEpubDeMuestra() y uiHandler para
     * refrescar la interfaz al terminar.
     */
    private void cargarLibroDeMuestra() {
        mostrarToast("Preparando libro EPUB de muestra...");
        hilo.execute(() -> {
            try {
                ImportadorLibros.crearEpubDeMuestra(getApplicationContext());
                uiHandler.post(() -> {
                    refrescar();
                    mostrarToast("Muestra guardada en tu biblioteca");
                });
            } catch (Exception e) {
                uiHandler.post(() -> mostrarToast("Error creando muestra"));
            }
        });
    }

    /**
     * Qué hace: Recibe los archivos elegidos por el usuario en el selector de Android (ya sea uno solo o varios),
     * los importa en segundo plano usando ImportadorLibros y al terminar actualiza la biblioteca o muestra
     * un diálogo con los archivos que no pudieron importarse.
     * Qué necesita: requestCode (debe coincidir con REQ_AGREGAR), resultCode, data (Intent con las URIs),
     * hilo secundario, ImportadorLibros.importar() y uiHandler.
     */
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_AGREGAR || resultCode != RESULT_OK || data == null) {
            return;
        }
        // Recolecta las URIs: si se eligieron varios archivos vienen en ClipData; si fue uno solo, en data.getData()
        final List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int k = 0; k < data.getClipData().getItemCount(); k++) {
                uris.add(data.getClipData().getItemAt(k).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            return;
        }
        mostrarToast("Importando " + uris.size() + (uris.size() == 1 ? " libro..." : " libros..."));
        // Copia y procesa los archivos en segundo plano para no trabar la pantalla
        hilo.execute(() -> {
            final ImportadorLibros.Resultado r = ImportadorLibros.importar(getApplicationContext(), uris);
            // Vuelve al hilo principal para actualizar la cuadrícula y mostrar el resultado
            uiHandler.post(() -> {
                refrescar();
                if (r.errores.isEmpty()) {
                    mostrarToast(r.agregados == 1
                            ? "Libro guardado en biblioteca"
                            : r.agregados + " libros guardados en biblioteca");
                } else {
                    new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle("Importados: " + r.agregados)
                            .setMessage("No se pudieron importar:\n\n" + TextUtils.join("\n", r.errores))
                            .setPositiveButton("Aceptar", null)
                            .show();
                }
            });
        });
    }

    /**
     * Qué hace: Carga la imagen de portada de un libro buscando primero en la caché en memoria (cachePortadas);
     * si aún no está en caché, la lee del archivo en disco y la guarda para futuros usos.
     * Qué necesita: La ruta del archivo de imagen en almacenamiento local y cachePortadas.
     */
    private Bitmap cargarPortada(String ruta) {
        if (ruta == null) return null;
        Bitmap b = cachePortadas.get(ruta);
        if (b == null) {
            b = BitmapFactory.decodeFile(ruta);
            if (b != null) {
                cachePortadas.put(ruta, b);
            }
        }
        return b;
    }

    /**
     * Qué hace: Muestra un aviso breve en el mensaje flotante verde (toastView) en la parte inferior
     * y programa su ocultamiento automático después de 2.4 segundos.
     * Qué necesita: El texto mensaje, la vista toastView, uiHandler y ocultarToastRunnable.
     */
    private void mostrarToast(String mensaje) {
        if (toastView == null) return;
        uiHandler.removeCallbacks(ocultarToastRunnable);
        toastView.setText(mensaje);
        toastView.setVisibility(View.VISIBLE);
        toastView.bringToFront();
        uiHandler.postDelayed(ocultarToastRunnable, 2400);
    }
}
