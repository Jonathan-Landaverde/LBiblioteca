package com.lecturabeta.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.lecturabeta.app.datos.BibliotecaRepositorio;
import com.lecturabeta.app.modelo.Libro;
import com.lecturabeta.app.servicio.EpubArchivo;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lector de EPUB. Cada capítulo se muestra en un WebView que lee SUS archivos directamente
 * desde dentro del .epub (sin internet, sin JavaScript). Guarda capítulo y posición.
 */
public class EpubLectorActivity extends Activity {

    private static final String BASE = "https://epub.local/";
    private static final Pattern CIERRE_HEAD = Pattern.compile("</head>", Pattern.CASE_INSENSITIVE);

    /** WebView que deja consultar cuánto se ha desplazado el lector. */
    private static class LectorWeb extends WebView {
        LectorWeb(Context c) {
            super(c);
        }

        int rango() {
            return computeVerticalScrollRange();
        }

        int desplazado() {
            return computeVerticalScrollOffset();
        }

        int visible() {
            return computeVerticalScrollExtent();
        }
    }

    private BibliotecaRepositorio repo;
    private Libro libro;
    private EpubArchivo epub;

    private LectorWeb web;
    private LinearLayout raiz;
    private LinearLayout barraSuperior;
    private LinearLayout barraInferior;
    private TextView tvProgreso;
    private Button btnTema;

    private int capitulo;
    private float fraccionPendiente;
    private boolean oscuro;
    private int tamanoFuente;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        repo = BibliotecaRepositorio.obtener(this);
        libro = repo.buscar(getIntent().getStringExtra("libroId"));
        if (libro == null || libro.getRutaCopiaLocal() == null) {
            finish();
            return;
        }
        try {
            epub = new EpubArchivo(new File(libro.getRutaCopiaLocal()));
        } catch (IOException | RuntimeException e) {
            Toast.makeText(this, "No se pudo abrir el EPUB.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (epub.capitulos() == 0) {
            Toast.makeText(this, "El EPUB no tiene contenido.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        oscuro = Ui.oscuro(this);
        tamanoFuente = (int) Math.round(libro.getTamanoFuente());
        capitulo = Math.min(libro.getPaginaActual(), epub.capitulos() - 1);
        fraccionPendiente = libro.getDesplazamiento();

        setContentView(construirUi());
        aplicarTema();
        cargarCapitulo();
    }

    // ---------------------------------------------------------- Interfaz

    private View construirUi() {
        raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);

        barraSuperior = new LinearLayout(this);
        barraSuperior.setOrientation(LinearLayout.HORIZONTAL);
        barraSuperior.setGravity(Gravity.CENTER_VERTICAL);
        barraSuperior.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);

        TextView titulo = Ui.texto(this, libro.getTitulo(), 14, Ui.TEXTO);
        titulo.setSingleLine(true);
        titulo.setEllipsize(TextUtils.TruncateAt.END);
        barraSuperior.addView(titulo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnIndice = Ui.boton(this, "\u2630 Cap\u00edtulos");
        btnIndice.setOnClickListener(v -> mostrarIndice());
        Button btnMenos = Ui.boton(this, "A\u2212");
        btnMenos.setOnClickListener(v -> cambiarFuente(-2));
        Button btnMas = Ui.boton(this, "A+");
        btnMas.setOnClickListener(v -> cambiarFuente(2));
        btnTema = Ui.boton(this, "");
        btnTema.setOnClickListener(v -> alternarTema());
        barraSuperior.addView(btnIndice);
        barraSuperior.addView(btnMenos);
        barraSuperior.addView(btnMas);
        barraSuperior.addView(btnTema);
        raiz.addView(barraSuperior, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));

        web = new LectorWeb(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(false);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setTextZoom(zoomActual());
        web.setWebViewClient(new ClienteEpub());
        web.setOnScrollChangeListener((v, x, y, ox, oy) -> actualizarProgreso());
        raiz.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        barraInferior = new LinearLayout(this);
        barraInferior.setOrientation(LinearLayout.HORIZONTAL);
        barraInferior.setGravity(Gravity.CENTER_VERTICAL);
        barraInferior.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        Button anterior = Ui.boton(this, "\u25C0 Anterior");
        anterior.setOnClickListener(v -> irACapitulo(capitulo - 1));
        Button siguiente = Ui.boton(this, "Siguiente \u25B6");
        siguiente.setOnClickListener(v -> irACapitulo(capitulo + 1));
        tvProgreso = Ui.texto(this, "", 13, Ui.TEXTO_SUAVE);
        tvProgreso.setGravity(Gravity.CENTER);
        barraInferior.addView(anterior);
        barraInferior.addView(tvProgreso, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        barraInferior.addView(siguiente);
        raiz.addView(barraInferior, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));
        return raiz;
    }

    private void aplicarTema() {
        int barra = oscuro ? Ui.SUPERFICIE : Color.parseColor("#E4E6EB");
        int fondo = oscuro ? Color.parseColor("#121418") : Color.parseColor("#F5F6F8");
        raiz.setBackgroundColor(fondo);
        web.setBackgroundColor(fondo);
        barraSuperior.setBackgroundColor(barra);
        barraInferior.setBackgroundColor(barra);
        btnTema.setText(oscuro ? "\u2600 Claro" : "\u263E Oscuro");
    }

    private void alternarTema() {
        fraccionPendiente = fraccionActual();
        oscuro = !oscuro;
        Ui.guardarOscuro(this, oscuro);
        aplicarTema();
        web.reload(); // vuelve a pedir la página y se le aplica el otro estilo
    }

    private int zoomActual() {
        return Math.round(tamanoFuente * 100f / 16f);
    }

    private void cambiarFuente(int delta) {
        tamanoFuente = Math.max(12, Math.min(28, tamanoFuente + delta));
        libro.setTamanoFuente(tamanoFuente);
        web.getSettings().setTextZoom(zoomActual());
    }

    // ------------------------------------------------------- Navegación

    private void mostrarIndice() {
        String[] titulos = new String[epub.capitulos()];
        for (int i = 0; i < titulos.length; i++) {
            titulos[i] = (i + 1) + ". " + epub.tituloCapitulo(i);
        }
        new AlertDialog.Builder(this)
                .setTitle("Capítulos")
                .setItems(titulos, (d, cual) -> irACapitulo(cual))
                .show();
    }

    private void irACapitulo(int indice) {
        if (indice < 0 || indice >= epub.capitulos()) {
            return;
        }
        capitulo = indice;
        fraccionPendiente = 0f;
        cargarCapitulo();
    }

    private void cargarCapitulo() {
        web.loadUrl(BASE + Uri.encode(epub.rutaCapitulo(capitulo), "/"));
        actualizarProgreso();
    }

    private float fraccionActual() {
        int recorrido = web.rango() - web.visible();
        return recorrido > 0 ? Math.max(0f, Math.min(1f, web.desplazado() / (float) recorrido)) : 0f;
    }

    private void actualizarProgreso() {
        if (epub == null || tvProgreso == null) {
            return;
        }
        double total = ((capitulo + fraccionActual()) / epub.capitulos()) * 100.0;
        tvProgreso.setText((capitulo + 1) + " / " + epub.capitulos() + "  \u2022  " + Math.round(total) + "%");
    }

    // --------------------------------------------- Servir archivos del EPUB

    private String rutaDeUrl(String url) {
        String r = url.substring(BASE.length());
        int f = r.indexOf('#');
        if (f >= 0) {
            r = r.substring(0, f);
        }
        int q = r.indexOf('?');
        if (q >= 0) {
            r = r.substring(0, q);
        }
        return Uri.decode(r);
    }

    private String estiloLectura() {
        String base = "body{margin:0;padding:14px 5% 40px;line-height:1.6;}"
                + "img,svg,video{max-width:100%;height:auto;}";
        if (oscuro) {
            return base + "html,body{background:#121418!important;color:#DCE0E8!important;}"
                    + "body *{color:inherit!important;background-color:transparent!important;}"
                    + "a,a *{color:#8AB4F8!important;}";
        }
        return base + "html,body{background:#F5F6F8!important;color:#1B1E24!important;}";
    }

    private WebResourceResponse respuestaVacia(int codigo, String texto) {
        return new WebResourceResponse("text/plain", "UTF-8", codigo, texto,
                new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }

    private class ClienteEpub extends WebViewClient {

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView vista, WebResourceRequest peticion) {
            String url = peticion.getUrl().toString();
            if (!url.startsWith(BASE)) {
                return respuestaVacia(403, "Bloqueado"); // la app no se conecta a internet
            }
            String ruta = rutaDeUrl(url);
            byte[] datos = epub.leerBytes(ruta);
            if (datos == null) {
                return respuestaVacia(404, "No encontrado");
            }
            String mime = epub.mime(ruta);
            if (mime.contains("html")) {
                String html = new String(datos, StandardCharsets.UTF_8);
                String estilo = "<style>" + estiloLectura() + "</style>";
                Matcher m = CIERRE_HEAD.matcher(html);
                html = m.find()
                        ? html.substring(0, m.start()) + estilo + html.substring(m.start())
                        : estilo + html;
                return new WebResourceResponse("text/html", "UTF-8",
                        new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
            }
            String codificacion = mime.startsWith("text/") ? "UTF-8" : null;
            return new WebResourceResponse(mime, codificacion, new ByteArrayInputStream(datos));
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView vista, WebResourceRequest peticion) {
            String url = peticion.getUrl().toString();
            if (!url.startsWith(BASE)) {
                return true; // enlaces externos: se ignoran
            }
            int indice = epub.indiceDeRuta(rutaDeUrl(url));
            if (indice >= 0 && indice != capitulo) {
                capitulo = indice;
                fraccionPendiente = 0f;
            }
            return false;
        }

        @Override
        public void onPageFinished(WebView vista, String url) {
            if (fraccionPendiente > 0f) {
                final float objetivo = fraccionPendiente;
                fraccionPendiente = 0f;
                web.postDelayed(() -> {
                    int recorrido = web.rango() - web.visible();
                    if (recorrido > 0) {
                        web.scrollTo(0, Math.round(objetivo * recorrido));
                    }
                    actualizarProgreso();
                }, 300);
            }
            actualizarProgreso();
        }
    }

    // ------------------------------------------------------- Ciclo de vida

    @Override
    protected void onPause() {
        super.onPause();
        guardarProgreso();
    }

    private void guardarProgreso() {
        if (libro == null || epub == null || web == null) {
            return;
        }
        float fraccion = fraccionActual();
        libro.setPaginaActual(capitulo);
        libro.setTotalPaginas(epub.capitulos());
        libro.setDesplazamiento(fraccion);
        libro.setProgresoPorcentaje(((capitulo + fraccion) / epub.capitulos()) * 100.0);
        libro.setUltimaLectura(System.currentTimeMillis());
        repo.guardar(libro);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (web != null) {
            web.destroy();
        }
        if (epub != null) {
            try {
                epub.close();
            } catch (IOException ignorada) {
                // nada que hacer al cerrar
            }
        }
    }
}
