package com.lecturabeta.app.servicio;

import com.lecturabeta.app.modelo.Capitulo;
import com.lecturabeta.app.modelo.ContenidoLibro;
import com.lecturabeta.app.modelo.SeccionLibro;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.jsoup.select.Elements;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Analizador fiel de archivos EPUB idéntico a la versión de escritorio:
 * respeta el orden exacto del spine (portada, portadilla, páginas en blanco,
 * información/créditos, advertencias, dedicatorias y capítulos).
 */
public class EpubParserServicio {

    public static class MetadatosEpub {
        public String titulo;
        public String autor;
        public byte[] bytesPortada;
    }

    public MetadatosEpub extraerMetadatos(File archivoEpub) throws IOException {
        MetadatosEpub meta = new MetadatosEpub();
        try (ZipFile zip = new ZipFile(archivoEpub)) {
            String rutaOpf = localizarRutaOpf(zip);
            if (rutaOpf == null) {
                meta.titulo = limpiarNombreArchivo(archivoEpub.getName());
                return meta;
            }
            String opfXml = leerEntradaTexto(zip, rutaOpf);
            if (opfXml == null) {
                meta.titulo = limpiarNombreArchivo(archivoEpub.getName());
                return meta;
            }

            Document opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser());
            Element titleEl = opfDoc.selectFirst("metadata title, metadata dc\\:title, title");
            Element creatorEl = opfDoc.selectFirst("metadata creator, metadata dc\\:creator, creator");

            meta.titulo = titleEl != null && !titleEl.text().trim().isEmpty()
                    ? titleEl.text().trim()
                    : limpiarNombreArchivo(archivoEpub.getName());
            meta.autor = creatorEl != null && !creatorEl.text().trim().isEmpty()
                    ? creatorEl.text().trim()
                    : "Autor desconocido";

            String baseDir = obtenerDirectorioPadre(rutaOpf);
            String hrefPortada = buscarHrefPortada(opfDoc);
            if (hrefPortada != null) {
                String rutaCompletaPortada = resolverRuta(baseDir, hrefPortada);
                meta.bytesPortada = leerEntradaBytes(zip, rutaCompletaPortada);
            }
        }
        return meta;
    }

    public ContenidoLibro extraerContenido(File archivoEpub) throws IOException {
        StringBuilder textoCompleto = new StringBuilder();
        List<Capitulo> capitulos = new ArrayList<>();
        List<SeccionLibro> secciones = new ArrayList<>();

        try (ZipFile zip = new ZipFile(archivoEpub)) {
            String rutaOpf = localizarRutaOpf(zip);
            if (rutaOpf == null) {
                return new ContenidoLibro("No se encontró la estructura OPF del EPUB.",
                        capitulos, secciones, 0, false);
            }
            String opfXml = leerEntradaTexto(zip, rutaOpf);
            if (opfXml == null) {
                return new ContenidoLibro("No se pudo leer el manifiesto del EPUB.",
                        capitulos, secciones, 0, false);
            }

            Document opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser());
            String baseDir = obtenerDirectorioPadre(rutaOpf);

            Map<String, String> manifestIdAHref = new LinkedHashMap<>();
            Map<String, String> manifestMediaType = new HashMap<>();
            for (Element item : opfDoc.select("manifest > item")) {
                String id = item.attr("id");
                String href = item.attr("href");
                String media = item.attr("media-type");
                if (!id.trim().isEmpty() && !href.trim().isEmpty()) {
                    manifestIdAHref.put(id, href);
                    manifestMediaType.put(id, media);
                }
            }

            List<String> spineHrefs = new ArrayList<>();
            for (Element itemref : opfDoc.select("spine > itemref")) {
                String idref = itemref.attr("idref");
                String href = manifestIdAHref.get(idref);
                String media = manifestMediaType.containsKey(idref) ? manifestMediaType.get(idref) : "";
                if (href != null && (media.isEmpty() || media.contains("html") || media.contains("xml"))) {
                    spineHrefs.add(resolverRuta(baseDir, href));
                }
            }

            if (spineHrefs.isEmpty()) {
                for (Map.Entry<String, String> entry : manifestIdAHref.entrySet()) {
                    String media = manifestMediaType.containsKey(entry.getKey())
                            ? manifestMediaType.get(entry.getKey()) : "";
                    if (media.contains("html")) {
                        spineHrefs.add(resolverRuta(baseDir, entry.getValue()));
                    }
                }
            }

            int indiceCap = 1;
            for (String rutaCapitulo : spineHrefs) {
                String html = leerEntradaTexto(zip, rutaCapitulo);
                if (html == null) {
                    continue;
                }
                Document docCap = Jsoup.parse(html);
                docCap.select("script, style, nav[epub\\:type=toc]").remove();

                String dirCapitulo = obtenerDirectorioPadre(rutaCapitulo);
                String tituloCap = extraerTituloCapitulo(docCap, indiceCap);
                byte[] imagenSeccion = extraerPrimeraImagenSeccion(zip, docCap, dirCapitulo);

                List<String> subPartes = extraerBloquesPorSaltoPagina(docCap);
                if (subPartes.isEmpty()) {
                    int pos = textoCompleto.length();
                    if (imagenSeccion != null) {
                        secciones.add(new SeccionLibro(tituloCap, pos, pos, "", imagenSeccion, true, false));
                        capitulos.add(new Capitulo(tituloCap, pos, pos));
                    } else {
                        secciones.add(new SeccionLibro(tituloCap, pos, pos, "", null, false, true));
                    }
                } else {
                    for (int p = 0; p < subPartes.size(); p++) {
                        String textoParte = subPartes.get(p);
                        byte[] imgParte = (p == 0) ? imagenSeccion : null;
                        if (textoParte.trim().isEmpty() && imgParte == null) {
                            int pos = textoCompleto.length();
                            secciones.add(new SeccionLibro(tituloCap, pos, pos, "", null, false, true));
                            continue;
                        }
                        if (textoParte.trim().isEmpty() && imgParte != null) {
                            int pos = textoCompleto.length();
                            secciones.add(new SeccionLibro(tituloCap, pos, pos, "", imgParte, true, false));
                            capitulos.add(new Capitulo(tituloCap, pos, pos));
                            continue;
                        }
                        if (textoCompleto.length() > 0) {
                            textoCompleto.append("\n\n");
                        }
                        int inicio = textoCompleto.length();
                        textoCompleto.append(textoParte);
                        int fin = textoCompleto.length();
                        capitulos.add(new Capitulo(tituloCap, inicio, fin));
                        secciones.add(new SeccionLibro(tituloCap, inicio, fin, textoParte, imgParte, false, false));
                    }
                }
                indiceCap++;
            }
        }

        boolean hayContenido = textoCompleto.length() > 0 || !secciones.isEmpty();
        return new ContenidoLibro(textoCompleto.toString(), capitulos, secciones, 0, hayContenido);
    }

    private byte[] extraerPrimeraImagenSeccion(ZipFile zip, Document docCap, String dirCapitulo) throws IOException {
        Element body = docCap.body();
        if (body == null) {
            return null;
        }
        Element img = body.selectFirst("img[src]");
        String src = img != null ? img.attr("src") : null;
        if (src == null || src.trim().isEmpty()) {
            Element svgImg = body.selectFirst("image[xlink\\:href], image[href]");
            if (svgImg != null) {
                src = svgImg.hasAttr("xlink:href") ? svgImg.attr("xlink:href") : svgImg.attr("href");
            }
        }
        if (src == null || src.trim().isEmpty()) {
            return null;
        }
        String rutaImagen = resolverRuta(dirCapitulo, src);
        return leerEntradaBytes(zip, rutaImagen);
    }

    private List<String> extraerBloquesPorSaltoPagina(Document docCap) {
        List<String> partes = new ArrayList<>();
        Element body = docCap.body();
        if (body == null) {
            return partes;
        }

        Elements bloques = body.select("h1, h2, h3, h4, p, blockquote, li, hr, div");
        StringBuilder actual = new StringBuilder();
        String ultimoTexto = "";

        for (Element el : bloques) {
            String tag = el.tagName().toLowerCase(Locale.ROOT);
            if ("div".equals(tag) && !el.select("h1, h2, h3, h4, p, blockquote, li, div").isEmpty()) {
                if (tieneSaltoPaginaExplicito(el) && !actual.toString().trim().isEmpty()) {
                    partes.add(actual.toString().trim());
                    actual.setLength(0);
                    ultimoTexto = "";
                }
                continue;
            }
            if (!el.parents().select("p, li, blockquote, h1, h2, h3, h4").isEmpty()) {
                continue;
            }

            if ("hr".equals(tag) || tieneSaltoPaginaExplicito(el)) {
                if (!actual.toString().trim().isEmpty()) {
                    partes.add(actual.toString().trim());
                    actual.setLength(0);
                    ultimoTexto = "";
                }
                if ("hr".equals(tag)) {
                    continue;
                }
            }

            String txt = el.text().replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
            if (txt.isEmpty()) {
                continue;
            }
            if (txt.equals(ultimoTexto) && !"li".equals(tag)) {
                continue;
            }
            ultimoTexto = txt;
            if (actual.length() > 0) {
                actual.append("\n\n");
            }
            actual.append(txt);
        }

        String remanente = actual.toString().trim();
        if (!remanente.isEmpty()) {
            partes.add(remanente);
        } else if (partes.isEmpty()) {
            String plano = body.text().replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
            if (!plano.isEmpty()) {
                partes.add(plano);
            }
        }
        return partes;
    }

    private boolean tieneSaltoPaginaExplicito(Element el) {
        String cls = el.className().toLowerCase(Locale.ROOT);
        String style = el.attr("style").toLowerCase(Locale.ROOT);
        return cls.contains("pagebreak")
                || style.contains("page-break-before: always")
                || style.contains("page-break-before:always")
                || style.contains("break-before: page")
                || style.contains("break-before:page");
    }

    private String localizarRutaOpf(ZipFile zip) throws IOException {
        String containerXml = leerEntradaTexto(zip, "META-INF/container.xml");
        if (containerXml != null) {
            Document doc = Jsoup.parse(containerXml, "", Parser.xmlParser());
            Element rootfile = doc.selectFirst("rootfile[full-path]");
            if (rootfile != null) {
                return rootfile.attr("full-path");
            }
        }
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.getName().toLowerCase(Locale.ROOT).endsWith(".opf")) {
                return entry.getName();
            }
        }
        return null;
    }

    private String buscarHrefPortada(Document opfDoc) {
        Element propCover = opfDoc.selectFirst("manifest > item[properties~=cover-image]");
        if (propCover != null) {
            return propCover.attr("href");
        }
        Element metaCover = opfDoc.selectFirst("metadata > meta[name=cover]");
        if (metaCover != null) {
            String coverId = metaCover.attr("content");
            if (!coverId.isEmpty()) {
                Element item = opfDoc.selectFirst("manifest > item[id=" + coverId + "]");
                if (item != null) {
                    return item.attr("href");
                }
            }
        }
        for (Element item : opfDoc.select("manifest > item")) {
            String media = item.attr("media-type").toLowerCase(Locale.ROOT);
            String id = item.attr("id").toLowerCase(Locale.ROOT);
            String href = item.attr("href").toLowerCase(Locale.ROOT);
            if (media.startsWith("image/") && (id.contains("cover") || href.contains("cover") || href.contains("portada"))) {
                return item.attr("href");
            }
        }
        return null;
    }

    private String extraerTituloCapitulo(Document docCap, int numero) {
        Element heading = docCap.selectFirst("h1, h2, h3, .tith1, .cap, .nota_de_autora, title");
        if (heading != null) {
            String t = heading.text().replace('\u00A0', ' ').trim();
            if (!t.isEmpty() && t.length() <= 90) {
                return t;
            }
        }
        return "Sección " + numero;
    }

    private String leerEntradaTexto(ZipFile zip, String ruta) throws IOException {
        byte[] bytes = leerEntradaBytes(zip, ruta);
        return bytes != null ? new String(bytes, StandardCharsets.UTF_8) : null;
    }

    private byte[] leerEntradaBytes(ZipFile zip, String ruta) throws IOException {
        ZipEntry entry = buscarEntrada(zip, ruta);
        if (entry == null) {
            return null;
        }
        try (InputStream is = zip.getInputStream(entry)) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                baos.write(buf, 0, n);
            }
            return baos.toByteArray();
        }
    }

    private ZipEntry buscarEntrada(ZipFile zip, String ruta) {
        if (ruta == null) {
            return null;
        }
        String normalizada = ruta.replace('\\', '/');
        while (normalizada.startsWith("/")) {
            normalizada = normalizada.substring(1);
        }
        ZipEntry entry = zip.getEntry(normalizada);
        if (entry != null) {
            return entry;
        }
        try {
            String decodificada = URLDecoder.decode(normalizada.replace("+", "%2B"), "UTF-8");
            entry = zip.getEntry(decodificada);
            if (entry != null) {
                return entry;
            }
        } catch (Exception ignored) {
        }
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry cand = entries.nextElement();
            if (cand.getName().equalsIgnoreCase(normalizada)) {
                return cand;
            }
        }
        return null;
    }

    private String obtenerDirectorioPadre(String ruta) {
        int idx = ruta.lastIndexOf('/');
        return idx >= 0 ? ruta.substring(0, idx + 1) : "";
    }

    private String resolverRuta(String baseDir, String href) {
        String sinAncla = href;
        int hash = sinAncla.indexOf('#');
        if (hash >= 0) {
            sinAncla = sinAncla.substring(0, hash);
        }
        if (sinAncla.startsWith("/")) {
            return sinAncla.substring(1);
        }
        String combinada = baseDir + sinAncla;
        String[] partes = combinada.split("/");
        List<String> limpias = new ArrayList<>();
        for (String p : partes) {
            if (p.isEmpty() || ".".equals(p)) {
                continue;
            }
            if ("..".equals(p)) {
                if (!limpias.isEmpty()) {
                    limpias.remove(limpias.size() - 1);
                }
            } else {
                limpias.add(p);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limpias.size(); i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(limpias.get(i));
        }
        return sb.toString();
    }

    private String limpiarNombreArchivo(String nombre) {
        int punto = nombre.lastIndexOf('.');
        return punto > 0 ? nombre.substring(0, punto) : nombre;
    }
}
