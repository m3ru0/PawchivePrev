# PawViewer

Visualizador nativo de Pawchive en Kotlin + Jetpack Compose + Media3 (ExoPlayer), basado en la API y estructura del módulo `kemono` / `pawchive` de Keiyoushi.

## Qué incluye
- **Catálogo nativo:** exploración de creadores y posts (Patreon y Pixiv Fanbox), filtros, ordenamientos, caché HTTP de 50 MiB, limitador adaptativo para HTTP 429 y encabezado `Accept: text/css` en `/api/`.
- **Lector de galerías:** modo vertical continuo u horizontal paginado, visor a pantalla completa con zoom y opción de imágenes dentro de `.zip` por rangos HTTP (activable en Ajustes).
- **Streaming de videos y links externos:**
  - Videos adjuntos de Pawchive → reproducción directa en **Media3 (ExoPlayer)**.
  - Enlaces de **MediaFire** → extractor automático del link directo temporal hacia **ExoPlayer** (con respaldo a WebView si aparece captcha/contraseña o si no es video).
  - Enlaces de **MEGA** → visor **WebView integrado** con bloqueo de popups, pantalla completa para video y botón de apertura externa.
- **Favoritos resilientes a cambios de dominio:**
  - Guardado local en Room usando rutas relativas (`/{service}/user/{id}`).
  - Inicio de sesión por WebView y sincronización con `/api/v1/account/favorites`.
  - Intento de sincronización remota al añadir/quitar favoritos (si la API remota rechaza `POST/DELETE`, mantiene el favorito local y avisa para guardarlo en WebView).
  - Dominio base editable en **Ajustes** + respaldo Exportar/Importar JSON.

## Cómo compilar el APK con GitHub Actions
1. Crea un repositorio nuevo en GitHub.
2. Descomprime este ZIP y sube **todo el contenido interno de `PawViewer/`** a la raíz del repositorio (la carpeta `.github/workflows/build.yml` debe quedar en la raíz, no dentro de una subcarpeta `PawViewer/`).
3. Ve a la pestaña **Actions** en GitHub y espera a que termine el workflow **Build PawViewer APK**.
4. Descarga el artefacto **PawViewer-debug** e instala `app-debug.apk`.
