# Biblioteca (Lectura Beta) para Android — Versión Completa 2.0

Versión Android sincronizada 1:1 en diseño y funciones con tu proyecto JavaFX **Lectura_Beta**. Todo funciona de forma 100 % local en el almacenamiento privado del teléfono (sin permisos de internet).

## Qué incluye esta versión 2.0

1. **Ícono oficial y pantalla de carga de 4 segundos** al abrir la app con animación de barra de progreso y transición suave.
2. **Biblioteca con cuadrícula adaptable (3 columnas en vertical)**:
   - Barra de búsqueda tipo cápsula con icono de filtro/orden (`Todos los formatos`, `Solo EPUB`, `Solo PDF`, `4★ o más` y orden por `Lectura reciente`, `Título`, `Mayor progreso %` o `Calificación ★`).
   - Subtítulo limpio `"X libros guardados"`.
   - Tarjetas con portada, botón de corazón para **Favoritos**, etiqueta de formato (`EPUB` / `PDF`), título, porcentaje de lectura e icono de guardado local, más selector interactivo de **5 estrellas**.
   - Tarjeta **"Añadir PDF / EPUB"** con borde punteado e igual proporción de portada dentro de la cuadrícula.
3. **Menú lateral desplegable de Ajustes (`⋮` arriba a la derecha)**:
   - **Temas de lectura**: *Oscuro clásico*, *Negro OLED*, *Sepia nocturno* y *Tema claro*, junto con el control global de **Tamaño de letra** (`A−` / `A+`) y vista previa en vivo.
   - **Favoritos**: lista de todos los libros marcados con el corazón para abrirlos directamente o quitarlos de favoritos.
4. **Lector horizontal paginado a medida de la pantalla**:
   - Paginación exacta por altura de pantalla con `StaticLayout` (~340 páginas en *Hooked*, respetando portadas, portadillas, advertencias y capítulos sin scroll vertical).
   - Cambio de página **tocando el lado izquierdo o derecho de la página** o deslizando horizontalmente (sin botones *Anterior / Siguiente*), más deslizador inferior con `"Página X de Y"` y `"XX%"`.
   - **Buscador interno de palabras y frases (`🔍`)** en la barra superior con salto directo y resaltado de la coincidencia.
   - **Subrayados, notas y marcadores**: mantén pulsada cualquier palabra (y arrastra los tiradores morados) para abrir la barra contextual flotante con **subrayado de línea verde prioritario**, resaltado sólido, línea ondulada, 5 colores + color personalizado, **Copiar**, **Borrar**, **Nota vinculada**, **Buscar** y **Marcador**.
   - En archivos PDF incluye además botón para alternar entre **Modo Texto** y **PDF Original** (adaptado al tema oscuro o claro).

---

## Cómo actualizar tu APK en GitHub

1. Entra a tu repositorio de GitHub donde subiste la versión anterior.
2. Sube el contenido actualizado de la carpeta `LBiblioteca` (`app/`, `.github/`, `build.gradle`, `settings.gradle`, `gradle.properties`, `README.md`) reemplazando los archivos anteriores y pulsa **Commit changes**.
3. Ve a la pestaña **Actions**, espera a que **Compilar APK** marque ✅ y descarga el artefacto **LecturaBeta-APK**.
4. Instala el nuevo `app-debug.apk` en tu teléfono Android: como conserva la misma llave (`app/debug.keystore`), **se instalará encima de la versión anterior conservando tus libros ya importados**.
