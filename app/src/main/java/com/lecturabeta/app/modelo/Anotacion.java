package com.lecturabeta.app.modelo;

import java.util.UUID;

public class Anotacion {

    private String id;
    private String libroId;
    private int inicioGlobal;
    private int finGlobal;
    private String textoSeleccionado;
    private EstiloSubrayado estilo;
    private String colorHex;
    private String nota;
    private String capituloTitulo;
    private long fechaCreacion;

    public Anotacion() {
        this.id = UUID.randomUUID().toString();
        this.estilo = EstiloSubrayado.LINEA_RECTA;
        this.colorHex = "#22C55E";
        this.fechaCreacion = System.currentTimeMillis();
    }

    public Anotacion(String libroId, int inicioGlobal, int finGlobal, String textoSeleccionado,
                     EstiloSubrayado estilo, String colorHex) {
        this();
        this.libroId = libroId;
        this.inicioGlobal = Math.min(inicioGlobal, finGlobal);
        this.finGlobal = Math.max(inicioGlobal, finGlobal);
        this.textoSeleccionado = textoSeleccionado;
        this.estilo = estilo != null ? estilo : EstiloSubrayado.LINEA_RECTA;
        this.colorHex = (colorHex != null && !colorHex.trim().isEmpty()) ? colorHex : "#22C55E";
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getLibroId() { return libroId; }
    public void setLibroId(String libroId) { this.libroId = libroId; }

    public int getInicioGlobal() { return inicioGlobal; }
    public void setInicioGlobal(int inicioGlobal) { this.inicioGlobal = inicioGlobal; }

    public int getFinGlobal() { return finGlobal; }
    public void setFinGlobal(int finGlobal) { this.finGlobal = finGlobal; }

    public String getTextoSeleccionado() { return textoSeleccionado != null ? textoSeleccionado : ""; }
    public void setTextoSeleccionado(String textoSeleccionado) { this.textoSeleccionado = textoSeleccionado; }

    public EstiloSubrayado getEstilo() { return estilo != null ? estilo : EstiloSubrayado.LINEA_RECTA; }
    public void setEstilo(EstiloSubrayado estilo) { this.estilo = estilo; }

    public String getColorHex() {
        return (colorHex != null && !colorHex.trim().isEmpty()) ? colorHex : "#22C55E";
    }
    public void setColorHex(String colorHex) { this.colorHex = colorHex; }

    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }

    public boolean tieneNota() { return nota != null && !nota.trim().isEmpty(); }

    public String getCapituloTitulo() { return capituloTitulo != null ? capituloTitulo : ""; }
    public void setCapituloTitulo(String capituloTitulo) { this.capituloTitulo = capituloTitulo; }

    public long getFechaCreacion() { return fechaCreacion; }
    public void setFechaCreacion(long fechaCreacion) { this.fechaCreacion = fechaCreacion; }
}
