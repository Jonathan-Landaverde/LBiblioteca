package com.lecturabeta.app.datos;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.lecturabeta.app.modelo.Libro;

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
 * Guarda el catálogo completo (libros, calificaciones, progreso, favoritos)
 * en un archivo JSON dentro del almacenamiento privado de la app.
 * Misma idea que tu BibliotecaRepositorio original (Gson + JSON).
 */
public class BibliotecaRepositorio {

    private static final Type TIPO_LISTA = new TypeToken<List<Libro>>() { }.getType();
    private static BibliotecaRepositorio instancia;

    public static synchronized BibliotecaRepositorio obtener(Context ctx) {
        if (instancia == null) {
            instancia = new BibliotecaRepositorio(ctx.getApplicationContext());
        }
        return instancia;
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final List<Libro> libros = new ArrayList<>();

    private BibliotecaRepositorio(Context ctx) {
        Almacenamiento.init(ctx);
        cargar();
    }

    private synchronized void cargar() {
        libros.clear();
        File archivo = Almacenamiento.archivoBiblioteca();
        if (!archivo.exists()) {
            return;
        }
        try (Reader r = new InputStreamReader(new FileInputStream(archivo), StandardCharsets.UTF_8)) {
            List<Libro> cargados = gson.fromJson(r, TIPO_LISTA);
            if (cargados != null) {
                libros.addAll(cargados);
            }
        } catch (Exception ex) {
            System.err.println("Error leyendo biblioteca.json: " + ex.getMessage());
        }
    }

    private synchronized void guardarEnDisco() {
        File destino = Almacenamiento.archivoBiblioteca();
        File temporal = new File(destino.getParentFile(), "biblioteca.json.tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(temporal), StandardCharsets.UTF_8)) {
            gson.toJson(libros, TIPO_LISTA, w);
        } catch (IOException ex) {
            System.err.println("Error guardando biblioteca.json: " + ex.getMessage());
            return;
        }
        if (!temporal.renameTo(destino)) {
            //noinspection ResultOfMethodCallIgnored
            destino.delete();
            //noinspection ResultOfMethodCallIgnored
            temporal.renameTo(destino);
        }
    }

    public synchronized List<Libro> obtenerLibros() {
        return new ArrayList<>(libros);
    }

    public synchronized Libro buscar(String id) {
        for (Libro l : libros) {
            if (l.getId().equals(id)) {
                return l;
            }
        }
        return null;
    }

    /** Agrega un libro nuevo o actualiza uno existente (mismo id) y guarda en disco. */
    public synchronized void guardar(Libro libro) {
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
        guardarEnDisco();
    }

    /** Elimina el libro del catálogo y borra su copia local y su portada. */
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
                it.remove();
                break;
            }
        }
        guardarEnDisco();
    }
}
