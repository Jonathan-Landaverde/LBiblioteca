package com.lecturabeta.app.modelo;

public enum EstiloSubrayado {
    LINEA_RECTA("Línea recta"),
    RESALTADO("Resaltado"),
    ONDULADO("Línea ondulada");

    private final String etiqueta;

    EstiloSubrayado(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
