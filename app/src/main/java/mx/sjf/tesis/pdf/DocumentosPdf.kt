package mx.sjf.tesis.pdf

import mx.sjf.tesis.data.model.Ejecutoria
import mx.sjf.tesis.data.model.Tesis
import mx.sjf.tesis.data.model.Voto
import mx.sjf.tesis.data.util.CitationBuilder
import mx.sjf.tesis.data.util.dividirPrecedentes
import mx.sjf.tesis.data.util.formatDateLong
import mx.sjf.tesis.data.util.parrafosPlanos
import java.io.OutputStream

/** Un documento listo para escribir: bloques, formato, metadatos y nombre de archivo. */
class DocumentoPdf(
    val titulo: String,
    val asunto: String,
    val nombreArchivo: String,
    private val formato: Formato,
    private val bloques: List<Bloque>
) {
    /** Escribe el PDF en [salida] (en flujo). Devuelve el número de páginas. */
    fun escribir(salida: OutputStream): Int = Maquetador(formato).escribir(salida, bloques, titulo, asunto)
}

/**
 * Documentos PDF de la app: tesis, ejecutoria, voto, expediente (tesis con sus
 * precedentes y votos) y compilación de varias tesis.
 *
 * Mismo diseño que la app: el tipo y la clave arriba, el rubro destacado, la
 * ficha de localización y el texto en serif. El azul marca lo que se puede
 * tocar y el dorado, la jurisprudencia.
 */
object DocumentosPdf {

    private const val PIE = "SJF Tesis · Generado a partir de sjf2.scjn.gob.mx · No es una publicación oficial de la SCJN"
    private const val SJF = "Semanario Judicial de la Federación"
    private const val DETALLE = "https://sjf2.scjn.gob.mx/detalle"

    // ── Documentos ──

    fun tesis(t: Tesis, ejecutorias: List<Ejecutoria> = emptyList(), votos: List<Voto> = emptyList()): DocumentoPdf {
        val bloques = mutableListOf<Bloque>()
        bloques += Bloque.Cabezal("Registro digital ${t.registro}")
        bloques += cuerpoTesis(t, ejecutorias, votos, ancla = null, conMarcadores = true)
        return DocumentoPdf(
            titulo = tituloTesis(t),
            asunto = t.rubro,
            nombreArchivo = "Tesis_${parteNombre(t)}.pdf",
            formato = formato("${designacion(t).replaceFirstChar { it.uppercase() }} · Registro digital ${t.registro}"),
            bloques = bloques
        )
    }

    fun ejecutoria(e: Ejecutoria, tesis: Tesis? = null): DocumentoPdf {
        val bloques = mutableListOf<Bloque>()
        bloques += Bloque.Cabezal("Registro digital ${e.registro}")
        bloques += cuerpoEjecutoria(e, tesis, ancla = null, marcadorRaiz = false)
        return DocumentoPdf(
            titulo = "Ejecutoria ${e.registro}" + if (e.asunto.isNotBlank()) " · ${e.asunto}" else "",
            asunto = e.rubro,
            nombreArchivo = "Ejecutoria_${e.registro}.pdf",
            formato = formato("Ejecutoria · Registro digital ${e.registro}"),
            bloques = bloques
        )
    }

    fun voto(v: Voto, tesis: Tesis? = null): DocumentoPdf {
        val bloques = mutableListOf<Bloque>()
        bloques += Bloque.Cabezal("Registro digital ${v.registro}")
        bloques += cuerpoVoto(v, tesis, ancla = null, marcador = false)
        return DocumentoPdf(
            titulo = v.titulo,
            asunto = tesis?.rubro ?: "",
            nombreArchivo = "Voto_${v.registro}.pdf",
            formato = formato("Voto · Registro digital ${v.registro}"),
            bloques = bloques
        )
    }

    /**
     * Expediente: la tesis con el texto completo de sus precedentes
     * (ejecutorias) y votos, con índice vinculado y marcadores.
     */
    fun expediente(t: Tesis, ejecutorias: List<Ejecutoria>, votos: List<Voto>): DocumentoPdf {
        val bloques = mutableListOf<Bloque>()
        bloques += Bloque.Cabezal("Expediente · Registro digital ${t.registro}")
        bloques += tipoDeTesis(t)
        bloques += rubro(t.rubro)
        bloques += parrafo(datosEnUnRenglon(t), PdfFont.SANS, 9.5f, Alineacion.IZQUIERDA, Tono.SECUNDARIO)
        bloques += seccion("Contenido", null)
        bloques += Bloque.EntradaIndice("Tesis ${t.clave.ifBlank { t.registro.toString() }}", "tesis", fuente = PdfFont.SERIF_SEMI)
        if (ejecutorias.isNotEmpty()) {
            bloques += Bloque.EntradaIndice(if (ejecutorias.size == 1) "Precedente de la tesis" else "Precedentes de la tesis", "ejecutoria-${ejecutorias.first().registro}", fuente = PdfFont.SERIF_SEMI)
            ejecutorias.forEach { e ->
                bloques += Bloque.EntradaIndice("Ejecutoria ${e.registro}" + if (e.asunto.isNotBlank()) " · ${e.asunto}" else "", "ejecutoria-${e.registro}", nivel = 1)
            }
        }
        if (votos.isNotEmpty()) {
            bloques += Bloque.EntradaIndice("Votos", "voto-${votos.first().registro}", fuente = PdfFont.SERIF_SEMI)
            votos.forEach { v -> bloques += Bloque.EntradaIndice(v.titulo, "voto-${v.registro}", nivel = 1) }
        }

        bloques += Bloque.SaltoDePagina
        bloques += cuerpoTesis(t, ejecutorias, votos, ancla = "tesis", conMarcadores = true, marcaRaiz = "Tesis ${t.clave.ifBlank { t.registro.toString() }}")
        ejecutorias.forEach { e ->
            bloques += Bloque.SaltoDePagina
            bloques += cuerpoEjecutoria(e, t, ancla = "ejecutoria-${e.registro}", marcadorRaiz = true)
        }
        votos.forEach { v ->
            bloques += Bloque.SaltoDePagina
            bloques += cuerpoVoto(v, t, ancla = "voto-${v.registro}", marcador = true)
        }
        return DocumentoPdf(
            titulo = "Expediente · ${tituloTesis(t)}",
            asunto = t.rubro,
            nombreArchivo = "Expediente_${parteNombre(t)}.pdf",
            formato = formato("Expediente · ${designacion(t).replaceFirstChar { it.uppercase() }}"),
            bloques = bloques
        )
    }

    /** Varias tesis en un solo archivo, con índice vinculado y marcadores. */
    fun compilacion(tesis: List<Tesis>, nombreArchivo: String): DocumentoPdf {
        val bloques = mutableListOf<Bloque>()
        bloques += Bloque.Cabezal(if (tesis.size == 1) "1 tesis" else "${tesis.size} tesis")
        bloques += parrafo("Compilación de tesis", PdfFont.SERIF_SEMI, 20f, Alineacion.IZQUIERDA, despues = 4f)
        bloques += seccion("Contenido", null)
        tesis.forEachIndexed { i, t ->
            val etiqueta = "${i + 1}. " + (t.clave.ifBlank { "Registro ${t.registro}" }) + " — " + t.rubro
            bloques += Bloque.EntradaIndice(etiqueta, "tesis-${t.registro}")
        }
        tesis.forEach { t ->
            bloques += Bloque.SaltoDePagina
            bloques += cuerpoTesis(t, emptyList(), emptyList(), ancla = "tesis-${t.registro}", conMarcadores = false,
                marcaRaiz = t.clave.ifBlank { "Registro ${t.registro}" })
        }
        return DocumentoPdf(
            titulo = "Compilación de tesis (${tesis.size})",
            asunto = SJF,
            nombreArchivo = nombreArchivo,
            formato = formato("Compilación de tesis"),
            bloques = bloques
        )
    }

    // ── Cuerpos ──

    private fun cuerpoTesis(
        t: Tesis,
        ejecutorias: List<Ejecutoria>,
        votos: List<Voto>,
        ancla: String?,
        conMarcadores: Boolean,
        marcaRaiz: String? = null
    ): List<Bloque> {
        val b = mutableListOf<Bloque>()
        val publicada = CitationBuilder.fechaDePublicacion(t.publicacion)
        val obligatoria = CitationBuilder.obligatoriaDesde(t.publicacion)

        b += tipoDeTesis(t, ancla, marcaRaiz?.let { Marca(it) })
        b += rubro(t.rubro.ifBlank { "Tesis sin rubro" }, if (conMarcadores) Marca("Rubro y texto", 1) else null)
        b += Bloque.Regla(antes = 0f, despues = 10f)
        // Ficha de localización (el tipo y la clave ya van arriba).
        b += Bloque.Fila("Registro digital", t.registro.toString())
        if (t.epoca.isNotBlank()) b += Bloque.Fila("Época", CitationBuilder.epocaCompleta(t.epoca))
        if (t.instancia.isNotBlank()) b += Bloque.Fila("Instancia", t.instancia)
        if (t.materia.isNotBlank()) b += Bloque.Fila("Materia(s)", t.materia)
        b += Bloque.Fila("Fuente", t.fuente.ifBlank { SJF })
        listOf(t.volumen, t.tomo).filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() }
            ?.let { b += Bloque.Fila("Libro / Tomo", it) }
        if (t.pagina.isNotBlank()) b += Bloque.Fila("Página", t.pagina)
        if (publicada != null) b += Bloque.Fila("Publicación", publicada)
        else if (t.fecha.isNotBlank()) b += Bloque.Fila("Fecha", formatDateLong(t.fecha).replace(Regex("\\bdel (\\d{4})\\b"), "de $1"))
        if (obligatoria != null) b += Bloque.Fila("Obligatoria desde", obligatoria)
        b += Bloque.Regla(antes = 6f, despues = 14f)

        // Texto con las etiquetas «Hechos:», «Criterio jurídico:», «Justificación:» en negritas.
        if (t.texto.isBlank()) {
            b += parrafo("El texto completo de esta tesis no está disponible en el servicio de consulta de la SCJN.", tono = Tono.SECUNDARIO)
        } else {
            for (p in parrafos(t.texto)) {
                val etiqueta = ETIQUETAS.firstOrNull { p.startsWith(it, ignoreCase = true) }
                b += when {
                    etiqueta != null -> Bloque.Parrafo(
                        listOf(Tramo(p.take(etiqueta.length), PdfFont.SERIF_SEMI, Tono.ACENTO), Tramo(p.drop(etiqueta.length))),
                        despues = 7f
                    )
                    esEncabezado(p) -> Bloque.Parrafo(listOf(Tramo(p, PdfFont.SERIF_SEMI)), alineacion = Alineacion.CENTRADA, antes = 4f, despues = 8f)
                    else -> Bloque.Parrafo(listOf(Tramo(p)), despues = 7f)
                }
            }
        }

        // Precedentes de la tesis (ejecutorias).
        val registrosEjec = ejecutorias.map { it.registro }.ifEmpty { t.ejecutorias }
        if (registrosEjec.isNotEmpty()) {
            b += seccion(if (registrosEjec.size == 1) "Precedente de la tesis" else "Precedentes de la tesis", if (conMarcadores) 1 else null)
            if (ejecutorias.isNotEmpty()) {
                ejecutorias.forEachIndexed { i, e ->
                    val numero = if (ejecutorias.size > 1) "${i + 1}. " else ""
                    b += Bloque.Parrafo(
                        listOf(Tramo("${numero}Registro digital ${e.registro}", PdfFont.SANS_SEMI, Tono.ACENTO), Tramo(" · " + e.localizacion, PdfFont.SANS, Tono.SECUNDARIO)),
                        tamano = 9.5f, alineacion = Alineacion.IZQUIERDA, despues = if (e.asunto.isNotBlank()) 1f else 7f,
                        conSiguiente = e.asunto.isNotBlank(), url = e.urlDetalle
                    )
                    if (e.asunto.isNotBlank()) b += parrafo(e.asunto, tamano = 9.5f, alineacion = Alineacion.IZQUIERDA, despues = 7f)
                }
            } else {
                registrosEjec.forEachIndexed { i, r ->
                    b += enlace(if (registrosEjec.size > 1) "${i + 1}. Registro digital $r" else "Registro digital $r")
                        .copy(url = "$DETALLE/ejecutoria/$r")
                }
            }
        }

        // Asuntos que integran la tesis.
        if (t.precedente.isNotBlank()) {
            val d = dividirPrecedentes(t.precedente)
            if (d.asuntos.isNotEmpty()) {
                b += seccion(if (d.asuntos.size == 1) "Asunto que integra la tesis" else "Asuntos que integran la tesis", if (conMarcadores) 1 else null)
                d.asuntos.forEachIndexed { i, a ->
                    val numero = if (d.asuntos.size > 1) "${i + 1}. " else ""
                    b += Bloque.Parrafo(listOf(Tramo("$numero${a.asunto}. ", PdfFont.SERIF_SEMI), Tramo(a.detalle)), tamano = 9.5f, despues = 6f)
                }
            } else {
                b += seccion("Precedentes", if (conMarcadores) 1 else null)
            }
            d.notas.forEach { n -> b += parrafo(n, tamano = 9f, tono = Tono.SECUNDARIO, despues = 5f) }
        }

        // Votos.
        val registrosVoto = votos.map { it.registro }.ifEmpty { t.votos }
        if (registrosVoto.isNotEmpty()) {
            b += seccion("Votos", if (conMarcadores) 1 else null)
            if (votos.isNotEmpty()) votos.forEach { v ->
                b += Bloque.Parrafo(
                    listOf(Tramo("Registro digital ${v.registro}", PdfFont.SANS_SEMI, Tono.ACENTO), Tramo(" · " + v.titulo, PdfFont.SANS)),
                    tamano = 9.5f, alineacion = Alineacion.IZQUIERDA, despues = 6f, url = v.urlDetalle
                )
            } else registrosVoto.forEach { r ->
                b += enlace("Registro digital $r")
                    .copy(url = "$DETALLE/voto/$r")
            }
        }

        // Nota oficial de publicación y forma de citar.
        if (t.publicacion.isNotBlank()) {
            b += Bloque.Espacio(6f)
            b += parrafo(t.publicacion, tamano = 9f, tono = Tono.SECUNDARIO)
        }
        b += seccion("Forma de citar", if (conMarcadores) 1 else null)
        b += parrafo(CitationBuilder.referencia(t), tamano = 9.5f, alineacion = Alineacion.IZQUIERDA, despues = 10f).copy(recuadro = true)
        b += enlaceOficial(t.urlDetalle)
        return b
    }

    private fun cuerpoEjecutoria(e: Ejecutoria, tesis: Tesis?, ancla: String?, marcadorRaiz: Boolean): List<Bloque> {
        val b = mutableListOf<Bloque>()
        b += Bloque.Tipo(
            "Ejecutoria", "", ancla = ancla,
            marcador = if (marcadorRaiz) Marca("Ejecutoria ${e.registro}" + if (e.asunto.isNotBlank()) " · ${e.asunto}" else "") else null
        )
        b += titulo(e.asunto.ifBlank { "Ejecutoria ${e.registro}" })
        b += Bloque.Regla(antes = 0f, despues = 10f)
        b += Bloque.Fila("Registro digital", e.registro.toString())
        if (e.epoca.isNotBlank()) b += Bloque.Fila("Época", e.epoca)
        if (e.instancia.isNotBlank()) b += Bloque.Fila("Instancia", e.instancia)
        b += Bloque.Fila("Fuente", e.fuente.ifBlank { SJF })
        listOf(e.volumen, e.tomo).filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() }
            ?.let { b += Bloque.Fila("Libro / Tomo", it) }
        if (e.pagina.isNotBlank()) b += Bloque.Fila("Página", e.pagina)
        CitationBuilder.fechaDePublicacion(e.publicacion)?.let { b += Bloque.Fila("Publicación", it) }
        if (tesis != null) b += Bloque.Fila("Tesis relacionada", listOf(tesis.clave, "registro digital ${tesis.registro}").filter { it.isNotBlank() }.joinToString(", "))
        b += Bloque.Regla(antes = 6f, despues = 14f)
        // Una ejecutoria puede originar varias tesis: un rubro por párrafo.
        val rubros = e.rubro.split(Regex("\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        rubros.forEachIndexed { i, r ->
            b += parrafo(r, PdfFont.SERIF_SEMI, 11f, Alineacion.IZQUIERDA, despues = if (i == rubros.lastIndex) 14f else 6f)
        }
        b += cuerpoLargo(e.texto, marcadores = marcadorRaiz || ancla == null)
        if (e.publicacion.isNotBlank()) {
            b += Bloque.Espacio(6f)
            b += parrafo(e.publicacion, tamano = 9f, tono = Tono.SECUNDARIO)
        }
        b += enlaceOficial(e.urlDetalle).copy(antes = 8f)
        return b
    }

    private fun cuerpoVoto(v: Voto, tesis: Tesis?, ancla: String?, marcador: Boolean): List<Bloque> {
        val b = mutableListOf<Bloque>()
        val tipo = if (v.tipo.isNotBlank()) "Voto ${v.tipo}" else "Voto"
        b += Bloque.Tipo(tipo, "", ancla = ancla, marcador = if (marcador) Marca(v.titulo) else null)
        // El primer párrafo del texto oficial suele ser el título del voto; si es largo, ya es el cuerpo.
        val cuerpo = parrafos(v.texto)
        val oficial = cuerpo.firstOrNull()?.takeIf { it.length <= 260 }
        b += titulo((oficial ?: v.titulo).ifBlank { tipo })
        b += Bloque.Regla(antes = 0f, despues = 10f)
        b += Bloque.Fila("Registro digital", v.registro.toString())
        CitationBuilder.fechaDePublicacion(v.publicacion)?.let { b += Bloque.Fila("Publicación", it) }
        if (tesis != null) b += Bloque.Fila("Tesis relacionada", listOf(tesis.clave, "registro digital ${tesis.registro}").filter { it.isNotBlank() }.joinToString(", "))
        b += Bloque.Regla(antes = 6f, despues = 14f)
        cuerpo.drop(if (oficial != null) 1 else 0).forEach { p -> b += parrafoLargo(p, marcadores = false) }
        b += enlaceOficial(v.urlDetalle).copy(antes = 8f)
        return b
    }

    /** Texto largo (sentencias): los encabezados en mayúsculas pasan al índice lateral. */
    private fun cuerpoLargo(html: String, marcadores: Boolean): List<Bloque> {
        var cuantos = 0
        return parrafos(html).map { p ->
            val marcar = marcadores && esEncabezado(p) && cuantos++ < 80
            parrafoLargo(p, marcadores = marcar)
        }
    }

    private fun parrafoLargo(p: String, marcadores: Boolean): Bloque.Parrafo =
        if (esEncabezado(p)) Bloque.Parrafo(
            listOf(Tramo(p, PdfFont.SERIF_SEMI)), alineacion = Alineacion.CENTRADA,
            antes = 6f, despues = 8f, conSiguiente = true,
            marcador = if (marcadores) Marca(p.trimEnd('.', ':').take(80), nivel = 1) else null
        )
        else Bloque.Parrafo(listOf(Tramo(p)), despues = 7f)

    // ── Piezas ──

    private val ETIQUETAS = listOf("Hechos:", "Criterio jurídico:", "Justificación:")

    /** Etiqueta con el tipo y, a su lado, la clave. */
    private fun tipoDeTesis(t: Tesis, ancla: String? = null, marcador: Marca? = null) = Bloque.Tipo(
        etiqueta = when {
            t.esJurisprudencia -> "Jurisprudencia"
            t.tipo.isNotBlank() -> "Tesis aislada"
            else -> "Tesis"
        },
        clave = t.clave, obligatoria = t.esJurisprudencia, ancla = ancla, marcador = marcador
    )

    private fun rubro(texto: String, marcador: Marca? = null) =
        parrafo(texto, PdfFont.SERIF_SEMI, 13f, Alineacion.IZQUIERDA, despues = 13f).copy(interlineado = 17.5f, marcador = marcador)

    private fun titulo(texto: String) =
        if (texto.length <= 120) parrafo(texto, PdfFont.SERIF_SEMI, 16f, Alineacion.IZQUIERDA, despues = 13f).copy(interlineado = 21f)
        else rubro(texto)

    private fun datosEnUnRenglon(t: Tesis) =
        listOf(t.instancia, CitationBuilder.epocaCompleta(t.epoca), t.materia).filter { it.isNotBlank() }.joinToString(" · ")

    private fun enlace(texto: String) =
        parrafo(texto, PdfFont.SANS_SEMI, 9.5f, Alineacion.IZQUIERDA, Tono.ACENTO, despues = 4f)

    /** Dirección del documento en el sitio oficial; al tocarla se abre. */
    private fun enlaceOficial(url: String) =
        parrafo(url, PdfFont.SANS, 9f, Alineacion.IZQUIERDA, Tono.ACENTO).copy(url = url)

    private fun seccion(titulo: String, nivelMarcador: Int?): Bloque.Parrafo =
        parrafo(titulo, PdfFont.SANS_SEMI, 11.5f, Alineacion.IZQUIERDA, antes = 14f, despues = 5f)
            .copy(conSiguiente = true, marcador = nivelMarcador?.let { Marca(titulo, it) })

    private fun parrafo(
        texto: String, fuente: PdfFont = PdfFont.SERIF, tamano: Float = 10f,
        alineacion: Alineacion = Alineacion.JUSTIFICADA, tono: Tono = Tono.TEXTO, antes: Float = 0f, despues: Float = 6f
    ) = Bloque.Parrafo(listOf(Tramo(texto, fuente)), tamano = tamano, alineacion = alineacion, tono = tono, antes = antes, despues = despues)

    private fun formato(encabezado: String) = Formato(encabezadoIzq = SJF, encabezadoDer = encabezado, pie = PIE)

    /** Párrafos de un texto HTML o plano de la API. */
    internal fun parrafos(texto: String): List<String> =
        parrafosPlanos(texto)

    /**
     * Encabezado de una sentencia o tesis: renglón corto en mayúsculas
     * («CONSIDERANDO:», «R E S U L T A N D O», «PLENO.»).
     */
    internal fun esEncabezado(p: String): Boolean {
        if (p.length > 90 || p.contains('\n')) return false
        val letras = p.filter { it.isLetter() }
        return letras.length >= 3 && letras.all { it.isUpperCase() } && !p.trimEnd().endsWith(",")
    }

    private fun designacion(t: Tesis) = CitationBuilder.designacion(t)

    private fun tituloTesis(t: Tesis) =
        designacion(t).replaceFirstChar { it.uppercase() } + " · Registro digital ${t.registro}"

    /** «P./J. 191/2026 (12a.)» + 2032690 → «PJ-191-2026-12a_2032690». */
    internal fun parteNombre(t: Tesis): String {
        val clave = t.clave
            .replace(Regex("[/ ]+"), "-")
            .replace(Regex("[^A-Za-z0-9ÁÉÍÓÚáéíóúÑñ-]"), "")
            .replace(Regex("-+"), "-")
            .trim('-')
        return if (clave.isBlank()) t.registro.toString() else "${clave}_${t.registro}"
    }
}
