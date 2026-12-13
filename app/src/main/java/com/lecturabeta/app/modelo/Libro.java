package com.lecturabeta.app.modelo;

import java.util.UUID;

/**
 * Libro guardado en la biblioteca del teléfono.
 * Adaptado de tu clase Libro original (se conservaron los nombres de los campos).
 *
 * Uso de los campos de progreso:
 *  - PDF : paginaActual = página (desde 0), totalPaginas = total de páginas.
 *  - EPUB: paginaActual = capítulo (desde 0), totalPaginas = total de capítulos,
 *          desplazamiento = posición dentro del capítulo (0.0 a 1.0).
 */
public class Libro {

    private String id;
    private String titulo;
    private String autor;
    private TipoFormato formato;
    private String nombreOriginal;
    private String rutaCopiaLocal;
    private String rutaPortada;
    private int calificacion; // 0 a 5 estrellas
    private double progresoPorcentaje; // 0.0 a 100.0
    private int paginaActual;
    private int totalPaginas;
    private float desplazamiento;
    private double tamanoFuente = 16.0;
    private boolean favorito;
    private long fechaAgregado;
    private long ultimaLectura;

    public Libro() {
        this.id = UUID.randomUUID().toString();
        this.fechaAgregado = System.currentTimeMillis();
        this.ultimaLectura = this.fechaAgregado;
    }

    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTitulo() { return !vacio(titulo) ? titulo : "Sin título"; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public String getAutor() { return !vacio(autor) ? autor : "Autor desconocido"; }
    public void setAutor(String autor) { this.autor = autor; }

    public TipoFormato getFormato() { return formato; }
    public void setFormato(TipoFormato formato) { this.formato = formato; }

    public String getNombreOriginal() { return nombreOriginal; }
    public void setNombreOriginal(String nombreOriginal) { this.nombreOriginal = nombreOriginal; }

    public String getRutaCopiaLocal() { return rutaCopiaLocal; }
    public void setRutaCopiaLocal(String rutaCopiaLocal) { this.rutaCopiaLocal = rutaCopiaLocal; }

    public String getRutaPortada() { return rutaPortada; }
    public void setRutaPortada(String rutaPortada) { this.rutaPortada = rutaPortada; }

    public int getCalificacion() { return Math.max(0, Math.min(5, calificacion)); }
    public void setCalificacion(int calificacion) { this.calificacion = Math.max(0, Math.min(5, calificacion)); }

    public double getProgresoPorcentaje() { return Math.max(0.0, Math.min(100.0, progresoPorcentaje)); }
    public void setProgresoPorcentaje(double p) { this.progresoPorcentaje = Math.max(0.0, Math.min(100.0, p)); }

    public String getProgresoFormateado() {
        int pct = (int) Math.round(getProgresoPorcentaje());
        if (getProgresoPorcentaje() > 0 && pct == 0) {
            pct = 1;
        }
        return pct + "%";
    }

    public int getPaginaActual() { return Math.max(0, paginaActual); }
    public void setPaginaActual(int paginaActual) { this.paginaActual = Math.max(0, paginaActual); }

    public int getTotalPaginas() { return Math.max(0, totalPaginas); }
    public void setTotalPaginas(int totalPaginas) { this.totalPaginas = Math.max(0, totalPaginas); }

    public float getDesplazamiento() { return Math.max(0f, Math.min(1f, desplazamiento)); }
    public void setDesplazamiento(float d) { this.desplazamiento = Math.max(0f, Math.min(1f, d)); }

    public double getTamanoFuente() { return tamanoFuente >= 12.0 ? tamanoFuente : 16.0; }
    public void setTamanoFuente(double t) { this.tamanoFuente = Math.max(12.0, Math.min(28.0, t)); }

    public boolean isFavorito() { return favorito; }
    public void setFavorito(boolean favorito) { this.favorito = favorito; }

    public long getFechaAgregado() { return fechaAgregado; }
    public void setFechaAgregado(long f) { this.fechaAgregado = f; }

    public long getUltimaLectura() { return ultimaLectura; }
    public void setUltimaLectura(long u) { this.ultimaLectura = u; }
}
