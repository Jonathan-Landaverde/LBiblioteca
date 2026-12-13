package com.lecturabeta.app.modelo;

public class PreferenciasLector {

    private String fondoLecturaHex = "#121418";
    private String estiloPredeterminado = EstiloSubrayado.LINEA_RECTA.name();
    private String colorSubrayadoPredeterminado = "#22C55E";
    private double tamanoFuentePredeterminado = 16.0;

    public String getFondoLecturaHex() {
        return (fondoLecturaHex != null && !fondoLecturaHex.trim().isEmpty())
                ? fondoLecturaHex
                : "#121418";
    }

    public void setFondoLecturaHex(String fondoLecturaHex) {
        this.fondoLecturaHex = fondoLecturaHex;
    }

    public EstiloSubrayado getEstiloPredeterminado() {
        try {
            return EstiloSubrayado.valueOf(estiloPredeterminado);
        } catch (Exception ex) {
            return EstiloSubrayado.LINEA_RECTA;
        }
    }

    public void setEstiloPredeterminado(EstiloSubrayado estilo) {
        this.estiloPredeterminado = (estilo != null ? estilo : EstiloSubrayado.LINEA_RECTA).name();
    }

    public String getColorSubrayadoPredeterminado() {
        return (colorSubrayadoPredeterminado != null && !colorSubrayadoPredeterminado.trim().isEmpty())
                ? colorSubrayadoPredeterminado
                : "#22C55E";
    }

    public void setColorSubrayadoPredeterminado(String colorHex) {
        this.colorSubrayadoPredeterminado = colorHex;
    }

    public double getTamanoFuentePredeterminado() {
        return tamanoFuentePredeterminado >= 12.0 ? tamanoFuentePredeterminado : 16.0;
    }

    public void setTamanoFuentePredeterminado(double tam) {
        this.tamanoFuentePredeterminado = Math.max(12.0, Math.min(28.0, tam));
    }
}
