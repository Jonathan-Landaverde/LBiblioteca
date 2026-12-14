package com.lecturabeta.app.modelo;

/**
 * Representa una coincidencia encontrada cuando el usuario busca una palabra o frase dentro de un libro.
 * Sirve para mostrar cada resultado en la lista (con un fragmento de contexto, capítulo y porcentaje)
 * y poder saltar exactamente a esa parte del texto.
 */
public class ResultadoBusqueda {

    private final int inicioGlobal;
    private final int finGlobal;
    private final String fragmento;
    private final String capitulo;
    private final double porcentaje;

    /**
     * Qué hace: Crea un resultado de búsqueda guardando dónde se encontró el texto y cómo mostrarlo.
     * Qué necesita para funcionar: Recibe las posiciones de inicio y fin en el libro (inicioGlobal, finGlobal),
     * el fragmento de texto cercano para dar contexto (fragmento), el nombre del capítulo (capitulo)
     * y el porcentaje aproximado del libro donde aparece (porcentaje).
     */
    public ResultadoBusqueda(int inicioGlobal, int finGlobal, String fragmento, String capitulo, double porcentaje) {
        this.inicioGlobal = inicioGlobal;
        this.finGlobal = finGlobal;
        this.fragmento = fragmento;
        this.capitulo = capitulo;
        this.porcentaje = porcentaje;
    }

    /**
     * Qué hace: Devuelve la posición (carácter) donde empieza la palabra o frase encontrada.
     * Qué necesita para funcionar: Usa el atributo interno inicioGlobal.
     */
    public int getInicioGlobal() { return inicioGlobal; }

    /**
     * Qué hace: Devuelve la posición (carácter) donde termina la palabra o frase encontrada.
     * Qué necesita para funcionar: Usa el atributo interno finGlobal.
     */
    public int getFinGlobal() { return finGlobal; }

    /**
     * Qué hace: Devuelve el pedazo de texto alrededor de la coincidencia para mostrarlo en los resultados.
     * Qué necesita para funcionar: Usa el atributo interno fragmento.
     */
    public String getFragmento() { return fragmento; }

    /**
     * Qué hace: Devuelve el título del capítulo donde se encontró la coincidencia.
     * Qué necesita para funcionar: Usa el atributo interno capitulo.
     */
    public String getCapitulo() { return capitulo; }

    /**
     * Qué hace: Devuelve el porcentaje del libro en el que aparece este resultado.
     * Qué necesita para funcionar: Usa el atributo interno porcentaje.
     */
    public double getPorcentaje() { return porcentaje; }
}