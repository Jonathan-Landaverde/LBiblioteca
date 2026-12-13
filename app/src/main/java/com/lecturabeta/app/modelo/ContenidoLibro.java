package com.lecturabeta.app.modelo;

import java.util.Collections;
import java.util.List;

public class ContenidoLibro {

    private final String textoCompleto;
    private final List<Capitulo> capitulos;
    private final List<SeccionLibro> secciones;
    private final int totalPaginasPdf;
    private final boolean tieneTextoExtraible;

    public ContenidoLibro(String textoCompleto, List<Capitulo> capitulos,
                          List<SeccionLibro> secciones,
                          int totalPaginasPdf, boolean tieneTextoExtraible) {
        this.textoCompleto = textoCompleto != null ? textoCompleto : "";
        this.capitulos = capitulos != null ? capitulos : Collections.emptyList();
        this.secciones = secciones != null ? secciones : Collections.emptyList();
        this.totalPaginasPdf = totalPaginasPdf;
        this.tieneTextoExtraible = tieneTextoExtraible;
    }

    public String getTextoCompleto() { return textoCompleto; }
    public List<Capitulo> getCapitulos() { return capitulos; }
    public List<SeccionLibro> getSecciones() { return secciones; }
    public int getTotalPaginasPdf() { return totalPaginasPdf; }
    public boolean isTieneTextoExtraible() { return tieneTextoExtraible; }

    public String obtenerCapituloEnPosicion(int posicionGlobal) {
        for (Capitulo cap : capitulos) {
            if (posicionGlobal >= cap.getInicioGlobal() && posicionGlobal <= cap.getFinGlobal()) {
                return cap.getTitulo();
            }
        }
        return "";
    }
}
