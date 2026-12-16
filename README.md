<p align="center">
  <img src="app/src/main/res/drawable-nodpi/leepe_logo.webp" alt="Lee.pe — Cuervo lector bajo la luna" width="160">
</p>

<h1 align="center">Lee.pe</h1>
<p align="center"><strong>Lee, escucha y organiza tus libros desde tu dispositivo.</strong></p>

<p align="center">
  <a href="https://github.com/cponce123com-create/Lee.pe/actions/workflows/android-build.yml"><img alt="Android CI" src="https://github.com/cponce123com-create/Lee.pe/actions/workflows/android-build.yml/badge.svg?branch=main"></a>
  <a href="https://github.com/cponce123com-create/Lee.pe/actions/workflows/quality.yml"><img alt="Quality reports" src="https://github.com/cponce123com-create/Lee.pe/actions/workflows/quality.yml/badge.svg?branch=main"></a>
  <img alt="Android 7+" src="https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white">
  <a href="LICENSE"><img alt="License Apache 2.0" src="https://img.shields.io/badge/license-Apache--2.0-blue.svg"></a>
</p>

<p align="center">
  <a href="#funciones">Funciones</a> ·
  <a href="#vistas-y-recursos-visuales">Vistas</a> ·
  <a href="#flujos">Flujos</a> ·
  <a href="#arquitectura">Arquitectura</a> ·
  <a href="#instalar-y-compilar">Compilar</a> ·
  <a href="#documentación">Documentación</a>
</p>

> **Estado del proyecto:** versión candidata **0.3.8** (código 11), en desarrollo activo. La lectura local no necesita cuenta ni conexión. La reproducción en segundo plano y TTS están implementados en el código, pero todavía requieren validación en teléfonos físicos.

## Qué es Lee.pe

Lee.pe es un lector nativo para Android desarrollado con Kotlin y Jetpack Compose. Reúne biblioteca local, lectura de EPUB y PDF, audiolibros, narración con voz Android y tarjetas visuales para compartir citas. Los archivos se abren desde ubicaciones que la persona elige mediante el selector seguro de Android (SAF).

- **Android mínimo:** API 24 (Android 7.0).
- **SDK de compilación y destino:** API 36.
- **Privacidad:** la lectura local funciona en modo avión. El permiso de Internet permite consultar catálogos HTTPS a petición del lector y descargar ediciones gratuitas de No Para Todos.
- **Sincronización en la nube:** no está implementada. Render, Neon y Cloudinary no son necesarios para usar la app.

## Intercambiar anotaciones entre dos dispositivos

Activa los respaldos automáticos en ambos dispositivos con la misma contraseña y una carpeta privada compartida mediante el selector de Android. Importa la misma edición de cada libro. Desde **Respaldo y restauración**, toca **Intercambiar anotaciones**. Cada intercambio guarda una copia completa cifrada y busca la copia automática compatible más reciente de la otra instalación. Espera a que el proveedor sincronice los archivos antes de repetirlo en el segundo dispositivo.

Revisa la fecha, los títulos y los fragmentos. Marca las anotaciones que quieres añadir. Las versiones locales en conflicto se conservan. Cuando difiere el texto de una misma nota puedes comparar ambas versiones y marcar la del otro dispositivo para guardarla como nota independiente. Una versión idéntica ya importada no vuelve a ofrecerse. El intercambio no cambia el progreso ni replica eliminaciones. Una nota eliminada puede reaparecer entre las candidatas. Las copias antiguas sin identificador de instalación se abren mediante la restauración manual.

### Activar la recepción automática

En la revisión del intercambio, activa **Sincronizar futuras anotaciones** y comprueba la lista de libros. Elige las notas actuales que quieras conservar y confirma la vinculación. Repite la vinculación en el otro dispositivo para recibir en ambos sentidos. Cada instalación crea su respaldo al volver a la biblioteca después de 24 horas. Para adelantar el envío, usa **Intercambiar anotaciones**.

Al volver a la biblioteca, Lee.pe busca una copia posterior del dispositivo vinculado y comprueba su nombre dentro del archivo cifrado. Importa solo anotaciones nuevas de los libros vinculados. No aplica ediciones ni eliminaciones. Si activas la opción de progreso en la vinculación, también avanzará al punto de lectura de un EPUB o PDF vinculado cuando la posición y la fecha sean posteriores a las locales. Recuerda los identificadores revisados para evitar volver a importar notas omitidas o eliminadas tras la revisión. Si cambias de edición, reinstalas la app o agregas libros, usa **Dejar de sincronizar anotaciones** y vuelve a vincular. La recepción depende del proveedor de archivos y de que los relojes estén en hora. No hay tareas con la aplicación cerrada.

## Pasar anotaciones a otro dispositivo

1. Exporta un respaldo cifrado en el dispositivo de origen. Contiene también otros datos de lectura. Guarda la contraseña por separado.
2. Abre los mismos libros en la biblioteca de destino. Transfiere el archivo de respaldo mediante el proveedor que elijas.
3. En **Restaurar**, abre el respaldo y marca **Solo anotaciones nuevas**. Revisa las coincidencias por título antes de confirmar.
4. Puedes repetir el proceso en sentido inverso. Las diferencias con el mismo identificador conservan la versión local. Una anotación borrada localmente puede reaparecer si sigue en el respaldo.

La transferencia es manual. No se comparten los archivos de los libros ni se cambian el progreso, las sesiones, las colecciones o las preferencias en este modo.

## Llevar una cita a Escribiendo

Desde el cuaderno elige **Abrir en Escribiendo**, indica el dominio HTTPS de tu instalación y revisa la dirección que termina en `/leepe`. **Copiar y abrir receptor** reemplaza el portapapeles y abre esa página. Inicia sesión si hace falta y, si el navegador te redirige al panel, vuelve a abrir el receptor. Pulsa **Leer cita del portapapeles**, revisa el texto, selecciona el libro y confirma. Escribiendo crea un capítulo que podrán ver las personas con acceso al manuscrito. Si el navegador impide leer el portapapeles, puedes pegar la cita en el mismo formulario. Se requiere una versión de Escribiendo con el receptor instalado.

## Funciones

| Área | Qué incluye | Estado |
|---|---|---|
| Biblioteca local | Importación múltiple, búsqueda por título/formato/colección, filtros, orden, cuadrícula o lista y progreso | Implementado |
| Escáner de carpetas | Búsqueda recursiva de EPUB, PDF y audio dentro de una carpeta autorizada por SAF | Implementado; requiere seleccionar la carpeta |
| Estantería | Portadas 3×3, nueve libros por página, y vista mixta de libros verticales y horizontales | Implementado |
| Personalización | Arrastrar libros y adornos, cambiar orientación y guardar el diseño; hasta 10 adornos colocados | Implementado |
| EPUB | Readium, índice, salto a porcentaje, paginación o desplazamiento, **efecto de paso de página 3D (con fallback accesible)**, temas, tipografía, márgenes, marcadores, notas y resaltados | Implementado |
| PDF | Lector offline, zoom, rotación, salto/restauración de página, marcadores, notas y resaltados | Implementado; algunas herramientas requieren API 35 |
| PDF escaneado | En Buscar, elige **Reconocer texto sin conexión**. Puedes seleccionar y copiar el resultado o crear una nota de la página. | Modelo latino de ML Kit incluido en la app. Pendiente de validación en dispositivos |
| CBZ | Desde el menú de biblioteca, abre un cómic de hasta 128 MiB con imágenes JPG, PNG o WebP de hasta 16 MiB cada una | Vista temporal sin guardar el progreso |
| TXT | El menú de biblioteca abre archivos UTF-8 de hasta 1 MiB | Vista previa temporal |
| Audio | Archivos locales, Media3 en segundo plano, controles del sistema y progreso guardado | Implementado en código; falta validación física |
| Narración EPUB | Readium y voces Android instaladas, resaltado del fragmento, velocidad y temporizador | Implementado en código; falta validación física |
| Tarjetas de citas | 50 plantillas, autor, marca Lee.pe y PNG en Historia, Cuadrado y Retrato | Implementado |
| Respaldo local | Archivo .leepebackup cifrado y compatibilidad con respaldos JSON antiguos | Implementado; no incluye los libros originales |

### Lectura de archivos

- **EPUB:** Readium conserva la posición con un locator estructural y porcentaje. Permite continuar, navegar por el índice, ajustar la apariencia, añadir marcadores, resaltar texto y tomar notas.
- **PDF:** PdfRenderer abre documentos locales. La selección y búsqueda requieren que el PDF tenga una capa de texto; la búsqueda está disponible desde Android 15 (API 35). Los documentos escaneados necesitan OCR, que no está incluido.
- **Audiolibros:** Media3 admite MP3, M4A, M4B, AAC, OGG, WAV y FLAC; la compatibilidad final depende del códec del dispositivo.
- **Libro de muestra:** una instalación limpia agrega el EPUB *El tesoro de los Incas*, de Emilio Salgari. Se guarda en el espacio privado de la app y puede eliminarse.

### Tarjetas para compartir

Al seleccionar una cita en un EPUB o en un PDF con texto, se puede abrir **Compartir como imagen**, elegir un diseño, editar la frase o el autor y usar la hoja de compartir de Android.

- 40 estilos existentes y 10 diseños editoriales añadidos.
- Tres formatos: Historia 1080×1920, Cuadrado 1080×1080 y Retrato 1080×1350.
- La frase, la atribución y el logotipo se dibujan al exportar; no están impresos en el fondo.
- El PNG se genera localmente y se comparte mediante un permiso temporal de FileProvider.
- La resolución de las texturas depende del atlas original; el texto y el logo se dibujan al tamaño de salida.
- No se publica nada automáticamente: la persona elige el destino en Android.

### Respaldo y recuperación

El archivo guarda datos de la biblioteca —progreso, anotaciones, marcadores, estadísticas y algunos ajustes—, pero **no contiene EPUB, PDF ni audio**. Para restaurar en otro dispositivo, hay que volver a importar los libros y luego vincular las coincidencias. Los permisos SAF también deben concederse de nuevo.

En **Respaldo y restauración → Activar respaldo automático**, crea una contraseña y selecciona una carpeta privada con acceso de lectura y escritura. Guarda la contraseña por separado para recuperar los datos en otro dispositivo. Android Keystore protege la contraseña en el dispositivo de origen. La primera copia se crea al activar la opción. Después, al volver a la biblioteca, se hace una copia si han transcurrido al menos 24 horas o si el reloj retrocedió respecto a la última copia. Con la aplicación cerrada no se ejecutan tareas periódicas.

Cada copia automática se guarda en un archivo nuevo. Lee.pe vuelve a leerlo y compara los bytes cifrados antes de registrar la fecha. Si el proveedor de archivos sincroniza la carpeta en la nube, esa verificación local no garantiza que la subida haya terminado. Revisa el espacio disponible y elimina manualmente copias antiguas cuando lo necesites. Desactivar la opción elimina la contraseña protegida del dispositivo y conserva los respaldos. La recepción de notas requiere vinculación explícita.

## Vistas y recursos visuales

El repositorio aún no contiene capturas completas de las pantallas tomadas en la app. Para no presentar mockups como si fueran screenshots reales, esta galería muestra recursos visuales originales que Lee.pe usa en el proyecto:

<table>
  <tr>
    <td align="center" width="50%">
      <img src="feature/library/src/main/res/drawable-nodpi/library_cabinet_3d.jpg" alt="Mueble gráfico de la estantería de Lee.pe" width="100%">
      <br><strong>Estantería</strong><br>Fondo gráfico usado por la biblioteca.
    </td>
    <td align="center" width="50%">
      <img src="docs/assets/ornaments-light.webp" alt="Catálogo visual de adornos de Lee.pe" width="100%">
      <br><strong>Adornos</strong><br>Recursos WebP transparentes para personalizar la estantería.
    </td>
  </tr>
  <tr>
    <td colspan="2" align="center">
      <img src="feature/sharecard/src/main/res/drawable-nodpi/quote_editorial_atlas.png" alt="Atlas de los diez fondos editoriales de tarjetas de citas" width="82%">
      <br><strong>Tarjetas editoriales</strong><br>Los diez fondos incorporados en la versión 0.3.7. La app añade frase, autor y marca al exportar.
    </td>
  </tr>
</table>

### Capturas de la app

| Vista | Marcador |
|---|---|
| Biblioteca clara | [library-light.png](docs/screenshots/library-light.png.gitkeep) |
| Biblioteca oscura | [library-dark.png](docs/screenshots/library-dark.png.gitkeep) |
| Lector EPUB | [reader-epub.png](docs/screenshots/reader-epub.png.gitkeep) |
| Lector PDF | [reader-pdf.png](docs/screenshots/reader-pdf.png.gitkeep) |
| Editor de tarjetas | [sharecard-editor.png](docs/screenshots/sharecard-editor.png.gitkeep) |

Consulta las [instrucciones de la galería](docs/screenshots/README.md) y la [matriz de QA manual](docs/QA-MANUAL-TESTING.md).

## Flujos

### Importar y leer sin subir libros

```mermaid
flowchart LR
    A["Elegir archivos o carpeta"] --> B["Permiso SAF elegido por el usuario"]
    B --> C["Guardar referencias y metadatos en Room"]
    C --> D{"Formato"}
    D --> E["EPUB · Readium"]
    D --> F["PDF · PdfRenderer"]
    D --> G["Audio · Media3"]
    E --> H["Progreso y anotaciones locales"]
    F --> H
    G --> H
```

Lee.pe conserva acceso a las URI autorizadas. Si se revoca el permiso o se mueve el archivo original, la app pedirá seleccionarlo de nuevo. El escáner se ejecuta cuando la persona lo solicita; no copia los libros ni vigila cambios de forma permanente.

### Compartir una cita como PNG

```mermaid
flowchart LR
    A["Seleccionar texto"] --> B["Elegir diseño y formato"]
    B --> C["Previsualizar y editar"]
    C --> D["Generar PNG en el dispositivo"]
    D --> E["URI temporal de FileProvider"]
    E --> F["Hoja de compartir de Android"]
```

### Exportar y restaurar un respaldo

```mermaid
flowchart LR
    A["Biblioteca y metadatos en Room"] --> B["Crear respaldo cifrado"]
    B --> C["Guardar en destino elegido"]
    C --> D["Importar respaldo"]
    D --> E["Volver a importar libros"]
    E --> F["Vincular libros y restaurar metadatos"]
```

## Arquitectura

La interfaz Compose observa el estado de ViewModels. Los casos de uso coordinan repositorios; Room conserva los datos de biblioteca y anotaciones. Las integraciones de lectura y medios se mantienen en módulos dedicados.

```mermaid
flowchart TD
    UI["Jetpack Compose"] --> VM["ViewModels"]
    VM --> DOMAIN["Dominio y casos de uso"]
    DOMAIN --> DATA["Repositorios"]
    DATA --> ROOM["Room"]
    DATA --> LOCAL["SAF y archivos locales"]
    VM --> READER["Readium · PdfRenderer · Media3"]
```

| Módulo | Responsabilidad |
|---|---|
| app | Entrada Android, navegación, actividades y servicios multimedia |
| core/domain | Modelos y reglas independientes de Android |
| core/database | Room y migraciones |
| core/datastore | Preferencias locales |
| core/ui | Componentes visuales compartidos |
| data | Repositorios, progreso, almacenamiento local y respaldos |
| feature/library | Biblioteca, búsqueda, estantería, adornos y escáner |
| feature/notes | Notas y anotaciones |
| feature/sharecard | Plantillas y exportación PNG |
| library/readium | Integración del toolkit Readium |
| benchmark | Macrobenchmarks; se incluye al activar la opción de benchmarks |

### Tecnologías

Kotlin · Jetpack Compose · AndroidX · Room 3 · Readium Kotlin Toolkit · Media3 · Storage Access Framework · Gradle Kotlin DSL.

## Instalar y compilar

### Requisitos

- JDK 21.
- Android SDK Platform 36.
- Android Gradle Plugin 9.3.1 y el Gradle Wrapper del repositorio.
- Android Studio compatible o un entorno con Android SDK instalado.

### Compilar localmente

```bash
git clone https://github.com/cponce123com-create/Lee.pe.git
cd Lee.pe
./gradlew lintDebug testDebugUnitTest :core:domain:test assembleDebug
```

El APK de depuración se genera en app/build/outputs/apk/debug/. En Windows se puede ejecutar gradlew.bat con los mismos argumentos.

### Descargar el APK de CI

1. Abre [Actions → Android debug APK](https://github.com/cponce123com-create/Lee.pe/actions/workflows/android-build.yml).
2. Elige una ejecución exitosa de main.
3. Descarga el artefacto lee-pe-debug-...
4. Revisa commit.txt, version.properties y SHA256SUMS para confirmar su origen.

Los APK release que CI genera sin secretos de firma están **sin firmar**; sirven para validar compilación, no para actualizar una app instalada. Consulta [Firma de APK](docs/FIRMA_APK.md).

## Calidad y validación

La automatización ejecuta compilación, lint, pruebas unitarias, validaciones del APK, pruebas instrumentadas en API 26 y API 35, y macrobenchmarks. La auditoría de dependencias se ejecuta en main y en ejecuciones manuales. Consulta el resultado del commit en [Actions](https://github.com/cponce123com-create/Lee.pe/actions).

Que el proyecto compile no demuestra por sí solo el comportamiento en un teléfono. La reproducción en segundo plano, TTS, selección de texto PDF, restauración y entrega a apps externas requieren validación manual; los pasos están en la [guía de validación](docs/VALIDACION_ANDROID.md).

## Documentación

Consulta el [índice completo de documentación](docs/README.md) para encontrar guías de producto, arquitectura, compilación, calidad, auditorías y planes.

| Guía | Contenido |
|---|---|
| [Arquitectura](ARCHITECTURE.md) | Módulos y límites |
| [Escáner local](docs/ESCANER_LOCAL.md) | SAF, formatos y límites del escaneo |
| [Estantería](docs/LIBRARY_3D.md) | Disposición, adornos y persistencia |
| [Interacciones de biblioteca](docs/LIBRARY_INTERACTIONS.md) | Portadas 3×3, arrastre y vista mixta |
| [Tarjetas premium](docs/TARJETAS_PREMIUM.md) | Diez diseños editoriales, formatos y calidad de imagen |
| [Compartir tarjetas](docs/COMPARTIR_TARJETAS.md) | Flujo PNG, hoja de compartir y límites |
| [Respaldo local](docs/RESPALDO_LOCAL.md) | Cifrado, importación y restauración |
| [Compilar](docs/BUILD.md) | Variantes y artefactos |
| [Calidad](docs/QUALITY.md) | Lint, pruebas, cobertura y benchmarks |
| [Validación Android](docs/VALIDACION_ANDROID.md) | Pruebas manuales en dispositivos |
| [Arquitectura offline-first](docs/ARQUITECTURA_OFFLINE_FIRST.md) | Principios y sincronización futura |

## Privacidad

- Los libros se abren desde una URI elegida por la persona o desde una copia local explícita.
- Lee.pe no sube libros automáticamente ni depende de una cuenta.
- Las tarjetas se renderizan en el dispositivo y se comparten solo después de elegir una app receptora.
- El respaldo se guarda donde la persona elija y no contiene los archivos originales.
- La copia de seguridad automática de Android está desactivada; exporta un respaldo manual antes de reinstalar o cambiar de teléfono.
- No se necesita permiso general de almacenamiento ni cámara para escanear carpetas. El escáner no realiza OCR.

## Licencias

El código de Lee.pe se distribuye bajo Apache License 2.0. Consulta [NOTICE](NOTICE) para las licencias y avisos de dependencias y recursos de terceros.

## Cuaderno y navegación

En Biblioteca abre ⋮ → **Mi cuaderno**. Busca por título, formato, cita o comentario y filtra por notas, citas y marcadores. La primera cita destacada cambia según el día. Toca una entrada para ir al pasaje del EPUB o a la página del PDF. El lector actualiza el progreso al navegar. Si la ubicación dejó de ser válida se intenta recuperar la posición guardada.

En EPUB, después de saltar desde el índice, una búsqueda, una anotación o el selector de progreso, usa ⋮ → **Volver al pasaje anterior**. El historial conserva hasta veinte saltos durante la sesión. En la biblioteca, el filtro **Sin colección** permite encontrar libros aún pendientes de organizar.

Consulta [privacidad y eliminación de datos](docs/PRIVACIDAD.md) y [cómo reportar problemas de seguridad](SECURITY.md).
