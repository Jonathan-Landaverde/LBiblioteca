# Lectura Beta para Android — Fase 1

Versión Android de tu proyecto JavaFX **Lectura_Beta**. Todo es local: **la app no tiene permiso de internet**.

## Qué incluye esta Fase 1

- Biblioteca de libros **PDF y EPUB** con portada, autor, barra de progreso y formato.
- **Calificación con estrellas** (tocar la misma estrella otra vez quita la calificación).
- **Favoritos** (corazón), **búsqueda** por título o autor y **orden** (recientes / título / calificación).
- **Lector de PDF**: desplazamiento vertical, "Ir a página", modo oscuro (colores invertidos).
- **Lector de EPUB**: capítulos, índice, tamaño de letra (A− / A+), tema oscuro/claro.
- Guarda **dónde te quedaste** en cada libro y el tamaño de letra.
- Mantener pulsado un libro en la lista → eliminarlo.

**Todavía no incluye (Fase 2):** subrayados, notas, marcadores y búsqueda dentro del libro.

---

## Paso a paso: convertirlo en APK con GitHub (sin instalar nada)

### 1. Cuenta de GitHub
Entra a https://github.com y crea una cuenta gratuita (solo necesita un correo).

### 2. Crear el repositorio
1. Arriba a la derecha pulsa **+** → **New repository**.
2. **Repository name:** `LecturaBeta`.
3. Elige **Private** (solo tú lo ves) o Public, como prefieras.
4. **No** marques "Add a README file" (ya traemos uno).
5. Pulsa **Create repository**.

### 3. Subir los archivos
1. **Descomprime** este .zip en tu PC.
2. En la página del repositorio recién creado pulsa el enlace **"uploading an existing file"**.
3. Abre la carpeta descomprimida y **selecciona TODO su contenido** (las carpetas `app` y `.github`, y los archivos `build.gradle`, `settings.gradle`, `gradle.properties`, `.gitignore`, `README.md`). Arrástralo a la página.
   - Arrastra el **contenido**, no la carpeta que lo envuelve. En la raíz del repositorio deben quedar `app/` y `build.gradle`.
4. Espera a que termine la subida y pulsa **Commit changes**.

### 4. Comprobar que el workflow quedó subido
En la página principal del repositorio debe aparecer la carpeta **`.github`** (con `workflows/build-apk.yml` adentro).

**Si NO aparece** (a veces el navegador ignora las carpetas que empiezan con punto):
1. Pulsa **Add file → Create new file**.
2. En el nombre escribe exactamente: `.github/workflows/build-apk.yml` (al escribir cada `/` se crea la carpeta).
3. Pega el contenido que está al final de este README (sección "Contenido del workflow").
4. Pulsa **Commit changes**.

### 5. Esperar la compilación
1. Entra a la pestaña **Actions** del repositorio. Si te pide habilitar los workflows, pulsa el botón verde.
2. Verás una ejecución llamada **Compilar APK**:
   - 🟡 amarillo = compilando (la primera vez tarda unos 4 a 8 minutos),
   - ✅ verde = listo,
   - ❌ rojo = hubo un error (ver "Si algo falla" más abajo).
3. Si no arrancó sola: pestaña Actions → **Compilar APK** → **Run workflow**.

### 6. Descargar el APK
1. Entra a la ejecución con ✅.
2. Baja hasta **Artifacts** y pulsa **LecturaBeta-APK**. Se descarga un .zip.
3. Descomprímelo: adentro está **`app-debug.apk`**.

### 7. Instalarlo en tu teléfono Android
1. Pasa `app-debug.apk` al teléfono (cable USB, Google Drive, correo, etc.).
2. Ábrelo desde el administrador de archivos.
3. Si Android lo pide, permite **"Instalar apps de esta fuente"** para esa app de archivos.
4. Si Google Play Protect avisa que es una app no reconocida, es normal (la hiciste tú): elige **Instalar de todos modos**.

### 8. Primera prueba
1. Abre **Lectura Beta** → **+ Agregar** → elige un PDF y un EPUB.
2. Toca las estrellas, abre cada libro, cierra la app y vuelve a abrirla: debe recordar la calificación y la página.

---

## Si algo falla (es normal en una primera compilación)

1. En **Actions**, abre la ejecución con ❌.
2. Pulsa el paso marcado en rojo (normalmente **Compilar el APK**).
3. Copia las líneas que contienen `error:` (y las 2 o 3 de arriba y abajo) y pégamelas en el chat. Con eso lo corrijo y te devuelvo los archivos a reemplazar.

## Actualizar la app después

Sube los archivos nuevos al repositorio (**Add file → Upload files**, mismo nombre y ruta reemplaza el anterior). GitHub compila otro APK solo. El APK nuevo **se instala encima del anterior sin perder tus libros ni calificaciones**, porque el proyecto usa siempre la misma llave de firma (`app/debug.keystore`).

---

## Notas importantes

- **Privacidad:** sin permiso de internet. Los libros, portadas y calificaciones están en el almacenamiento privado de la app y se borran si desinstalas la app.
- **Los libros se copian** dentro de la app (igual que hacía tu versión de escritorio con `rutaCopiaLocal`), así que ocupan el doble de espacio mientras conserves el archivo original.
- **EPUB:** se muestra como lo diseñó el libro (no se repagina como en la versión JavaFX). El progreso es por capítulo y posición dentro del capítulo.
- **PDF:** se muestra como imagen de cada página (equivale a tu "modo PDF original"). El modo de texto reflowable del PDF queda para una fase posterior.
- **Google Play:** este APK es para uso personal. Para publicarlo en Play Store habría que subir `targetSdk`, firmar con una llave propia y generar un .aab.

## Equivalencias con tu proyecto original

| Original (JavaFX) | Android |
|---|---|
| `Modelo/Libro` | `modelo/Libro` (mismos campos principales) |
| `Repositorio/BibliotecaRepositorio` (Gson + JSON) | `datos/BibliotecaRepositorio` (Gson + JSON) |
| `Configuracion/StorageConfig` | `datos/Almacenamiento` (usa `getFilesDir()`) |
| `Servicio/EpubParserServicio` | `servicio/EpubArchivo` (jsoup) |
| `Servicio/PdfParserServicio` (PDFBox) | `PdfRenderer` de Android |
| `Servicio/PortadaServicio` (java.awt) | `servicio/PortadaServicio` (Bitmap/Canvas) |
| `Uii/BibliotecaVista` + FXML | `MainActivity` |
| `Uii/LectorVista` + `PaginaTextoComponente` | `EpubLectorActivity` / `PdfLectorActivity` |
| `Uii/EstrellasComponente` | estrellas dentro de `MainActivity` |

---

## Contenido del workflow (`.github/workflows/build-apk.yml`)

```yaml
name: Compilar APK

on:
  push:
    branches: [ main, master ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Descargar el código
        uses: actions/checkout@v4

      - name: Instalar Java 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Instalar Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.9'

      - name: Compilar el APK
        run: gradle assembleDebug --stacktrace

      - name: Guardar el APK para descargarlo
        uses: actions/upload-artifact@v4
        with:
          name: LecturaBeta-APK
          path: app/build/outputs/apk/debug/*.apk
          if-no-files-found: error
```
