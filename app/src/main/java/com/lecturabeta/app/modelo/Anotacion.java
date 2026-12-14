package com.lecturabeta.app.modelo;

import java.util.UUID;

/**
 * Representa una anotación o subrayado hecho por el usuario dentro de un libro.
 * Sirve para guardar qué parte del texto se marcó, con qué estilo y color,
 * en qué capítulo está y si el usuario agregó una nota personal.
 */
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

    /**
     * Qué hace: Crea una anotación vacía con valores iniciales por defecto
     * (un identificador único automático, estilo de línea recta, color verde y la fecha actual).
     * Qué necesita para funcionar: No recibe parámetros; usa UUID para generar el id,
     * EstiloSubrayado para el estilo inicial y System.currentTimeMillis() para la fecha.
     */
    public Anotacion() {
        this.id = UUID.randomUUID().toString();
        this.estilo = EstiloSubrayado.LINEA_RECTA;
        this.colorHex = "#22C55E";
        this.fechaCreacion = System.currentTimeMillis();
    }

    /**
     * Qué hace: Crea una anotación completa con los datos del texto seleccionado en el libro.
     * Si el inicio y fin vienen al revés, los ordena automáticamente para que inicioGlobal sea el menor.
     * Qué necesita para funcionar: El id del libro (libroId), las posiciones de inicio y fin en el texto
     * (inicioGlobal, finGlobal), el texto seleccionado, el estilo de subrayado y el color en formato hexadecimal.
     * También llama al constructor vacío this() para inicializar el id y la fecha.
     */
    public Anotacion(String libroId, int inicioGlobal, int finGlobal, String textoSeleccionado,
                     EstiloSubrayado estilo, String colorHex) {
        this();
        this.libroId = libroId;
        // Se asegura de que el inicio siempre sea menor o igual que el fin,
        // sin importar si el usuario seleccionó el texto de izquierda a derecha o al revés.
        this.inicioGlobal = Math.min(inicioGlobal, finGlobal);
        this.finGlobal = Math.max(inicioGlobal, finGlobal);
        this.textoSeleccionado = textoSeleccionado;
        // Si no se especifica estilo o color válido, se usan los valores por defecto.
        this.estilo = estilo != null ? estilo : EstiloSubrayado.LINEA_RECTA;
        this.colorHex = (colorHex != null && !colorHex.trim().isEmpty()) ? colorHex : "#22C55E";
    }

    /**
     * Qué hace: Devuelve el identificador único de esta anotación.
     * Qué necesita para funcionar: Usa el atributo interno id.
     */
    public String getId() { return id; }

    /**
     * Qué hace: Cambia el identificador único de esta anotación.
     * Qué necesita para funcionar: Recibe el nuevo texto id.
     */
    public void setId(String id) { this.id = id; }

    /**
     * Qué hace: Devuelve el identificador del libro al que pertenece esta anotación.
     * Qué necesita para funcionar: Usa el atributo interno libroId.
     */
    public String getLibroId() { return libroId; }

    /**
     * Qué hace: Asigna el identificador del libro al que pertenece esta anotación.
     * Qué necesita para funcionar: Recibe el texto libroId.
     */
    public void setLibroId(String libroId) { this.libroId = libroId; }

    /**
     * Qué hace: Devuelve la posición (carácter) donde empieza el subrayado dentro del texto completo del libro.
     * Qué necesita para funcionar: Usa el atributo interno inicioGlobal.
     */
    public int getInicioGlobal() { return inicioGlobal; }

    /**
     * Qué hace: Cambia la posición donde empieza el subrayado.
     * Qué necesita para funcionar: Recibe el número entero inicioGlobal.
     */
    public void setInicioGlobal(int inicioGlobal) { this.inicioGlobal = inicioGlobal; }

    /**
     * Qué hace: Devuelve la posición (carácter) donde termina el subrayado dentro del texto completo del libro.
     * Qué necesita para funcionar: Usa el atributo interno finGlobal.
     */
    public int getFinGlobal() { return finGlobal; }

    /**
     * Qué hace: Cambia la posición donde termina el subrayado.
     * Qué necesita para funcionar: Recibe el número entero finGlobal.
     */
    public void setFinGlobal(int finGlobal) { this.finGlobal = finGlobal; }

    /**
     * Qué hace: Devuelve el fragmento de texto que fue subrayado, o una cadena vacía si es nulo.
     * Qué necesita para funcionar: Usa el atributo interno textoSeleccionado.
     */
    public String getTextoSeleccionado() { return textoSeleccionado != null ? textoSeleccionado : ""; }

    /**
     * Qué hace: Guarda el fragmento de texto que el usuario seleccionó.
     * Qué necesita para funcionar: Recibe el texto textoSeleccionado.
     */
    public void setTextoSeleccionado(String textoSeleccionado) { this.textoSeleccionado = textoSeleccionado; }

    /**
     * Qué hace: Devuelve el estilo de subrayado elegido, o LINEA_RECTA si no tiene ninguno asignado.
     * Qué necesita para funcionar: Usa el atributo interno estilo y el enum EstiloSubrayado.
     */
    public EstiloSubrayado getEstilo() { return estilo != null ? estilo : EstiloSubrayado.LINEA_RECTA; }

    /**
     * Qué hace: Cambia el estilo visual del subrayado.
     * Qué necesita para funcionar: Recibe un valor del enum EstiloSubrayado.
     */
    public void setEstilo(EstiloSubrayado estilo) { this.estilo = estilo; }

    /**
     * Qué hace: Devuelve el color del subrayado en formato hexadecimal (por ejemplo "#22C55E").
     * Si está vacío o nulo, devuelve el color verde por defecto.
     * Qué necesita para funcionar: Usa el atributo interno colorHex.
     */
    public String getColorHex() {
        return (colorHex != null && !colorHex.trim().isEmpty()) ? colorHex : "#22C55E";
    }

    /**
     * Qué hace: Cambia el color del subrayado.
     * Qué necesita para funcionar: Recibe el texto colorHex con el código de color.
     */
    public void setColorHex(String colorHex) { this.colorHex = colorHex; }

    /**
     * Qué hace: Devuelve la nota personal escrita por el usuario (puede ser null si no escribió nada).
     * Qué necesita para funcionar: Usa el atributo interno nota.
     */
    public String getNota() { return nota; }

    /**
     * Qué hace: Guarda o actualiza la nota personal asociada al subrayado.
     * Qué necesita para funcionar: Recibe el texto nota.
     */
    public void setNota(String nota) { this.nota = nota; }

    /**
     * Qué hace: Indica si esta anotación tiene una nota escrita con texto real (que no sea nula ni puros espacios).
     * Qué necesita para funcionar: Usa el atributo interno nota.
     */
    public boolean tieneNota() { return nota != null && !nota.trim().isEmpty(); }

    /**
     * Qué hace: Devuelve el título del capítulo donde se hizo la anotación, o texto vacío si no hay título.
     * Qué necesita para funcionar: Usa el atributo interno capituloTitulo.
     */
    public String getCapituloTitulo() { return capituloTitulo != null ? capituloTitulo : ""; }

    /**
     * Qué hace: Guarda el título del capítulo donde se encuentra esta anotación.
     * Qué necesita para funcionar: Recibe el texto capituloTitulo.
     */
    public void setCapituloTitulo(String capituloTitulo) { this.capituloTitulo = capituloTitulo; }

    /**
     * Qué hace: Devuelve la fecha y hora en que se creó la anotación (en milisegundos).
     * Qué necesita para funcionar: Usa el atributo interno fechaCreacion.
     */
    public long getFechaCreacion() { return fechaCreacion; }

    /**
     * Qué hace: Cambia la fecha de creación de la anotación.
     * Qué necesita para funcionar: Recibe el número largo fechaCreacion en milisegundos.
     */
    public void setFechaCreacion(long fechaCreacion) { this.fechaCreacion = fechaCreacion; }
}