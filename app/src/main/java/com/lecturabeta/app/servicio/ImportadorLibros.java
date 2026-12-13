package com.lecturabeta.app.servicio;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import com.lecturabeta.app.datos.Almacenamiento;
import com.lecturabeta.app.datos.BibliotecaRepositorio;
import com.lecturabeta.app.modelo.Libro;
import com.lecturabeta.app.modelo.TipoFormato;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Copia los archivos elegidos al almacenamiento de la app y registra cada libro en la biblioteca. */
public final class ImportadorLibros {

    public static final class Resultado {
        public int agregados;
        public final List<String> errores = new ArrayList<>();
    }

    private ImportadorLibros() {
    }

    /** Debe llamarse desde un hilo secundario (copia archivos y renderiza portadas). */
    public static Resultado importar(Context ctx, List<Uri> uris) {
        Resultado r = new Resultado();
        BibliotecaRepositorio repo = BibliotecaRepositorio.obtener(ctx);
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
                destino = new File(Almacenamiento.dirLibros(),
                        libro.getId() + (fmt == TipoFormato.EPUB ? ".epub" : ".pdf"));
                copiar(ctx, uri, destino);
                libro.setRutaCopiaLocal(destino.getAbsolutePath());
                if (fmt == TipoFormato.PDF) {
                    prepararPdf(libro, destino, nombre);
                } else {
                    prepararEpub(libro, destino, nombre);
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

    // ------------------------------------------------------------------ PDF

    private static void prepararPdf(Libro libro, File archivo, String nombre) throws IOException {
        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(archivo, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer = null;
        try {
            renderer = new PdfRenderer(pfd);
            int paginas = renderer.getPageCount();
            if (paginas <= 0) {
                throw new IOException("el PDF no tiene páginas");
            }
            libro.setTotalPaginas(paginas);
            libro.setTitulo(limpiarNombre(nombre));

            PdfRenderer.Page pagina = renderer.openPage(0);
            Bitmap portada;
            try {
                int w = PortadaServicio.ANCHO;
                int h = Math.max(1, Math.round(w * pagina.getHeight() / (float) pagina.getWidth()));
                portada = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                portada.eraseColor(Color.WHITE);
                pagina.render(portada, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } finally {
                pagina.close();
            }
            libro.setRutaPortada(PortadaServicio.guardar(libro.getId(), portada));
        } catch (SecurityException e) {
            throw new IOException("el PDF está protegido con contraseña");
        } finally {
            if (renderer != null) {
                renderer.close();
            }
            pfd.close();
        }
    }

    // ----------------------------------------------------------------- EPUB

    private static void prepararEpub(Libro libro, File archivo, String nombre) throws IOException {
        EpubArchivo epub = new EpubArchivo(archivo);
        try {
            if (epub.capitulos() == 0) {
                throw new IOException("el EPUB no tiene contenido legible");
            }
            String t = epub.titulo();
            libro.setTitulo(t.isEmpty() ? limpiarNombre(nombre) : t);
            libro.setAutor(epub.autor());
            libro.setTotalPaginas(epub.capitulos());

            Bitmap portada = decodificarEscalado(epub.portada());
            if (portada == null) {
                portada = PortadaServicio.generar(libro.getTitulo());
            }
            libro.setRutaPortada(PortadaServicio.guardar(libro.getId(), portada));
        } finally {
            epub.close();
        }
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

    // ------------------------------------------------------------ Utilidades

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
        // Último recurso: mirar los primeros bytes del archivo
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
            // se devuelve null abajo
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
            // se usa el respaldo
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
