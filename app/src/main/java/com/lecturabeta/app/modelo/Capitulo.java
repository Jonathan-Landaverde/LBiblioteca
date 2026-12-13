package com.lecturabeta.app.modelo;

public class Capitulo {

    private final String titulo;
    private final int inicioGlobal;
    private final int finGlobal;

    public Capitulo(String titulo, int inicioGlobal, int finGlobal) {
        this.titulo = titulo != null ? titulo : "";
        this.inicioGlobal = inicioGlobal;
        this.finGlobal = finGlobal;
    }

    public String getTitulo() { return titulo; }
    public int getInicioGlobal() { return inicioGlobal; }
    public int getFinGlobal() { return finGlobal; }
}
