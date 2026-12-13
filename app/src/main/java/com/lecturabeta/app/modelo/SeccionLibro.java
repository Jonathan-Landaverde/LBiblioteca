package com.lecturabeta.app.modelo;

public class SeccionLibro {

    private final String titulo;
    private final int inicioGlobal;
    private final int finGlobal;
    private final String texto;
    private final byte[] imagenBytes;
    private final boolean soloImagen;
    private final boolean paginaEnBlanco;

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

    public String getTitulo() { return titulo; }
    public int getInicioGlobal() { return inicioGlobal; }
    public int getFinGlobal() { return finGlobal; }
    public String getTexto() { return texto; }
    public byte[] getImagenBytes() { return imagenBytes; }
    public boolean isSoloImagen() { return soloImagen; }
    public boolean isPaginaEnBlanco() { return paginaEnBlanco; }
}
