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
 * Paginador nativo de Android basado en {@link StaticLayout}.
 * Divide cada sección del libro en páginas exactas del tamaño de la pantalla del teléfono,
 * eliminando el scroll vertical infinito y respetando portadas, portadillas y saltos de sección
 * (produciendo ~340 páginas en Hooked tal como en la versión de escritorio).
 */
public class PaginadorAndroid {

    public static final float MULTIPLICADOR_INTERLINEADO = 1.32f;

    public static class PaginaPaginada {
        private final int indicePagina;
        private final int inicioGlobal;
        private final int finGlobal;
        private final String texto;
        private final byte[] imagenBytes;
        private final boolean soloImagen;
        private final boolean paginaEnBlanco;
        private final String tituloSeccion;

        public PaginaPaginada(int indicePagina, int inicioGlobal, int finGlobal, String texto,
                              byte[] imagenBytes, boolean soloImagen, boolean paginaEnBlanco,
                              String tituloSeccion) {
            this.indicePagina = indicePagina;
            this.inicioGlobal = inicioGlobal;
            this.finGlobal = finGlobal;
            this.texto = texto != null ? texto : "";
            this.imagenBytes = imagenBytes;
            this.soloImagen = soloImagen;
            this.paginaEnBlanco = paginaEnBlanco;
            this.tituloSeccion = tituloSeccion != null ? tituloSeccion : "";
        }

        public int getIndicePagina() { return indicePagina; }
        public int getInicioGlobal() { return inicioGlobal; }
        public int getFinGlobal() { return finGlobal; }
        public String getTexto() { return texto; }
        public byte[] getImagenBytes() { return imagenBytes; }
        public boolean isSoloImagen() { return soloImagen; }
        public boolean isPaginaEnBlanco() { return paginaEnBlanco; }
        public String getTituloSeccion() { return tituloSeccion; }
    }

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

        int anchoSeguro = Math.max(180, anchoTextoPx);
        int altoSeguro = Math.max(180, altoTextoPx);
        List<SeccionLibro> secciones = contenido.getSecciones();

        if (secciones == null || secciones.isEmpty()) {
            return paginarSegmento(contenido.getTextoCompleto(), 0, paint, anchoSeguro,
                    altoSeguro, altoSeguro, null, "", 0);
        }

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
                        sec.getTitulo()
                ));
            } else if (sec.isPaginaEnBlanco() || (sec.getTexto().isEmpty() && sec.getImagenBytes() == null)) {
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
                int altoPrimera = sec.getImagenBytes() != null
                        ? Math.max(140, altoSeguro - reservaCabeceraPx)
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

    private List<PaginaPaginada> paginarSegmento(String textoSegmento,
                                                 int baseGlobalOffset,
                                                 TextPaint paint,
                                                 int anchoPx,
                                                 int altoPrimeraPx,
                                                 int altoRestoPx,
                                                 byte[] imagenCabecera,
                                                 String tituloSeccion,
                                                 int indiceInicial) {
        List<PaginaPaginada> paginas = new ArrayList<>();
        if (textoSegmento == null || textoSegmento.isEmpty()) {
            paginas.add(new PaginaPaginada(indiceInicial, baseGlobalOffset, baseGlobalOffset, "",
                    imagenCabecera, imagenCabecera != null, imagenCabecera == null, tituloSeccion));
            return paginas;
        }

        StaticLayout layout = StaticLayout.Builder
                .obtain(textoSegmento, 0, textoSegmento.length(), paint, anchoPx)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, MULTIPLICADOR_INTERLINEADO)
                .setIncludePad(false)
                .build();

        int totalLineas = layout.getLineCount();
        int lineaInicio = 0;
        int indice = indiceInicial;

        while (lineaInicio < totalLineas) {
            boolean esPrimera = (indice == indiceInicial);
            int altoMax = esPrimera ? altoPrimeraPx : altoRestoPx;
            int topBase = layout.getLineTop(lineaInicio);
            int lineaFin = lineaInicio;

            while (lineaFin + 1 < totalLineas) {
                int bottomSig = layout.getLineBottom(lineaFin + 1);
                if (bottomSig - topBase <= altoMax) {
                    lineaFin++;
                } else {
                    break;
                }
            }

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

            if (finVisible > charIni || (esPrimera && imagenCabecera != null)) {
                String frag = textoSegmento.substring(charIni, finVisible);
                paginas.add(new PaginaPaginada(
                        indice++,
                        baseGlobalOffset + charIni,
                        baseGlobalOffset + finVisible,
                        frag,
                        esPrimera ? imagenCabecera : null,
                        false,
                        false,
                        tituloSeccion
                ));
            }
            lineaInicio = lineaFin + 1;
        }

        if (paginas.isEmpty()) {
            paginas.add(new PaginaPaginada(indiceInicial, baseGlobalOffset,
                    baseGlobalOffset + textoSegmento.length(), textoSegmento,
                    imagenCabecera, false, false, tituloSeccion));
        }
        return paginas;
    }

    public int encontrarIndicePagina(List<PaginaPaginada> paginas, int posicionGlobal) {
        if (paginas == null || paginas.isEmpty()) {
            return 0;
        }
        for (int i = 0; i < paginas.size(); i++) {
            PaginaPaginada p = paginas.get(i);
            if (!p.isSoloImagen() && !p.isPaginaEnBlanco() && posicionGlobal <= p.getFinGlobal()) {
                return i;
            }
        }
        for (int i = 0; i < paginas.size(); i++) {
            if (posicionGlobal <= paginas.get(i).getFinGlobal()) {
                return i;
            }
        }
        return paginas.size() - 1;
    }

    public List<ResultadoBusqueda> buscarEnContenido(ContenidoLibro contenido, String consulta) {
        List<ResultadoBusqueda> resultados = new ArrayList<>();
        if (contenido == null || consulta == null || consulta.trim().isEmpty()) {
            return resultados;
        }
        String texto = contenido.getTextoCompleto();
        String textoLower = texto.toLowerCase(Locale.ROOT);
        String queryLower = consulta.trim().toLowerCase(Locale.ROOT);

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
