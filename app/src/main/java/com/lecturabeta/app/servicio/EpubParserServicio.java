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
 * Qué hace:
 * Analizador fiel de archivos EPUB (idéntico a la versión de escritorio). Abre el archivo EPUB
 * como un ZIP, extrae sus metadatos (título, autor y portada) y lee todo su contenido respetando
 * el orden exacto del spine (portada, portadilla, páginas en blanco, información/créditos,
 * advertencias, dedicatorias y capítulos).
 *
 * Qué necesita para funcionar:
 * - Un archivo EPUB válido en el dispositivo ({@link File}).
 * - La librería externa Jsoup para leer y analizar archivos XML y HTML internos.
 * - Las clases estándar de Java ({@link ZipFile}) para descomprimir las entradas del EPUB.
 * - Las clases de modelo {@link Capitulo}, {@link ContenidoLibro} y {@link SeccionLibro}.
 */
public class EpubParserServicio {

    /**
     * Qué hace:
     * Contenedor simple de datos que guarda la información básica (metadatos) extraída de un EPUB:
     * el título, el autor y los bytes crudos de la imagen de portada.
     *
     * Qué necesita para funcionar:
     * Solo se rellena con texto y un arreglo de bytes desde {@link #extraerMetadatos(File)}.
     */
    public static class MetadatosEpub {
        public String titulo;
        public String autor;
        public byte[] bytesPortada;
    }

    /**
     * Qué hace:
     * Abre el archivo EPUB y extrae su título, autor y los bytes de la imagen de portada.
     * Si algún dato falta o no existe el archivo OPF, usa valores de respaldo (como el nombre del archivo).
     *
     * Qué necesita para funcionar:
     * - {@code archivoEpub}: el archivo {@link File} del libro EPUB existente en disco.
     * - {@link ZipFile} de Java para abrir el paquete EPUB y Jsoup para leer el XML del OPF.
     */
    public MetadatosEpub extraerMetadatos(File archivoEpub) throws IOException {
        MetadatosEpub meta = new MetadatosEpub();
        // Un archivo EPUB es en realidad un archivo ZIP; se abre para leer su índice (archivo OPF)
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

            // Analiza el XML del archivo OPF con Jsoup para buscar etiquetas de título y autor
            Document opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser());
            Element titleEl = opfDoc.selectFirst("metadata title, metadata dc\\:title, title");
            Element creatorEl = opfDoc.selectFirst("metadata creator, metadata dc\\:creator, creator");

            meta.titulo = titleEl != null && !titleEl.text().trim().isEmpty()
                    ? titleEl.text().trim()
                    : limpiarNombreArchivo(archivoEpub.getName());
            meta.autor = creatorEl != null && !creatorEl.text().trim().isEmpty()
                    ? creatorEl.text().trim()
                    : "Autor desconocido";

            // Resuelve la ruta relativa de la portada dentro del ZIP y lee sus bytes
            String baseDir = obtenerDirectorioPadre(rutaOpf);
            String hrefPortada = buscarHrefPortada(opfDoc);
            if (hrefPortada != null) {
                String rutaCompletaPortada = resolverRuta(baseDir, hrefPortada);
                meta.bytesPortada = leerEntradaBytes(zip, rutaCompletaPortada);
            }
        }
        return meta;
    }

    /**
     * Qué hace:
     * Lee el texto completo, las imágenes y la lista de capítulos y secciones de un archivo EPUB,
     * manteniendo el orden oficial de lectura definido en el spine del libro.
     *
     * Qué necesita para funcionar:
     * - {@code archivoEpub}: el archivo {@link File} del EPUB a leer.
     * - {@link ZipFile} para acceder a los archivos internos y Jsoup para limpiar y extraer texto de cada XHTML.
     */
    public ContenidoLibro extraerContenido(File archivoEpub) throws IOException {
        StringBuilder textoCompleto = new StringBuilder();
        List<Capitulo> capitulos = new ArrayList<>();
        List<SeccionLibro> secciones = new ArrayList<>();

        try (ZipFile zip = new ZipFile(archivoEpub)) {
            // 1. Localiza y lee el archivo OPF (el "índice maestro" del EPUB)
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

            // 2. Lee el <manifest>: tabla que relaciona cada ID con la ruta real (href) y su tipo de archivo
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

            // 3. Lee el <spine>: define el orden exacto en que deben aparecer los capítulos y páginas del libro
            List<String> spineHrefs = new ArrayList<>();
            for (Element itemref : opfDoc.select("spine > itemref")) {
                String idref = itemref.attr("idref");
                String href = manifestIdAHref.get(idref);
                String media = manifestMediaType.containsKey(idref) ? manifestMediaType.get(idref) : "";
                if (href != null && (media.isEmpty() || media.contains("html") || media.contains("xml"))) {
                    spineHrefs.add(resolverRuta(baseDir, href));
                }
            }

            // Respaldo: si el spine vino vacío, toma todos los archivos HTML del manifiesto en orden
            if (spineHrefs.isEmpty()) {
                for (Map.Entry<String, String> entry : manifestIdAHref.entrySet()) {
                    String media = manifestMediaType.containsKey(entry.getKey())
                            ? manifestMediaType.get(entry.getKey()) : "";
                    if (media.contains("html")) {
                        spineHrefs.add(resolverRuta(baseDir, entry.getValue()));
                    }
                }
            }

            // 4. Recorre cada archivo HTML del spine para extraer su título, imagen principal y bloques de texto
            int indiceCap = 1;
            for (String rutaCapitulo : spineHrefs) {
                String html = leerEntradaTexto(zip, rutaCapitulo);
                if (html == null) {
                    continue;
                }
                Document docCap = Jsoup.parse(html);
                // Elimina código, estilos CSS y tablas de contenido ocultas para que no aparezcan como texto
                docCap.select("script, style, nav[epub\\:type=toc]").remove();

                String dirCapitulo = obtenerDirectorioPadre(rutaCapitulo);
                String tituloCap = extraerTituloCapitulo(docCap, indiceCap);
                byte[] imagenSeccion = extraerPrimeraImagenSeccion(zip, docCap, dirCapitulo);
                // Detecta el encabezado visual del inicio de capítulo (número + nombre) y lo separa del cuerpo narrativo
                String[] encabezado = extraerEncabezadoCapitulo(docCap);
                String encNum = encabezado[0];
                String encSub = encabezado[1];
                if (!encNum.isEmpty() && !encSub.isEmpty()) {
                    tituloCap = encNum + ". " + encSub;
                } else if (!encNum.isEmpty()) {
                    tituloCap = encNum;
                }

                // Divide el HTML en sub-bloques si contiene saltos de página explícitos o separadores <hr>
                List<String> subPartes = extraerBloquesPorSaltoPagina(docCap);
                if (subPartes.isEmpty()) {
                    // Si no hay texto, registra la sección como página de solo imagen o página en blanco
                    int pos = textoCompleto.length();
                    if (imagenSeccion != null) {
                        secciones.add(new SeccionLibro(tituloCap, pos, pos, "", imagenSeccion, true, false, encNum, encSub));
                        capitulos.add(new Capitulo(tituloCap, pos, pos));
                    } else if (!encNum.isEmpty() || !encSub.isEmpty()) {
                        secciones.add(new SeccionLibro(tituloCap, pos, pos, "", null, false, false, encNum, encSub));
                        capitulos.add(new Capitulo(tituloCap, pos, pos));
                    } else {
                        secciones.add(new SeccionLibro(tituloCap, pos, pos, "", null, false, true));
                    }
                } else {
                    // Si hay texto, agrega cada sub-bloque y calcula su posición de inicio y fin en el texto global
                    for (int p = 0; p < subPartes.size(); p++) {
                        String textoParte = subPartes.get(p);
                        // La imagen y el encabezado visual de capítulo solo van en la primera parte de la sección
                        byte[] imgParte = (p == 0) ? imagenSeccion : null;
                        String numParte = (p == 0) ? encNum : "";
                        String subParte = (p == 0) ? encSub : "";
                        if (textoParte.trim().isEmpty() && imgParte == null) {
                            int pos = textoCompleto.length();
                            secciones.add(new SeccionLibro(tituloCap, pos, pos, "", null, false, true));
                            continue;
                        }
                        if (textoParte.trim().isEmpty() && imgParte != null) {
                            int pos = textoCompleto.length();
                            secciones.add(new SeccionLibro(tituloCap, pos, pos, "", imgParte, true, false, numParte, subParte));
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
                        secciones.add(new SeccionLibro(tituloCap, inicio, fin, textoParte, imgParte, false, false, numParte, subParte));
                    }
                }
                indiceCap++;
            }
        }

        boolean hayContenido = textoCompleto.length() > 0 || !secciones.isEmpty();
        return new ContenidoLibro(textoCompleto.toString(), capitulos, secciones, 0, hayContenido);
    }

    /**
     * Qué hace:
     * Busca la primera imagen dentro del HTML de un capítulo (ya sea etiqueta {@code <img>} o
     * {@code <image>} dentro de un SVG) y devuelve sus bytes desde el archivo ZIP.
     *
     * Qué necesita para funcionar:
     * - {@code zip}: el archivo EPUB abierto.
     * - {@code docCap}: el documento HTML del capítulo analizado con Jsoup.
     * - {@code dirCapitulo}: la carpeta base del capítulo para resolver rutas relativas de imágenes.
     */
    private byte[] extraerPrimeraImagenSeccion(ZipFile zip, Document docCap, String dirCapitulo) throws IOException {
        Element body = docCap.body();
        if (body == null) {
            return null;
        }
        // Primero busca una etiqueta HTML estándar <img src="...">
        Element img = body.selectFirst("img[src]");
        String src = img != null ? img.attr("src") : null;
        // Si no encuentra, busca imágenes incrustadas en etiquetas SVG (muy común en portadas EPUB)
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

    /**
     * Qué hace:
     * Extrae el texto de un capítulo HTML en bloques ordenados y lo divide en partes separadas cada vez
     * que detecta un salto de página explícito o una línea divisoria {@code <hr>}.
     *
     * Qué necesita para funcionar:
     * - {@code docCap}: el documento HTML del capítulo ya analizado por Jsoup.
     */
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
            // Si es un <div> contenedor que tiene otros párrafos o títulos adentro, no lee su texto para no duplicarlo,
            // pero sí respeta si ese <div> marca un salto de página
            if ("div".equals(tag) && !el.select("h1, h2, h3, h4, p, blockquote, li, div").isEmpty()) {
                if (tieneSaltoPaginaExplicito(el) && !actual.toString().trim().isEmpty()) {
                    partes.add(actual.toString().trim());
                    actual.setLength(0);
                    ultimoTexto = "";
                }
                continue;
            }
            // Omite elementos que ya están dentro de un párrafo, lista, cita o título para evitar texto repetido
            if (!el.parents().select("p, li, blockquote, h1, h2, h3, h4").isEmpty()) {
                continue;
            }

            // Si encuentra un separador <hr> o un estilo CSS de salto de página, cierra el bloque actual y empieza otro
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

            // Limpia espacios duros (\u00A0) y múltiples espacios seguidos
            String txt = el.text().replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
            if (txt.isEmpty()) {
                continue;
            }
            // Evita agregar dos veces el mismo texto consecutivo (excepto en elementos de lista)
            if (txt.equals(ultimoTexto) && !"li".equals(tag)) {
                continue;
            }
            ultimoTexto = txt;
            if (actual.length() > 0) {
                actual.append("\n\n");
            }
            actual.append(txt);
        }

        // Agrega el texto sobrante del último bloque, o usa todo el texto plano del <body> si no había etiquetas de bloque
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

    /**
     * Qué hace:
     * Revisa si un elemento HTML indica un salto de página forzado mediante su clase CSS o su atributo {@code style}.
     *
     * Qué necesita para funcionar:
     * - {@code el}: el elemento HTML de Jsoup a inspeccionar.
     */
    private boolean tieneSaltoPaginaExplicito(Element el) {
        String cls = el.className().toLowerCase(Locale.ROOT);
        String style = el.attr("style").toLowerCase(Locale.ROOT);
        return cls.contains("pagebreak")
                || style.contains("page-break-before: always")
                || style.contains("page-break-before:always")
                || style.contains("break-before: page")
                || style.contains("break-before:page");
    }

    /**
     * Qué hace:
     * Encuentra la ruta interna del archivo {@code .opf} (el archivo principal que describe el EPUB).
     * Primero consulta el archivo estándar {@code META-INF/container.xml} y, si falla, busca cualquier archivo {@code .opf} en el ZIP.
     *
     * Qué necesita para funcionar:
     * - {@code zip}: el archivo EPUB abierto como {@link ZipFile}.
     * - Jsoup para leer el XML de {@code container.xml}.
     */
    private String localizarRutaOpf(ZipFile zip) throws IOException {
        // Método oficial: leer META-INF/container.xml y tomar el atributo full-path de <rootfile>
        String containerXml = leerEntradaTexto(zip, "META-INF/container.xml");
        if (containerXml != null) {
            Document doc = Jsoup.parse(containerXml, "", Parser.xmlParser());
            Element rootfile = doc.selectFirst("rootfile[full-path]");
            if (rootfile != null) {
                return rootfile.attr("full-path");
            }
        }
        // Respaldo: recorrer todas las entradas del ZIP buscando la primera que termine en ".opf"
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.getName().toLowerCase(Locale.ROOT).endsWith(".opf")) {
                return entry.getName();
            }
        }
        return null;
    }

    /**
     * Qué hace:
     * Busca dentro del documento OPF la ruta relativa ({@code href}) de la imagen de portada del libro.
     * Intenta tres formas distintas para ser compatible con EPUB 3, EPUB 2 y libros mal etiquetados.
     *
     * Qué necesita para funcionar:
     * - {@code opfDoc}: el documento XML del archivo OPF ya analizado con Jsoup.
     */
    private String buscarHrefPortada(Document opfDoc) {
        // 1. Estándar EPUB 3: el elemento del manifiesto tiene la propiedad "cover-image"
        Element propCover = opfDoc.selectFirst("manifest > item[properties~=cover-image]");
        if (propCover != null) {
            return propCover.attr("href");
        }
        // 2. Estándar EPUB 2: una etiqueta <meta name="cover" content="id_imagen"> apunta al ítem del manifiesto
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
        // 3. Respaldo por nombre: busca cualquier imagen en el manifiesto cuyo id o archivo contenga "cover" o "portada"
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

    /**
     * Qué hace:
     * Detecta al inicio de un documento XHTML de capítulo el número y/o nombre del capítulo
     * (por ejemplo "2" + "Josh", o "CAPÍTULO 18" + "La manipuladora") antes de que comience el
     * cuerpo narrativo, los remueve del DOM para que no salgan duplicados como párrafo normal
     * y devuelve un arreglo de 2 elementos: [encabezadoNumero, encabezadoSubtitulo].
     *
     * Qué necesita para funcionar:
     * - {@code docCap}: el documento HTML del capítulo analizado con Jsoup.
     */
    private String[] extraerEncabezadoCapitulo(Document docCap) {
        Element body = docCap.body();
        if (body == null) {
            return new String[]{"", ""};
        }
        Elements candidatos = body.select("h1, h2, h3, h4, p");
        List<Element> encabezados = new ArrayList<>();

        for (Element el : candidatos) {
            if (!el.parents().select("h1, h2, h3, h4, p, li, blockquote").isEmpty()) {
                continue;
            }
            String txt = el.text().replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
            if (txt.isEmpty()) {
                continue;
            }
            String tag = el.tagName().toLowerCase(Locale.ROOT);
            String cls = el.className().toLowerCase(Locale.ROOT);
            boolean esHeading = tag.equals("h1") || tag.equals("h2") || tag.equals("h3") || tag.equals("h4");
            boolean esClaseTitulo = cls.contains("chap") || cls.contains("cap") || cls.contains("tit")
                    || cls.contains("num") || cls.contains("head") || cls.contains("sub");
            boolean pareceCortoDeCabecera = txt.length() <= 65 && !txt.startsWith("—") && !txt.startsWith("-")
                    && !txt.startsWith("\"") && !txt.startsWith("«");

            // Solo aceptamos elementos de encabezado al principio del capítulo (antes del primer párrafo largo)
            if ((esHeading || (esClaseTitulo && pareceCortoDeCabecera)) && txt.length() <= 90) {
                encabezados.add(el);
                if (encabezados.size() >= 2) {
                    break;
                }
            } else if (encabezados.size() == 1 && pareceCortoDeCabecera && txt.length() <= 45
                    && !txt.endsWith(".") && !txt.endsWith("?") && !txt.endsWith("!")) {
                // Caso común: <h1>2</h1> seguido de <p>Josh</p> (nombre del personaje/capítulo)
                encabezados.add(el);
                break;
            } else {
                // Llegó el primer párrafo de lectura normal; detenemos la búsqueda de encabezado
                break;
            }
        }

        if (encabezados.isEmpty()) {
            return new String[]{"", ""};
        }

        String linea1 = encabezados.get(0).text().replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
        String linea2 = encabezados.size() >= 2
                ? encabezados.get(1).text().replace('\u00A0', ' ').replaceAll("\\s+", " ").trim()
                : "";

        // Si vino todo en una sola línea como "CAPÍTULO 18: La manipuladora" o "2. Josh", lo divide en 2 líneas
        if (linea2.isEmpty()) {
            String[] sep = linea1.split("\\s*[:—–\\-]\\s+|(?<=^\\d{1,3})\\.\\s+", 2);
            if (sep.length == 2 && !sep[0].trim().isEmpty() && !sep[1].trim().isEmpty()) {
                linea1 = sep[0].trim();
                linea2 = sep[1].trim();
            }
        }

        // Remueve estos elementos del documento para que no aparezcan duplicados en el cuerpo del texto
        for (Element el : encabezados) {
            el.remove();
        }

        // Normaliza el resultado en [numero, nombre]:
        // - Si solo hay número (ej. "14" o "CAPÍTULO 14"), usa "Capítulo" como nombre por defecto.
        // - Si hay número y nombre (ej. "16" + "Josh" o "CAPÍTULO 18" + "La manipuladora"), conserva ambos.
        String numFinal;
        String nomFinal;
        if (!linea2.isEmpty()) {
            if (pareceNumeroCapitulo(linea1) && !pareceNumeroCapitulo(linea2)) {
                numFinal = linea1;
                nomFinal = linea2;
            } else if (!pareceNumeroCapitulo(linea1) && pareceNumeroCapitulo(linea2)) {
                nomFinal = linea1;
                numFinal = linea2;
            } else {
                numFinal = linea1;
                nomFinal = linea2;
            }
        } else {
            String soloNum = extraerSoloNumeroDeCapitulo(linea1);
            if (!soloNum.isEmpty()) {
                nomFinal = "Capítulo";
                numFinal = soloNum;
            } else {
                nomFinal = linea1;
                numFinal = "";
            }
        }
        return new String[]{numFinal, nomFinal};
    }

    /**
     * Qué hace: Indica si un texto corto corresponde a un número o etiqueta de capítulo
     * (por ejemplo "2", "22", "CAPÍTULO 18", "Capítulo IV", "Chapter 5").
     * Qué necesita para funcionar: La cadena de texto a evaluar.
     */
    private boolean pareceNumeroCapitulo(String texto) {
        if (texto == null) return false;
        String t = texto.trim().toLowerCase(Locale.ROOT);
        return t.matches("^\\d{1,4}$")
                || t.matches("^(cap[ií]tulo|chapter|cap\\.?|parte|part)\\s*[\\divxlc]+$");
    }

    /**
     * Qué hace: Si la línea es únicamente un número de capítulo (ej. "14" o "CAPÍTULO 14"),
     * devuelve el número limpio ("14") para mostrar "Capítulo" arriba y el número debajo.
     * Qué necesita para funcionar: La cadena de texto a evaluar.
     */
    private String extraerSoloNumeroDeCapitulo(String texto) {
        if (texto == null) return "";
        String t = texto.trim();
        if (t.matches("^\\d{1,4}$")) {
            return t;
        }
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.matches("^(cap[ií]tulo|chapter|cap\\.?)\\s+[\\divxlc]+$")) {
            int sp = t.lastIndexOf(' ');
            if (sp >= 0 && sp + 1 < t.length()) {
                return t.substring(sp + 1).trim();
            }
        }
        return "";
    }

    /**
     * Qué hace:
     * Intenta obtener el título visible de un capítulo buscando encabezados ({@code h1}, {@code h2}, etc.)
     * o la etiqueta {@code title}. Si no encuentra un título corto válido, genera "Sección N".
     *
     * Qué necesita para funcionar:
     * - {@code docCap}: documento HTML del capítulo analizado con Jsoup.
     * - {@code numero}: número secuencial de la sección para usarlo como título de respaldo.
     */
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

    /**
     * Qué hace:
     * Lee un archivo interno del ZIP y lo convierte a texto en formato UTF-8.
     *
     * Qué necesita para funcionar:
     * - {@code zip}: el archivo EPUB abierto.
     * - {@code ruta}: la ruta interna del archivo dentro del ZIP.
     */
    private String leerEntradaTexto(ZipFile zip, String ruta) throws IOException {
        byte[] bytes = leerEntradaBytes(zip, ruta);
        return bytes != null ? new String(bytes, StandardCharsets.UTF_8) : null;
    }

    /**
     * Qué hace:
     * Lee todos los bytes de un archivo interno del ZIP (sirve tanto para texto como para imágenes).
     *
     * Qué necesita para funcionar:
     * - {@code zip}: el archivo EPUB abierto.
     * - {@code ruta}: la ruta interna del archivo que se desea leer.
     */
    private byte[] leerEntradaBytes(ZipFile zip, String ruta) throws IOException {
        ZipEntry entry = buscarEntrada(zip, ruta);
        if (entry == null) {
            return null;
        }
        // Lee el flujo del ZIP en bloques de 8 KB y los acumula en memoria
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

    /**
     * Qué hace:
     * Localiza una entrada ({@link ZipEntry}) dentro del ZIP aunque tenga barras invertidas,
     * caracteres codificados como URL (por ejemplo {@code %20}) o diferencias entre mayúsculas y minúsculas.
     *
     * Qué necesita para funcionar:
     * - {@code zip}: el archivo EPUB abierto.
     * - {@code ruta}: la ruta interna a buscar.
     */
    private ZipEntry buscarEntrada(ZipFile zip, String ruta) {
        if (ruta == null) {
            return null;
        }
        // Normaliza barras invertidas y quita barras iniciales "/"
        String normalizada = ruta.replace('\\', '/');
        while (normalizada.startsWith("/")) {
            normalizada = normalizada.substring(1);
        }
        // Intento 1: búsqueda directa exacta
        ZipEntry entry = zip.getEntry(normalizada);
        if (entry != null) {
            return entry;
        }
        // Intento 2: decodifica caracteres especiales de URL (ej. %20 -> espacio) conservando el signo "+"
        try {
            String decodificada = URLDecoder.decode(normalizada.replace("+", "%2B"), "UTF-8");
            entry = zip.getEntry(decodificada);
            if (entry != null) {
                return entry;
            }
        } catch (Exception ignored) {
        }
        // Intento 3: recorre todo el ZIP ignorando mayúsculas y minúsculas
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry cand = entries.nextElement();
            if (cand.getName().equalsIgnoreCase(normalizada)) {
                return cand;
            }
        }
        return null;
    }

    /**
     * Qué hace:
     * Obtiene la carpeta que contiene a un archivo dentro del ZIP (por ejemplo, de "OEBPS/content.opf" devuelve "OEBPS/").
     *
     * Qué necesita para funcionar:
     * - {@code ruta}: cadena con la ruta del archivo dentro del ZIP.
     */
    private String obtenerDirectorioPadre(String ruta) {
        int idx = ruta.lastIndexOf('/');
        return idx >= 0 ? ruta.substring(0, idx + 1) : "";
    }

    /**
     * Qué hace:
     * Combina una carpeta base con una ruta relativa (como "../Images/portada.jpg") y devuelve
     * la ruta limpia dentro del ZIP, eliminando anclas ({@code #seccion}) y resolviendo {@code .} y {@code ..}.
     *
     * Qué necesita para funcionar:
     * - {@code baseDir}: carpeta base donde está el archivo actual.
     * - {@code href}: ruta relativa o absoluta del recurso referenciado.
     */
    private String resolverRuta(String baseDir, String href) {
        // Quita cualquier ancla de enlace interno (lo que va después de "#")
        String sinAncla = href;
        int hash = sinAncla.indexOf('#');
        if (hash >= 0) {
            sinAncla = sinAncla.substring(0, hash);
        }
        if (sinAncla.startsWith("/")) {
            return sinAncla.substring(1);
        }
        // Divide la ruta por "/" y resuelve carpetas actuales "." y carpetas padre ".."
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

    /**
     * Qué hace:
     * Quita la extensión del nombre de un archivo (por ejemplo, "libro.epub" pasa a ser "libro")
     * para usarlo como título de respaldo.
     *
     * Qué necesita para funcionar:
     * - {@code nombre}: nombre original del archivo.
     */
    private String limpiarNombreArchivo(String nombre) {
        int punto = nombre.lastIndexOf('.');
        return punto > 0 ? nombre.substring(0, punto) : nombre;
    }
}
