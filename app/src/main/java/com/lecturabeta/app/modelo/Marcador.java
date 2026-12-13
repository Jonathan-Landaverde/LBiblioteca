package com.lecturabeta.app.modelo;

import java.util.UUID;

public class Marcador {

    private String id;
    private String libroId;
    private int posicionGlobal;
    private double porcentaje;
    private String etiqueta;
    private long fechaCreacion;

    public Marcador() {
        this.id = UUID.randomUUID().toString();
        this.fechaCreacion = System.currentTimeMillis();
    }

    public Marcador(String libroId, int posicionGlobal, double porcentaje, String etiqueta) {
        this();
        this.libroId = libroId;
        this.posicionGlobal = posicionGlobal;
        this.porcentaje = porcentaje;
        this.etiqueta = etiqueta;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getLibroId() { return libroId; }
    public void setLibroId(String libroId) { this.libroId = libroId; }

    public int getPosicionGlobal() { return posicionGlobal; }
    public void setPosicionGlobal(int posicionGlobal) { this.posicionGlobal = posicionGlobal; }

    public double getPorcentaje() { return porcentaje; }
    public void setPorcentaje(double porcentaje) { this.porcentaje = porcentaje; }

    public String getEtiqueta() { return etiqueta != null ? etiqueta : ""; }
    public void setEtiqueta(String etiqueta) { this.etiqueta = etiqueta; }

    public long getFechaCreacion() { return fechaCreacion; }
    public void setFechaCreacion(long fechaCreacion) { this.fechaCreacion = fechaCreacion; }
}
