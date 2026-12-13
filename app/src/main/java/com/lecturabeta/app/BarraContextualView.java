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
 * Barra contextual flotante al seleccionar texto (idéntica a BarraContextualComponente en escritorio):
 * - Fila superior: estilos ('A' resaltado, 'A' línea recta verde prioritaria, 'A' ondulado),
 *   lista de notas, paleta de 5 colores y selector de color personalizado.
 * - Fila inferior: Copiar, Borrar, Nota vinculada, Buscar en libro y Guardar marcador.
 */
public class BarraContextualView extends LinearLayout {

    private EstiloSubrayado estiloActual = EstiloSubrayado.LINEA_RECTA;
    private String colorActualHex = "#22C55E";

    private FrameLayout btnResaltado;
    private FrameLayout btnLineaRecta;
    private FrameLayout btnOndulado;
    private LinearLayout contenedorColores;

    private BiConsumer<EstiloSubrayado, String> alAplicarEstilo;
    private Consumer<String> alElegirColorPersonalizado;
    private Runnable alCopiar;
    private Runnable alBorrar;
    private Runnable alCrearNota;
    private Runnable alBuscar;
    private Runnable alAgregarMarcador;
    private Runnable alAbrirListaNotas;

    public BarraContextualView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        addView(construirFilaSuperior());
        LinearLayout.LayoutParams lpInf = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpInf.topMargin = Ui.dp(context, 6);
        addView(construirFilaInferior(), lpInf);

        actualizarIndicadores();
    }

    public void configurarEstado(EstiloSubrayado estilo, String colorHex) {
        this.estiloActual = estilo != null ? estilo : EstiloSubrayado.LINEA_RECTA;
        this.colorActualHex = (colorHex != null && !colorHex.trim().isEmpty()) ? colorHex : "#22C55E";
        actualizarIndicadores();
    }

    public EstiloSubrayado getEstiloActual() { return estiloActual; }
    public String getColorActualHex() { return colorActualHex; }

    public void setAlAplicarEstilo(BiConsumer<EstiloSubrayado, String> cb) { this.alAplicarEstilo = cb; }
    public void setAlElegirColorPersonalizado(Consumer<String> cb) { this.alElegirColorPersonalizado = cb; }
    public void setAlCopiar(Runnable r) { this.alCopiar = r; }
    public void setAlBorrar(Runnable r) { this.alBorrar = r; }
    public void setAlCrearNota(Runnable r) { this.alCrearNota = r; }
    public void setAlBuscar(Runnable r) { this.alBuscar = r; }
    public void setAlAgregarMarcador(Runnable r) { this.alAgregarMarcador = r; }
    public void setAlAbrirListaNotas(Runnable r) { this.alAbrirListaNotas = r; }

    private View construirFilaSuperior() {
        Context c = getContext();
        LinearLayout fila = new LinearLayout(c);
        fila.setOrientation(HORIZONTAL);
        fila.setGravity(Gravity.CENTER);

        // Cápsula 1: estilos 'A' + acceso a lista de notas
        LinearLayout pillEstilos = new LinearLayout(c);
        pillEstilos.setOrientation(HORIZONTAL);
        pillEstilos.setGravity(Gravity.CENTER_VERTICAL);
        pillEstilos.setPadding(Ui.dp(c, 7), Ui.dp(c, 4), Ui.dp(c, 7), Ui.dp(c, 4));
        pillEstilos.setBackground(Ui.cajaRedondeada(
                Color.argb(246, 34, 38, 49), Ui.dp(c, 999), Color.parseColor("#374151"), Ui.dp(c, 1)));
        pillEstilos.setElevation(Ui.dp(c, 6));

        btnResaltado = crearBotonEstilo(EstiloSubrayado.RESALTADO);
        btnLineaRecta = crearBotonEstilo(EstiloSubrayado.LINEA_RECTA);
        btnOndulado = crearBotonEstilo(EstiloSubrayado.ONDULADO);

        FrameLayout btnLista = crearBotonIconoCompacto(Ui.TipoIcono.LISTA_NOTAS, 17, () -> {
            if (alAbrirListaNotas != null) alAbrirListaNotas.run();
        });

        pillEstilos.addView(btnResaltado);
        pillEstilos.addView(btnLineaRecta, margenIzq(4));
        pillEstilos.addView(btnOndulado, margenIzq(4));
        pillEstilos.addView(btnLista, margenIzq(4));

        // Cápsula 2: paleta de colores + selector personalizado
        LinearLayout pillColores = new LinearLayout(c);
        pillColores.setOrientation(HORIZONTAL);
        pillColores.setGravity(Gravity.CENTER_VERTICAL);
        pillColores.setPadding(Ui.dp(c, 8), Ui.dp(c, 5), Ui.dp(c, 8), Ui.dp(c, 5));
        pillColores.setBackground(Ui.cajaRedondeada(
                Color.argb(246, 34, 38, 49), Ui.dp(c, 999), Color.parseColor("#374151"), Ui.dp(c, 1)));
        pillColores.setElevation(Ui.dp(c, 6));

        contenedorColores = new LinearLayout(c);
        contenedorColores.setOrientation(HORIZONTAL);
        contenedorColores.setGravity(Gravity.CENTER_VERTICAL);
        pillColores.addView(contenedorColores);

        FrameLayout btnCustom = crearBotonIconoCompacto(Ui.TipoIcono.PALETA, 18, this::abrirSelectorColorPersonalizado);
        pillColores.addView(btnCustom, margenIzq(5));

        fila.addView(pillEstilos);
        LinearLayout.LayoutParams lpCol = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpCol.leftMargin = Ui.dp(c, 5);
        fila.addView(pillColores, lpCol);
        return fila;
    }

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
        barra.addView(crearBotonAccionPrincipal(Ui.TipoIcono.BORRAR, () -> {
            if (alBorrar != null) alBorrar.run();
        }), margenIzq(4));
        barra.addView(crearBotonAccionPrincipal(Ui.TipoIcono.NOTA_LAPIZ, () -> {
            if (alCrearNota != null) alCrearNota.run();
        }), margenIzq(4));
        barra.addView(crearBotonAccionPrincipal(Ui.TipoIcono.LUPA, () -> {
            if (alBuscar != null) alBuscar.run();
        }), margenIzq(4));
        barra.addView(crearBotonAccionPrincipal(Ui.TipoIcono.MARCADOR, () -> {
            if (alAgregarMarcador != null) alAgregarMarcador.run();
        }), margenIzq(4));

        return barra;
    }

    private FrameLayout crearBotonEstilo(final EstiloSubrayado estilo) {
        Context c = getContext();
        int tam = Ui.dp(c, 28);
        FrameLayout cont = new FrameLayout(c);
        cont.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));

        if (estilo == EstiloSubrayado.RESALTADO) {
            TextView tv = Ui.texto(c, "A", 12f, Color.parseColor("#111318"));
            tv.setTypeface(null, Typeface.BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Ui.cajaRedondeada(Color.argb(205, 250, 204, 21), Ui.dp(c, 4), 0, 0));
            cont.addView(tv, new FrameLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18), Gravity.CENTER));
        } else if (estilo == EstiloSubrayado.LINEA_RECTA) {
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

    private void reconstruirCirculosColor() {
        Context c = getContext();
        contenedorColores.removeAllViews();
        int tam = Ui.dp(c, 20);
        for (int i = 0; i < Ui.PALETA_SUBRAYADO.length; i++) {
            final String hex = Ui.PALETA_SUBRAYADO[i];
            FrameLayout item = new FrameLayout(c);
            item.setBackground(Ui.cajaRedondeada(
                    Ui.colorSeguro(hex, Ui.VERDE_PRIORIDAD), tam, Color.argb(55, 255, 255, 255), Ui.dp(c, 1)));
            if (hex.equalsIgnoreCase(colorActualHex)) {
                TextView check = Ui.texto(c, "✓", 10f, Color.parseColor("#0B0D11"));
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
                lp.leftMargin = Ui.dp(c, 5);
            }
            contenedorColores.addView(item, lp);
        }
    }

    private void actualizarIndicadores() {
        aplicarBordeEstilo(btnResaltado, estiloActual == EstiloSubrayado.RESALTADO);
        aplicarBordeEstilo(btnLineaRecta, estiloActual == EstiloSubrayado.LINEA_RECTA);
        aplicarBordeEstilo(btnOndulado, estiloActual == EstiloSubrayado.ONDULADO);
        reconstruirCirculosColor();
    }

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

    private void abrirSelectorColorPersonalizado() {
        Context c = getContext();
        int inicial = Ui.colorSeguro(colorActualHex, Ui.VERDE_PRIORIDAD);
        final int[] rgb = {Color.red(inicial), Color.green(inicial), Color.blue(inicial)};

        LinearLayout raiz = new LinearLayout(c);
        raiz.setOrientation(VERTICAL);
        int p = Ui.dp(c, 18);
        raiz.setPadding(p, p, p, p);

        final View muestra = new View(c);
        muestra.setBackground(Ui.cajaRedondeada(inicial, Ui.dp(c, 10), Ui.BORDE_SUTIL, Ui.dp(c, 1)));
        raiz.addView(muestra, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 44)));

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

    private LinearLayout.LayoutParams margenIzq(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(getContext(), dp);
        return lp;
    }
}
