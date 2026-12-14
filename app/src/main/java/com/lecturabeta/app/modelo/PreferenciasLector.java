package com.lecturabeta.app.modelo;

/**
 * Guarda las preferencias generales de lectura elegidas por el usuario.
 * Sirve para recordar el color de fondo del lector, el estilo y color predeterminado
 * de los subrayados y el tamaño de letra por defecto al abrir libros.
 */
public class PreferenciasLector {

    private String fondoLecturaHex = "#121418";
    private String estiloPredeterminado = EstiloSubrayado.LINEA_RECTA.name();
    private String colorSubrayadoPredeterminado = "#22C55E";
    private double tamanoFuentePredeterminado = 16.0;

    /**
     * Qué hace: Devuelve el color de fondo configurado para leer en formato hexadecimal.
     * Si no hay ningún color guardado o está vacío, devuelve el oscuro por defecto ("#121418").
     * Qué necesita para funcionar: Usa el atributo interno fondoLecturaHex.
     */
    public String getFondoLecturaHex() {
        return (fondoLecturaHex != null && !fondoLecturaHex.trim().isEmpty())
                ? fondoLecturaHex
                : "#121418";
    }

    /**
     * Qué hace: Cambia el color de fondo preferido para la pantalla de lectura.
     * Qué necesita para funcionar: Recibe el código de color fondoLecturaHex.
     */
    public void setFondoLecturaHex(String fondoLecturaHex) {
        this.fondoLecturaHex = fondoLecturaHex;
    }

    /**
     * Qué hace: Devuelve el estilo de subrayado predeterminado como un valor del enum EstiloSubrayado.
     * Si el texto guardado no coincide con ningún estilo válido, devuelve LINEA_RECTA para no fallar.
     * Qué necesita para funcionar: Usa el atributo estiloPredeterminado y EstiloSubrayado.valueOf().
     */
    public EstiloSubrayado getEstiloPredeterminado() {
        // Se usa try-catch por si el archivo JSON tiene un nombre viejo o inválido,
        // evitando que la app se cierre por error.
        try {
            return EstiloSubrayado.valueOf(estiloPredeterminado);
        } catch (Exception ex) {
            return EstiloSubrayado.LINEA_RECTA;
        }
    }

    /**
     * Qué hace: Guarda el estilo de subrayado predeterminado convirtiéndolo a texto (su nombre en el enum).
     * Si recibe null, guarda LINEA_RECTA.
     * Qué necesita para funcionar: Recibe un valor del enum EstiloSubrayado.
     */
    public void setEstiloPredeterminado(EstiloSubrayado estilo) {
        this.estiloPredeterminado = (estilo != null ? estilo : EstiloSubrayado.LINEA_RECTA).name();
    }

    /**
     * Qué hace: Devuelve el color predeterminado para nuevos subrayados en formato hexadecimal.
     * Si está vacío o nulo, devuelve verde ("#22C55E").
     * Qué necesita para funcionar: Usa el atributo interno colorSubrayadoPredeterminado.
     */
    public String getColorSubrayadoPredeterminado() {
        return (colorSubrayadoPredeterminado != null && !colorSubrayadoPredeterminado.trim().isEmpty())
                ? colorSubrayadoPredeterminado
                : "#22C55E";
    }

    /**
     * Qué hace: Cambia el color predeterminado para los subrayados.
     * Qué necesita para funcionar: Recibe el código de color colorHex.
     */
    public void setColorSubrayadoPredeterminado(String colorHex) {
        this.colorSubrayadoPredeterminado = colorHex;
    }

    /**
     * Qué hace: Devuelve el tamaño de fuente predeterminado para leer.
     * Si el valor es menor a 12.0, devuelve 16.0 como tamaño seguro.
     * Qué necesita para funcionar: Usa el atributo interno tamanoFuentePredeterminado.
     */
    public double getTamanoFuentePredeterminado() {
        return tamanoFuentePredeterminado >= 12.0 ? tamanoFuentePredeterminado : 16.0;
    }

    /**
     * Qué hace: Cambia el tamaño de fuente predeterminado asegurándose de mantenerlo entre 12.0 y 28.0.
     * Qué necesita para funcionar: Recibe el número decimal tam.
     */
    public void setTamanoFuentePredeterminado(double tam) {
        this.tamanoFuentePredeterminado = Math.max(12.0, Math.min(28.0, tam));
    }
}