package com.lecturabeta.app.datos;

import android.content.Context;

import java.io.File;

/**
 * Rutas de almacenamiento PRIVADO de la app (equivale a tu StorageConfig original).
 * Todo vive en la carpeta interna de la app: ninguna otra app puede leerla
 * y se borra solo al desinstalar.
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

    public static File dirLibros() {
        return sub("libros");
    }

    public static File dirPortadas() {
        return sub("portadas");
    }
}
