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
 * Pantalla principal en Android con diseño idéntico a la versión de escritorio:
 * - Pantalla de carga animada de 4 segundos con el logo de la app
 * - Barra superior tipo cápsula con buscador, menú de filtro/orden e icono ⋮ de Ajustes
 * - Subtítulo limpio "X libros guardados"
 * - Cuadrícula adaptable de tarjetas (3 columnas en vertical) + tarjeta "Añadir PDF / EPUB"
 * - Panel lateral desplegable de Ajustes ("Temas de lectura" + "Favoritos")
 */
public class MainActivity extends Activity {

    private static final int REQ_AGREGAR = 100;
    private static boolean splashMostradoEnSesion = false;

    private enum FiltroFormato { TODOS, EPUB, PDF, MEJOR_VALORADOS }
    private enum OrdenBiblioteca { RECIENTE, TITULO, PROGRESO, ESTRELLAS }

    private BibliotecaRepositorio repo;
    private EditText campoBuscar;
    private View btnFiltrar;
    private TextView lblEstadoSub;
    private LinearLayout contenedorFilasCuadricula;

    // Panel lateral de Ajustes
    private FrameLayout capaAjustes;
    private View fondoOscurecido;
    private LinearLayout panelAjustes;
    private LinearLayout contenidoAjustes;
    private int anchoPanelPx;
    private boolean panelAbierto = false;

    // Toast propio estilo pill
    private TextView toastView;
    private final Runnable ocultarToastRunnable = () -> {
        if (toastView != null) {
            toastView.setVisibility(View.GONE);
        }
    };

    private FiltroFormato filtroActual = FiltroFormato.TODOS;
    private OrdenBiblioteca ordenActual = OrdenBiblioteca.RECIENTE;

    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cachePortadas =
            new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 12)) {
                @Override
                protected int sizeOf(String clave, Bitmap b) {
                    return b.getByteCount();
                }
            };

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        repo = BibliotecaRepositorio.obtener(this);

        boolean mostrarSplash = (estado == null && !splashMostradoEnSesion);
        splashMostradoEnSesion = true;

        setContentView(construirUi(mostrarSplash));
        refrescar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refrescar();
        if (panelAbierto) {
            reconstruirContenidoAjustes();
        }
    }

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

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (panelAbierto) {
            cerrarPanelAjustes();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        hilo.shutdown();
    }

    // ---------------------------------------------------------- Construcción UI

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

    private View crearPantallaCarga4Segundos() {
        final FrameLayout splash = new FrameLayout(this);
        splash.setBackgroundColor(Color.parseColor("#0D1523"));
        splash.setClickable(true);

        LinearLayout centro = new LinearLayout(this);
        centro.setOrientation(LinearLayout.VERTICAL);
        centro.setGravity(Gravity.CENTER);
        centro.setPadding(Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24));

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

        ValueAnimator anim = ValueAnimator.ofFloat(0.08f, 1.0f);
        anim.setDuration(3700);
        anim.addUpdateListener(a -> {
            float f = (Float) a.getAnimatedValue();
            ViewGroup.LayoutParams lp = relleno.getLayoutParams();
            lp.width = Math.max(1, Math.round(anchoBarra * f));
            relleno.setLayoutParams(lp);
        });
        anim.start();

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

    private void refrescar() {
        int total = repo.obtenerLibros().size();
        campoBuscar.setHint("Buscar en " + total + (total == 1 ? " libro..." : " libros..."));
        lblEstadoSub.setText(total + (total == 1 ? " libro guardado" : " libros guardados"));
        renderizarCuadricula();
    }

    private void renderizarCuadricula() {
        contenedorFilasCuadricula.removeAllViews();

        int anchoPantallaPx = getResources().getDisplayMetrics().widthPixels;
        float anchoDp = anchoPantallaPx / getResources().getDisplayMetrics().density;
        int columnas = anchoDp < 520f ? 3 : (anchoDp < 780f ? 4 : 5);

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

        if (repo.obtenerLibros().isEmpty()) {
            LinearLayout.LayoutParams lpBienvenida = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpBienvenida.topMargin = Ui.dp(this, 18);
            contenedorFilasCuadricula.addView(crearBannerBienvenida(), lpBienvenida);
        }
    }

    private View crearTarjetaLibro(final Libro libro, int anchoTarjetaPx) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 4);
        card.setPadding(pad, pad, pad, pad);

        int anchoPortada = Math.max(Ui.dp(this, 80), anchoTarjetaPx - pad * 2);
        int altoPortada = Math.round(anchoPortada * 1.48f);
        final int radioPortada = Ui.dp(this, 8);

        FrameLayout contenedorPortada = new FrameLayout(this);
        contenedorPortada.setBackground(Ui.cajaRedondeada(
                Ui.SUPERFICIE, radioPortada, Ui.BORDE_SUTIL, Ui.dp(this, 1)));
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

        View.OnClickListener abrirClick = v -> abrirLibro(libro);
        contenedorPortada.setOnClickListener(abrirClick);
        titulo.setOnClickListener(abrirClick);

        View.OnLongClickListener menuLargo = v -> {
            mostrarOpcionesLibro(libro);
            return true;
        };
        contenedorPortada.setOnLongClickListener(menuLargo);
        card.setOnLongClickListener(menuLargo);

        return card;
    }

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

    public static LinearLayout crearSelectorEstrellas(Context ctx, int calificacionInicial,
                                                      int tamIconoDp,
                                                      final java.util.function.IntConsumer alCambiar) {
        LinearLayout fila = new LinearLayout(ctx);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER_VERTICAL);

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

    private LinearLayout crearSelectorEstrellas(int calInicial, int tamIconoDp,
                                                java.util.function.IntConsumer alCambiar) {
        return crearSelectorEstrellas(this, calInicial, tamIconoDp, alCambiar);
    }

    private static void pintarEstrellas(View[] vistas, int activas) {
        for (int i = 0; i < vistas.length; i++) {
            boolean llena = (i + 1) <= activas;
            vistas[i].setBackground(Ui.iconoDrawable(
                    llena ? Ui.TipoIcono.ESTRELLA_LLENA : Ui.TipoIcono.ESTRELLA_BORDE,
                    llena ? Ui.ESTRELLA_ACTIVA : Ui.ESTRELLA_INACTIVA));
        }
    }

    private void actualizarIconoCorazon(View vista, boolean favorito) {
        vista.setBackground(Ui.iconoDrawable(
                favorito ? Ui.TipoIcono.CORAZON_LLENO : Ui.TipoIcono.CORAZON_BORDE,
                favorito ? Ui.CORAZON_FAVORITO : Ui.TEXTO_PRIMARIO));
    }

    // ---------------------------------------------------------- Menú de filtro / orden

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

    private String marca(boolean activo) {
        return activo ? "✓  " : "    ";
    }

    private List<Libro> obtenerLibrosFiltradosYOrdenados() {
        String consulta = campoBuscar != null
                ? campoBuscar.getText().toString().trim().toLowerCase(Locale.ROOT)
                : "";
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

    private void construirPanelAjustes() {
        capaAjustes = new FrameLayout(this);
        capaAjustes.setVisibility(View.GONE);

        fondoOscurecido = new View(this);
        fondoOscurecido.setBackgroundColor(Color.argb(145, 0, 0, 0));
        fondoOscurecido.setOnClickListener(v -> cerrarPanelAjustes());
        capaAjustes.addView(fondoOscurecido, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        panelAjustes = new LinearLayout(this);
        panelAjustes.setOrientation(LinearLayout.VERTICAL);
        panelAjustes.setBackgroundColor(Ui.PANEL_AJUSTES);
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

    private void ajustarAnchoPanel() {
        int wPantalla = getResources().getDisplayMetrics().widthPixels;
        anchoPanelPx = Math.min(Ui.dp(this, 360), Math.max(Ui.dp(this, 260), Math.round(wPantalla * 0.86f)));
        if (panelAjustes != null && panelAjustes.getLayoutParams() != null) {
            panelAjustes.getLayoutParams().width = anchoPanelPx;
            panelAjustes.requestLayout();
        }
    }

    private void abrirPanelAjustes() {
        if (panelAbierto) return;
        panelAbierto = true;
        ajustarAnchoPanel();
        reconstruirContenidoAjustes();

        capaAjustes.setVisibility(View.VISIBLE);
        fondoOscurecido.setAlpha(0f);
        panelAjustes.setTranslationX(anchoPanelPx);

        fondoOscurecido.animate().alpha(1f).setDuration(250).setListener(null).start();
        panelAjustes.animate().translationX(0f).setDuration(250).setListener(null).start();
    }

    private void cerrarPanelAjustes() {
        if (!panelAbierto) return;
        panelAbierto = false;
        fondoOscurecido.animate().alpha(0f).setDuration(210).start();
        panelAjustes.animate().translationX(anchoPanelPx).setDuration(210)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (!panelAbierto) {
                            capaAjustes.setVisibility(View.GONE);
                        }
                    }
                }).start();
    }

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

    private View crearFilaFavorito(final Libro libro) {
        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 8);
        fila.setPadding(p, p, p, p);
        fila.setBackground(Ui.cajaRedondeada(Ui.SUPERFICIE, Ui.dp(this, 10), 0, 0));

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

    private void abrirLibro(Libro libro) {
        if (libro.getRutaCopiaLocal() == null || !new File(libro.getRutaCopiaLocal()).exists()) {
            Toast.makeText(this, "No se encontró el archivo del libro.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(this, LectorActivity.class);
        i.putExtra("libroId", libro.getId());
        startActivity(i);
    }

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

    private void elegirArchivos() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/pdf", "application/epub+zip", "application/octet-stream"});
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_AGREGAR);
    }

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

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_AGREGAR || resultCode != RESULT_OK || data == null) {
            return;
        }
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
        hilo.execute(() -> {
            final ImportadorLibros.Resultado r = ImportadorLibros.importar(getApplicationContext(), uris);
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

    private void mostrarToast(String mensaje) {
        if (toastView == null) return;
        uiHandler.removeCallbacks(ocultarToastRunnable);
        toastView.setText(mensaje);
        toastView.setVisibility(View.VISIBLE);
        toastView.bringToFront();
        uiHandler.postDelayed(ocultarToastRunnable, 2400);
    }
}
