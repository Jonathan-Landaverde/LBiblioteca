package com.lecturabeta.app.modelo;

/**
 * Representa un capítulo dentro de un libro.
 * Sirve para guardar el título del capítulo y saber en qué parte del texto completo
 * empieza y termina, lo que permite armar el índice y navegar entre capítulos.
 */
public class Capitulo {

    private final String titulo;
    private final int inicioGlobal;
    private final int finGlobal;

    /**
     * Qué hace: Crea un capítulo con su título y el rango de posiciones que ocupa en el libro.
     * Si el título llega nulo, lo guarda como texto vacío para evitar errores.
     * Qué necesita para funcionar: Recibe el título del capítulo (titulo) y las posiciones
     * de inicio y fin dentro del texto completo (inicioGlobal, finGlobal).
     */
    public Capitulo(String titulo, int inicioGlobal, int finGlobal) {
        this.titulo = titulo != null ? titulo : "";
        this.inicioGlobal = inicioGlobal;
        this.finGlobal = finGlobal;
    }

    /**
     * Qué hace: Devuelve el título del capítulo.
     * Qué necesita para funcionar: Usa el atributo interno titulo.
     */
    public String getTitulo() { return titulo; }

    /**
     * Qué hace: Devuelve la posición (carácter) donde comienza el capítulo en el texto del libro.
     * Qué necesita para funcionar: Usa el atributo interno inicioGlobal.
     */
    public int getInicioGlobal() { return inicioGlobal; }

    /**
     * Qué hace: Devuelve la posición (carácter) donde termina el capítulo en el texto del libro.
     * Qué necesita para funcionar: Usa el atributo interno finGlobal.
     */
    public int getFinGlobal() { return finGlobal; }
}