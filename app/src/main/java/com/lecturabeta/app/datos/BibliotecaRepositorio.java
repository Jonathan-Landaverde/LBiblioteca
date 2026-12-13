package com.lecturabeta.app.datos;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.lecturabeta.app.modelo.Anotacion;
import com.lecturabeta.app.modelo.Libro;
import com.lecturabeta.app.modelo.Marcador;
import com.lecturabeta.app.modelo.PreferenciasLector;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Repositorio persistente en JSON con Gson (idéntico en estructura a la versión de escritorio):
 * guarda catálogo completo, favoritos, calificaciones, preferencias de tema/fuente,
 * subrayados, notas vinculadas y marcadores.
 */
public class BibliotecaRepositorio {

    private static final Type TIPO_LISTA = new TypeToken<List<Libro>>() { }.getType();
    private static BibliotecaRepositorio instancia;

    public static class DatosAnotacionLibro {
        private List<Anotacion> anotaciones = new ArrayList<>();
        private List<Marcador> marcadores = new ArrayList<>();

        public List<Anotacion> getAnotaciones() {
            if (anotaciones == null) {
                anotaciones = new ArrayList<>();
            }
            return anotaciones;
        }

        public void setAnotaciones(List<Anotacion> anotaciones) {
            this.anotaciones = anotaciones;
        }

        public List<Marcador> getMarcadores() {
            if (marcadores == null) {
                marcadores = new ArrayList<>();
            }
            return marcadores;
        }

        public void setMarcadores(List<Marcador> marcadores) {
            this.marcadores = marcadores;
        }
    }

    public static synchronized BibliotecaRepositorio obtener(Context ctx) {
        if (instancia == null) {
            instancia = new BibliotecaRepositorio(ctx.getApplicationContext());
        }
        return instancia;
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final List<Libro> libros = new ArrayList<>();
    private PreferenciasLector preferencias;

    private BibliotecaRepositorio(Context ctx) {
        Almacenamiento.init(ctx);
        cargarTodo();
    }

    public synchronized void cargarTodo() {
        libros.clear();
        File archivoBib = Almacenamiento.archivoBiblioteca();
        if (archivoBib.exists()) {
            try (Reader r = new InputStreamReader(new FileInputStream(archivoBib), StandardCharsets.UTF_8)) {
                List<Libro> cargados = gson.fromJson(r, TIPO_LISTA);
                if (cargados != null) {
                    libros.addAll(cargados);
                }
            } catch (Exception ex) {
                System.err.println("Error leyendo biblioteca.json: " + ex.getMessage());
            }
        }

        File archivoPref = Almacenamiento.archivoPreferencias();
        if (archivoPref.exists()) {
            try (Reader r = new InputStreamReader(new FileInputStream(archivoPref), StandardCharsets.UTF_8)) {
                preferencias = gson.fromJson(r, PreferenciasLector.class);
            } catch (Exception ex) {
                System.err.println("Error leyendo preferencias.json: " + ex.getMessage());
            }
        }
        if (preferencias == null) {
            preferencias = new PreferenciasLector();
        }
    }

    public synchronized List<Libro> obtenerLibros() {
        return new ArrayList<>(libros);
    }

    public synchronized List<Libro> obtenerFavoritos() {
        List<Libro> favs = new ArrayList<>();
        for (Libro l : libros) {
            if (l.isFavorito()) {
                favs.add(l);
            }
        }
        return favs;
    }

    public synchronized Libro buscar(String id) {
        if (id == null) {
            return null;
        }
        for (Libro l : libros) {
            if (id.equals(l.getId())) {
                return l;
            }
        }
        return null;
    }

    public synchronized void guardar(Libro libro) {
        if (libro == null) {
            return;
        }
        int idx = -1;
        for (int i = 0; i < libros.size(); i++) {
            if (libros.get(i).getId().equals(libro.getId())) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) {
            libros.set(idx, libro);
        } else {
            libros.add(0, libro);
        }
        guardarBibliotecaEnDisco();
    }

    public synchronized void actualizarCalificacion(String libroId, int calificacion) {
        Libro l = buscar(libroId);
        if (l != null) {
            l.setCalificacion(calificacion);
            guardarBibliotecaEnDisco();
        }
    }

    public synchronized void actualizarFavorito(String libroId, boolean favorito) {
        Libro l = buscar(libroId);
        if (l != null) {
            l.setFavorito(favorito);
            guardarBibliotecaEnDisco();
        }
    }

    public synchronized void eliminar(String id) {
        Iterator<Libro> it = libros.iterator();
        while (it.hasNext()) {
            Libro l = it.next();
            if (l.getId().equals(id)) {
                if (l.getRutaCopiaLocal() != null) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(l.getRutaCopiaLocal()).delete();
                }
                if (l.getRutaPortada() != null) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(l.getRutaPortada()).delete();
                }
                //noinspection ResultOfMethodCallIgnored
                Almacenamiento.archivoAnotaciones(id).delete();
                it.remove();
                break;
            }
        }
        guardarBibliotecaEnDisco();
    }

    public synchronized DatosAnotacionLibro cargarAnotacionesLibro(String libroId) {
        File archivo = Almacenamiento.archivoAnotaciones(libroId);
        if (archivo.exists()) {
            try (Reader r = new InputStreamReader(new FileInputStream(archivo), StandardCharsets.UTF_8)) {
                DatosAnotacionLibro datos = gson.fromJson(r, DatosAnotacionLibro.class);
                if (datos != null) {
                    return datos;
                }
            } catch (Exception ex) {
                System.err.println("Error leyendo anotaciones: " + ex.getMessage());
            }
        }
        return new DatosAnotacionLibro();
    }

    public synchronized void guardarAnotacionesLibro(String libroId, DatosAnotacionLibro datos) {
        if (libroId == null || datos == null) {
            return;
        }
        escribirJsonAtomico(Almacenamiento.archivoAnotaciones(libroId), gson.toJson(datos));
    }

    public synchronized PreferenciasLector obtenerPreferencias() {
        return preferencias;
    }

    public synchronized void guardarPreferencias(PreferenciasLector nuevas) {
        if (nuevas != null) {
            this.preferencias = nuevas;
            escribirJsonAtomico(Almacenamiento.archivoPreferencias(), gson.toJson(this.preferencias));
        }
    }

    private void guardarBibliotecaEnDisco() {
        escribirJsonAtomico(Almacenamiento.archivoBiblioteca(), gson.toJson(libros, TIPO_LISTA));
    }

    private void escribirJsonAtomico(File destino, String json) {
        File padre = destino.getParentFile();
        if (padre != null && !padre.exists()) {
            //noinspection ResultOfMethodCallIgnored
            padre.mkdirs();
        }
        File temporal = new File(padre, destino.getName() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(temporal), StandardCharsets.UTF_8)) {
            w.write(json);
        } catch (IOException ex) {
            System.err.println("Error guardando " + destino.getName() + ": " + ex.getMessage());
            return;
        }
        if (!temporal.renameTo(destino)) {
            //noinspection ResultOfMethodCallIgnored
            destino.delete();
            //noinspection ResultOfMethodCallIgnored
            temporal.renameTo(destino);
        }
    }
}
