package com.lecturabeta.app.modelo;

import java.util.UUID;

/**
 * Libro guardado en la biblioteca del teléfono (compatible 100 % con biblioteca.json existente
 * y con todos los campos de la versión de escritorio).
 */
public class Libro {

    private String id;
    private String titulo;
    private String autor;
    private TipoFormato formato;
    private String nombreOriginal;
    private String rutaCopiaLocal;
    private String rutaPortada;
    private int calificacion;
    private double progresoPorcentaje;
    private int posicionGlobal;
    private int paginaActual;
    private int totalPaginas;
    private float desplazamiento;
    private double tamanoFuente = 16.0;
    private boolean modoPdfOriginal;
    private boolean favorito;
    private boolean migradoPaginacion;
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

    public int getPosicionGlobal() { return Math.max(0, posicionGlobal); }
    public void setPosicionGlobal(int pos) { this.posicionGlobal = Math.max(0, pos); }

    public int getPaginaActual() { return Math.max(0, paginaActual); }
    public void setPaginaActual(int paginaActual) { this.paginaActual = Math.max(0, paginaActual); }

    public int getTotalPaginas() { return Math.max(0, totalPaginas); }
    public void setTotalPaginas(int totalPaginas) { this.totalPaginas = Math.max(0, totalPaginas); }

    public float getDesplazamiento() { return Math.max(0f, Math.min(1f, desplazamiento)); }
    public void setDesplazamiento(float d) { this.desplazamiento = Math.max(0f, Math.min(1f, d)); }

    public double getTamanoFuente() { return tamanoFuente >= 12.0 ? tamanoFuente : 16.0; }
    public void setTamanoFuente(double t) { this.tamanoFuente = Math.max(12.0, Math.min(28.0, t)); }

    public boolean isModoPdfOriginal() { return modoPdfOriginal; }
    public void setModoPdfOriginal(boolean m) { this.modoPdfOriginal = m; }

    public boolean isFavorito() { return favorito; }
    public void setFavorito(boolean favorito) { this.favorito = favorito; }

    public boolean isMigradoPaginacion() { return migradoPaginacion; }
    public void setMigradoPaginacion(boolean migradoPaginacion) { this.migradoPaginacion = migradoPaginacion; }

    public long getFechaAgregado() { return fechaAgregado; }
    public void setFechaAgregado(long f) { this.fechaAgregado = f; }

    public long getUltimaLectura() { return ultimaLectura; }
    public void setUltimaLectura(long u) { this.ultimaLectura = u; }
}
