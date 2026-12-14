package com.lecturabeta.app;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.lecturabeta.app.modelo.EstiloSubrayado;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Barra contextual flotante que aparece cuando el usuario selecciona texto en el lector
 * (réplica del componente BarraContextualComponente de la versión de escritorio).
 *
 * Qué hace:
 * Organiza dos filas de controles sobre el texto seleccionado:
 * - Fila superior: botones de estilo ('A' resaltado, 'A' línea recta verde prioritaria,
 *   'A' ondulado), acceso a la lista de notas, paleta de 5 colores y selector de color RGB.
 * - Fila inferior: acciones rápidas para Copiar, Borrar, Crear nota vinculada, Buscar
 *   en el libro y Guardar marcador.
 *
 * Qué necesita para funcionar:
 * Un {@link Context} de Android para construir sus vistas y los callbacks (funciones de respuesta)
 * configurados mediante los métodos setAl...() por la pantalla que la aloja (por ejemplo {@link LectorActivity}).
 */
public class BarraContextualView extends LinearLayout {

    // Estado visual actual de la barra (estilo y color seleccionados por el usuario)
    private EstiloSubrayado estiloActual = EstiloSubrayado.LINEA_RECTA;
    private String colorActualHex = "#22C55E";

    // Referencias a los botones de estilo y al contenedor de círculos de color para actualizar su estado visual
    private FrameLayout btnResaltado;
    private FrameLayout btnLineaRecta;
    private FrameLayout btnOndulado;
    private LinearLayout contenedorColores;

    // Callbacks (acciones delegadas) que la Activity conecta para responder a cada botón
    private BiConsumer<EstiloSubrayado, String> alAplicarEstilo;
    private Consumer<String> alElegirColorPersonalizado;
    private Runnable alCopiar;
    private Runnable alBorrar;
    private Runnable alCrearNota;
    private Runnable alBuscar;
    private Runnable alAgregarMarcador;
    private Runnable alAbrirListaNotas;

    /**
     * Qué hace:
     * Construye la barra contextual completa en orientación vertical: agrega la fila superior
     * (estilos y colores), añade un pequeño margen y agrega la fila inferior (acciones rápidas),
     * dejando los indicadores visuales sincronizados con el estado inicial.
     *
     * Qué necesita para funcionar:
     * - context: Context de Android necesario para crear los layouts, textos, botones y convertir medidas dp.
     */
    public BarraContextualView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        addView(construirFilaSuperior(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lpInf = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpInf.topMargin = Ui.dp(context, 6);
        addView(construirFilaInferior(), lpInf);

        actualizarIndicadores();
    }

    /**
     * Qué hace:
     * Actualiza el estilo y color activos que muestra la barra (por ejemplo, cuando el usuario
     * toca un subrayado ya existente y queremos reflejar su estilo y color actuales).
     *
     * Qué necesita para funcionar:
     * - estilo: estilo de subrayado a marcar como activo (si es null usa LINEA_RECTA).
     * - colorHex: código hexadecimal del color a marcar (si es null o vacío usa verde "#22C55E").
     */
    public void configurarEstado(EstiloSubrayado estilo, String colorHex) {
        this.estiloActual = estilo != null ? estilo : EstiloSubrayado.LINEA_RECTA;
        this.colorActualHex = (colorHex != null && !colorHex.trim().isEmpty()) ? colorHex : "#22C55E";
        actualizarIndicadores();
    }

    /**
     * Qué hace:
     * Devuelve el estilo de subrayado seleccionado actualmente en la barra.
     *
     * Qué necesita para funcionar:
     * No requiere parámetros; lee el campo interno estiloActual.
     */
    public EstiloSubrayado getEstiloActual() { return estiloActual; }

    /**
     * Qué hace:
     * Devuelve el código hexadecimal del color seleccionado actualmente en la barra.
     *
     * Qué necesita para funcionar:
     * No requiere parámetros; lee el campo interno colorActualHex.
     */
    public String getColorActualHex() { return colorActualHex; }

    /**
     * Qué hace:
     * Registra la acción que se ejecutará cada vez que el usuario elija un estilo o un color.
     *
     * Qué necesita para funcionar:
     * - cb: función BiConsumer que recibe el {@link EstiloSubrayado} y el color hexadecimal elegido.
     */
    public void setAlAplicarEstilo(BiConsumer<EstiloSubrayado, String> cb) { this.alAplicarEstilo = cb; }

    /**
     * Qué hace:
     * Registra la acción que se ejecutará cuando el usuario confirme un color en el selector RGB.
     *
     * Qué necesita para funcionar:
     * - cb: función Consumer que recibe el nuevo color en formato hexadecimal ("#RRGGBB").
     */
    public void setAlElegirColorPersonalizado(Consumer<String> cb) { this.alElegirColorPersonalizado = cb; }

    /**
     * Qué hace:
     * Registra la acción del botón Copiar texto seleccionado.
     *
     * Qué necesita para funcionar:
     * - r: Runnable que ejecutará el copiado al portapapeles.
     */
    public void setAlCopiar(Runnable r) { this.alCopiar = r; }

    /**
     * Qué hace:
     * Registra la acción del botón Borrar subrayado/anotación.
     *
     * Qué necesita para funcionar:
     * - r: Runnable que eliminará la anotación activa.
     */
    public void setAlBorrar(Runnable r) { this.alBorrar = r; }

    /**
     * Qué hace:
     * Registra la acción del botón Crear o editar nota vinculada al texto seleccionado.
     *
     * Qué necesita para funcionar:
     * - r: Runnable que abrirá el editor de nota.
     */
    public void setAlCrearNota(Runnable r) { this.alCrearNota = r; }

    /**
     * Qué hace:
     * Registra la acción del botón Buscar el texto seleccionado dentro del libro.
     *
     * Qué necesita para funcionar:
     * - r: Runnable que lanzará la búsqueda en el lector.
     */
    public void setAlBuscar(Runnable r) { this.alBuscar = r; }

    /**
     * Qué hace:
     * Registra la acción del botón Guardar marcador en la página actual.
     *
     * Qué necesita para funcionar:
     * - r: Runnable que guardará el marcador.
     */
    public void setAlAgregarMarcador(Runnable r) { this.alAgregarMarcador = r; }

    /**
     * Qué hace:
     * Registra la acción del botón de acceso rápido a la lista de notas del libro.
     *
     * Qué necesita para funcionar:
     * - r: Runnable que abrirá el panel o diálogo con todas las notas.
     */
    public void setAlAbrirListaNotas(Runnable r) { this.alAbrirListaNotas = r; }

    /**
     * Qué hace:
     * Construye el bloque superior de la barra flotante, compuesto por dos cápsulas redondeadas
     * apiladas y centradas (para que nunca se recorten en pantallas estrechas de Android):
     * arriba los 3 estilos de subrayado + acceso a lista de notas, y debajo la paleta completa
     * de los 5 colores rápidos + el botón de color personalizado RGB.
     *
     * Qué necesita para funcionar:
     * El Context de esta vista (obtenido con getContext()) y las utilidades visuales de {@link Ui}.
     */
    private View construirFilaSuperior() {
        Context c = getContext();
        LinearLayout bloque = new LinearLayout(c);
        bloque.setOrientation(VERTICAL);
        bloque.setGravity(Gravity.CENTER_HORIZONTAL);

        // Cápsula 1: estilos 'A' + acceso a lista de notas
        LinearLayout pillEstilos = new LinearLayout(c);
        pillEstilos.setOrientation(HORIZONTAL);
        pillEstilos.setGravity(Gravity.CENTER_VERTICAL);
        pillEstilos.setPadding(Ui.dp(c, 10), Ui.dp(c, 5), Ui.dp(c, 10), Ui.dp(c, 5));
        // Radio de 999 dp para lograr bordes completamente semicirculares (forma de píldora)
        pillEstilos.setBackground(Ui.cajaRedondeada(
                Color.argb(246, 34, 38, 49), Ui.dp(c, 999), Color.parseColor("#374151"), Ui.dp(c, 1)));
        pillEstilos.setElevation(Ui.dp(c, 6));

        btnResaltado = crearBotonEstilo(EstiloSubrayado.RESALTADO);
        btnLineaRecta = crearBotonEstilo(EstiloSubrayado.LINEA_RECTA);
        btnOndulado = crearBotonEstilo(EstiloSubrayado.ONDULADO);

        FrameLayout btnLista = crearBotonIconoCompacto(Ui.TipoIcono.LISTA_NOTAS, 18, () -> {
            if (alAbrirListaNotas != null) alAbrirListaNotas.run();
        });

        pillEstilos.addView(btnResaltado);
        agregarConMargen(pillEstilos, btnLineaRecta, 6);
        agregarConMargen(pillEstilos, btnOndulado, 6);
        agregarConMargen(pillEstilos, btnLista, 6);

        // Cápsula 2: paleta completa de 5 colores + selector personalizado RGB
        LinearLayout pillColores = new LinearLayout(c);
        pillColores.setOrientation(HORIZONTAL);
        pillColores.setGravity(Gravity.CENTER_VERTICAL);
        pillColores.setPadding(Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 10), Ui.dp(c, 6));
        pillColores.setBackground(Ui.cajaRedondeada(
                Color.argb(246, 34, 38, 49), Ui.dp(c, 999), Color.parseColor("#374151"), Ui.dp(c, 1)));
        pillColores.setElevation(Ui.dp(c, 6));

        contenedorColores = new LinearLayout(c);
        contenedorColores.setOrientation(HORIZONTAL);
        contenedorColores.setGravity(Gravity.CENTER_VERTICAL);
        pillColores.addView(contenedorColores, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout btnCustom = crearBotonIconoCompacto(Ui.TipoIcono.PALETA, 19, this::abrirSelectorColorPersonalizado);
        agregarConMargen(pillColores, btnCustom, 8);

        bloque.addView(pillEstilos, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lpCol = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpCol.topMargin = Ui.dp(c, 5);
        bloque.addView(pillColores, lpCol);
        return bloque;
    }

    /**
     * Qué hace:
     * Construye la fila inferior con fondo oscuro redondeado y sombra, colocando en orden
     * los 5 botones principales de acción: Copiar, Borrar, Nota, Buscar y Marcador.
     *
     * Qué necesita para funcionar:
     * El Context de la vista y los Runnables de callback (alCopiar, alBorrar, alCrearNota,
     * alBuscar, alAgregarMarcador) que se ejecutan al pulsar cada botón.
     */
    private View construirFilaInferior() {
        Context c = getContext();
        LinearLayout barra = new LinearLayout(c);
        barra.setOrientation(HORIZONTAL);
        barra.setGravity(Gravity.CENTER);
        barra.setPadding(Ui.dp(c, 10), Ui.dp(c, 5), Ui.dp(c, 10), Ui.dp(c, 5));
        barra.setBackground(Ui.cajaRedondeada(
                Color.argb(248, 30, 34, 43), Ui.dp(c, 14), Color.parseColor("#374151"), Ui.dp(c, 1)));
        barra.setElevation(Ui.dp(c, 8));

        barra.addView(crearBotonAccionPrincipal(Ui.TipoIcono.COPIAR, () -> {
            if (alCopiar != null) alCopiar.run();
        }));
        agregarConMargen(barra, crearBotonAccionPrincipal(Ui.TipoIcono.BORRAR, () -> {
            if (alBorrar != null) alBorrar.run();
        }), 4);
        agregarConMargen(barra, crearBotonAccionPrincipal(Ui.TipoIcono.NOTA_LAPIZ, () -> {
            if (alCrearNota != null) alCrearNota.run();
        }), 4);
        agregarConMargen(barra, crearBotonAccionPrincipal(Ui.TipoIcono.LUPA, () -> {
            if (alBuscar != null) alBuscar.run();
        }), 4);
        agregarConMargen(barra, crearBotonAccionPrincipal(Ui.TipoIcono.MARCADOR, () -> {
            if (alAgregarMarcador != null) alAgregarMarcador.run();
        }), 4);

        return barra;
    }

    /**
     * Qué hace:
     * Crea uno de los 3 botones circulares de estilo ('A' con fondo amarillo para resaltado,
     * 'A' con línea verde debajo para línea recta, o 'A' con onda roja debajo para ondulado)
     * y conecta su clic para cambiar el estilo actual y avisar al lector.
     *
     * Qué necesita para funcionar:
     * - estilo: valor de {@link EstiloSubrayado} que representa este botón.
     * - alAplicarEstilo: callback opcional que se invoca al tocar el botón.
     */
    private FrameLayout crearBotonEstilo(final EstiloSubrayado estilo) {
        Context c = getContext();
        int tam = Ui.dp(c, 28);
        FrameLayout cont = new FrameLayout(c);
        cont.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));

        if (estilo == EstiloSubrayado.RESALTADO) {
            // Letra 'A' oscura dentro de un cuadrito amarillo semitransparente
            TextView tv = Ui.texto(c, "A", 12f, Color.parseColor("#111318"));
            tv.setTypeface(null, Typeface.BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.cajaRedondeada(Color.argb(205, 250, 204, 21), Ui.dp(c, 4), 0, 0));
            cont.addView(tv, new FrameLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18), Gravity.CENTER));
        } else if (estilo == EstiloSubrayado.LINEA_RECTA) {
            // Letra 'A' clara con una pequeña barra verde horizontal debajo
            LinearLayout box = new LinearLayout(c);
            box.setOrientation(VERTICAL);
            box.setGravity(Gravity.CENTER);
            TextView tv = Ui.texto(c, "A", 13f, Ui.TEXTO_PRIMARIO);
            tv.setTypeface(null, Typeface.BOLD);
            tv.setIncludeFontPadding(false);
            View linea = new View(c);
            linea.setBackgroundColor(Ui.VERDE_PRIORIDAD);
            box.addView(tv);
            box.addView(linea, new LinearLayout.LayoutParams(Ui.dp(c, 13), Ui.dp(c, 2.2f)));
            cont.addView(box, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        } else {
            // Letra 'A' clara con un símbolo ondulado rojo pegado debajo
            LinearLayout box = new LinearLayout(c);
            box.setOrientation(VERTICAL);
            box.setGravity(Gravity.CENTER);
            TextView tv = Ui.texto(c, "A", 13f, Ui.TEXTO_PRIMARIO);
            tv.setTypeface(null, Typeface.BOLD);
            tv.setIncludeFontPadding(false);
            TextView onda = Ui.texto(c, "∿", 10f, Color.parseColor("#EF4444"));
            onda.setIncludeFontPadding(false);
            onda.setPadding(0, -Ui.dp(c, 4), 0, 0);
            box.addView(tv);
            box.addView(onda);
            cont.addView(box, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }

        cont.setOnClickListener(v -> {
            estiloActual = estilo;
            actualizarIndicadores();
            if (alAplicarEstilo != null) {
                alAplicarEstilo.accept(estiloActual, colorActualHex);
            }
        });
        return cont;
    }

    /**
     * Qué hace:
     * Borra y vuelve a crear los 5 círculos de la paleta de colores. Al color que coincide
     * con colorActualHex le coloca un símbolo "✓" en el centro para indicar que está activo,
     * y configura el clic de cada círculo para aplicar ese color.
     *
     * Qué necesita para funcionar:
     * - contenedorColores: LinearLayout donde se agregan los círculos.
     * - Ui.PALETA_SUBRAYADO: arreglo con los 5 colores hexadecimales disponibles.
     * - colorActualHex: color actualmente seleccionado.
     */
    private void reconstruirCirculosColor() {
        Context c = getContext();
        contenedorColores.removeAllViews();
        int tam = Ui.dp(c, 22);
        for (int i = 0; i < Ui.PALETA_SUBRAYADO.length; i++) {
            final String hex = Ui.PALETA_SUBRAYADO[i];
            FrameLayout item = new FrameLayout(c);
            item.setBackground(Ui.cajaRedondeada(
                    Ui.colorSeguro(hex, Ui.VERDE_PRIORIDAD), tam, Color.argb(55, 255, 255, 255), Ui.dp(c, 1)));
            // Si este círculo corresponde al color activo, dibujamos una palomita centrada
            if (hex.equalsIgnoreCase(colorActualHex)) {
                TextView check = Ui.texto(c, "✓", 10.5f, Color.parseColor("#0B0D11"));
                check.setTypeface(null, Typeface.BOLD);
                item.addView(check, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            }
            item.setOnClickListener(v -> {
                colorActualHex = hex;
                actualizarIndicadores();
                if (alAplicarEstilo != null) {
                    alAplicarEstilo.accept(estiloActual, colorActualHex);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tam, tam);
            if (i > 0) {
                lp.leftMargin = Ui.dp(c, 7);
            }
            contenedorColores.addView(item, lp);
        }
        requestLayout();
    }

    /**
     * Qué hace:
     * Sincroniza toda la apariencia visual de la fila superior con el estado actual:
     * remarca con un aro del color activo el botón del estilo seleccionado y actualiza
     * la palomita "✓" en los círculos de color.
     *
     * Qué necesita para funcionar:
     * Que los 3 botones de estilo y contenedorColores ya estén inicializados.
     */
    private void actualizarIndicadores() {
        aplicarBordeEstilo(btnResaltado, estiloActual == EstiloSubrayado.RESALTADO);
        aplicarBordeEstilo(btnLineaRecta, estiloActual == EstiloSubrayado.LINEA_RECTA);
        aplicarBordeEstilo(btnOndulado, estiloActual == EstiloSubrayado.ONDULADO);
        reconstruirCirculosColor();
    }

    /**
     * Qué hace:
     * Pone un círculo semitransparente con borde del color activo alrededor de un botón de estilo
     * cuando está seleccionado, o le quita el fondo cuando no lo está.
     *
     * Qué necesita para funcionar:
     * - btn: el FrameLayout del botón de estilo.
     * - activo: true si ese estilo es el seleccionado actualmente, false en caso contrario.
     */
    private void aplicarBordeEstilo(FrameLayout btn, boolean activo) {
        if (btn == null) return;
        if (activo) {
            btn.setBackground(Ui.cajaRedondeada(
                    Color.argb(30, 255, 255, 255), Ui.dp(getContext(), 999),
                    Ui.colorSeguro(colorActualHex, Ui.VERDE_PRIORIDAD), Ui.dp(getContext(), 1.8f)));
        } else {
            btn.setBackground(null);
        }
    }

    /**
     * Qué hace:
     * Abre un cuadro de diálogo (AlertDialog) con una vista previa del color y tres barras
     * deslizantes (Rojo, Verde y Azul de 0 a 255) para que el usuario mezcle cualquier color
     * personalizado. Al pulsar "Aplicar", guarda el nuevo color hexadecimal y dispara los callbacks.
     *
     * Qué necesita para funcionar:
     * - Context de una Activity (para poder mostrar un AlertDialog).
     * - colorActualHex como punto de partida inicial de los 3 deslizadores RGB.
     */
    private void abrirSelectorColorPersonalizado() {
        Context c = getContext();
        int inicial = Ui.colorSeguro(colorActualHex, Ui.VERDE_PRIORIDAD);
        // Descomponemos el color actual en sus 3 componentes RGB (0..255)
        final int[] rgb = {Color.red(inicial), Color.green(inicial), Color.blue(inicial)};

        LinearLayout raiz = new LinearLayout(c);
        raiz.setOrientation(VERTICAL);
        int p = Ui.dp(c, 18);
        raiz.setPadding(p, p, p, p);

        // Rectángulo de vista previa que cambia de color en tiempo real al mover los SeekBars
        final View muestra = new View(c);
        muestra.setBackground(Ui.cajaRedondeada(inicial, Ui.dp(c, 10), Ui.BORDE_SUTIL, Ui.dp(c, 1)));
        raiz.addView(muestra, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 44)));

        // Creamos 3 deslizadores (uno por cada canal: Rojo, Verde, Azul)
        String[] etiquetas = {"Rojo", "Verde", "Azul"};
        for (int canal = 0; canal < 3; canal++) {
            final int idx = canal;
            TextView tv = Ui.texto(c, etiquetas[canal], 12f, Ui.TEXTO_SECUNDARIO);
            tv.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 2));
            raiz.addView(tv);

            SeekBar sb = new SeekBar(c);
            sb.setMax(255);
            sb.setProgress(rgb[idx]);
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    rgb[idx] = progress;
                    muestra.setBackground(Ui.cajaRedondeada(
                            Color.rgb(rgb[0], rgb[1], rgb[2]), Ui.dp(c, 10), Ui.BORDE_SUTIL, Ui.dp(c, 1)));
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) { }
                @Override public void onStopTrackingTouch(SeekBar seekBar) { }
            });
            raiz.addView(sb);
        }

        new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Color personalizado")
                .setView(raiz)
                .setPositiveButton("Aplicar", (d, w) -> {
                    // Convertimos los 3 números RGB a formato hexadecimal "#RRGGBB"
                    colorActualHex = String.format("#%02X%02X%02X", rgb[0], rgb[1], rgb[2]);
                    actualizarIndicadores();
                    if (alElegirColorPersonalizado != null) {
                        alElegirColorPersonalizado.accept(colorActualHex);
                    }
                    if (alAplicarEstilo != null) {
                        alAplicarEstilo.accept(estiloActual, colorActualHex);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /**
     * Qué hace:
     * Crea un botón táctil cómodo (40x34 dp) con un icono vectorial centrado para la fila inferior
     * de acciones principales.
     *
     * Qué necesita para funcionar:
     * - icono: tipo de icono vectorial de {@link Ui.TipoIcono}.
     * - accion: Runnable que se ejecutará al tocar el botón.
     */
    private FrameLayout crearBotonAccionPrincipal(Ui.TipoIcono icono, final Runnable accion) {
        Context c = getContext();
        FrameLayout btn = new FrameLayout(c);
        btn.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 34)));
        View ic = Ui.crearVistaIcono(c, icono, 19, Ui.TEXTO_PRIMARIO);
        btn.addView(ic, new FrameLayout.LayoutParams(
                Ui.dp(c, 19), Ui.dp(c, 19), Gravity.CENTER));
        btn.setOnClickListener(v -> {
            if (accion != null) accion.run();
        });
        return btn;
    }

    /**
     * Qué hace:
     * Crea un botón cuadrado pequeño (26x26 dp) con un icono vectorial centrado, usado en las
     * cápsulas compactas de la fila superior (lista de notas y paleta de colores).
     *
     * Qué necesita para funcionar:
     * - icono: tipo de icono vectorial de {@link Ui.TipoIcono}.
     * - tamDp: tamaño del dibujo del icono en dp dentro del botón.
     * - accion: Runnable que se ejecutará al pulsar el botón.
     */
    private FrameLayout crearBotonIconoCompacto(Ui.TipoIcono icono, int tamDp, final Runnable accion) {
        Context c = getContext();
        FrameLayout btn = new FrameLayout(c);
        int wrap = Ui.dp(c, 26);
        btn.setLayoutParams(new LinearLayout.LayoutParams(wrap, wrap));
        View ic = Ui.crearVistaIcono(c, icono, tamDp, Ui.TEXTO_PRIMARIO);
        btn.addView(ic, new FrameLayout.LayoutParams(
                Ui.dp(c, tamDp), Ui.dp(c, tamDp), Gravity.CENTER));
        btn.setOnClickListener(v -> {
            if (accion != null) accion.run();
        });
        return btn;
    }

    /**
     * Qué hace:
     * Agrega una vista hija al LinearLayout padre conservando exactamente su ancho y alto
     * ya definidos (sin sobrescribirlos con WRAP_CONTENT) y sumándole el margen izquierdo en dp.
     *
     * Qué necesita para funcionar:
     * - padre: LinearLayout contenedor.
     * - hijo: vista a agregar (con sus LayoutParams ya creados o null).
     * - margenIzqDp: separación izquierda deseada en unidades dp.
     */
    private void agregarConMargen(LinearLayout padre, View hijo, int margenIzqDp) {
        ViewGroup.LayoutParams orig = hijo.getLayoutParams();
        LinearLayout.LayoutParams lp = (orig instanceof LinearLayout.LayoutParams)
                ? (LinearLayout.LayoutParams) orig
                : new LinearLayout.LayoutParams(
                        orig != null ? orig.width : ViewGroup.LayoutParams.WRAP_CONTENT,
                        orig != null ? orig.height : ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(getContext(), margenIzqDp);
        padre.addView(hijo, lp);
    }

    /**
     * Qué hace:
     * Genera unos LayoutParams de tipo WRAP_CONTENT con un margen izquierdo en dp, para separar
     * botones horizontalmente sin repetir código.
     *
     * Qué necesita para funcionar:
     * - dp: separación izquierda deseada en unidades dp.
     */
    private LinearLayout.LayoutParams margenIzq(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(getContext(), dp);
        return lp;
    }
}
