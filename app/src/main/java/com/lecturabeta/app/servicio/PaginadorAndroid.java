package com.lecturabeta.app.servicio;

import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import com.lecturabeta.app.modelo.ContenidoLibro;
import com.lecturabeta.app.modelo.ResultadoBusqueda;
import com.lecturabeta.app.modelo.SeccionLibro;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Qué hace:
 * Paginador nativo de Android basado en {@link StaticLayout}. Divide cada sección del libro en
 * páginas exactas del tamaño de la pantalla del teléfono, eliminando el scroll vertical infinito y
 * respetando portadas, portadillas y saltos de sección (produciendo ~340 páginas en Hooked tal como
 * en la versión de escritorio). También permite ubicar páginas por posición y buscar palabras.
 *
 * Qué necesita para funcionar:
 * - Un objeto {@link ContenidoLibro} con el texto y las secciones del libro.
 * - Un {@link TextPaint} con la tipografía y el tamaño de letra actuales del lector.
 * - Las medidas en píxeles del área visible de lectura (ancho, alto y reserva para cabecera).
 * - La clase nativa {@link StaticLayout} de Android para medir exactamente cuántas líneas caben.
 */
public class PaginadorAndroid {

    public static final float MULTIPLICADOR_INTERLINEADO = 1.32f;

    /**
     * Qué hace:
     * Representa una sola página ya calculada y lista para dibujarse en pantalla, con su número,
     * el fragmento de texto que contiene, su posición dentro del texto global y una posible imagen.
     *
     * Qué necesita para funcionar:
     * Los datos calculados por {@link PaginadorAndroid} al dividir el contenido del libro.
     */
    public static class PaginaPaginada {
        private final int indicePagina;
        private final int inicioGlobal;
        private final int finGlobal;
        private final String texto;
        private final byte[] imagenBytes;
        private final boolean soloImagen;
        private final boolean paginaEnBlanco;
        private final String tituloSeccion;
        private final String encabezadoNumero;
        private final String encabezadoSubtitulo;

        /**
         * Qué hace:
         * Crea una página paginada guardando su índice, sus posiciones globales, el texto visible,
         * su imagen opcional y las banderas que indican si es solo imagen o página en blanco.
         */
        public PaginaPaginada(int indicePagina, int inicioGlobal, int finGlobal, String texto,
                              byte[] imagenBytes, boolean soloImagen, boolean paginaEnBlanco,
                              String tituloSeccion) {
            this(indicePagina, inicioGlobal, finGlobal, texto, imagenBytes, soloImagen, paginaEnBlanco,
                    tituloSeccion, "", "");
        }

        /**
         * Qué hace:
         * Crea una página paginada incluyendo opcionalmente el encabezado editorial de inicio de capítulo
         * (número/título grande y nombre del capítulo) que se dibujará centrado encima del primer párrafo.
         */
        public PaginaPaginada(int indicePagina, int inicioGlobal, int finGlobal, String texto,
                              byte[] imagenBytes, boolean soloImagen, boolean paginaEnBlanco,
                              String tituloSeccion, String encabezadoNumero, String encabezadoSubtitulo) {
            this.indicePagina = indicePagina;
            this.inicioGlobal = inicioGlobal;
            this.finGlobal = finGlobal;
            this.texto = texto != null ? texto : "";
            this.imagenBytes = imagenBytes;
            this.soloImagen = soloImagen;
            this.paginaEnBlanco = paginaEnBlanco;
            this.tituloSeccion = tituloSeccion != null ? tituloSeccion : "";
            this.encabezadoNumero = encabezadoNumero != null ? encabezadoNumero : "";
            this.encabezadoSubtitulo = encabezadoSubtitulo != null ? encabezadoSubtitulo : "";
        }

        /** Qué hace: devuelve el índice (número) de esta página. Qué necesita: no recibe parámetros. */
        public int getIndicePagina() { return indicePagina; }
        /** Qué hace: devuelve la posición del primer carácter de esta página en el texto global. Qué necesita: no recibe parámetros. */
        public int getInicioGlobal() { return inicioGlobal; }
        /** Qué hace: devuelve la posición final de esta página en el texto global. Qué necesita: no recibe parámetros. */
        public int getFinGlobal() { return finGlobal; }
        /** Qué hace: devuelve el texto que se debe mostrar en esta página. Qué necesita: no recibe parámetros. */
        public String getTexto() { return texto; }
        /** Qué hace: devuelve los bytes de la imagen asociada a la página, si existe. Qué necesita: no recibe parámetros. */
        public byte[] getImagenBytes() { return imagenBytes; }
        /** Qué hace: indica si la página muestra únicamente una imagen sin texto. Qué necesita: no recibe parámetros. */
        public boolean isSoloImagen() { return soloImagen; }
        /** Qué hace: indica si la página está intencionalmente en blanco. Qué necesita: no recibe parámetros. */
        public boolean isPaginaEnBlanco() { return paginaEnBlanco; }
        /** Qué hace: devuelve el título de la sección o capítulo de esta página. Qué necesita: no recibe parámetros. */
        public String getTituloSeccion() { return tituloSeccion; }
        /** Qué hace: devuelve la línea principal del encabezado de capítulo (ej. "2" o "CAPÍTULO 18"). */
        public String getEncabezadoNumero() { return encabezadoNumero; }
        /** Qué hace: devuelve el nombre o subtítulo del capítulo (ej. "Josh" o "La manipuladora"). */
        public String getEncabezadoSubtitulo() { return encabezadoSubtitulo; }
        /** Qué hace: indica si esta página inicia un capítulo con encabezado visual centrado. */
        public boolean tieneEncabezadoCapitulo() {
            return !encabezadoNumero.isEmpty() || !encabezadoSubtitulo.isEmpty();
        }
    }

    /**
     * Qué hace:
     * Toma todo el contenido de un libro y lo convierte en una lista ordenada de {@link PaginaPaginada}
     * adaptadas al tamaño de pantalla y fuente actuales, respetando secciones de solo imagen, páginas
     * en blanco y cabeceras ilustradas.
     *
     * Qué necesita para funcionar:
     * - {@code contenido}: el {@link ContenidoLibro} extraído del EPUB o PDF.
     * - {@code paint}: el {@link TextPaint} con la fuente y tamaño de letra configurados.
     * - {@code anchoTextoPx} y {@code altoTextoPx}: ancho y alto disponibles en píxeles para el texto.
     * - {@code reservaCabeceraPx}: altura en píxeles que se descuenta en la primera página si lleva imagen arriba.
     */
    public List<PaginaPaginada> paginarContenido(ContenidoLibro contenido,
                                                 TextPaint paint,
                                                 int anchoTextoPx,
                                                 int altoTextoPx,
                                                 int reservaCabeceraPx) {
        List<PaginaPaginada> todas = new ArrayList<>();
        if (contenido == null) {
            todas.add(new PaginaPaginada(0, 0, 0, "", null, false, true, ""));
            return todas;
        }

        // Garantiza un tamaño mínimo seguro de 180 px para evitar errores de medición si la vista aún no mide bien
        int anchoSeguro = Math.max(180, anchoTextoPx);
        int altoSeguro = Math.max(180, altoTextoPx);
        List<SeccionLibro> secciones = contenido.getSecciones();

        // Si el libro no viene dividido en secciones (por ejemplo, un PDF), pagina todo el texto de corrido
        if (secciones == null || secciones.isEmpty()) {
            return paginarSegmento(contenido.getTextoCompleto(), 0, paint, anchoSeguro,
                    altoSeguro, altoSeguro, null, "", "", "", 0);
        }

        // Recorre cada sección del libro y decide si es solo imagen, página en blanco o texto paginable
        int indiceGlobal = 0;
        for (SeccionLibro sec : secciones) {
            if (sec.isSoloImagen() && sec.getImagenBytes() != null) {
                todas.add(new PaginaPaginada(
                        indiceGlobal++,
                        sec.getInicioGlobal(),
                        sec.getFinGlobal(),
                        "",
                        sec.getImagenBytes(),
                        true,
                        false,
                        sec.getTitulo(),
                        sec.getEncabezadoNumero(),
                        sec.getEncabezadoSubtitulo()
                ));
            } else if (sec.isPaginaEnBlanco()
                    || (sec.getTexto().isEmpty() && sec.getImagenBytes() == null && !sec.tieneEncabezadoCapitulo())) {
                todas.add(new PaginaPaginada(
                        indiceGlobal++,
                        sec.getInicioGlobal(),
                        sec.getFinGlobal(),
                        "",
                        null,
                        false,
                        true,
                        sec.getTitulo()
                ));
            } else {
                // Calcula la altura reservada arriba en la primera página (encabezado de capítulo y/o imagen)
                int reservaArriba = 0;
                if (sec.tieneEncabezadoCapitulo()) {
                    float tamBase = paint.getTextSize();
                    reservaArriba += Math.round(tamBase * (!sec.getEncabezadoSubtitulo().isEmpty() ? 6.2f : 4.2f));
                }
                if (sec.getImagenBytes() != null) {
                    reservaArriba += reservaCabeceraPx;
                }
                int altoPrimera = reservaArriba > 0
                        ? Math.max(140, altoSeguro - reservaArriba)
                        : altoSeguro;
                List<PaginaPaginada> sub = paginarSegmento(
                        sec.getTexto(),
                        sec.getInicioGlobal(),
                        paint,
                        anchoSeguro,
                        altoPrimera,
                        altoSeguro,
                        sec.getImagenBytes(),
                        sec.getTitulo(),
                        sec.getEncabezadoNumero(),
                        sec.getEncabezadoSubtitulo(),
                        indiceGlobal
                );
                todas.addAll(sub);
                indiceGlobal += sub.size();
            }
        }

        if (todas.isEmpty()) {
            todas.add(new PaginaPaginada(0, 0, 0, "", null, false, true, ""));
        }
        return todas;
    }

    /**
     * Qué hace:
     * Usa {@link StaticLayout} de Android para dividir un bloque largo de texto en páginas exactas,
     * midiendo línea por línea cuántas caben en el alto disponible sin cortar renglones a la mitad.
     *
     * Qué necesita para funcionar:
     * - {@code textoSegmento}: texto de la sección a dividir.
     * - {@code baseGlobalOffset}: posición donde empieza este texto dentro del libro completo.
     * - {@code paint}: {@link TextPaint} con la tipografía actual.
     * - {@code anchoPx}, {@code altoPrimeraPx} y {@code altoRestoPx}: dimensiones en píxeles.
     * - {@code imagenCabecera}, {@code tituloSeccion} e {@code indiceInicial}: datos adicionales de la sección.
     */
    private List<PaginaPaginada> paginarSegmento(String textoSegmento,
                                                 int baseGlobalOffset,
                                                 TextPaint paint,
                                                 int anchoPx,
                                                 int altoPrimeraPx,
                                                 int altoRestoPx,
                                                 byte[] imagenCabecera,
                                                 String tituloSeccion,
                                                 String encNumero,
                                                 String encSubtitulo,
                                                 int indiceInicial) {
        List<PaginaPaginada> paginas = new ArrayList<>();
        boolean tieneEnc = (encNumero != null && !encNumero.isEmpty())
                || (encSubtitulo != null && !encSubtitulo.isEmpty());
        if (textoSegmento == null || textoSegmento.isEmpty()) {
            paginas.add(new PaginaPaginada(indiceInicial, baseGlobalOffset, baseGlobalOffset, "",
                    imagenCabecera, imagenCabecera != null && !tieneEnc, imagenCabecera == null && !tieneEnc,
                    tituloSeccion, encNumero, encSubtitulo));
            return paginas;
        }

        // StaticLayout simula cómo se acomodaría todo el texto en el ancho dado y calcula la altura exacta de cada línea
        StaticLayout layout = StaticLayout.Builder
                .obtain(textoSegmento, 0, textoSegmento.length(), paint, anchoPx)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, MULTIPLICADOR_INTERLINEADO)
                .setIncludePad(false)
                .build();

        int totalLineas = layout.getLineCount();
        int lineaInicio = 0;
        int indice = indiceInicial;

        // Agrupa líneas consecutivas en cada página mientras la altura acumulada no supere altoMax
        while (lineaInicio < totalLineas) {
            boolean esPrimera = (indice == indiceInicial);
            int altoMax = esPrimera ? altoPrimeraPx : altoRestoPx;
            int topBase = layout.getLineTop(lineaInicio);
            int lineaFin = lineaInicio;

            // Avanza línea por línea comprobando si la siguiente línea todavía cabe dentro del alto de la página
            while (lineaFin + 1 < totalLineas) {
                int bottomSig = layout.getLineBottom(lineaFin + 1);
                if (bottomSig - topBase <= altoMax) {
                    lineaFin++;
                } else {
                    break;
                }
            }

            // Convierte el rango de líneas [lineaInicio..lineaFin] en índices de caracteres del texto
            int charIni = layout.getLineStart(lineaInicio);
            int charFin = layout.getLineEnd(lineaFin);

            // Omitir espacios/saltos iniciales sobrantes al comienzo de página
            while (charIni < charFin && (textoSegmento.charAt(charIni) == '\n' || textoSegmento.charAt(charIni) == ' ')) {
                charIni++;
            }
            // Recortar saltos de línea finales para no empujar el pie de página
            int finVisible = charFin;
            while (finVisible > charIni && textoSegmento.charAt(finVisible - 1) == '\n') {
                finVisible--;
            }

            if (finVisible > charIni || (esPrimera && (imagenCabecera != null || tieneEnc))) {
                String frag = textoSegmento.substring(charIni, finVisible);
                paginas.add(new PaginaPaginada(
                        indice++,
                        baseGlobalOffset + charIni,
                        baseGlobalOffset + finVisible,
                        frag,
                        esPrimera ? imagenCabecera : null,
                        false,
                        false,
                        tituloSeccion,
                        esPrimera ? encNumero : "",
                        esPrimera ? encSubtitulo : ""
                ));
            }
            lineaInicio = lineaFin + 1;
        }

        if (paginas.isEmpty()) {
            paginas.add(new PaginaPaginada(indiceInicial, baseGlobalOffset,
                    baseGlobalOffset + textoSegmento.length(), textoSegmento,
                    imagenCabecera, false, false, tituloSeccion, encNumero, encSubtitulo));
        }
        return paginas;
    }

    /**
     * Qué hace:
     * Dado un desplazamiento de carácter en el texto global del libro (por ejemplo, al saltar a un
     * capítulo, subrayado o resultado de búsqueda), encuentra en qué número de página cayó.
     *
     * Qué necesita para funcionar:
     * - {@code paginas}: lista de páginas generadas por {@link #paginarContenido}.
     * - {@code posicionGlobal}: índice del carácter buscado dentro del texto completo del libro.
     */
    public int encontrarIndicePagina(List<PaginaPaginada> paginas, int posicionGlobal) {
        if (paginas == null || paginas.isEmpty()) {
            return 0;
        }
        // Primero busca entre páginas que realmente tienen texto (ignorando imágenes y páginas en blanco)
        for (int i = 0; i < paginas.size(); i++) {
            PaginaPaginada p = paginas.get(i);
            if (!p.isSoloImagen() && !p.isPaginaEnBlanco() && posicionGlobal <= p.getFinGlobal()) {
                return i;
            }
        }
        // Si no coincidió ninguna página con texto, busca en cualquier página
        for (int i = 0; i < paginas.size(); i++) {
            if (posicionGlobal <= paginas.get(i).getFinGlobal()) {
                return i;
            }
        }
        return paginas.size() - 1;
    }

    /**
     * Qué hace:
     * Busca una palabra o frase en todo el texto del libro sin distinguir mayúsculas ni minúsculas,
     * y devuelve hasta 250 coincidencias con un pequeño fragmento de contexto, el capítulo y el porcentaje.
     *
     * Qué necesita para funcionar:
     * - {@code contenido}: el {@link ContenidoLibro} donde se hará la búsqueda.
     * - {@code consulta}: el texto que escribió el usuario para buscar.
     */
    public List<ResultadoBusqueda> buscarEnContenido(ContenidoLibro contenido, String consulta) {
        List<ResultadoBusqueda> resultados = new ArrayList<>();
        if (contenido == null || consulta == null || consulta.trim().isEmpty()) {
            return resultados;
        }
        String texto = contenido.getTextoCompleto();
        String textoLower = texto.toLowerCase(Locale.ROOT);
        String queryLower = consulta.trim().toLowerCase(Locale.ROOT);

        // Recorre todas las apariciones de la consulta y recorta 42 caracteres antes y 58 después como vista previa
        int idx = 0;
        int totalLen = Math.max(1, texto.length());
        while ((idx = textoLower.indexOf(queryLower, idx)) >= 0) {
            int fin = idx + queryLower.length();
            int ctxIni = Math.max(0, idx - 42);
            int ctxFin = Math.min(texto.length(), fin + 58);
            String frag = texto.substring(ctxIni, ctxFin).replace('\n', ' ').trim();
            if (ctxIni > 0) {
                frag = "..." + frag;
            }
            if (ctxFin < texto.length()) {
                frag = frag + "...";
            }
            String cap = contenido.obtenerCapituloEnPosicion(idx);
            double pct = (idx * 100.0) / totalLen;
            resultados.add(new ResultadoBusqueda(idx, fin, frag, cap, pct));
            idx = fin;
            if (resultados.size() >= 250) {
                break;
            }
        }
        return resultados;
    }
}
