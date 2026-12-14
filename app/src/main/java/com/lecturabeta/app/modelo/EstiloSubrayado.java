package com.lecturabeta.app.modelo;

/**
 * Define los estilos visuales disponibles para subrayar o resaltar texto en el lector.
 * Cada opción tiene una etiqueta legible en español para mostrarla en la pantalla al usuario.
 */
public enum EstiloSubrayado {
    LINEA_RECTA("Línea recta"),
    RESALTADO("Resaltado"),
    ONDULADO("Línea ondulada");

    private final String etiqueta;

    /**
     * Qué hace: Asigna el nombre legible que verá el usuario para cada estilo de subrayado.
     * Qué necesita para funcionar: Recibe el texto etiqueta al declarar cada valor del enum.
     */
    EstiloSubrayado(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /**
     * Qué hace: Devuelve el nombre legible del estilo (por ejemplo "Línea recta" o "Resaltado").
     * Qué necesita para funcionar: Usa el atributo interno etiqueta.
     */
    public String getEtiqueta() {
        return etiqueta;
    }
}