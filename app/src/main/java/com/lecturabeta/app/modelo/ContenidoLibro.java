package com.lecturabeta.app.modelo;

import java.util.Collections;
import java.util.List;

/**
 * Representa todo el contenido ya leído y procesado de un libro.
 * Sirve para agrupar en un solo objeto el texto completo, la lista de capítulos,
 * las secciones (páginas o bloques), el total de páginas si es PDF y si se pudo extraer texto.
 */
public class ContenidoLibro {

    private final String textoCompleto;
    private final List<Capitulo> capitulos;
    private final List<SeccionLibro> secciones;
    private final int totalPaginasPdf;
    private final boolean tieneTextoExtraible;

    /**
     * Qué hace: Crea el objeto con todo el contenido de un libro ya cargado.
     * Si el texto o las listas llegan nulas, los reemplaza por texto vacío o listas vacías para evitar fallos.
     * Qué necesita para funcionar: Recibe el texto completo, la lista de Capitulo, la lista de SeccionLibro,
     * el número total de páginas PDF (totalPaginasPdf) y un booleano que indica si tiene texto extraíble.
     */
    public ContenidoLibro(String textoCompleto, List<Capitulo> capitulos,
                          List<SeccionLibro> secciones,
                          int totalPaginasPdf, boolean tieneTextoExtraible) {
        this.textoCompleto = textoCompleto != null ? textoCompleto : "";
        this.capitulos = capitulos != null ? capitulos : Collections.emptyList();
        this.secciones = secciones != null ? secciones : Collections.emptyList();
        this.totalPaginasPdf = totalPaginasPdf;
        this.tieneTextoExtraible = tieneTextoExtraible;
    }

    /**
     * Qué hace: Devuelve todo el texto extraído del libro en una sola cadena.
     * Qué necesita para funcionar: Usa el atributo interno textoCompleto.
     */
    public String getTextoCompleto() { return textoCompleto; }

    /**
     * Qué hace: Devuelve la lista de capítulos detectados en el libro.
     * Qué necesita para funcionar: Usa el atributo interno capitulos.
     */
    public List<Capitulo> getCapitulos() { return capitulos; }

    /**
     * Qué hace: Devuelve la lista de secciones (bloques de texto o imágenes) en las que se divide el libro.
     * Qué necesita para funcionar: Usa el atributo interno secciones.
     */
    public List<SeccionLibro> getSecciones() { return secciones; }

    /**
     * Qué hace: Devuelve la cantidad total de páginas cuando el libro es un archivo PDF.
     * Qué necesita para funcionar: Usa el atributo interno totalPaginasPdf.
     */
    public int getTotalPaginasPdf() { return totalPaginasPdf; }

    /**
     * Qué hace: Indica si el libro contiene texto que se puede leer y seleccionar
     * (por ejemplo, es falso en un PDF escaneado que solo tiene imágenes).
     * Qué necesita para funcionar: Usa el atributo interno tieneTextoExtraible.
     */
    public boolean isTieneTextoExtraible() { return tieneTextoExtraible; }

    /**
     * Qué hace: Busca y devuelve el título del capítulo al que pertenece una posición específica del texto.
     * Si ningún capítulo cubre esa posición, devuelve una cadena vacía.
     * Qué necesita para funcionar: Recibe el número de carácter (posicionGlobal) y recorre la lista capitulos.
     */
    public String obtenerCapituloEnPosicion(int posicionGlobal) {
        for (Capitulo cap : capitulos) {
            // Verifica si la posición buscada cae dentro del rango de inicio y fin de este capítulo.
            if (posicionGlobal >= cap.getInicioGlobal() && posicionGlobal <= cap.getFinGlobal()) {
                return cap.getTitulo();
            }
        }
        return "";
    }
}