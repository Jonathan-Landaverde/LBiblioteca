package com.lecturabeta.app.modelo;

import java.util.UUID;

/**
 * Representa un libro guardado en la biblioteca del teléfono (compatible 100 % con biblioteca.json
 * existente y con todos los campos de la versión de escritorio).
 * Sirve para almacenar toda la información del libro: título, autor, formato, rutas de archivos,
 * progreso de lectura, calificación, favoritos y ajustes propios de lectura.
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

    /**
     * Qué hace: Crea un libro nuevo con un identificador único automático y registra
     * la fecha y hora actuales tanto como fecha de agregado como de última lectura.
     * Qué necesita para funcionar: No recibe parámetros; usa UUID para crear el id
     * y System.currentTimeMillis() para obtener la hora actual.
     */
    public Libro() {
        this.id = UUID.randomUUID().toString();
        this.fechaAgregado = System.currentTimeMillis();
        this.ultimaLectura = this.fechaAgregado;
    }

    /**
     * Qué hace: Método auxiliar interno que comprueba si un texto está vacío o es nulo.
     * Qué necesita para funcionar: Recibe el texto s a evaluar.
     */
    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }

    /**
     * Qué hace: Devuelve el identificador único del libro.
     * Qué necesita para funcionar: Usa el atributo interno id.
     */
    public String getId() { return id; }

    /**
     * Qué hace: Asigna el identificador único del libro.
     * Qué necesita para funcionar: Recibe el texto id.
     */
    public void setId(String id) { this.id = id; }

    /**
     * Qué hace: Devuelve el título del libro, o "Sin título" si está vacío o nulo.
     * Qué necesita para funcionar: Usa el atributo titulo y el método auxiliar vacio().
     */
    public String getTitulo() { return !vacio(titulo) ? titulo : "Sin título"; }

    /**
     * Qué hace: Cambia el título del libro.
     * Qué necesita para funcionar: Recibe el texto titulo.
     */
    public void setTitulo(String titulo) { this.titulo = titulo; }

    /**
     * Qué hace: Devuelve el nombre del autor, o "Autor desconocido" si está vacío o nulo.
     * Qué necesita para funcionar: Usa el atributo autor y el método auxiliar vacio().
     */
    public String getAutor() { return !vacio(autor) ? autor : "Autor desconocido"; }

    /**
     * Qué hace: Cambia el nombre del autor del libro.
     * Qué necesita para funcionar: Recibe el texto autor.
     */
    public void setAutor(String autor) { this.autor = autor; }

    /**
     * Qué hace: Devuelve el formato del archivo del libro (EPUB o PDF).
     * Qué necesita para funcionar: Usa el atributo interno formato (enum TipoFormato).
     */
    public TipoFormato getFormato() { return formato; }

    /**
     * Qué hace: Asigna el formato del libro (EPUB o PDF).
     * Qué necesita para funcionar: Recibe un valor de TipoFormato.
     */
    public void setFormato(TipoFormato formato) { this.formato = formato; }

    /**
     * Qué hace: Devuelve el nombre original del archivo con el que fue importado el libro.
     * Qué necesita para funcionar: Usa el atributo interno nombreOriginal.
     */
    public String getNombreOriginal() { return nombreOriginal; }

    /**
     * Qué hace: Guarda el nombre original del archivo importado.
     * Qué necesita para funcionar: Recibe el texto nombreOriginal.
     */
    public void setNombreOriginal(String nombreOriginal) { this.nombreOriginal = nombreOriginal; }

    /**
     * Qué hace: Devuelve la ruta en el dispositivo donde está guardada la copia interna del libro.
     * Qué necesita para funcionar: Usa el atributo interno rutaCopiaLocal.
     */
    public String getRutaCopiaLocal() { return rutaCopiaLocal; }

    /**
     * Qué hace: Guarda la ruta del archivo del libro copiado en la carpeta privada de la app.
     * Qué necesita para funcionar: Recibe el texto rutaCopiaLocal.
     */
    public void setRutaCopiaLocal(String rutaCopiaLocal) { this.rutaCopiaLocal = rutaCopiaLocal; }

    /**
     * Qué hace: Devuelve la ruta del archivo de imagen usado como portada del libro.
     * Qué necesita para funcionar: Usa el atributo interno rutaPortada.
     */
    public String getRutaPortada() { return rutaPortada; }

    /**
     * Qué hace: Guarda la ruta de la imagen de portada del libro.
     * Qué necesita para funcionar: Recibe el texto rutaPortada.
     */
    public void setRutaPortada(String rutaPortada) { this.rutaPortada = rutaPortada; }

    /**
     * Qué hace: Devuelve la calificación en estrellas del libro, asegurando que siempre esté entre 0 y 5.
     * Qué necesita para funcionar: Usa el atributo interno calificacion y Math.max/Math.min.
     */
    public int getCalificacion() { return Math.max(0, Math.min(5, calificacion)); }

    /**
     * Qué hace: Guarda la calificación del libro limitándola al rango válido de 0 a 5 estrellas.
     * Qué necesita para funcionar: Recibe el número entero calificacion.
     */
    public void setCalificacion(int calificacion) { this.calificacion = Math.max(0, Math.min(5, calificacion)); }

    /**
     * Qué hace: Devuelve el porcentaje de avance de lectura, garantizando que esté entre 0.0 y 100.0.
     * Qué necesita para funcionar: Usa el atributo interno progresoPorcentaje.
     */
    public double getProgresoPorcentaje() { return Math.max(0.0, Math.min(100.0, progresoPorcentaje)); }

    /**
     * Qué hace: Guarda el porcentaje de avance de lectura limitándolo entre 0.0 y 100.0.
     * Qué necesita para funcionar: Recibe el número decimal p.
     */
    public void setProgresoPorcentaje(double p) { this.progresoPorcentaje = Math.max(0.0, Math.min(100.0, p)); }

    /**
     * Qué hace: Convierte el progreso de lectura a un texto listo para mostrar (por ejemplo "45%").
     * Si el usuario ya avanzó un poco (más de 0%) pero el redondeo da 0, muestra "1%" para que se note el avance.
     * Qué necesita para funcionar: Usa getProgresoPorcentaje() y Math.round().
     */
    public String getProgresoFormateado() {
        int pct = (int) Math.round(getProgresoPorcentaje());
        // Evita mostrar "0%" cuando el usuario ya empezó a leer el libro.
        if (getProgresoPorcentaje() > 0 && pct == 0) {
            pct = 1;
        }
        return pct + "%";
    }

    /**
     * Qué hace: Devuelve la posición exacta (carácter) donde el usuario dejó la lectura (nunca menor que 0).
     * Qué necesita para funcionar: Usa el atributo interno posicionGlobal.
     */
    public int getPosicionGlobal() { return Math.max(0, posicionGlobal); }

    /**
     * Qué hace: Guarda la posición exacta de lectura asegurándose de que no sea negativa.
     * Qué necesita para funcionar: Recibe el número entero pos.
     */
    public void setPosicionGlobal(int pos) { this.posicionGlobal = Math.max(0, pos); }

    /**
     * Qué hace: Devuelve el número de página actual donde está leyendo el usuario (mínimo 0).
     * Qué necesita para funcionar: Usa el atributo interno paginaActual.
     */
    public int getPaginaActual() { return Math.max(0, paginaActual); }

    /**
     * Qué hace: Guarda la página actual del libro asegurándose de que no sea negativa.
     * Qué necesita para funcionar: Recibe el número entero paginaActual.
     */
    public void setPaginaActual(int paginaActual) { this.paginaActual = Math.max(0, paginaActual); }

    /**
     * Qué hace: Devuelve el número total de páginas calculadas para el libro (mínimo 0).
     * Qué necesita para funcionar: Usa el atributo interno totalPaginas.
     */
    public int getTotalPaginas() { return Math.max(0, totalPaginas); }

    /**
     * Qué hace: Guarda el total de páginas del libro asegurándose de que no sea negativo.
     * Qué necesita para funcionar: Recibe el número entero totalPaginas.
     */
    public void setTotalPaginas(int totalPaginas) { this.totalPaginas = Math.max(0, totalPaginas); }

    /**
     * Qué hace: Devuelve el nivel de desplazamiento vertical (scroll) dentro de la página o documento,
     * limitado siempre entre 0 (inicio) y 1 (final).
     * Qué necesita para funcionar: Usa el atributo interno desplazamiento.
     */
    public float getDesplazamiento() { return Math.max(0f, Math.min(1f, desplazamiento)); }

    /**
     * Qué hace: Guarda el desplazamiento vertical limitándolo al rango de 0.0 a 1.0.
     * Qué necesita para funcionar: Recibe el número decimal d.
     */
    public void setDesplazamiento(float d) { this.desplazamiento = Math.max(0f, Math.min(1f, d)); }

    /**
     * Qué hace: Devuelve el tamaño de letra configurado para este libro.
     * Si el valor guardado es menor a 12, devuelve 16.0 como tamaño seguro por defecto.
     * Qué necesita para funcionar: Usa el atributo interno tamanoFuente.
     */
    public double getTamanoFuente() { return tamanoFuente >= 12.0 ? tamanoFuente : 16.0; }

    /**
     * Qué hace: Guarda el tamaño de letra para este libro limitándolo entre 12.0 y 28.0 puntos.
     * Qué necesita para funcionar: Recibe el número decimal t.
     */
    public void setTamanoFuente(double t) { this.tamanoFuente = Math.max(12.0, Math.min(28.0, t)); }

    /**
     * Qué hace: Indica si el libro PDF se debe mostrar en su diseño original (como páginas visuales)
     * en lugar de texto fluido extraído.
     * Qué necesita para funcionar: Usa el atributo interno modoPdfOriginal.
     */
    public boolean isModoPdfOriginal() { return modoPdfOriginal; }

    /**
     * Qué hace: Activa o desactiva el modo de visualización PDF original para este libro.
     * Qué necesita para funcionar: Recibe el valor booleano m.
     */
    public void setModoPdfOriginal(boolean m) { this.modoPdfOriginal = m; }

    /**
     * Qué hace: Indica si el usuario marcó este libro como favorito.
     * Qué necesita para funcionar: Usa el atributo interno favorito.
     */
    public boolean isFavorito() { return favorito; }

    /**
     * Qué hace: Marca o desmarca este libro como favorito.
     * Qué necesita para funcionar: Recibe el valor booleano favorito.
     */
    public void setFavorito(boolean favorito) { this.favorito = favorito; }

    /**
     * Qué hace: Indica si el progreso de este libro ya fue convertido al nuevo sistema de paginación.
     * Qué necesita para funcionar: Usa el atributo interno migradoPaginacion.
     */
    public boolean isMigradoPaginacion() { return migradoPaginacion; }

    /**
     * Qué hace: Guarda si el libro ya pasó por la migración de paginación.
     * Qué necesita para funcionar: Recibe el valor booleano migradoPaginacion.
     */
    public void setMigradoPaginacion(boolean migradoPaginacion) { this.migradoPaginacion = migradoPaginacion; }

    /**
     * Qué hace: Devuelve la fecha y hora en que el libro se agregó a la biblioteca (en milisegundos).
     * Qué necesita para funcionar: Usa el atributo interno fechaAgregado.
     */
    public long getFechaAgregado() { return fechaAgregado; }

    /**
     * Qué hace: Cambia la fecha en que se agregó el libro.
     * Qué necesita para funcionar: Recibe el número largo f en milisegundos.
     */
    public void setFechaAgregado(long f) { this.fechaAgregado = f; }

    /**
     * Qué hace: Devuelve la fecha y hora de la última vez que se abrió o leyó el libro (en milisegundos).
     * Qué necesita para funcionar: Usa el atributo interno ultimaLectura.
     */
    public long getUltimaLectura() { return ultimaLectura; }

    /**
     * Qué hace: Actualiza la fecha de última lectura del libro.
     * Qué necesita para funcionar: Recibe el número largo u en milisegundos.
     */
    public void setUltimaLectura(long u) { this.ultimaLectura = u; }
}