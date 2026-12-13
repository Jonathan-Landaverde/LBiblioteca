package com.lecturabeta.app.modelo;

public class ResultadoBusqueda {

    private final int inicioGlobal;
    private final int finGlobal;
    private final String fragmento;
    private final String capitulo;
    private final double porcentaje;

    public ResultadoBusqueda(int inicioGlobal, int finGlobal, String fragmento, String capitulo, double porcentaje) {
        this.inicioGlobal = inicioGlobal;
        this.finGlobal = finGlobal;
        this.fragmento = fragmento;
        this.capitulo = capitulo;
        this.porcentaje = porcentaje;
    }

    public int getInicioGlobal() { return inicioGlobal; }
    public int getFinGlobal() { return finGlobal; }
    public String getFragmento() { return fragmento; }
    public String getCapitulo() { return capitulo; }
    public double getPorcentaje() { return porcentaje; }
}
