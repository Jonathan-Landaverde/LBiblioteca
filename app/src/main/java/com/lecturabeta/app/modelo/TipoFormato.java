package com.lecturabeta.app.modelo;

import java.util.Locale;

/**
 * Define los formatos de libros digitales soportados por el lector (EPUB y PDF).
 * Sirve para identificar de qué tipo es cada archivo y decidir cómo debe abrirse y leerse.
 */
public enum TipoFormato {
    EPUB,
    PDF;

    /**
     * Qué hace: Detecta el formato del libro revisando la extensión al final del nombre del archivo
     * (sin importar si está en mayúsculas o minúsculas). Devuelve null si el formato no es soportado.
     * Qué necesita para funcionar: Recibe el nombre del archivo (nombre) y usa Locale.ROOT
     * para convertirlo a minúsculas de forma segura en cualquier idioma.
     */
    public static TipoFormato desdeNombreArchivo(String nombre) {
        if (nombre == null) {
            return null;
        }
        String lower = nombre.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".epub")) {
            return EPUB;
        }
        if (lower.endsWith(".pdf")) {
            return PDF;
        }
        return null;
    }
}