# SJF Tesis v2.12.0

App Android para consultar el Semanario Judicial de la Federación y las sentencias del Poder Judicial de la Federación.

## Novedades de esta versión (2.12.0)

### 💬 Preguntar a Claude
Para cuando no sabes con qué términos buscar. Está arriba en **Buscar**:
1. **Describe tu asunto** con tus palabras, en español o en inglés, y toca «Abrir Claude»
2. Claude te hace preguntas si hace falta y te da una lista de búsquedas. **Copia su respuesta y pégala** en la app, o compártela con SJF Tesis
3. Toca **Buscar todas**: la app consulta tesis y sentencias. Si una frase exacta no aparece en sentencias, prueba con las palabras cercanas
4. Toca **Enviar resultados a Claude** para saber cuáles te ayudan, cuáles te perjudican y qué buscar después

Funciona con la app de Claude y tu propia cuenta; si no la tienes instalada, se abre claude.ai. La app no se conecta con Anthropic ni pide claves: solo comparte el texto cuando tú tocas el botón. La descripción de tu asunto se queda en el teléfono, fuera de las copias de seguridad, y se borra con «Borrar». No escribas nombres ni datos personales, y lee cada documento completo antes de citarlo.

## Novedades de la versión 2.11.0

### ⚖️ Búsqueda de sentencias
- En **Buscar** hay ahora un selector **Tesis | Sentencias**. Sentencias consulta el Buscador de Sentencias (SISE) del Poder Judicial de la Federación, con más de 11 millones de sentencias de juzgados y tribunales federales
- **Busca por tema o por expediente**: «pensión alimenticia» busca en el tema y el contenido; «123/2024» busca ese expediente. Puedes pedir la frase exacta, cualquier palabra, palabras cercanas o que no contenga algo
- **Filtros** por materia, tipo de asunto, circuito, estado, ciudad, tipo de órgano, especialidad, órgano y fecha, con el número de sentencias de cada opción
- **Detalle del asunto**: síntesis completa, coincidencias con tu búsqueda, resoluciones del expediente, datos de captura y acuerdos publicados
- **Sentencia en PDF**: el botón «Sentencia» guarda la versión pública en Descargas
- **Citar** para un escrito, en una línea o como ficha; **guardar** sentencias junto a tus tesis y compartirlas

La consulta se hace a través de la página oficial, que se abre dentro de la app como visitante, sin cuenta. Si el sitio no entrega la sentencia por sí solo, la app muestra la página para que toques el ícono de descarga. Necesita Android System WebView, que ya viene en el teléfono.

## Novedades de la versión 2.10.0

### 📄 PDF con el nuevo diseño
- **Todos los documentos** —tesis, ejecutorias, votos, expedientes y compilaciones— llevan ahora el diseño de la app: logotipo, tipo y clave arriba, rubro destacado y ficha de localización clara
- **La misma letra que la app**: Source Serif 4 para el texto y Source Sans 3 para los datos. Va incluida en cada archivo, así que el PDF se ve igual en cualquier teléfono, computadora o impresora
- **Colores con significado**: dorado para la jurisprudencia, azul para lo que se puede tocar
- **Forma de citar** en un recuadro, fácil de ubicar y copiar, e índices más legibles en expedientes y compilaciones
- Los archivos siguen siendo ligeros: solo se incluyen las letras que usa cada documento, unos 20 KB más por archivo
- Se conservan los marcadores, los enlaces al sitio oficial y el índice vinculado

## Novedades de la versión 2.9.0

### 🎨 Nuevo diseño
- **Ícono nuevo**: una balanza cuyo brazo es un libro abierto. En Android 13 o posterior también se adapta al color de tus íconos temáticos
- **Colores sobrios**: azul tinta y neutros, sin degradados. El dorado queda solo para la marca, la jurisprudencia y las palabras encontradas
- **Letra para leer**: rubros, tesis, ejecutorias, votos y citas usan Source Serif 4; los botones y datos, la letra del teléfono
- **Resultados más claros**: tipo y clave arriba, rubro destacado, y la instancia, época y materia en un solo renglón en lugar de cuatro etiquetas de colores
- Guardadas, Descargas, Historial y Ajustes tienen ahora título, y todas las pantallas comparten los mismos márgenes, botones y líneas

### ⚡ Inicio y accesibilidad
- La app abre directo: se quitó la animación de bienvenida, que retrasaba un segundo cada inicio
- Con el texto ampliado ya no se cortan los nombres de las pestañas ni se desacomoda el encabezado de resultados

## Novedades de la versión 2.8.3

### 🔒 Conexión con la SCJN
- Se corrigió el error **«Trust anchor for certification path not found»** que impedía conectarse desde el 10 de diciembre de 2026. Ese día la SCJN cambió su certificado a uno emitido bajo la raíz *DigiCert TLS RSA4096 Root G5*, que muchos teléfonos Android todavía no incluyen
- La app incluye ahora las raíces G5 oficiales de DigiCert y las usa **solo para los dominios de la SCJN**, junto con las del sistema. La verificación del certificado sigue completa: no se desactiva ninguna comprobación

## Novedades de la versión 2.8.2

### 📄 PDF de tesis
- **Enlaces al sitio oficial**: en el PDF se puede tocar cada precedente (ejecutoria) y cada voto para abrir su página en sjf2.scjn.gob.mx, y la dirección al final del documento también se abre. Aplica a los PDF de tesis, ejecutorias, votos y expedientes
- El índice lateral (marcadores) incluye ahora **Rubro y texto** y **Forma de citar**, además de precedentes, asuntos y votos

## Novedades de la versión 2.8.1

### 📄 PDF y lector
- Se corrigieron los renglones cortados a media frase en ejecutorias y votos: los textos de la SCJN traen saltos de línea sueltos dentro de los rubros citados («…ARTÍCULO 22 DE LA ⏎ CONSTITUCIÓN…»), que dejaban un renglón corto sin justificar en medio del párrafo. Ahora se unen, y se conservan los saltos con sentido (fin de oración, incisos «a)», «I.», «1.»)

## Novedades de la versión 2.8.0

### 🔗 Enlaces del Semanario
- Los enlaces de **sjf2.scjn.gob.mx** (tesis, ejecutorias y votos) se abren directo en la app, también los del sistema anterior (*DetalleGeneralV2.aspx*), comunes en demandas y sentencias
- **Compartir → SJF Tesis** desde el navegador o WhatsApp abre el documento; si lo compartido es texto sin enlace, se busca
- Pegar un enlace en el buscador también abre el documento
- Ejecutorias y votos abiertos desde un enlace se leen en el lector, con descarga en PDF
- En Android 12 o más reciente, actívalo una sola vez en *Ajustes › Enlaces del Semanario › Abrir enlaces en la app*

### 📴 Tesis guardadas sin conexión
- Al guardar una tesis también se guardan en el teléfono sus **precedentes (ejecutorias) y votos**: se leen y se descargan en PDF sin internet, por ejemplo en audiencia
- La ficha indica «Disponible sin conexión»
- Las tesis guardadas con versiones anteriores se completan solas en segundo plano
- *Ajustes › Datos* muestra cuánto espacio ocupan

### ⚡ App más ligera
- La APK pasa de **11 MB a menos de 2 MB**: la versión de release ya no incluye código ni recursos que la app no usa

## Novedades de la versión 2.7.1

### ↩️ Botón «Atrás»
- Ya no cierra la app desde los resultados de una búsqueda: primero regresa a la pantalla de inicio
- En la pantalla de inicio pide confirmación («Presiona atrás otra vez para salir») antes de cerrar la app
- Se mantiene el orden: cierra la tesis o el lector abiertos, sale del modo selección y regresa a «Buscar» desde las demás pestañas

## Novedades de la versión 2.7.0

### ⬇️ Cada pieza de la tesis, por separado
- Nueva sección **Descargas** en la ficha de la tesis: la tesis, cada ejecutoria y cada voto se descargan en su propio PDF con un toque
- **Todo por separado**: un ZIP con cada documento en su propio PDF (la tesis, sus ejecutorias y sus votos)
- **Expediente completo**: todo en un solo PDF con índice, también desde esta sección
- Botón de descarga directo en cada tarjeta de **precedente** y de **voto**, sin necesidad de abrirlos

### ✨ Lectura más limpia
- **División silábica en español**: el texto justificado ya no deja huecos enormes entre palabras en la pantalla del teléfono
- Las tarjetas de votos muestran el tipo y quién lo formula («Voto paralelo · Ministro Sergio Salvador Aguirre Anguiano») sin repetir el título
- **Descargas** identifica cada archivo: Tesis, Ejecutoria, Voto, Expediente, Documentos de la tesis o Compilación, con su ícono y su registro
- Fechas con la forma recomendada: «febrero de 2006» (antes «febrero del 2006»)

## Novedades de la versión 2.6.0

### 📄 Nuevo generador de PDF
- Motor PDF propio, escrito desde cero: los archivos pesan una fracción de los del sitio de la SCJN y se generan al instante. Ejemplo, la ejecutoria 19501 (43 páginas): **117 KB en menos de 0.1 s**
- Formato de documento jurídico: Times, texto justificado, ficha de localización como la del Semanario, encabezados «RESULTANDO» / «CONSIDERANDO» centrados, encabezado corrido y «Página X de Y»
- **Índice lateral (marcadores)** para saltar entre la tesis, los resultandos, los considerandos y los votos; el texto se puede buscar y copiar con acentos

### ⬇️ Descargas
- **Ejecutorias**: botón **Descargar PDF** en el lector de la sentencia (arriba y al final)
- **Votos**: cada voto tiene su botón **Descargar PDF**
- **Expediente completo**: el botón **PDF** de una tesis con precedentes o votos ofrece «Solo la tesis» o «Expediente completo» — la tesis, sus ejecutorias y sus votos en un solo archivo con índice vinculado
- El PDF de la tesis ahora incluye la clave, la publicación, los asuntos que la integran, sus precedentes con localización y la lista de votos
- Los PDF combinados y los ZIP por lote usan el nuevo motor

## Novedades de la versión 2.5.0

### ⚖️ Precedente(s) de la tesis
- Nueva sección **Precedentes de la tesis**, como en el Semanario: cada ejecutoria de la que deriva la tesis aparece numerada con su registro y localización. Ejemplo, P./J. 2/2006:
  > **1. Registro 19501** — Novena Época. Pleno. Semanario Judicial de la Federación y su Gaceta, Tomo XXIII, Mayo de 2006, Pág. 339.
- Tócala para leer la **sentencia completa** dentro de la app, compartirla o abrirla en el sitio oficial
- Los asuntos con su votación y ponente siguen debajo, como «Asuntos que integran la tesis»
- Cada voto incluye ahora un enlace a su página en el sitio oficial

### 🔍 Pestaña «Buscar»
- La pestaña **Buscar** de la barra inferior siempre regresa a la pantalla de inicio, con una búsqueda nueva

## Novedades de la versión 2.4.0

### 🔍 Botón «Buscar»
- Regresa el botón **Buscar** junto al campo de búsqueda (en la 2.3.0 solo se podía buscar con la tecla del teclado). Con el campo vacío muestra las tesis más recientes

### 📚 Precedentes y votos
- **Precedentes** ordenados: cada asunto que integra la tesis aparece por separado y numerado («Amparo directo en revisión 6627/2025») con su fecha, votación y ponente; las notas, la aprobación y los criterios contendientes aparecen aparte
- Nueva sección **Votos**: los votos particulares, concurrentes y aclaratorios publicados con la tesis, con su autor; tócalos para leer el texto completo
- Las tesis guardadas conservan la lista de sus votos

## Novedades de la versión 2.3.0

### ⚖️ Citas con los datos oficiales
- Ahora se obtienen de la SCJN la **clave de la tesis** (p. ej. *P./J. 191/2026 (12a.)*), la **fuente**, el **libro, tomo y página** de la Gaceta y la **fecha y hora de publicación** del Semanario electrónico
- Las citas se rehicieron con esos datos:
  - **Cita jurídica**: «Lo anterior encuentra sustento en la jurisprudencia P./J. 191/2026 (12a.), emitida por el Pleno de la Suprema Corte de Justicia de la Nación, publicada en el Semanario Judicial de la Federación, Duodécima Época, el viernes 2 de octubre de 2026 a las 10:12 horas, registro digital 2032690, de rubro y texto siguientes: …»
  - **Ficha oficial**: los mismos campos y en el mismo orden que la ficha del Semanario
  - **Académica**: criterios editoriales de la SCJN («Tesis [J.]: …, p. 52. Reg. digital …»)
  - **Cita breve**: una línea con clave, rubro y localización, para notas al pie
- Si a una tesis le faltan datos oficiales, el diálogo de cita lo advierte
- El diálogo de cita abre en tu formato predeterminado

### 📖 Lectura de tesis
- La clave de la tesis aparece arriba del rubro; el rubro se muestra completo
- Las secciones **Hechos**, **Criterio jurídico** y **Justificación** se destacan
- Nuevo recuadro de **Publicación**: fecha de publicación y desde cuándo es de aplicación obligatoria
- Datos de localización completos: registro digital, tesis, época, instancia, tipo, materias, fuente, libro/tomo y página
- Las tesis guardadas con versiones anteriores se completan solas al abrirlas

### 🔌 Conexión más confiable
- **La primera tesis que se abría en cada sesión fallaba**: el firewall de la SCJN bloquea las consultas durante los primeros segundos de una sesión nueva, y la app respondía con ~30 s de intentos y un mensaje erróneo. Ahora la sesión se abre al iniciar la app, y si hay bloqueo se reintenta con espera (la tesis carga en segundos)
- Las tesis de la Gaceta impresa se piden directamente en su edición, con una consulta menos
- **Se eliminó la «base local» de tesis de ejemplo**: sin conexión, la búsqueda se hace en tus tesis guardadas (datos reales), nunca en contenido de muestra

### ✨ Interfaz más pulida
- **Mensajes con acción**: los avisos ahora aparecen en la parte inferior con botones útiles — **Deshacer** al quitar una tesis guardada o una búsqueda, **Abrir** al generar un PDF y **Ver** tras una descarga por lote
- **Filtros combinables**: tipo de documento y materia se eligen por separado (p. ej. *Jurisprudencia + Penal*)
- **Tema automático**: la app sigue el modo claro/oscuro del teléfono; también puedes fijar Claro u Oscuro en Ajustes
- **Búsquedas recientes** en la pantalla de inicio
- **Guardadas**: nuevo campo para filtrar por rubro, texto o número de registro
- Tarjetas de resultados más limpias, emblema vectorial y menos emojis en la interfaz
- Las herramientas de diagnóstico se movieron a *Ajustes › Avanzado*

### 🛠 Corregido
- El botón **PDF** de una tesis ya no abría una hoja vacía de «acciones por lote»
- Después de una descarga por lote, la barra quedaba atorada y no permitía descargar de nuevo
- El botón **Atrás** cerraba la app: ahora sale del modo selección o regresa a «Buscar»
- La lista de resultados conserva su posición al cambiar de pestaña
- La animación de inicio ya no se repite al girar la pantalla
- Borrar un archivo de Descargas pide confirmación, y los archivos de instalaciones anteriores ya se pueden eliminar
- Si falla la conexión al abrir una tesis, se muestra un botón **Reintentar** en lugar de un mensaje engañoso

## Cómo instalar

> ⚠️ **A partir de esta versión la app se firma con una llave nueva.** Android no permite instalarla
> encima de la versión anterior: hay que **desinstalar la app una sola vez** y
> después instalar el APK nuevo. Las siguientes versiones volverán a
> instalarse como actualización normal.
>
> Al desinstalar se borran las **tesis guardadas** y el **historial**. Los PDF
> descargados se conservan en *Documents/SJF_Tesis*. Si necesitas una tesis
> guardada, expórtala a PDF o cópiala antes de desinstalar.

**Requiere Android 8.0 (API 26) o superior.**
