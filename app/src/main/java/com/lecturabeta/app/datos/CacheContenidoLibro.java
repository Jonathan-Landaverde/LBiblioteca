package com.lecturabeta.app.datos;

import com.lecturabeta.app.modelo.Capitulo;
import com.lecturabeta.app.modelo.ContenidoLibro;
import com.lecturabeta.app.modelo.SeccionLibro;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Qué hace:
 * Acelera la apertura de libros guardando el {@link ContenidoLibro} ya analizado en dos niveles:
 * 1) Caché en memoria RAM (últimos 2 libros abiertos, acceso instantáneo en 0 ms).
 * 2) Caché binario en disco (evita volver a descomprimir EPUBs o ejecutar Jsoup/PDFBox al reabrir).
 *
 * Qué necesita para funcionar:
 * Que {@link Almacenamiento#init(android.content.Context)} ya haya sido llamado y el archivo original
 * del libro para validar su tamaño y fecha de modificación.
 */
public final class CacheContenidoLibro {

    private static final int MAGIC = 0x4C424331; // "LBC1"
    private static final int VERSION = 5;
    private static final int MAX_EN_MEMORIA = 2;

    /**
     * Caché LRU en memoria RAM con los últimos libros abiertos para reapertura instantánea.
     */
    private static final Map<String, EntradaMemoria> MEMORIA = new LinkedHashMap<String, EntradaMemoria>(4, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, EntradaMemoria> eldest) {
            return size() > MAX_EN_MEMORIA;
        }
    };

    private static final class EntradaMemoria {
        final long tamanoArchivo;
        final long fechaArchivo;
        final ContenidoLibro contenido;

        EntradaMemoria(long tamanoArchivo, long fechaArchivo, ContenidoLibro contenido) {
            this.tamanoArchivo = tamanoArchivo;
            this.fechaArchivo = fechaArchivo;
            this.contenido = contenido;
        }
    }

    /**
     * Qué hace: Constructor privado porque todos los métodos de esta clase son estáticos.
     * Qué necesita para funcionar: Nada.
     */
    private CacheContenidoLibro() {
    }

    /**
     * Qué hace:
     * Busca el contenido ya procesado de un libro primero en memoria RAM y luego en disco.
     * Si existe y coincide con el tamaño y fecha del archivo original, lo devuelve de inmediato;
     * en caso contrario devuelve null para que el lector lo procese normalmente.
     *
     * Qué necesita para funcionar:
     * - libroId: identificador único del libro.
     * - archivoOriginal: archivo local del EPUB o PDF para verificar que no cambió.
     */
    public static ContenidoLibro obtener(String libroId, File archivoOriginal) {
        if (libroId == null || archivoOriginal == null || !archivoOriginal.exists()) {
            return null;
        }
        long tam = archivoOriginal.length();
        long mod = archivoOriginal.lastModified();

        // Nivel 1: búsqueda instantánea en memoria RAM
        synchronized (MEMORIA) {
            EntradaMemoria em = MEMORIA.get(libroId);
            if (em != null && em.tamanoArchivo == tam && em.fechaArchivo == mod) {
                return em.contenido;
            }
        }

        // Nivel 2: lectura rápida del caché binario en disco
        File cache = Almacenamiento.archivoCacheContenido(libroId);
        if (!cache.exists() || cache.length() < 20) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(cache), 32768))) {
            int magic = in.readInt();
            int version = in.readInt();
            if (magic != MAGIC || version != VERSION) {
                return null;
            }
            long tamGuardado = in.readLong();
            long modGuardado = in.readLong();
            if (tamGuardado != tam || modGuardado != mod) {
                return null;
            }

            String textoCompleto = leerCadena(in);
            int totalPaginasPdf = in.readInt();
            boolean tieneTexto = in.readBoolean();

            int numCaps = in.readInt();
            List<Capitulo> capitulos = new ArrayList<>(Math.max(0, numCaps));
            for (int i = 0; i < numCaps; i++) {
                String titulo = leerCadena(in);
                int ini = in.readInt();
                int fin = in.readInt();
                capitulos.add(new Capitulo(titulo, ini, fin));
            }

            int numSecs = in.readInt();
            List<SeccionLibro> secciones = new ArrayList<>(Math.max(0, numSecs));
            for (int i = 0; i < numSecs; i++) {
                String titulo = leerCadena(in);
                int ini = in.readInt();
                int fin = in.readInt();
                String texto = leerCadena(in);
                int imgLen = in.readInt();
                byte[] imgBytes = null;
                if (imgLen > 0) {
                    imgBytes = new byte[imgLen];
                    in.readFully(imgBytes);
                }
                boolean soloImagen = in.readBoolean();
                boolean enBlanco = in.readBoolean();
                String encNum = leerCadena(in);
                String encSub = leerCadena(in);
                secciones.add(new SeccionLibro(titulo, ini, fin, texto, imgBytes, soloImagen, enBlanco, encNum, encSub));
            }

            ContenidoLibro cargado = new ContenidoLibro(textoCompleto, capitulos, secciones, totalPaginasPdf, tieneTexto);
            synchronized (MEMORIA) {
                MEMORIA.put(libroId, new EntradaMemoria(tam, mod, cargado));
            }
            return cargado;
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Qué hace:
     * Guarda en memoria RAM y en un archivo binario en disco el {@link ContenidoLibro} recién
     * analizado, usando escritura atómica (.tmp y renombrado) para evitar archivos dañados.
     *
     * Qué necesita para funcionar:
     * - libroId: identificador del libro.
     * - archivoOriginal: archivo fuente del libro (para registrar su tamaño y fecha).
     * - contenido: objeto {@link ContenidoLibro} a almacenar.
     */
    public static void guardar(String libroId, File archivoOriginal, ContenidoLibro contenido) {
        if (libroId == null || archivoOriginal == null || contenido == null) {
            return;
        }
        long tam = archivoOriginal.length();
        long mod = archivoOriginal.lastModified();

        synchronized (MEMORIA) {
            MEMORIA.put(libroId, new EntradaMemoria(tam, mod, contenido));
        }

        File destino = Almacenamiento.archivoCacheContenido(libroId);
        File tmp = new File(destino.getAbsolutePath() + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp), 32768))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeLong(tam);
            out.writeLong(mod);

            escribirCadena(out, contenido.getTextoCompleto());
            out.writeInt(contenido.getTotalPaginasPdf());
            out.writeBoolean(contenido.isTieneTextoExtraible());

            List<Capitulo> caps = contenido.getCapitulos();
            out.writeInt(caps.size());
            for (Capitulo c : caps) {
                escribirCadena(out, c.getTitulo());
                out.writeInt(c.getInicioGlobal());
                out.writeInt(c.getFinGlobal());
            }

            List<SeccionLibro> secs = contenido.getSecciones();
            out.writeInt(secs.size());
            for (SeccionLibro s : secs) {
                escribirCadena(out, s.getTitulo());
                out.writeInt(s.getInicioGlobal());
                out.writeInt(s.getFinGlobal());
                escribirCadena(out, s.getTexto());
                byte[] img = s.getImagenBytes();
                if (img != null && img.length > 0) {
                    out.writeInt(img.length);
                    out.write(img);
                } else {
                    out.writeInt(0);
                }
                out.writeBoolean(s.isSoloImagen());
                out.writeBoolean(s.isPaginaEnBlanco());
                escribirCadena(out, s.getEncabezadoNumero());
                escribirCadena(out, s.getEncabezadoSubtitulo());
            }
            out.flush();
        } catch (Exception ignored) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return;
        }

        if (destino.exists()) {
            //noinspection ResultOfMethodCallIgnored
            destino.delete();
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(destino);
    }

    /**
     * Qué hace:
     * Elimina el caché en memoria y en disco de un libro (por ejemplo cuando el usuario lo borra).
     *
     * Qué necesita para funcionar:
     * - libroId: identificador del libro a limpiar.
     */
    public static void invalidar(String libroId) {
        if (libroId == null) return;
        synchronized (MEMORIA) {
            MEMORIA.remove(libroId);
        }
        try {
            File f = Almacenamiento.archivoCacheContenido(libroId);
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Qué hace: Escribe una cadena UTF-8 precedida por su longitud en bytes (sin límite de 64 KB).
     * Qué necesita para funcionar: El DataOutputStream abierto y la cadena a escribir.
     */
    private static void escribirCadena(DataOutputStream out, String s) throws Exception {
        if (s == null || s.isEmpty()) {
            out.writeInt(0);
            return;
        }
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    /**
     * Qué hace: Lee una cadena UTF-8 guardada previamente con {@link #escribirCadena}.
     * Qué necesita para funcionar: El DataInputStream posicionado al inicio de la cadena.
     */
    private static String leerCadena(DataInputStream in) throws Exception {
        int len = in.readInt();
        if (len <= 0) {
            return "";
        }
        byte[] bytes = new byte[len];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
