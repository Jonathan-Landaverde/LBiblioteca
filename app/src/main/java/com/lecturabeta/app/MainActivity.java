package com.lecturabeta.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.util.LruCache;

import com.lecturabeta.app.datos.BibliotecaRepositorio;
import com.lecturabeta.app.modelo.Libro;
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

/** Pantalla principal: biblioteca con búsqueda, favoritos, orden y calificación con estrellas. */
public class MainActivity extends Activity {

    private static final int REQ_AGREGAR = 100;
    private static final String[] NOMBRES_ORDEN = {"Recientes", "Título", "Calificación"};

    private BibliotecaRepositorio repo;
    private final List<Libro> visibles = new ArrayList<>();
    private AdaptadorLibros adaptador;
    private EditText buscar;
    private Button btnFavoritos;
    private Button btnOrden;
    private TextView contador;
    private boolean soloFavoritos = false;
    private int orden = 0;

    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cachePortadas =
            new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 16)) {
                @Override
                protected int sizeOf(String clave, Bitmap b) {
                    return b.getByteCount();
                }
            };

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        repo = BibliotecaRepositorio.obtener(this);
        setContentView(construirUi());
        aplicarFiltros();
    }

    @Override
    protected void onResume() {
        super.onResume();
        aplicarFiltros(); // refresca el progreso al volver de leer
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        hilo.shutdown();
    }

    // ---------------------------------------------------------- Interfaz

    private View construirUi() {
        final int p = Ui.dp(this, 12);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Ui.FONDO);
        raiz.setPadding(p, p, p, 0);

        // Cabecera
        LinearLayout cabecera = new LinearLayout(this);
        cabecera.setOrientation(LinearLayout.HORIZONTAL);
        cabecera.setGravity(Gravity.CENTER_VERTICAL);
        TextView titulo = Ui.texto(this, "Mi biblioteca", 24, Ui.TEXTO);
        titulo.setTypeface(null, Typeface.BOLD);
        cabecera.addView(titulo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button agregar = Ui.boton(this, "+ Agregar");
        agregar.setOnClickListener(v -> elegirArchivos());
        cabecera.addView(agregar);
        raiz.addView(cabecera);

        // Búsqueda
        buscar = new EditText(this);
        buscar.setHint("Buscar por título o autor");
        buscar.setSingleLine(true);
        buscar.setTextColor(Ui.TEXTO);
        buscar.setHintTextColor(Ui.TEXTO_SUAVE);
        buscar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                aplicarFiltros();
            }
        });
        raiz.addView(buscar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Filtros
        LinearLayout filtros = new LinearLayout(this);
        filtros.setOrientation(LinearLayout.HORIZONTAL);
        filtros.setGravity(Gravity.CENTER_VERTICAL);
        btnFavoritos = Ui.boton(this, "\u2661 Favoritos");
        btnFavoritos.setOnClickListener(v -> {
            soloFavoritos = !soloFavoritos;
            aplicarFiltros();
        });
        btnOrden = Ui.boton(this, "Orden: " + NOMBRES_ORDEN[0]);
        btnOrden.setOnClickListener(v -> {
            orden = (orden + 1) % NOMBRES_ORDEN.length;
            aplicarFiltros();
        });
        contador = Ui.texto(this, "", 13, Ui.TEXTO_SUAVE);
        contador.setGravity(Gravity.END);
        filtros.addView(btnFavoritos);
        filtros.addView(btnOrden);
        filtros.addView(contador, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        raiz.addView(filtros);

        // Lista
        FrameLayout cuerpo = new FrameLayout(this);
        ListView lista = new ListView(this);
        lista.setDivider(null);
        lista.setDividerHeight(Ui.dp(this, 8));
        adaptador = new AdaptadorLibros();
        lista.setAdapter(adaptador);
        lista.setOnItemClickListener((padre, vista, posicion, id) -> abrir(visibles.get(posicion)));
        lista.setOnItemLongClickListener((padre, vista, posicion, id) -> {
            confirmarEliminar(visibles.get(posicion));
            return true;
        });
        TextView vacio = Ui.texto(this,
                "Aún no hay libros.\nToca \u201c+ Agregar\u201d para elegir archivos PDF o EPUB.",
                16, Ui.TEXTO_SUAVE);
        vacio.setGravity(Gravity.CENTER);
        lista.setEmptyView(vacio);
        cuerpo.addView(lista, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cuerpo.addView(vacio, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        raiz.addView(cuerpo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return raiz;
    }

    // ----------------------------------------------------- Filtros y orden

    private void aplicarFiltros() {
        if (adaptador == null) {
            return;
        }
        List<Libro> todos = repo.obtenerLibros();
        String q = buscar.getText().toString().trim().toLowerCase(Locale.getDefault());
        visibles.clear();
        for (Libro l : todos) {
            if (soloFavoritos && !l.isFavorito()) {
                continue;
            }
            if (!q.isEmpty()
                    && !l.getTitulo().toLowerCase(Locale.getDefault()).contains(q)
                    && !l.getAutor().toLowerCase(Locale.getDefault()).contains(q)) {
                continue;
            }
            visibles.add(l);
        }
        Collections.sort(visibles, new Comparator<Libro>() {
            @Override
            public int compare(Libro a, Libro b) {
                if (orden == 0) {
                    return Long.compare(b.getUltimaLectura(), a.getUltimaLectura());
                }
                if (orden == 2) {
                    int c = Integer.compare(b.getCalificacion(), a.getCalificacion());
                    if (c != 0) {
                        return c;
                    }
                }
                return a.getTitulo().compareToIgnoreCase(b.getTitulo());
            }
        });
        btnFavoritos.setText(soloFavoritos ? "\u2665 Favoritos" : "\u2661 Favoritos");
        btnOrden.setText("Orden: " + NOMBRES_ORDEN[orden]);
        contador.setText(visibles.size() + " de " + todos.size());
        adaptador.notifyDataSetChanged();
    }

    // -------------------------------------------------------- Abrir / borrar

    private void abrir(Libro libro) {
        if (libro.getRutaCopiaLocal() == null || !new File(libro.getRutaCopiaLocal()).exists()) {
            Toast.makeText(this, "No se encontró el archivo del libro.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(this,
                libro.getFormato() == TipoFormato.PDF ? PdfLectorActivity.class : EpubLectorActivity.class);
        i.putExtra("libroId", libro.getId());
        startActivity(i);
    }

    private void confirmarEliminar(final Libro libro) {
        new AlertDialog.Builder(this)
                .setTitle(libro.getTitulo())
                .setMessage("¿Quitar este libro de la biblioteca? Se borra su copia dentro de la app "
                        + "(tu archivo original no se toca).")
                .setPositiveButton("Eliminar", (d, w) -> {
                    repo.eliminar(libro.getId());
                    aplicarFiltros();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------- Importar

    private void elegirArchivos() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_AGREGAR);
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
        final AlertDialog espera = new AlertDialog.Builder(this)
                .setMessage("Importando " + uris.size() + " archivo(s)\u2026")
                .setCancelable(false)
                .show();
        hilo.execute(() -> {
            final ImportadorLibros.Resultado r = ImportadorLibros.importar(getApplicationContext(), uris);
            ui.post(() -> {
                try {
                    espera.dismiss();
                } catch (RuntimeException ignorada) {
                    // la pantalla ya se cerró
                }
                aplicarFiltros();
                if (r.errores.isEmpty()) {
                    Toast.makeText(this, "Libros agregados: " + r.agregados, Toast.LENGTH_SHORT).show();
                } else {
                    new AlertDialog.Builder(this)
                            .setTitle("Agregados: " + r.agregados)
                            .setMessage("No se pudieron agregar:\n\n" + TextUtils.join("\n", r.errores))
                            .setPositiveButton("Aceptar", null)
                            .show();
                }
            });
        });
    }

    // ------------------------------------------------------------ Portadas

    private Bitmap cargarPortada(String ruta) {
        if (ruta == null) {
            return null;
        }
        Bitmap b = cachePortadas.get(ruta);
        if (b == null) {
            b = BitmapFactory.decodeFile(ruta);
            if (b != null) {
                cachePortadas.put(ruta, b);
            }
        }
        return b;
    }

    // ------------------------------------------------------------ Adaptador

    private class AdaptadorLibros extends BaseAdapter {
        @Override
        public int getCount() {
            return visibles.size();
        }

        @Override
        public Object getItem(int posicion) {
            return visibles.get(posicion);
        }

        @Override
        public long getItemId(int posicion) {
            return posicion;
        }

        @Override
        public View getView(int posicion, View convertView, ViewGroup padre) {
            Fila fila;
            if (convertView == null) {
                fila = new Fila();
                fila.raiz.setTag(fila);
                convertView = fila.raiz;
            } else {
                fila = (Fila) convertView.getTag();
            }
            fila.enlazar(visibles.get(posicion));
            return convertView;
        }
    }

    /** Una fila de la lista: portada, título, autor, progreso, estrellas y corazón. */
    private class Fila {
        final LinearLayout raiz;
        final ImageView portada;
        final TextView titulo;
        final TextView autor;
        final TextView progreso;
        final ProgressBar barra;
        final TextView corazon;
        final TextView[] estrellas = new TextView[5];
        Libro libro;

        Fila() {
            final MainActivity c = MainActivity.this;
            raiz = new LinearLayout(c);
            raiz.setOrientation(LinearLayout.HORIZONTAL);
            raiz.setBackgroundColor(Ui.SUPERFICIE);
            raiz.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10));

            portada = new ImageView(c);
            portada.setScaleType(ImageView.ScaleType.CENTER_CROP);
            portada.setBackgroundColor(Ui.ELEVADO);
            raiz.addView(portada, new LinearLayout.LayoutParams(Ui.dp(c, 64), Ui.dp(c, 96)));

            LinearLayout info = new LinearLayout(c);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 4), 0);
            raiz.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            titulo = Ui.texto(c, "", 16, Ui.TEXTO);
            titulo.setTypeface(null, Typeface.BOLD);
            titulo.setMaxLines(2);
            titulo.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(titulo);

            autor = Ui.texto(c, "", 13, Ui.TEXTO_SUAVE);
            autor.setSingleLine(true);
            autor.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(autor);

            progreso = Ui.texto(c, "", 12, Ui.TEXTO_SUAVE);
            progreso.setPadding(0, Ui.dp(c, 4), 0, 0);
            info.addView(progreso);

            barra = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
            barra.setMax(100);
            info.addView(barra, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 6)));

            LinearLayout filaEstrellas = new LinearLayout(c);
            filaEstrellas.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < 5; k++) {
                final int valor = k + 1;
                TextView e = Ui.texto(c, "\u2605", 24, Ui.ESTRELLA_VACIA);
                e.setPadding(0, Ui.dp(c, 4), Ui.dp(c, 6), 0);
                e.setOnClickListener(v -> {
                    // Tocar la estrella ya marcada quita la calificación
                    libro.setCalificacion(libro.getCalificacion() == valor ? 0 : valor);
                    repo.guardar(libro);
                    aplicarFiltros();
                });
                estrellas[k] = e;
                filaEstrellas.addView(e);
            }
            info.addView(filaEstrellas);

            corazon = Ui.texto(c, "\u2661", 26, Ui.TEXTO_SUAVE);
            corazon.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 4), 0);
            corazon.setOnClickListener(v -> {
                libro.setFavorito(!libro.isFavorito());
                repo.guardar(libro);
                aplicarFiltros();
            });
            raiz.addView(corazon, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        void enlazar(Libro l) {
            libro = l;
            titulo.setText(l.getTitulo());
            autor.setText(l.getAutor());
            progreso.setText(String.valueOf(l.getFormato()) + "  \u2022  " + l.getProgresoFormateado());
            barra.setProgress((int) Math.round(l.getProgresoPorcentaje()));
            Bitmap b = cargarPortada(l.getRutaPortada());
            if (b != null) {
                portada.setImageBitmap(b);
            } else {
                portada.setImageDrawable(null);
            }
            for (int k = 0; k < 5; k++) {
                estrellas[k].setTextColor(k < l.getCalificacion() ? Ui.ESTRELLA : Ui.ESTRELLA_VACIA);
            }
            corazon.setText(l.isFavorito() ? "\u2665" : "\u2661");
            corazon.setTextColor(l.isFavorito() ? Ui.CORAZON : Ui.TEXTO_SUAVE);
        }
    }
}
