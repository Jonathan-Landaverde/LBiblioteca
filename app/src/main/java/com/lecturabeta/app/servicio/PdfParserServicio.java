package com.lecturabeta.app.servicio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import com.lecturabeta.app.modelo.Capitulo;
import com.lecturabeta.app.modelo.ContenidoLibro;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Servicio PDF para Android: extrae texto fluido con pdfbox-android para lectura paginada
 * con subrayados/búsqueda, y renderiza páginas visuales en modo oscuro o claro con PdfRenderer.
 */
public class PdfParserServicio {

    private static boolean pdfboxInicializado = false;

    // Matriz que transforma blanco (255) en carbón oscuro (#121418 = 18,20,24)
    // y negro (0) en blanco suave (#DCE0E8 = 220,224,232)
    private static final float[] MATRIZ_CONFORT_OSCURO = {
            -202f / 255f, 0, 0, 0, 220f,
            0, -204f / 255f, 0, 0, 224f,
            0, 0, -208f / 255f, 0, 232f,
            0, 0, 0, 1f, 0
    };

    public static synchronized void asegurarInit(Context ctx) {
        if (!pdfboxInicializado && ctx != null) {
            PDFBoxResourceLoader.init(ctx.getApplicationContext());
            pdfboxInicializado = true;
        }
    }

    public static class MetadatosPdf {
        public String titulo;
        public String autor;
        public int totalPaginas;
        public Bitmap portada;
    }

    public MetadatosPdf extraerMetadatos(Context ctx, File archivoPdf, String nombreRespaldo) throws IOException {
        asegurarInit(ctx);
        MetadatosPdf meta = new MetadatosPdf();

        try (PDDocument doc = PDDocument.load(archivoPdf)) {
            PDDocumentInformation info = doc.getDocumentInformation();
            String t = info != null ? info.getTitle() : null;
            String a = info != null ? info.getAuthor() : null;
            meta.titulo = (t != null && !t.trim().isEmpty()) ? t.trim() : nombreRespaldo;
            meta.autor = (a != null && !a.trim().isEmpty()) ? a.trim() : "Autor desconocido";
            meta.totalPaginas = doc.getNumberOfPages();
        } catch (Exception ignorada) {
            meta.titulo = nombreRespaldo;
            meta.autor = "Autor desconocido";
        }

        try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(archivoPdf, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(pfd)) {
            if (renderer.getPageCount() <= 0) {
                throw new IOException("El PDF no tiene páginas.");
            }
            meta.totalPaginas = renderer.getPageCount();
            try (PdfRenderer.Page page = renderer.openPage(0)) {
                int w = PortadaServicio.ANCHO;
                int h = Math.max(1, Math.round(w * page.getHeight() / (float) page.getWidth()));
                Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                bmp.eraseColor(Color.WHITE);
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                meta.portada = bmp;
            }
        }
        return meta;
    }

    public ContenidoLibro extraerContenido(Context ctx, File archivoPdf) throws IOException {
        asegurarInit(ctx);
        StringBuilder textoCompleto = new StringBuilder();
        List<Capitulo> capitulos = new ArrayList<>();
        int totalPaginas = 0;

        try (PDDocument doc = PDDocument.load(archivoPdf)) {
            totalPaginas = doc.getNumberOfPages();
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);

            for (int i = 1; i <= totalPaginas; i++) {
                stripper.setStartPage(i);
                stripper.setEndPage(i);
                String crudo = stripper.getText(doc);
                String limpio = normalizarTextoPdf(crudo);
                if (!limpio.trim().isEmpty()) {
                    if (textoCompleto.length() > 0) {
                        textoCompleto.append("\n\n");
                    }
                    int ini = textoCompleto.length();
                    textoCompleto.append(limpio);
                    int fin = textoCompleto.length();
                    capitulos.add(new Capitulo("Página " + i, ini, fin));
                }
            }
        } catch (Exception ex) {
            try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(archivoPdf, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(pfd)) {
                totalPaginas = renderer.getPageCount();
            }
        }

        boolean hayTexto = !textoCompleto.toString().trim().isEmpty();
        return new ContenidoLibro(textoCompleto.toString(), capitulos,
                Collections.emptyList(), totalPaginas, hayTexto);
    }

    public Bitmap renderizarPagina(File archivoPdf, int indicePagina, int anchoDestino, boolean modoOscuro) throws IOException {
        try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(archivoPdf, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(pfd)) {
            if (indicePagina < 0 || indicePagina >= renderer.getPageCount()) {
                return null;
            }
            int w = Math.max(320, anchoDestino);
            Bitmap base;
            try (PdfRenderer.Page pagina = renderer.openPage(indicePagina)) {
                int h = Math.max(1, Math.round(w * pagina.getHeight() / (float) pagina.getWidth()));
                base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                base.eraseColor(Color.WHITE);
                pagina.render(base, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            }
            if (!modoOscuro) {
                return base;
            }
            Bitmap oscuro = Bitmap.createBitmap(base.getWidth(), base.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(oscuro);
            Paint paint = new Paint();
            paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(MATRIZ_CONFORT_OSCURO)));
            canvas.drawBitmap(base, 0, 0, paint);
            base.recycle();
            return oscuro;
        }
    }

    private String normalizarTextoPdf(String crudo) {
        if (crudo == null || crudo.trim().isEmpty()) {
            return "";
        }
        String texto = crudo.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ');
        texto = texto.replaceAll("([\\p{L}])-\n([\\p{L}])", "$1$2");

        String[] lineas = texto.split("\n");
        StringBuilder resultado = new StringBuilder();
        StringBuilder parrafo = new StringBuilder();

        for (String linea : lineas) {
            String limpia = linea.trim().replaceAll("\\s+", " ");
            if (limpia.isEmpty()) {
                if (parrafo.length() > 0) {
                    if (resultado.length() > 0) {
                        resultado.append("\n\n");
                    }
                    resultado.append(parrafo);
                    parrafo.setLength(0);
                }
            } else {
                if (parrafo.length() > 0) {
                    parrafo.append(' ');
                }
                parrafo.append(limpia);
                if ((limpia.endsWith(".") || limpia.endsWith("!") || limpia.endsWith("?") || limpia.endsWith("»"))
                        && limpia.length() < 55) {
                    if (resultado.length() > 0) {
                        resultado.append("\n\n");
                    }
                    resultado.append(parrafo);
                    parrafo.setLength(0);
                }
            }
        }
        if (parrafo.length() > 0) {
            if (resultado.length() > 0) {
                resultado.append("\n\n");
            }
            resultado.append(parrafo);
        }
        return resultado.toString();
    }
}
