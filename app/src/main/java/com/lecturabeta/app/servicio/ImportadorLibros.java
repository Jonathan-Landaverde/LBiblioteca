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
 * Qué hace:
 * Clase de utilidad encargada de importar libros (PDF y EPUB) elegidos por el usuario: los copia
 * al almacenamiento interno de la app, extrae sus metadatos y portada (o genera una portada si no
 * tienen) y los registra en {@link BibliotecaRepositorio}. También puede crear un libro EPUB de muestra.
 *
 * Qué necesita para funcionar:
 * - El {@link Context} de Android para leer archivos desde {@link Uri} mediante {@code ContentResolver}.
 * - Los servicios {@link EpubParserServicio}, {@link PdfParserServicio} y {@link PortadaServicio}.
 * - {@link Almacenamiento} (para saber dónde guardar los archivos) y {@link BibliotecaRepositorio}.
 */
public final class ImportadorLibros {

    /**
     * Qué hace:
     * Guarda el resumen de una importación: cuántos libros se agregaron con éxito y la lista de
     * mensajes de error de los archivos que fallaron.
     *
     * Qué necesita para funcionar:
     * No requiere parámetros; se llena automáticamente dentro de {@link #importar(Context, List)}.
     */
    public static final class Resultado {
        public int agregados;
        public final List<String> errores = new ArrayList<>();
    }

    /**
     * Qué hace:
     * Constructor privado vacío para impedir instanciar esta clase, ya que todos sus métodos son estáticos.
     *
     * Qué necesita para funcionar:
     * No recibe parámetros ni recursos.
     */
    private ImportadorLibros() {
    }

    /**
     * Qué hace:
     * Recorre una lista de archivos seleccionados por el usuario, verifica que sean PDF o EPUB,
     * los copia a la carpeta privada de la app, extrae título/autor/portada y guarda cada libro
     * en la biblioteca. Si algún archivo falla, borra la copia incompleta y anota el error.
     *
     * Qué necesita para funcionar:
     * - {@code ctx}: contexto de Android para acceder al {@code ContentResolver} y al repositorio.
     * - {@code uris}: lista de {@link Uri} devueltas por el selector de archivos del sistema.
     */
    public static Resultado importar(Context ctx, List<Uri> uris) {
        Resultado r = new Resultado();
        BibliotecaRepositorio repo = BibliotecaRepositorio.obtener(ctx);
        EpubParserServicio epubParser = new EpubParserServicio();
        PdfParserServicio pdfParser = new PdfParserServicio();

        for (Uri uri : uris) {
            String nombre = nombreDe(ctx, uri);
            File destino = null;
            try {
                // 1. Verifica si el archivo es PDF o EPUB
                TipoFormato fmt = detectarFormato(ctx, uri, nombre);
                if (fmt == null) {
                    throw new IOException("solo se admiten archivos PDF y EPUB");
                }
                Libro libro = new Libro();
                libro.setFormato(fmt);
                libro.setNombreOriginal(nombre);
                libro.setMigradoPaginacion(true);
                libro.setTamanoFuente(repo.obtenerPreferencias().getTamanoFuentePredeterminado());

                // 2. Copia el archivo original al almacenamiento interno de la app usando el ID único del libro
                destino = new File(Almacenamiento.dirLibros(),
                        libro.getId() + (fmt == TipoFormato.EPUB ? ".epub" : ".pdf"));
                copiar(ctx, uri, destino);
                libro.setRutaCopiaLocal(destino.getAbsolutePath());

                // 3. Extrae metadatos y portada según el formato (PDF o EPUB)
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

                // 4. Guarda el libro en la base de datos/repositorio local
                repo.guardar(libro);
                r.agregados++;
            } catch (Exception e) {
                // Si algo falló, elimina el archivo copiado para no dejar basura en el almacenamiento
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

    /**
     * Qué hace:
     * Construye desde cero un pequeño archivo EPUB de prueba con dos capítulos en español,
     * le genera una portada y lo guarda en la biblioteca para que el usuario pueda probar el lector.
     *
     * Qué necesita para funcionar:
     * - {@code ctx}: contexto de Android para acceder a {@link BibliotecaRepositorio}.
     * - {@link ZipOutputStream} de Java para empaquetar los archivos internos del EPUB y {@link PortadaServicio}.
     */
    public static Libro crearEpubDeMuestra(Context ctx) throws IOException {
        BibliotecaRepositorio repo = BibliotecaRepositorio.obtener(ctx);
        Libro libro = new Libro();
        libro.setFormato(TipoFormato.EPUB);
        libro.setMigradoPaginacion(true);
        libro.setTamanoFuente(repo.obtenerPreferencias().getTamanoFuentePredeterminado());

        File destino = new File(Almacenamiento.dirLibros(), libro.getId() + ".epub");
        // Empaqueta en un ZIP los archivos mínimos obligatorios de un EPUB válido:
        // mimetype, META-INF/container.xml, OEBPS/content.opf y los capítulos XHTML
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

    /**
     * Qué hace:
     * Escribe un archivo de texto UTF-8 como una entrada dentro de un flujo ZIP abierto.
     *
     * Qué necesita para funcionar:
     * - {@code zos}: flujo {@link ZipOutputStream} donde se está creando el EPUB.
     * - {@code nombre}: ruta interna que tendrá el archivo dentro del ZIP.
     * - {@code contenido}: texto que se escribirá dentro de esa entrada.
     */
    private static void escribirZip(ZipOutputStream zos, String nombre, String contenido) throws IOException {
        zos.putNextEntry(new ZipEntry(nombre));
        zos.write(contenido.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    /**
     * Qué hace:
     * Convierte un arreglo de bytes de imagen en un {@link Bitmap} reducido de tamaño para
     * evitar consumir demasiada memoria si la portada original es muy grande.
     *
     * Qué necesita para funcionar:
     * - {@code datos}: los bytes crudos de la imagen de portada.
     * - {@link BitmapFactory} de Android y la constante {@link PortadaServicio#ANCHO}.
     */
    private static Bitmap decodificarEscalado(byte[] datos) {
        if (datos == null || datos.length == 0) {
            return null;
        }
        // Paso 1: lee solo las dimensiones de la imagen sin cargarla completa en memoria RAM
        BitmapFactory.Options limites = new BitmapFactory.Options();
        limites.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(datos, 0, datos.length, limites);
        if (limites.outWidth <= 0) {
            return null;
        }
        // Paso 2: calcula el factor de reducción (inSampleSize) y decodifica la imagen ya escalada
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inSampleSize = Math.max(1, limites.outWidth / (PortadaServicio.ANCHO * 2));
        return BitmapFactory.decodeByteArray(datos, 0, datos.length, op);
    }

    /**
     * Qué hace:
     * Copia el contenido completo de un archivo elegido por el usuario ({@link Uri}) a un archivo
     * local en el almacenamiento interno de la aplicación.
     *
     * Qué necesita para funcionar:
     * - {@code ctx}: contexto de Android para abrir el flujo con {@code ContentResolver}.
     * - {@code uri}: ubicación del archivo de origen.
     * - {@code destino}: archivo {@link File} donde se guardará la copia.
     */
    private static void copiar(Context ctx, Uri uri, File destino) throws IOException {
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new IOException("no se pudo abrir el archivo");
        }
        // Copia los datos en bloques de 64 KB para que sea rápido y use poca memoria
        try (InputStream entrada = in; FileOutputStream salida = new FileOutputStream(destino)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = entrada.read(buf)) > 0) {
                salida.write(buf, 0, n);
            }
        }
    }

    /**
     * Qué hace:
     * Averigua si el archivo elegido es un PDF o un EPUB usando tres comprobaciones en orden:
     * por su extensión, por su tipo MIME y, si hace falta, leyendo los primeros 4 bytes del archivo.
     *
     * Qué necesita para funcionar:
     * - {@code ctx}: contexto de Android para consultar tipo MIME y abrir el archivo.
     * - {@code uri}: URI del archivo seleccionado.
     * - {@code nombre}: nombre del archivo obtenido previamente.
     */
    private static TipoFormato detectarFormato(Context ctx, Uri uri, String nombre) {
        // 1. Intenta detectar por la extensión del nombre (.pdf o .epub)
        TipoFormato f = TipoFormato.desdeNombreArchivo(nombre);
        if (f != null) {
            return f;
        }
        // 2. Intenta detectar por el tipo MIME reportado por Android
        String mime = ctx.getContentResolver().getType(uri);
        if ("application/pdf".equals(mime)) {
            return TipoFormato.PDF;
        }
        if ("application/epub+zip".equals(mime)) {
            return TipoFormato.EPUB;
        }
        // 3. Intenta detectar leyendo la "firma mágica" (los primeros bytes):
        // los PDF empiezan con "%PDF" y los EPUB (que son ZIP) empiezan con "PK"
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

    /**
     * Qué hace:
     * Obtiene el nombre legible del archivo a partir de su {@link Uri} (por ejemplo "mi_libro.epub").
     * Si no puede consultarlo, toma el último segmento de la ruta o devuelve "libro".
     *
     * Qué necesita para funcionar:
     * - {@code ctx}: contexto de Android para consultar {@code ContentResolver}.
     * - {@code uri}: URI del archivo seleccionado.
     */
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

    /**
     * Qué hace:
     * Limpia el nombre de un archivo quitando la extensión ({@code .pdf} o {@code .epub}) y
     * cambiando guiones bajos por espacios para usarlo como título de respaldo.
     *
     * Qué necesita para funcionar:
     * - {@code nombre}: nombre original del archivo.
     */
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
