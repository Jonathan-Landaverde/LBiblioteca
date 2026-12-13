package com.lecturabeta.app.servicio;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.lecturabeta.app.datos.Almacenamiento;
import com.lecturabeta.app.datos.BibliotecaRepositorio;
import com.lecturabeta.app.modelo.Libro;
import com.lecturabeta.app.modelo.TipoFormato;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Copia los archivos elegidos al almacenamiento interno de la app, extrae metadatos y portada
 * y los guarda en {@link BibliotecaRepositorio}.
 */
public final class ImportadorLibros {

    public static final class Resultado {
        public int agregados;
        public final List<String> errores = new ArrayList<>();
    }

    private ImportadorLibros() {
    }

    public static Resultado importar(Context ctx, List<Uri> uris) {
        Resultado r = new Resultado();
        BibliotecaRepositorio repo = BibliotecaRepositorio.obtener(ctx);
        EpubParserServicio epubParser = new EpubParserServicio();
        PdfParserServicio pdfParser = new PdfParserServicio();

        for (Uri uri : uris) {
            String nombre = nombreDe(ctx, uri);
            File destino = null;
            try {
                TipoFormato fmt = detectarFormato(ctx, uri, nombre);
                if (fmt == null) {
                    throw new IOException("solo se admiten archivos PDF y EPUB");
                }
                Libro libro = new Libro();
                libro.setFormato(fmt);
                libro.setNombreOriginal(nombre);
                libro.setMigradoPaginacion(true);
                libro.setTamanoFuente(repo.obtenerPreferencias().getTamanoFuentePredeterminado());

                destino = new File(Almacenamiento.dirLibros(),
                        libro.getId() + (fmt == TipoFormato.EPUB ? ".epub" : ".pdf"));
                copiar(ctx, uri, destino);
                libro.setRutaCopiaLocal(destino.getAbsolutePath());

                if (fmt == TipoFormato.PDF) {
                    PdfParserServicio.MetadatosPdf meta = pdfParser.extraerMetadatos(ctx, destino, limpiarNombre(nombre));
                    libro.setTitulo(meta.titulo);
                    libro.setAutor(meta.autor);
                    libro.setTotalPaginas(meta.totalPaginas);
                    Bitmap portada = meta.portada != null
                            ? meta.portada
                            : PortadaServicio.generar(libro.getTitulo(), libro.getAutor(), TipoFormato.PDF);
                    libro.setRutaPortada(PortadaServicio.guardar(libro.getId(), portada));
                } else {
                    EpubParserServicio.MetadatosEpub meta = epubParser.extraerMetadatos(destino);
                    libro.setTitulo(meta.titulo != null && !meta.titulo.isEmpty() ? meta.titulo : limpiarNombre(nombre));
                    libro.setAutor(meta.autor);
                    Bitmap portada = decodificarEscalado(meta.bytesPortada);
                    if (portada == null) {
                        portada = PortadaServicio.generar(libro.getTitulo(), libro.getAutor(), TipoFormato.EPUB);
                    }
                    libro.setRutaPortada(PortadaServicio.guardar(libro.getId(), portada));
                }

                repo.guardar(libro);
                r.agregados++;
            } catch (Exception e) {
                if (destino != null) {
                    //noinspection ResultOfMethodCallIgnored
                    destino.delete();
                }
                String motivo = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                r.errores.add(nombre + ": " + motivo);
            }
        }
        return r;
    }

    public static Libro crearEpubDeMuestra(Context ctx) throws IOException {
        BibliotecaRepositorio repo = BibliotecaRepositorio.obtener(ctx);
        Libro libro = new Libro();
        libro.setFormato(TipoFormato.EPUB);
        libro.setMigradoPaginacion(true);
        libro.setTamanoFuente(repo.obtenerPreferencias().getTamanoFuentePredeterminado());

        File destino = new File(Almacenamiento.dirLibros(), libro.getId() + ".epub");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(destino))) {
            escribirZip(zos, "mimetype", "application/epub+zip");
            escribirZip(zos, "META-INF/container.xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n"
                    + "  <rootfiles>\n"
                    + "    <rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/>\n"
                    + "  </rootfiles>\n"
                    + "</container>");
            escribirZip(zos, "OEBPS/content.opf",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<package xmlns=\"http://www.idpf.org/2007/opf\" unique-identifier=\"BookId\" version=\"3.0\">\n"
                    + "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n"
                    + "    <dc:title>A Oscuras — Muestra Interactiva</dc:title>\n"
                    + "    <dc:creator>Lectura Beta</dc:creator>\n"
                    + "    <dc:language>es</dc:language>\n"
                    + "  </metadata>\n"
                    + "  <manifest>\n"
                    + "    <item id=\"cap1\" href=\"cap1.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
                    + "    <item id=\"cap2\" href=\"cap2.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
                    + "  </manifest>\n"
                    + "  <spine>\n"
                    + "    <itemref idref=\"cap1\"/>\n"
                    + "    <itemref idref=\"cap2\"/>\n"
                    + "  </spine>\n"
                    + "</package>");
            escribirZip(zos, "OEBPS/cap1.xhtml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>Capítulo 1</title></head><body>\n"
                    + "<h1>Capítulo 1: En la sala de guardia</h1>\n"
                    + "<p>Con la cita de psicología en la agenda, ella había dejado de temblar y poco a poco empezaba a regresarle el color a las mejillas. En la sala ya solo quedaba con nosotras otra enfermera, que había sustituido a las dos tan poco cooperadoras de hacía un rato.</p>\n"
                    + "<p>Se trataba de Tanya, una mujer serena y esbelta de cuarenta y pico años que trabajaba en unidades de traumatología desde hacía casi el mismo tiempo que llevaba Brinley en el mundo. Era mi compañera preferida. Rendía genial bajo presión, tenía un trato excelente con los pacientes y sabía atender a la gente en situaciones de emergencia mejor que la mayoría de los médicos del hospital.</p>\n"
                    + "<p>En ese momento, Tanya estaba junto a Brinley cerca de la ventana, le hablaba a la joven en voz baja y le apretaba el hombro con una mano. Oí fragmentos sueltos de la conversación mientras recogía mis cosas y las de Brinley; confiaba en que Tanya sabría qué palabras utilizar para alejarla del punto crítico.</p>\n"
                    + "</body></html>");
            escribirZip(zos, "OEBPS/cap2.xhtml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>Capítulo 2</title></head><body>\n"
                    + "<h1>Capítulo 2: Lectura cómoda</h1>\n"
                    + "<p>Toca los bordes izquierdo o derecho o desliza horizontalmente para avanzar entre páginas. Mantén pulsada cualquier palabra para seleccionar una frase y abrir la barra contextual con subrayado de línea verde, resaltado sólido o línea ondulada, notas y búsqueda.</p>\n"
                    + "</body></html>");
        }

        EpubParserServicio.MetadatosEpub meta = new EpubParserServicio().extraerMetadatos(destino);
        libro.setTitulo(meta.titulo);
        libro.setAutor(meta.autor);
        libro.setRutaCopiaLocal(destino.getAbsolutePath());
        Bitmap portada = PortadaServicio.generar(libro.getTitulo(), libro.getAutor(), TipoFormato.EPUB);
        libro.setRutaPortada(PortadaServicio.guardar(libro.getId(), portada));
        repo.guardar(libro);
        return libro;
    }

    private static void escribirZip(ZipOutputStream zos, String nombre, String contenido) throws IOException {
        zos.putNextEntry(new ZipEntry(nombre));
        zos.write(contenido.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static Bitmap decodificarEscalado(byte[] datos) {
        if (datos == null || datos.length == 0) {
            return null;
        }
        BitmapFactory.Options limites = new BitmapFactory.Options();
        limites.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(datos, 0, datos.length, limites);
        if (limites.outWidth <= 0) {
            return null;
        }
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inSampleSize = Math.max(1, limites.outWidth / (PortadaServicio.ANCHO * 2));
        return BitmapFactory.decodeByteArray(datos, 0, datos.length, op);
    }

    private static void copiar(Context ctx, Uri uri, File destino) throws IOException {
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new IOException("no se pudo abrir el archivo");
        }
        try (InputStream entrada = in; FileOutputStream salida = new FileOutputStream(destino)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = entrada.read(buf)) > 0) {
                salida.write(buf, 0, n);
            }
        }
    }

    private static TipoFormato detectarFormato(Context ctx, Uri uri, String nombre) {
        TipoFormato f = TipoFormato.desdeNombreArchivo(nombre);
        if (f != null) {
            return f;
        }
        String mime = ctx.getContentResolver().getType(uri);
        if ("application/pdf".equals(mime)) {
            return TipoFormato.PDF;
        }
        if ("application/epub+zip".equals(mime)) {
            return TipoFormato.EPUB;
        }
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in != null) {
                byte[] b = new byte[4];
                if (in.read(b) == 4) {
                    if (b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') {
                        return TipoFormato.PDF;
                    }
                    if (b[0] == 'P' && b[1] == 'K') {
                        return TipoFormato.EPUB;
                    }
                }
            }
        } catch (IOException ignorada) {
        }
        return null;
    }

    private static String nombreDe(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.trim().isEmpty()) {
                    return n;
                }
            }
        } catch (Exception ignorada) {
        }
        String ultimo = uri.getLastPathSegment();
        return ultimo != null ? ultimo : "libro";
    }

    private static String limpiarNombre(String nombre) {
        String s = nombre;
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf") || lower.endsWith(".epub")) {
            s = s.substring(0, s.lastIndexOf('.'));
        }
        s = s.replace('_', ' ').trim();
        return s.isEmpty() ? "Sin título" : s;
    }
}
