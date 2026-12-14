package com.lecturabeta.app.datos;

import android.content.Context;

import java.io.File;

/**
 * Centraliza las rutas de archivos y carpetas privadas de la aplicación en el teléfono
 * (equivalente a StorageConfig en la versión de escritorio).
 * Sirve para que toda la app sepa exactamente dónde guardar la biblioteca, las preferencias,
 * los libros copiados, las portadas y las anotaciones.
 */
public final class Almacenamiento {

    private static File raiz;

    /**
     * Qué hace: Constructor privado para impedir que se creen objetos de esta clase,
     * ya que todos sus métodos son estáticos y se usan directamente como Almacenamiento.metodo().
     * Qué necesita para funcionar: No recibe parámetros.
     */
    private Almacenamiento() {
    }

    /**
     * Qué hace: Inicializa la carpeta raíz privada donde Android permite a la app guardar sus archivos.
     * Es synchronized para que, si varios hilos la llaman al mismo tiempo, solo se configure una vez.
     * Qué necesita para funcionar: Recibe un Context de Android para obtener la carpeta privada con getFilesDir().
     */
    public static synchronized void init(Context ctx) {
        if (raiz == null) {
            raiz = ctx.getApplicationContext().getFilesDir();
        }
    }

    /**
     * Qué hace: Devuelve la carpeta raíz privada de la aplicación.
     * Qué necesita para funcionar: Que init(ctx) se haya llamado antes para que raiz tenga valor.
     */
    public static File dirRaiz() {
        return raiz;
    }

    /**
     * Qué hace: Método auxiliar interno que devuelve una subcarpeta dentro de la carpeta raíz
     * y la crea automáticamente en el teléfono si todavía no existe.
     * Qué necesita para funcionar: Recibe el nombre de la subcarpeta y usa el atributo raiz.
     */
    private static File sub(String nombre) {
        File d = new File(raiz, nombre);
        if (!d.exists()) {
            //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        }
        return d;
    }

    /**
     * Qué hace: Devuelve la referencia al archivo "biblioteca.json" donde se guarda la lista de libros.
     * Qué necesita para funcionar: Que la carpeta raiz ya esté inicializada.
     */
    public static File archivoBiblioteca() {
        return new File(raiz, "biblioteca.json");
    }

    /**
     * Qué hace: Devuelve la referencia al archivo "preferencias.json" donde se guardan los ajustes del lector.
     * Qué necesita para funcionar: Que la carpeta raiz ya esté inicializada.
     */
    public static File archivoPreferencias() {
        return new File(raiz, "preferencias.json");
    }

    /**
     * Qué hace: Devuelve (y crea si no existe) la carpeta "libros" donde se guardan las copias locales de EPUB y PDF.
     * Qué necesita para funcionar: Usa el método auxiliar sub().
     */
    public static File dirLibros() {
        return sub("libros");
    }

    /**
     * Qué hace: Devuelve (y crea si no existe) la carpeta "portadas" donde se guardan las imágenes de portada.
     * Qué necesita para funcionar: Usa el método auxiliar sub().
     */
    public static File dirPortadas() {
        return sub("portadas");
    }

    /**
     * Qué hace: Devuelve (y crea si no existe) la carpeta "anotaciones" donde se guardan los subrayados y marcadores.
     * Qué necesita para funcionar: Usa el método auxiliar sub().
     */
    public static File dirAnotaciones() {
        return sub("anotaciones");
    }

    /**
     * Qué hace: Devuelve la referencia al archivo JSON de anotaciones y marcadores de un libro en particular
     * (nombrado como "<libroId>.json" dentro de la carpeta de anotaciones).
     * Qué necesita para funcionar: Recibe el identificador del libro (libroId) y usa dirAnotaciones().
     */
    public static File archivoAnotaciones(String libroId) {
        return new File(dirAnotaciones(), libroId + ".json");
    }

    /**
     * Qué hace: Devuelve (y crea si no existe) la carpeta "cache_contenido" donde se guarda el contenido
     * ya procesado de cada libro en formato binario rápido para abrirlo casi al instante.
     * Qué necesita para funcionar: Usa el método auxiliar sub().
     */
    public static File dirCacheContenido() {
        return sub("cache_contenido");
    }

    /**
     * Qué hace: Devuelve la referencia al archivo binario de caché de un libro específico.
     * Qué necesita para funcionar: Recibe el identificador del libro (libroId) y usa dirCacheContenido().
     */
    public static File archivoCacheContenido(String libroId) {
        return new File(dirCacheContenido(), libroId + ".bin");
    }
}