package com.lecturabeta.app.servicio;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Lector de archivos EPUB (que son un .zip con páginas XHTML).
 * Obtiene título, autor, portada, orden de lectura (spine) y títulos de capítulos.
 * No depende de Android, solo de Java y jsoup.
 */
public class EpubArchivo implements Closeable {

    private final ZipFile zip;
    private final Map<String, String> nombresReales = new HashMap<>();
    private final Map<String, String> mimes = new HashMap<>();
    private final Map<String, String> titulosToc = new HashMap<>();
    private final List<String> spine = new ArrayList<>();
    private String titulo = "";
    private String autor = "";
    private String rutaPortada;

    public EpubArchivo(File archivo) throws IOException {
        zip = new ZipFile(archivo);
        try {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName();
                nombresReales.put(n.toLowerCase(Locale.ROOT), n);
            }
            analizar();
        } catch (IOException | RuntimeException e) {
            zip.close();
            throw e;
        }
    }

    // ------------------------------------------------------------------ API

    public String titulo() { return titulo; }

    public String autor() { return autor; }

    public int capitulos() { return spine.size(); }

    public String rutaCapitulo(int i) { return spine.get(i); }

    public String tituloCapitulo(int i) {
        String t = titulosToc.get(spine.get(i));
        return (t != null && !t.isEmpty()) ? t : "Sección " + (i + 1);
    }

    public int indiceDeRuta(String ruta) {
        if (ruta == null) {
            return -1;
        }
        for (int i = 0; i < spine.size(); i++) {
            if (spine.get(i).equalsIgnoreCase(ruta)) {
                return i;
            }
        }
        return -1;
    }

    public byte[] portada() {
        return rutaPortada != null ? leerBytes(rutaPortada) : null;
    }

    public String mime(String ruta) {
        String m = mimes.get(ruta.toLowerCase(Locale.ROOT));
        if (m != null && !m.isEmpty()) {
            return m;
        }
        String r = ruta.toLowerCase(Locale.ROOT);
        if (r.endsWith(".xhtml") || r.endsWith(".html") || r.endsWith(".htm")) return "application/xhtml+xml";
        if (r.endsWith(".css")) return "text/css";
        if (r.endsWith(".jpg") || r.endsWith(".jpeg")) return "image/jpeg";
        if (r.endsWith(".png")) return "image/png";
        if (r.endsWith(".gif")) return "image/gif";
        if (r.endsWith(".svg")) return "image/svg+xml";
        if (r.endsWith(".webp")) return "image/webp";
        if (r.endsWith(".ttf")) return "font/ttf";
        if (r.endsWith(".otf")) return "font/otf";
        if (r.endsWith(".woff")) return "font/woff";
        return "application/octet-stream";
    }

    /** Lee un archivo interno del EPUB. Devuelve null si no existe. */
    public byte[] leerBytes(String ruta) {
        String real = nombresReales.get(ruta.toLowerCase(Locale.ROOT));
        if (real == null) {
            return null;
        }
        ZipEntry e = zip.getEntry(real);
        if (e == null) {
            return null;
        }
        try (InputStream in = zip.getInputStream(e)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (IOException ex) {
            return null;
        }
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }

    // ------------------------------------------------------------- Análisis

    private void analizar() throws IOException {
        String container = leerTexto("META-INF/container.xml");
        if (container == null) {
            throw new IOException("EPUB inválido: falta container.xml");
        }
        Document dc = Jsoup.parse(container, "", Parser.xmlParser());
        String rutaOpf = null;
        for (Element el : dc.getAllElements()) {
            if (nombreLocal(el).equals("rootfile") && el.hasAttr("full-path")) {
                rutaOpf = decodificar(el.attr("full-path"));
                break;
            }
        }
        if (rutaOpf == null) {
            throw new IOException("EPUB inválido: no se encontró el archivo OPF");
        }
        String dirOpf = directorio(rutaOpf);
        String opf = leerTexto(rutaOpf);
        if (opf == null) {
            throw new IOException("EPUB inválido: falta " + rutaOpf);
        }
        Document d = Jsoup.parse(opf, "", Parser.xmlParser());

        // Metadatos
        for (Element el : d.getAllElements()) {
            String n = nombreLocal(el);
            if (titulo.isEmpty() && n.equals("title")) {
                titulo = el.text().trim();
            } else if (autor.isEmpty() && n.equals("creator")) {
                autor = el.text().trim();
            }
        }

        // Manifest: id -> {ruta, mime, propiedades}
        Map<String, String[]> items = new HashMap<>();
        String idNcx = null;
        for (Element el : d.getAllElements()) {
            String n = nombreLocal(el);
            if (n.equals("item")) {
                String ruta = resolver(dirOpf, el.attr("href"));
                if (ruta == null) {
                    continue;
                }
                String media = el.attr("media-type");
                items.put(el.attr("id"), new String[]{ruta, media, el.attr("properties")});
                mimes.put(ruta.toLowerCase(Locale.ROOT), media);
            } else if (n.equals("spine") && el.hasAttr("toc")) {
                idNcx = el.attr("toc");
            }
        }

        // Spine (orden de lectura)
        for (Element el : d.getAllElements()) {
            if (nombreLocal(el).equals("itemref")) {
                String[] it = items.get(el.attr("idref"));
                if (it != null && it[1].toLowerCase(Locale.ROOT).contains("html")
                        && nombresReales.containsKey(it[0].toLowerCase(Locale.ROOT))) {
                    spine.add(it[0]);
                }
            }
        }

        // Portada
        for (String[] it : items.values()) {
            if (it[2].toLowerCase(Locale.ROOT).contains("cover-image")) {
                rutaPortada = it[0];
                break;
            }
        }
        if (rutaPortada == null) {
            for (Element el : d.getAllElements()) {
                if (nombreLocal(el).equals("meta") && el.attr("name").equalsIgnoreCase("cover")) {
                    String[] it = items.get(el.attr("content"));
                    if (it != null) {
                        rutaPortada = it[0];
                        break;
                    }
                }
            }
        }

        // Índice (títulos de capítulos): primero nav (EPUB 3), luego NCX (EPUB 2)
        String rutaNav = null;
        String rutaNcx = null;
        for (Map.Entry<String, String[]> e : items.entrySet()) {
            String[] it = e.getValue();
            if (rutaNav == null && (" " + it[2].toLowerCase(Locale.ROOT) + " ").contains(" nav ")) {
                rutaNav = it[0];
            }
            if (rutaNcx == null && (it[1].contains("dtbncx") || e.getKey().equals(idNcx))) {
                rutaNcx = it[0];
            }
        }
        try {
            if (rutaNav != null) {
                leerNav(rutaNav);
            }
            if (titulosToc.isEmpty() && rutaNcx != null) {
                leerNcx(rutaNcx);
            }
        } catch (RuntimeException ignorada) {
            // Sin índice: se usarán nombres genéricos ("Sección 1"...)
        }
    }

    private void leerNav(String rutaNav) {
        String html = leerTexto(rutaNav);
        if (html == null) {
            return;
        }
        String dir = directorio(rutaNav);
        Document doc = Jsoup.parse(html);
        Element objetivo = null;
        for (Element nav : doc.select("nav")) {
            if (nav.attr("epub:type").contains("toc")) {
                objetivo = nav;
                break;
            }
        }
        if (objetivo == null) {
            objetivo = doc.selectFirst("nav");
        }
        if (objetivo == null) {
            return;
        }
        for (Element a : objetivo.select("a[href]")) {
            String ruta = resolver(dir, a.attr("href"));
            String t = a.text().trim();
            if (ruta != null && !t.isEmpty() && !titulosToc.containsKey(ruta)) {
                titulosToc.put(ruta, t);
            }
        }
    }

    private void leerNcx(String rutaNcx) {
        String xml = leerTexto(rutaNcx);
        if (xml == null) {
            return;
        }
        String dir = directorio(rutaNcx);
        Document doc = Jsoup.parse(xml, "", Parser.xmlParser());
        for (Element punto : doc.getAllElements()) {
            if (!nombreLocal(punto).equals("navpoint")) {
                continue;
            }
            String etiqueta = null;
            String src = null;
            for (Element h : punto.getAllElements()) {
                String n = nombreLocal(h);
                if (etiqueta == null && n.equals("text")) {
                    etiqueta = h.text().trim();
                } else if (src == null && n.equals("content")) {
                    src = h.attr("src");
                }
                if (etiqueta != null && src != null) {
                    break;
                }
            }
            String ruta = src != null ? resolver(dir, src) : null;
            if (ruta != null && etiqueta != null && !etiqueta.isEmpty() && !titulosToc.containsKey(ruta)) {
                titulosToc.put(ruta, etiqueta);
            }
        }
    }

    // ------------------------------------------------------------ Utilidades

    private String leerTexto(String ruta) {
        byte[] b = leerBytes(ruta);
        return b != null ? new String(b, StandardCharsets.UTF_8) : null;
    }

    private static String nombreLocal(Element el) {
        String n = el.tagName().toLowerCase(Locale.ROOT);
        int i = n.lastIndexOf(':');
        return i >= 0 ? n.substring(i + 1) : n;
    }

    private static String decodificar(String s) {
        try {
            return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String directorio(String ruta) {
        int i = ruta.lastIndexOf('/');
        return i >= 0 ? ruta.substring(0, i) : "";
    }

    /** Convierte un enlace relativo (href) a una ruta absoluta dentro del zip. */
    static String resolver(String base, String href) {
        if (href == null) {
            return null;
        }
        String h = href;
        int f = h.indexOf('#');
        if (f >= 0) {
            h = h.substring(0, f);
        }
        int q = h.indexOf('?');
        if (q >= 0) {
            h = h.substring(0, q);
        }
        h = decodificar(h);
        if (h.isEmpty()) {
            return null;
        }
        String completo = h.startsWith("/") ? h.substring(1) : (base.isEmpty() ? h : base + "/" + h);
        List<String> partes = new ArrayList<>();
        for (String p : completo.split("/")) {
            if (p.isEmpty() || p.equals(".")) {
                continue;
            }
            if (p.equals("..")) {
                if (!partes.isEmpty()) {
                    partes.remove(partes.size() - 1);
                }
            } else {
                partes.add(p);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < partes.size(); i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(partes.get(i));
        }
        return sb.toString();
    }
}
