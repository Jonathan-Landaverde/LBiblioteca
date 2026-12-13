package com.lecturabeta.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.lecturabeta.app.datos.BibliotecaRepositorio;
import com.lecturabeta.app.modelo.Libro;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lector de PDF: páginas con desplazamiento vertical, "ir a página" y modo oscuro (colores invertidos). */
public class PdfLectorActivity extends Activity {

    private static final float[] INVERTIR = {
            -1, 0, 0, 0, 255,
            0, -1, 0, 0, 255,
            0, 0, -1, 0, 255,
            0, 0, 0, 1, 0};

    private BibliotecaRepositorio repo;
    private Libro libro;

    private final Object candado = new Object();
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private int totalPaginas;
    private int anchoPagina;
    private int altoPagina;
    private boolean oscuro;

    private ListView lista;
    private TextView contador;
    private Button btnTema;
    private LinearLayout raiz;

    private final ExecutorService hiloRender = Executors.newSingleThreadExecutor();
    private final Set<Integer> pendientes = new HashSet<>(); // solo se usa en el hilo principal
    private LruCache<Integer, Bitmap> cache;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        repo = BibliotecaRepositorio.obtener(this);
        libro = repo.buscar(getIntent().getStringExtra("libroId"));
        if (libro == null || libro.getRutaCopiaLocal() == null) {
            finish();
            return;
        }
        oscuro = Ui.oscuro(this);

        try {
            descriptor = ParcelFileDescriptor.open(new File(libro.getRutaCopiaLocal()),
                    ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(descriptor);
            totalPaginas = renderer.getPageCount();
            PdfRenderer.Page p = renderer.openPage(0);
            float proporcion = p.getHeight() / (float) p.getWidth();
            p.close();
            anchoPagina = getResources().getDisplayMetrics().widthPixels;
            altoPagina = Math.round(anchoPagina * proporcion);
        } catch (IOException | RuntimeException e) {
            Toast.makeText(this, "No se pudo abrir el PDF.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        cache = new LruCache<Integer, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 8)) {
            @Override
            protected int sizeOf(Integer clave, Bitmap b) {
                return b.getByteCount();
            }
        };

        setContentView(construirUi());
        aplicarTema();
        lista.post(() -> lista.setSelection(Math.min(libro.getPaginaActual(), Math.max(0, totalPaginas - 1))));
    }

    private View construirUi() {
        raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);

        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setBackgroundColor(Ui.SUPERFICIE);
        barra.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);

        TextView titulo = Ui.texto(this, libro.getTitulo(), 15, Ui.TEXTO);
        titulo.setSingleLine(true);
        titulo.setEllipsize(android.text.TextUtils.TruncateAt.END);
        barra.addView(titulo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        contador = Ui.texto(this, "", 14, Ui.TEXTO_SUAVE);
        contador.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        barra.addView(contador);

        Button btnIr = Ui.boton(this, "Ir a\u2026");
        btnIr.setOnClickListener(v -> dialogoIrAPagina());
        barra.addView(btnIr);

        btnTema = Ui.boton(this, "");
        btnTema.setOnClickListener(v -> {
            oscuro = !oscuro;
            Ui.guardarOscuro(this, oscuro);
            aplicarTema();
        });
        barra.addView(btnTema);

        raiz.addView(barra, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));

        lista = new ListView(this);
        lista.setDivider(null);
        lista.setDividerHeight(Ui.dp(this, 4));
        lista.setAdapter(new AdaptadorPaginas());
        lista.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView v, int estado) {
            }

            @Override
            public void onScroll(AbsListView v, int primero, int visibles, int total) {
                actualizarContador();
            }
        });
        raiz.addView(lista, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return raiz;
    }

    private void aplicarTema() {
        int fondo = oscuro ? Color.BLACK : Color.parseColor("#D0D3D9");
        raiz.setBackgroundColor(fondo);
        lista.setBackgroundColor(fondo);
        btnTema.setText(oscuro ? "\u2600 Claro" : "\u263E Oscuro");
        ((BaseAdapter) lista.getAdapter()).notifyDataSetChanged();
        actualizarContador();
    }

    private void actualizarContador() {
        int pos = Math.min(lista.getFirstVisiblePosition(), Math.max(0, totalPaginas - 1));
        contador.setText((pos + 1) + " / " + totalPaginas);
    }

    private void dialogoIrAPagina() {
        final EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_NUMBER);
        campo.setHint("1 a " + totalPaginas);
        new AlertDialog.Builder(this)
                .setTitle("Ir a la página")
                .setView(campo)
                .setPositiveButton("Ir", (d, w) -> {
                    try {
                        int n = Integer.parseInt(campo.getText().toString().trim());
                        lista.setSelection(Math.max(0, Math.min(totalPaginas - 1, n - 1)));
                    } catch (NumberFormatException ignorada) {
                        Toast.makeText(this, "Escribe un número de página.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------ Dibujo de páginas

    private void pedirPagina(final int posicion, final ImageView destino) {
        if (!pendientes.add(posicion)) {
            return;
        }
        hiloRender.execute(() -> {
            Bitmap resultado = null;
            synchronized (candado) {
                if (renderer != null) {
                    try {
                        PdfRenderer.Page pagina = renderer.openPage(posicion);
                        try {
                            int alto = Math.max(1, Math.round(anchoPagina * pagina.getHeight() / (float) pagina.getWidth()));
                            resultado = Bitmap.createBitmap(anchoPagina, alto, Bitmap.Config.ARGB_8888);
                            resultado.eraseColor(Color.WHITE);
                            pagina.render(resultado, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        } finally {
                            pagina.close();
                        }
                    } catch (RuntimeException | OutOfMemoryError e) {
                        resultado = null;
                    }
                }
            }
            final Bitmap listo = resultado;
            runOnUiThread(() -> {
                pendientes.remove(posicion);
                if (listo != null) {
                    cache.put(posicion, listo);
                    if (Integer.valueOf(posicion).equals(destino.getTag())) {
                        destino.setImageBitmap(listo);
                    }
                }
            });
        });
    }

    private class AdaptadorPaginas extends BaseAdapter {
        @Override
        public int getCount() {
            return totalPaginas;
        }

        @Override
        public Object getItem(int posicion) {
            return posicion;
        }

        @Override
        public long getItemId(int posicion) {
            return posicion;
        }

        @Override
        public View getView(int posicion, View convertView, ViewGroup padre) {
            ImageView iv;
            if (convertView == null) {
                iv = new ImageView(PdfLectorActivity.this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, altoPagina));
            } else {
                iv = (ImageView) convertView;
            }
            iv.setTag(posicion);
            iv.setColorFilter(oscuro ? new ColorMatrixColorFilter(new ColorMatrix(INVERTIR)) : null);
            Bitmap b = cache.get(posicion);
            if (b != null) {
                iv.setImageBitmap(b);
            } else {
                iv.setImageDrawable(null);
                pedirPagina(posicion, iv);
            }
            return iv;
        }
    }

    // ------------------------------------------------------- Ciclo de vida

    @Override
    protected void onPause() {
        super.onPause();
        guardarProgreso();
    }

    private void guardarProgreso() {
        if (libro == null || lista == null || totalPaginas <= 0) {
            return;
        }
        int pos = Math.min(lista.getFirstVisiblePosition(), totalPaginas - 1);
        libro.setPaginaActual(pos);
        libro.setTotalPaginas(totalPaginas);
        libro.setProgresoPorcentaje((pos + 1) * 100.0 / totalPaginas);
        libro.setUltimaLectura(System.currentTimeMillis());
        repo.guardar(libro);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        hiloRender.shutdownNow();
        synchronized (candado) {
            try {
                if (renderer != null) {
                    renderer.close();
                }
                if (descriptor != null) {
                    descriptor.close();
                }
            } catch (IOException | RuntimeException ignorada) {
                // nada que hacer al cerrar
            }
            renderer = null;
        }
    }
}
