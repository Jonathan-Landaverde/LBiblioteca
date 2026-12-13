package com.lecturabeta.app.modelo;

import java.util.Locale;

/** Formatos digitales soportados por el lector. */
public enum TipoFormato {
    EPUB,
    PDF;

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
