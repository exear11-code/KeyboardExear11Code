# Keyboard exear11-code (Etapa 1)

Proyecto Android nativo en Kotlin (`com.exear11code.keyboard`) compatible con Android 10 (API 29) en adelante, con estética predeterminada inspirada en **Windows 11 Fluent / Mica**.

## Qué incluye esta Etapa 1

- **Identidad real**: nombre visible `Keyboard exear11-code`, paquete `com.exear11code.keyboard`, logotipo e ícono adaptativo propio.
- **Servicio de teclado (`InputMethodService`) funcional**:
  - Distribución QWERTY **Español (Latinoamérica / Argentina con Ñ)** e **Inglés (US)**.
  - Fila numérica superior (`1–0`) y dos páginas de símbolos (`?123` y `=\<`).
  - Acentos rápidos manteniendo presionadas las vocales (`a, e, i, o, u`) y `n`, `?`, `!`.
  - Shift, Bloq Mayús (doble toque), borrado continuo al mantener `⌫`, barra espaciadora con doble espacio para punto, y botón de acción adaptable (`Enviar`, `Buscar`, `Ir`, `Siguiente`, `Listo`).
  - Detección de campos de contraseña (`MODO PRIVADO`).
- **Pantalla principal y ajustes**:
  - Asistente en vivo para activar el teclado y elegirlo como predeterminado.
  - Caja de prueba integrada.
  - Idioma, vibración + intensidad (ms), sonido al pulsar, altura de teclas (dp), autocapitalización y doble espacio para punto.
  - Pantalla de información, versión y hoja de ruta de las 8 etapas.

---

## Cómo compilar la APK desde Android usando GitHub (sin PC)

1. Creá un repositorio nuevo en GitHub (por ejemplo `KeyboardExear11Code`).
2. Descomprimí el archivo `.zip` en tu teléfono y subí **todos los archivos y carpetas** (incluyendo la carpeta oculta `.github/workflows/build-apk.yml`) a la rama `main`.
3. En GitHub, entrá a la pestaña **Actions** de tu repositorio.
4. Vas a ver el workflow **Compilar APK - Keyboard exear11-code** ejecutándose automáticamente (también podés iniciarlo manualmente con **Run workflow**).
5. Cuando termine con tilde verde (1–3 minutos), abrí la ejecución, bajá hasta **Artifacts** y descargá **`KeyboardExear11Code-Etapa1-APK`**.
6. Descomprimí el artefacto descargado e instalá `KeyboardExear11Code-Etapa1.apk` en tu Android.
