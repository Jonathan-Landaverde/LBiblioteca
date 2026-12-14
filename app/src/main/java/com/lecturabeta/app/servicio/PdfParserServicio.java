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
 * Qué hace:
 * Servicio encargado de leer y mostrar archivos PDF en Android. Por un lado extrae metadatos y
 * texto fluido (para lectura paginada, subrayados y búsqueda) usando {@code pdfbox-android}, y por
 * otro lado dibuja (renderiza) páginas visuales del PDF en modo claro u oscuro usando {@link PdfRenderer}.
 *
 * Qué necesita para funcionar:
 * - Un archivo PDF válido ({@link File}) y el {@link Context} de Android.
 * - La librería externa {@code pdfbox-android} (inicializada con {@link PDFBoxResourceLoader}).
 * - La clase nativa {@link PdfRenderer} de Android para convertir páginas PDF en imágenes {@link Bitmap}.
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

    /**
     * Qué hace:
     * Inicializa los recursos internos de la librería {@code pdfbox-android} una sola vez durante
     * la vida de la app (es {@code synchronized} para que sea seguro si se llama desde varios hilos).
     *
     * Qué necesita para funcionar:
     * - {@code ctx}: contexto de Android para cargar los recursos internos de PDFBox.
     */
    public static synchronized void asegurarInit(Context ctx) {
        if (!pdfboxInicializado && ctx != null) {
            PDFBoxResourceLoader.init(ctx.getApplicationContext());
            pdfboxInicializado = true;
        }
    }

    /**
     * Qué hace:
     * Contenedor simple que agrupa los metadatos extraídos de un PDF: título, autor, cantidad total
     * de páginas y una imagen {@link Bitmap} de la primera página usada como portada.
     *
     * Qué necesita para funcionar:
     * Se rellena dentro de {@link #extraerMetadatos(Context, File, String)}.
     */
    public static class MetadatosPdf {
        public String titulo;
        public String autor;
        public int totalPaginas;
        public Bitmap portada;
    }

    /**
     * Qué hace:
     * Extrae el título, el autor, el número total de páginas y genera una miniatura de la primera
     * página del PDF para usarla como portada en la biblioteca.
     *
     * Qué necesita para funcionar:
     * - {@code ctx}: contexto de Android para inicializar PDFBox.
     * - {@code archivoPdf}: archivo PDF local.
     * - {@code nombreRespaldo}: título a usar si el PDF no trae metadatos de título.
     */
    public MetadatosPdf extraerMetadatos(Context ctx, File archivoPdf, String nombreRespaldo) throws IOException {
        asegurarInit(ctx);
        MetadatosPdf meta = new MetadatosPdf();

        // 1. Intenta leer título, autor y conteo de páginas usando PDFBox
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

        // 2. Abre el PDF con PdfRenderer nativo de Android para confirmar páginas y dibujar la página 0 como portada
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

    /**
     * Qué hace:
     * Recorre todas las páginas del PDF extrayendo su texto con PDFBox, lo limpia para formar párrafos
     * continuos y crea un marcador de capítulo ("Página 1", "Página 2", etc.) por cada página con texto.
     *
     * Qué necesita para funcionar:
     * - {@code ctx}: contexto de Android para inicializar PDFBox.
     * - {@code archivoPdf}: archivo PDF local del que se extraerá el texto.
     */
    public ContenidoLibro extraerContenido(Context ctx, File archivoPdf) throws IOException {
        asegurarInit(ctx);
        StringBuilder textoCompleto = new StringBuilder();
        List<Capitulo> capitulos = new ArrayList<>();
        int totalPaginas = 0;

        // Extrae el texto página por página ordenando las palabras según su posición visual en la hoja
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
            // Si PDFBox no pudo leer el PDF (por ejemplo, un PDF escaneado o dañado), al menos obtiene el total de páginas con PdfRenderer
            try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(archivoPdf, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(pfd)) {
                totalPaginas = renderer.getPageCount();
            }
        }

        boolean hayTexto = !textoCompleto.toString().trim().isEmpty();
        return new ContenidoLibro(textoCompleto.toString(), capitulos,
                Collections.emptyList(), totalPaginas, hayTexto);
    }

    /**
     * Qué hace:
     * Dibuja una página específica del PDF como una imagen {@link Bitmap} con el ancho solicitado.
     * Si el modo oscuro está activo, aplica un filtro de color que invierte suavemente el fondo blanco
     * a carbón oscuro y el texto negro a gris claro para lectura cómoda.
     *
     * Qué necesita para funcionar:
     * - {@code archivoPdf}: archivo PDF local.
     * - {@code indicePagina}: índice de página a dibujar (empezando en 0).
     * - {@code anchoDestino}: ancho en píxeles deseado para la imagen resultante.
     * - {@code modoOscuro}: {@code true} para aplicar el filtro de confort oscuro, {@code false} para dejarlo normal.
     */
    public Bitmap renderizarPagina(File archivoPdf, int indicePagina, int anchoDestino, boolean modoOscuro) throws IOException {
        try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(archivoPdf, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(pfd)) {
            if (indicePagina < 0 || indicePagina >= renderer.getPageCount()) {
                return null;
            }
            int w = Math.max(320, anchoDestino);
            Bitmap base;
            // Dibuja la página original sobre un lienzo blanco manteniendo su proporción alto/ancho
            try (PdfRenderer.Page pagina = renderer.openPage(indicePagina)) {
                int h = Math.max(1, Math.round(w * pagina.getHeight() / (float) pagina.getWidth()));
                base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                base.eraseColor(Color.WHITE);
                pagina.render(base, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            }
            if (!modoOscuro) {
                return base;
            }
            // En modo oscuro, copia la imagen aplicando MATRIZ_CONFORT_OSCURO y libera la imagen base de memoria
            Bitmap oscuro = Bitmap.createBitmap(base.getWidth(), base.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(oscuro);
            Paint paint = new Paint();
            paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(MATRIZ_CONFORT_OSCURO)));
            canvas.drawBitmap(base, 0, 0, paint);
            base.recycle();
            return oscuro;
        }
    }

    /**
     * Qué hace:
     * Limpia el texto crudo extraído de un PDF: une palabras partidas con guion al final del renglón,
     * elimina saltos de línea innecesarios dentro de una misma oración y reconstruye párrafos legibles.
     *
     * Qué necesita para funcionar:
     * - {@code crudo}: texto sin procesar obtenido por {@link PDFTextStripper}.
     */
    private String normalizarTextoPdf(String crudo) {
        if (crudo == null || crudo.trim().isEmpty()) {
            return "";
        }
        // Unifica saltos de línea y espacios duros, y junta palabras divididas con guion al final de línea (ej. "pala-\nbra")
        String texto = crudo.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ');
        texto = texto.replaceAll("([\\p{L}])-\n([\\p{L}])", "$1$2");

        String[] lineas = texto.split("\n");
        StringBuilder resultado = new StringBuilder();
        StringBuilder parrafo = new StringBuilder();

        // Une líneas seguidas en un solo párrafo; cierra el párrafo si encuentra una línea vacía
        // o una línea corta (< 55 caracteres) que termina en puntuación final (., !, ?, »)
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
