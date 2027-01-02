# SJF Tesis

App Android nativa para consultar, leer y descargar tesis y jurisprudencias del Semanario Judicial de la Federación (SCJN). Es una versión mejorada de [sjf2.scjn.gob.mx/busqueda-principal-tesis](https://sjf2.scjn.gob.mx/busqueda-principal-tesis) para dispositivos móviles.

## ✨ Funciones principales

- **🔍 Búsqueda en tiempo real** contra `sjf2.scjn.gob.mx`, con filtros combinables por tipo (Jurisprudencia / Tesis Aislada) y materia (Penal, Civil, Laboral, Constitucional). Repite automáticamente palabra por palabra si la frase completa no arroja resultados.
- **⚖️ Sentencias**: búsqueda en el Buscador de Sentencias (SISE) del Poder Judicial de la Federación por tema, expediente y filtros, con síntesis, resoluciones, acuerdos, cita y versión pública en PDF.
- **💬 Preguntar a Claude**: describe un asunto con tus palabras; Claude (en su app, con la cuenta del usuario) propone las búsquedas, SJF Tesis las hace y le devuelve los resultados reales. Sin clave de API ni conexión directa con Anthropic.
- **⚡ Cachés en memoria**: los detalles consultados se guardan en un LRU (reabrir una tesis es instantáneo), las búsquedas repetidas se sirven de caché con TTL de 5 minutos y el microservicio correcto se recuerda por registro — sin probar los 4 endpoints cada vez.
- **🔄 Pull-to-refresh**: desliza hacia abajo en los resultados para reconsultar la SCJN; si la red falla, conservas lo que ya está en pantalla.
- **📚 Precedentes y votos**: los precedentes de la tesis (ejecutorias) con su localización y la sentencia completa, los asuntos que la integran y los votos particulares, concurrentes y aclaratorios con su texto completo.
- **📖 Lectura del texto completo**: la app obtiene el contenido de la página de detalle, intenta primero el prerendering de Googlebot y cae al cascarón JS si hace falta.
- **📑 PDF de tesis, ejecutorias y votos**: motor PDF propio en Kotlin puro (paquete `pdf/`), sin dependencias: mismo diseño que la app, con Source Serif 4 y Source Sans 3 incrustadas y reducidas a las letras que usa cada documento (unos 20 KB por archivo, sin importar las páginas), compresión Flate y escritura en flujo. Incluye marcadores, «Página X de Y» y encabezado corrido.
- **🔗 Enlaces del Semanario**: los enlaces de sjf2.scjn.gob.mx (y del sistema anterior) se abren en la app, desde otra app, con «Compartir» o pegados en el buscador.
- **📴 Sin conexión**: las tesis guardadas conservan sus ejecutorias y votos en el teléfono (`data/local/DocumentosLocales.kt`).
- **📚 Expediente**: la tesis con el texto completo de sus precedentes (ejecutorias) y votos en un solo PDF con índice vinculado.
- **🗂 PDF combinado con índice**: varias tesis en un solo documento, con índice vinculado y números de página reales.
- **📦 ZIP de PDFs**: cada tesis como PDF individual, empaquetados en un ZIP descargable y compartible.
- **✍️ Constructor de citas jurídicas** en 5 formatos, armados con los datos oficiales de localización (clave de la tesis, fuente, libro/tomo/página o fecha y hora de publicación, registro digital):
  - **Cita jurídica** — frase de sustento para escritos, con rubro, texto y precedentes
  - **Ficha oficial** — mismos campos y orden que la ficha del Semanario
  - **Académica** — criterios editoriales de la SCJN («Tesis [J.]: …, p. 52. Reg. digital …»)
  - **Cita breve** — una sola línea con clave, rubro y localización
  - **HTML** — fragmento embebible en páginas web
- **🔖 Selección múltiple**: activa el modo selección desde el ícono superior, marca varias tesis y ejecuta acciones por lote (exportar PDF combinado, copiar todas las citas, compartir). Las descargas por lote van en paralelo (máx. 3 simultáneas).
- **💾 Guardado offline**: tesis favoritas disponibles sin conexión; sin red, la búsqueda se hace sobre ellas.
- **🕘 Historial**: últimas 50 búsquedas (las más recientes también en la pantalla de inicio); desliza para eliminar, con opción de deshacer.
- **🎨 Diseño sobrio**: tinta azul sobre neutros, con dorado solo para la jurisprudencia; rubros y textos en Source Serif 4; sigue el modo claro/oscuro del sistema o se fija en Ajustes; escala de tipografía configurable.
- **🐛 Registro de red** (Ajustes › Avanzado): cada solicitud HTTP queda asentada con hora, cuerpo enviado y respuesta — útil para diagnosticar fallas o reportar bloqueos del WAF.

## 🧪 Pruebas

```bash
./gradlew testDebugUnitTest   # pruebas JVM: citas, fechas, texto, HTML, variantes de la API
```

Las pruebas corren también en CI antes de compilar la APK.

## 🏗 Arquitectura

El código está organizado por capas:

```
app/src/main/java/mx/sjf/tesis/
├── MainActivity.kt                       # Entry point
├── core/
│   ├── Constants.kt                     # URLs, versiones, épocas
│   └── NetLog.kt                        # Registro de red global
├── data/
│   ├── model/Models.kt                   # Tesis, Settings, BatchState, PdfExportMode
│   ├── local/Store.kt                    # SharedPreferences: settings, saved, history
│   ├── remote/SjfApi.kt                  # Cliente OkHttp, sesión Incapsula, reintentos ante el firewall
│   ├── remote/DetalleVariants.kt         # Variantes de edición del endpoint de detalle
│   ├── remote/sise/                      # Buscador de Sentencias: SesionSise (página oficial en un WebView), SiseApi, SiseJson, DescargaSise
│   └── util/
│       ├── TextUtils.kt                 # foldAccents, parseFecha, sanitizeFileName
│       ├── HtmlUtils.kt                 # decodificarEntidades, limpiarHtml, parrafosDeTexto
│       ├── CitationBuilder.kt            # 5 formatos de cita con datos oficiales
│       ├── PdfExporter.kt               # Guarda los PDF (individual / combinado / ZIP)
│       ├── PdfStorage.kt                # Guardado en Documents/SJF_Tesis (MediaStore)
│       └── FileSharer.kt                # FileProvider intents
├── pdf/                                  # Motor PDF propio (Kotlin puro, probado en la JVM)
│   ├── PdfWriter.kt                      # Objetos PDF, Flate, marcadores, vínculos, xref
│   ├── Maquetador.kt                     # Párrafos justificados, paginación en dos pasadas, índice
│   ├── DocumentosPdf.kt                  # Tesis, ejecutoria, voto, expediente, compilación
│   ├── PdfText.kt                        # Fuentes, colores y codificación WinAnsi
│   └── FuenteTtf.kt                      # Lee y reduce las fuentes incrustadas (scripts/fuentes_pdf.py las prepara)
├── ui/
│   ├── theme/                            # Color, Typography, Theme
│   ├── components/                       # BrandMark, Buttons, Tags, Loading, ResultCard…
│   ├── navigation/SjfApp.kt             # Scaffold + NavigationBar
│   └── screens/
│       ├── search/SearchScreen.kt
│       ├── claude/                      # «Preguntar a Claude»: asunto, lista de búsquedas y resultados
│       ├── sentencias/                  # Búsqueda, filtros y detalle de sentencias
│       ├── saved/SavedScreen.kt
│       ├── downloads/DownloadsScreen.kt
│       ├── history/HistoryScreen.kt
│       ├── settings/SettingsScreen.kt
│       ├── detail/DetailSheet.kt        # Hoja de detalle con acciones
│       ├── ejecutoria/EjecutoriaReader.kt # Lector de sentencias (precedentes de la tesis)
│       ├── batch/BatchActionSheet.kt    # Acciones por lote
│       ├── citation/CitationDialog.kt   # Constructor de citas
│       └── debug/DebugSheet.kt          # Panel de registro de red (Ajustes › Avanzado)
└── viewmodel/                           # AppViewModel (tesis), SentenciasViewModel y ClaudeViewModel
```

## 🚀 Build

```bash
./gradlew assembleDebug
# APK → app/build/outputs/apk/debug/app-debug.apk
```

Requiere JDK 17 y Android SDK 34; el wrapper descarga Gradle 8.5 (con
verificación de checksum). Compatible con Android 8.0+ (API 26).

La APK de release se firma con una llave derivada de un único secreto,
`ANDROID_UPDATE_SEED` (ver [SIGNING.md](SIGNING.md)). La llave de firma nunca
se guarda en el repositorio.

## 📦 CI/CD

El workflow [`build.yml`](.github/workflows/build.yml) corre en cada push a
`main`, en tags `v*`, en pull requests y a mano (**Actions › Build APK › Run
workflow**):

1. Pruebas unitarias.
2. **Con** el secreto `ANDROID_UPDATE_SEED`: APK de release firmada, verificación de la
   firma y publicación como release `v<versión>` en la página de
   [Releases](../../releases).
3. **Sin** el secreto (o en pull requests): APK de depuración, descargable
   como artefacto de la corrida.

La versión se toma de `versionName` en `app/build.gradle.kts` y las notas de
`RELEASE_NOTES.md`: para publicar una versión nueva basta con actualizar esos
dos archivos.

## 📋 Endpoints utilizados

La API pública del microservicio `sjftesismicroservice`:

- **`GET /busqueda-principal-tesis`** — Establece sesión (cookies Incapsula `visid_incap_*`, `incap_ses_*`)
- **`POST /services/sjftesismicroservice/api/public/tesis?page=0&size=20`** — Búsqueda con clasificadores
- **`GET /services/sjftesismicroservice/api/public/query-field/SJFAPP2020`** — Metadatos de facetas
- **`GET /detalle/tesis/{registro}`** — Página de detalle (HTML cascarón o prerendered)
- **`GET /content/images/tipo-juris/*.png`** — Iconos de tipo de jurisprudencia

El cuerpo oficial de búsqueda replica el del sitio, con `classifiers` por época (todas), tipo de documento y materia, y `searchTerms` con campos `localizacionBusqueda`, `rubro`, `texto`.

### Buscador de Sentencias (SISE)

El servicio `apisise.cjf.gob.mx` solo atiende a su propia página, que abre una
sesión de visitante por sí misma. La app **no contiene las credenciales del
sitio**: carga `ejusticia.cjf.gob.mx/BuscadorSISE` en un WebView y hace las
consultas desde esa página (`data/remote/sise/SesionSise.kt`). La versión
pública de cada sentencia se descarga de la dirección que entrega el sitio, y
solo de servidores oficiales por HTTPS.

## ⚖️ Aviso

Aplicación **no oficial**. Los datos provienen de fuentes públicas de la Suprema Corte de Justicia de la Nación y del Poder Judicial de la Federación. Esta app no está afiliada ni respaldada por ellos.

## 📝 Licencia

Código abierto para uso educativo y profesional.
