package com.lecturabeta.app.modelo;

import java.util.UUID;

/**
 * Representa un marcador (separador de página) guardado por el usuario dentro de un libro.
 * Sirve para recordar una ubicación exacta del libro y poder regresar a ella rápidamente.
 */
public class Marcador {

    private String id;
    private String libroId;
    private int posicionGlobal;
    private double porcentaje;
    private String etiqueta;
    private long fechaCreacion;

    /**
     * Qué hace: Crea un marcador nuevo asignándole automáticamente un identificador único
     * y la fecha y hora actuales de creación.
     * Qué necesita para funcionar: No recibe parámetros; usa UUID y System.currentTimeMillis().
     */
    public Marcador() {
        this.id = UUID.randomUUID().toString();
        this.fechaCreacion = System.currentTimeMillis();
    }

    /**
     * Qué hace: Crea un marcador completo con el libro, la posición exacta, el porcentaje
     * de lectura y una etiqueta descriptiva.
     * Qué necesita para funcionar: Recibe el id del libro (libroId), la posición de carácter
     * (posicionGlobal), el porcentaje del libro (porcentaje) y un texto corto (etiqueta).
     * También llama a this() para generar el id y la fecha.
     */
    public Marcador(String libroId, int posicionGlobal, double porcentaje, String etiqueta) {
        this();
        this.libroId = libroId;
        this.posicionGlobal = posicionGlobal;
        this.porcentaje = porcentaje;
        this.etiqueta = etiqueta;
    }

    /**
     * Qué hace: Devuelve el identificador único del marcador.
     * Qué necesita para funcionar: Usa el atributo interno id.
     */
    public String getId() { return id; }

    /**
     * Qué hace: Cambia el identificador único del marcador.
     * Qué necesita para funcionar: Recibe el texto id.
     */
    public void setId(String id) { this.id = id; }

    /**
     * Qué hace: Devuelve el identificador del libro al que pertenece este marcador.
     * Qué necesita para funcionar: Usa el atributo interno libroId.
     */
    public String getLibroId() { return libroId; }

    /**
     * Qué hace: Asigna el identificador del libro al que pertenece este marcador.
     * Qué necesita para funcionar: Recibe el texto libroId.
     */
    public void setLibroId(String libroId) { this.libroId = libroId; }

    /**
     * Qué hace: Devuelve la posición (carácter) guardada en el texto del libro.
     * Qué necesita para funcionar: Usa el atributo interno posicionGlobal.
     */
    public int getPosicionGlobal() { return posicionGlobal; }

    /**
     * Qué hace: Cambia la posición guardada del marcador.
     * Qué necesita para funcionar: Recibe el número entero posicionGlobal.
     */
    public void setPosicionGlobal(int posicionGlobal) { this.posicionGlobal = posicionGlobal; }

    /**
     * Qué hace: Devuelve el porcentaje del libro donde se colocó el marcador.
     * Qué necesita para funcionar: Usa el atributo interno porcentaje.
     */
    public double getPorcentaje() { return porcentaje; }

    /**
     * Qué hace: Cambia el porcentaje asociado al marcador.
     * Qué necesita para funcionar: Recibe el número decimal porcentaje.
     */
    public void setPorcentaje(double porcentaje) { this.porcentaje = porcentaje; }

    /**
     * Qué hace: Devuelve el texto o descripción del marcador, o cadena vacía si es nulo.
     * Qué necesita para funcionar: Usa el atributo interno etiqueta.
     */
    public String getEtiqueta() { return etiqueta != null ? etiqueta : ""; }

    /**
     * Qué hace: Cambia el texto o descripción del marcador.
     * Qué necesita para funcionar: Recibe el texto etiqueta.
     */
    public void setEtiqueta(String etiqueta) { this.etiqueta = etiqueta; }

    /**
     * Qué hace: Devuelve la fecha y hora en que se creó el marcador (en milisegundos).
     * Qué necesita para funcionar: Usa el atributo interno fechaCreacion.
     */
    public long getFechaCreacion() { return fechaCreacion; }

    /**
     * Qué hace: Cambia la fecha de creación del marcador.
     * Qué necesita para funcionar: Recibe el número largo fechaCreacion en milisegundos.
     */
    public void setFechaCreacion(long fechaCreacion) { this.fechaCreacion = fechaCreacion; }
}