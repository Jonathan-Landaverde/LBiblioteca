package com.lecturabeta.app.modelo;

/**
 * Representa una sección o bloque individual dentro de un libro (por ejemplo, un documento interno de EPUB
 * o una página específica).
 * Sirve para guardar el texto de esa parte, su posición global y también si contiene una imagen
 * o si corresponde a una página en blanco.
 */
public class SeccionLibro {

    private final String titulo;
    private final int inicioGlobal;
    private final int finGlobal;
    private final String texto;
    private final byte[] imagenBytes;
    private final boolean soloImagen;
    private final boolean paginaEnBlanco;

    /**
     * Qué hace: Crea una sección del libro con su título, rango de posiciones, texto y datos opcionales de imagen.
     * Si el título o el texto llegan nulos, los reemplaza por cadenas vacías para evitar errores.
     * Qué necesita para funcionar: Recibe el título, inicioGlobal, finGlobal, texto, los bytes de la imagen
     * (imagenBytes, puede ser null) y los indicadores soloImagen y paginaEnBlanco.
     */
    public SeccionLibro(String titulo, int inicioGlobal, int finGlobal, String texto,
                        byte[] imagenBytes, boolean soloImagen, boolean paginaEnBlanco) {
        this.titulo = titulo != null ? titulo : "";
        this.inicioGlobal = inicioGlobal;
        this.finGlobal = finGlobal;
        this.texto = texto != null ? texto : "";
        this.imagenBytes = imagenBytes;
        this.soloImagen = soloImagen;
        this.paginaEnBlanco = paginaEnBlanco;
    }

    /**
     * Qué hace: Devuelve el título de la sección.
     * Qué necesita para funcionar: Usa el atributo interno titulo.
     */
    public String getTitulo() { return titulo; }

    /**
     * Qué hace: Devuelve la posición (carácter) donde inicia esta sección dentro del texto total del libro.
     * Qué necesita para funcionar: Usa el atributo interno inicioGlobal.
     */
    public int getInicioGlobal() { return inicioGlobal; }

    /**
     * Qué hace: Devuelve la posición (carácter) donde termina esta sección dentro del texto total del libro.
     * Qué necesita para funcionar: Usa el atributo interno finGlobal.
     */
    public int getFinGlobal() { return finGlobal; }

    /**
     * Qué hace: Devuelve el contenido de texto de esta sección.
     * Qué necesita para funcionar: Usa el atributo interno texto.
     */
    public String getTexto() { return texto; }

    /**
     * Qué hace: Devuelve los datos binarios (bytes) de la imagen de esta sección, si tiene una.
     * Qué necesita para funcionar: Usa el atributo interno imagenBytes.
     */
    public byte[] getImagenBytes() { return imagenBytes; }

    /**
     * Qué hace: Indica si esta sección está formada únicamente por una imagen (sin texto normal).
     * Qué necesita para funcionar: Usa el atributo interno soloImagen.
     */
    public boolean isSoloImagen() { return soloImagen; }

    /**
     * Qué hace: Indica si esta sección representa una página vacía o en blanco.
     * Qué necesita para funcionar: Usa el atributo interno paginaEnBlanco.
     */
    public boolean isPaginaEnBlanco() { return paginaEnBlanco; }
}