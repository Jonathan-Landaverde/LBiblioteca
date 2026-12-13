package com.lecturabeta.app.datos;

import android.content.Context;

import java.io.File;

/**
 * Rutas de almacenamiento privado de la app en el dispositivo (equivalente a StorageConfig).
 */
public final class Almacenamiento {

    private static File raiz;

    private Almacenamiento() {
    }

    public static synchronized void init(Context ctx) {
        if (raiz == null) {
            raiz = ctx.getApplicationContext().getFilesDir();
        }
    }

    public static File dirRaiz() {
        return raiz;
    }

    private static File sub(String nombre) {
        File d = new File(raiz, nombre);
        if (!d.exists()) {
            //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        }
        return d;
    }

    public static File archivoBiblioteca() {
        return new File(raiz, "biblioteca.json");
    }

    public static File archivoPreferencias() {
        return new File(raiz, "preferencias.json");
    }

    public static File dirLibros() {
        return sub("libros");
    }

    public static File dirPortadas() {
        return sub("portadas");
    }

    public static File dirAnotaciones() {
        return sub("anotaciones");
    }

    public static File archivoAnotaciones(String libroId) {
        return new File(dirAnotaciones(), libroId + ".json");
    }
}
