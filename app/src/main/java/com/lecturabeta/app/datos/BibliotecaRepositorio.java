package com.lecturabeta.app.datos;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.lecturabeta.app.modelo.Anotacion;
import com.lecturabeta.app.modelo.Libro;
import com.lecturabeta.app.modelo.Marcador;
import com.lecturabeta.app.modelo.PreferenciasLector;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Repositorio encargado de leer y guardar todos los datos de la app en archivos JSON usando Gson
 * (con la misma estructura que la versión de escritorio).
 * Sirve para mantener en memoria y en el almacenamiento del teléfono el catálogo completo de libros,
 * favoritos, calificaciones, preferencias del lector, subrayados, notas y marcadores.
 */
public class BibliotecaRepositorio {

    // Indica a Gson el tipo exacto List<Libro> para poder convertir el JSON en una lista de libros.
    private static final Type TIPO_LISTA = new TypeToken<List<Libro>>() { }.getType();
    private static BibliotecaRepositorio instancia;

    /**
     * Clase auxiliar que agrupa en un solo objeto las anotaciones (subrayados/notas)
     * y los marcadores de un mismo libro para guardarlos juntos en su archivo JSON.
     */
    public static class DatosAnotacionLibro {
        private List<Anotacion> anotaciones = new ArrayList<>();
        private List<Marcador> marcadores = new ArrayList<>();

        /**
         * Qué hace: Devuelve la lista de anotaciones del libro; si por alguna razón es nula,
         * crea una lista vacía para evitar errores al usarla.
         * Qué necesita para funcionar: Usa el atributo interno anotaciones.
         */
        public List<Anotacion> getAnotaciones() {
            if (anotaciones == null) {
                anotaciones = new ArrayList<>();
            }
            return anotaciones;
        }

        /**
         * Qué hace: Reemplaza la lista de anotaciones del libro.
         * Qué necesita para funcionar: Recibe la nueva lista anotaciones.
         */
        public void setAnotaciones(List<Anotacion> anotaciones) {
            this.anotaciones = anotaciones;
        }

        /**
         * Qué hace: Devuelve la lista de marcadores del libro; si es nula, la inicializa vacía.
         * Qué necesita para funcionar: Usa el atributo interno marcadores.
         */
        public List<Marcador> getMarcadores() {
            if (marcadores == null) {
                marcadores = new ArrayList<>();
            }
            return marcadores;
        }

        /**
         * Qué hace: Reemplaza la lista de marcadores del libro.
         * Qué necesita para funcionar: Recibe la nueva lista marcadores.
         */
        public void setMarcadores(List<Marcador> marcadores) {
            this.marcadores = marcadores;
        }
    }

    /**
     * Qué hace: Devuelve la única instancia compartida del repositorio (patrón Singleton).
     * Si todavía no existe, la crea una sola vez. Es synchronized para ser segura con múltiples hilos.
     * Qué necesita para funcionar: Recibe un Context de Android para inicializar las rutas de almacenamiento.
     */
    public static synchronized BibliotecaRepositorio obtener(Context ctx) {
        if (instancia == null) {
            instancia = new BibliotecaRepositorio(ctx.getApplicationContext());
        }
        return instancia;
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final List<Libro> libros = new ArrayList<>();
    private PreferenciasLector preferencias;

    /**
     * Qué hace: Constructor privado que prepara las carpetas de almacenamiento y carga
     * desde el disco los libros y las preferencias guardadas.
     * Qué necesita para funcionar: Recibe el Context de la aplicación y llama a Almacenamiento.init() y cargarTodo().
     */
    private BibliotecaRepositorio(Context ctx) {
        Almacenamiento.init(ctx);
        cargarTodo();
    }

    /**
     * Qué hace: Lee los archivos "biblioteca.json" y "preferencias.json" desde el almacenamiento
     * del dispositivo y carga su contenido en memoria. Si no existen o fallan, usa valores vacíos/por defecto.
     * Qué necesita para funcionar: Usa Almacenamiento para ubicar los archivos, Gson para leer el JSON
     * y synchronized para evitar conflictos si otro hilo lee o escribe al mismo tiempo.
     */
    public synchronized void cargarTodo() {
        libros.clear();
        File archivoBib = Almacenamiento.archivoBiblioteca();
        if (archivoBib.exists()) {
            // Abre el archivo en UTF-8 para leer bien tildes y caracteres especiales;
            // el bloque try-with-resources cierra el archivo automáticamente al terminar.
            try (Reader r = new InputStreamReader(new FileInputStream(archivoBib), StandardCharsets.UTF_8)) {
                List<Libro> cargados = gson.fromJson(r, TIPO_LISTA);
                if (cargados != null) {
                    libros.addAll(cargados);
                }
            } catch (Exception ex) {
                System.err.println("Error leyendo biblioteca.json: " + ex.getMessage());
            }
        }

        File archivoPref = Almacenamiento.archivoPreferencias();
        if (archivoPref.exists()) {
            try (Reader r = new InputStreamReader(new FileInputStream(archivoPref), StandardCharsets.UTF_8)) {
                preferencias = gson.fromJson(r, PreferenciasLector.class);
            } catch (Exception ex) {
                System.err.println("Error leyendo preferencias.json: " + ex.getMessage());
            }
        }
        // Si nunca se guardaron preferencias o hubo un error al leerlas, crea unas nuevas por defecto.
        if (preferencias == null) {
            preferencias = new PreferenciasLector();
        }
    }

    /**
     * Qué hace: Devuelve una copia nueva de la lista completa de libros en la biblioteca
     * (se devuelve una copia para que cambios externos no dañen la lista interna).
     * Qué necesita para funcionar: Usa la lista interna libros con acceso sincronizado.
     */
    public synchronized List<Libro> obtenerLibros() {
        return new ArrayList<>(libros);
    }

    /**
     * Qué hace: Filtra y devuelve una lista únicamente con los libros marcados como favoritos.
     * Qué necesita para funcionar: Recorre la lista interna libros y revisa isFavorito() en cada uno.
     */
    public synchronized List<Libro> obtenerFavoritos() {
        List<Libro> favs = new ArrayList<>();
        for (Libro l : libros) {
            if (l.isFavorito()) {
                favs.add(l);
            }
        }
        return favs;
    }

    /**
     * Qué hace: Busca un libro por su identificador único y lo devuelve, o null si no existe.
     * Qué necesita para funcionar: Recibe el texto id y recorre la lista interna libros.
     */
    public synchronized Libro buscar(String id) {
        if (id == null) {
            return null;
        }
        for (Libro l : libros) {
            if (id.equals(l.getId())) {
                return l;
            }
        }
        return null;
    }

    /**
     * Qué hace: Guarda un libro en la biblioteca y actualiza el archivo JSON en el disco.
     * Si el libro ya existía (mismo id), lo actualiza en su posición; si es nuevo, lo agrega al principio.
     * Qué necesita para funcionar: Recibe el objeto Libro, actualiza la lista libros y llama a guardarBibliotecaEnDisco().
     */
    public synchronized void guardar(Libro libro) {
        if (libro == null) {
            return;
        }
        // Busca si ya existe un libro con el mismo id para decidir si actualizar o insertar.
        int idx = -1;
        for (int i = 0; i < libros.size(); i++) {
            if (libros.get(i).getId().equals(libro.getId())) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) {
            libros.set(idx, libro);
        } else {
            libros.add(0, libro);
        }
        guardarBibliotecaEnDisco();
    }

    /**
     * Qué hace: Cambia la calificación (estrellas) de un libro específico y guarda el cambio en disco.
     * Qué necesita para funcionar: Recibe el libroId y la nueva calificacion; usa buscar() y guardarBibliotecaEnDisco().
     */
    public synchronized void actualizarCalificacion(String libroId, int calificacion) {
        Libro l = buscar(libroId);
        if (l != null) {
            l.setCalificacion(calificacion);
            guardarBibliotecaEnDisco();
        }
    }

    /**
     * Qué hace: Marca o desmarca un libro como favorito y guarda el cambio en disco.
     * Qué necesita para funcionar: Recibe el libroId y el valor booleano favorito; usa buscar() y guardarBibliotecaEnDisco().
     */
    public synchronized void actualizarFavorito(String libroId, boolean favorito) {
        Libro l = buscar(libroId);
        if (l != null) {
            l.setFavorito(favorito);
            guardarBibliotecaEnDisco();
        }
    }

    /**
     * Qué hace: Elimina un libro de la biblioteca y borra del teléfono todos sus archivos asociados
     * (la copia del libro, la imagen de portada y su archivo de anotaciones), luego guarda la lista actualizada.
     * Qué necesita para funcionar: Recibe el id del libro, usa un Iterator para quitarlo de la lista de forma segura,
     * Almacenamiento para ubicar sus anotaciones y guardarBibliotecaEnDisco().
     */
    public synchronized void eliminar(String id) {
        // Se usa Iterator para poder eliminar el elemento mientras se recorre la lista sin lanzar errores.
        Iterator<Libro> it = libros.iterator();
        while (it.hasNext()) {
            Libro l = it.next();
            if (l.getId().equals(id)) {
                if (l.getRutaCopiaLocal() != null) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(l.getRutaCopiaLocal()).delete();
                }
                if (l.getRutaPortada() != null) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(l.getRutaPortada()).delete();
                }
                //noinspection ResultOfMethodCallIgnored
                Almacenamiento.archivoAnotaciones(id).delete();
                CacheContenidoLibro.invalidar(id);
                it.remove();
                break;
            }
        }
        guardarBibliotecaEnDisco();
    }

    /**
     * Qué hace: Carga desde el disco las anotaciones y marcadores guardados para un libro específico.
     * Si el archivo aún no existe o ocurre un error al leerlo, devuelve un objeto DatosAnotacionLibro vacío.
     * Qué necesita para funcionar: Recibe el libroId, usa Almacenamiento.archivoAnotaciones() y Gson.
     */
    public synchronized DatosAnotacionLibro cargarAnotacionesLibro(String libroId) {
        File archivo = Almacenamiento.archivoAnotaciones(libroId);
        if (archivo.exists()) {
            try (Reader r = new InputStreamReader(new FileInputStream(archivo), StandardCharsets.UTF_8)) {
                DatosAnotacionLibro datos = gson.fromJson(r, DatosAnotacionLibro.class);
                if (datos != null) {
                    return datos;
                }
            } catch (Exception ex) {
                System.err.println("Error leyendo anotaciones: " + ex.getMessage());
            }
        }
        return new DatosAnotacionLibro();
    }

    /**
     * Qué hace: Guarda en el disco las anotaciones y marcadores de un libro en su archivo JSON propio.
     * Qué necesita para funcionar: Recibe el libroId y el objeto DatosAnotacionLibro; usa Gson,
     * Almacenamiento.archivoAnotaciones() y escribirJsonAtomico().
     */
    public synchronized void guardarAnotacionesLibro(String libroId, DatosAnotacionLibro datos) {
        if (libroId == null || datos == null) {
            return;
        }
        escribirJsonAtomico(Almacenamiento.archivoAnotaciones(libroId), gson.toJson(datos));
    }

    /**
     * Qué hace: Devuelve el objeto con las preferencias actuales del lector cargadas en memoria.
     * Qué necesita para funcionar: Usa el atributo interno preferencias.
     */
    public synchronized PreferenciasLector obtenerPreferencias() {
        return preferencias;
    }

    /**
     * Qué hace: Actualiza las preferencias del lector en memoria y las guarda en "preferencias.json".
     * Qué necesita para funcionar: Recibe el objeto PreferenciasLector nuevas; usa Gson,
     * Almacenamiento.archivoPreferencias() y escribirJsonAtomico().
     */
    public synchronized void guardarPreferencias(PreferenciasLector nuevas) {
        if (nuevas != null) {
            this.preferencias = nuevas;
            escribirJsonAtomico(Almacenamiento.archivoPreferencias(), gson.toJson(this.preferencias));
        }
    }

    /**
     * Qué hace: Convierte la lista actual de libros a texto JSON y la escribe de forma segura en "biblioteca.json".
     * Qué necesita para funcionar: Usa la lista libros, TIPO_LISTA, Gson, Almacenamiento y escribirJsonAtomico().
     */
    private void guardarBibliotecaEnDisco() {
        escribirJsonAtomico(Almacenamiento.archivoBiblioteca(), gson.toJson(libros, TIPO_LISTA));
    }

    /**
     * Qué hace: Escribe un texto JSON en un archivo de forma "atómica" (segura): primero lo guarda
     * en un archivo temporal ".tmp" y luego reemplaza el archivo definitivo. Así, si la app se cierra
     * o falla a mitad de la escritura, el archivo original no queda corrupto ni a medias.
     * Qué necesita para funcionar: Recibe el archivo destino (File destino) y el contenido en texto JSON.
     */
    private void escribirJsonAtomico(File destino, String json) {
        // Se asegura de que la carpeta padre exista antes de intentar crear el archivo.
        File padre = destino.getParentFile();
        if (padre != null && !padre.exists()) {
            //noinspection ResultOfMethodCallIgnored
            padre.mkdirs();
        }
        // 1. Escribe todo el contenido primero en un archivo temporal con extensión ".tmp".
        File temporal = new File(padre, destino.getName() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(temporal), StandardCharsets.UTF_8)) {
            w.write(json);
        } catch (IOException ex) {
            System.err.println("Error guardando " + destino.getName() + ": " + ex.getMessage());
            return;
        }
        // 2. Renombra el archivo temporal al nombre final. Si el sistema no permite sobrescribir
        // directamente al renombrar, borra el destino anterior y vuelve a intentar renombrar.
        if (!temporal.renameTo(destino)) {
            //noinspection ResultOfMethodCallIgnored
            destino.delete();
            //noinspection ResultOfMethodCallIgnored
            temporal.renameTo(destino);
        }
    }
}