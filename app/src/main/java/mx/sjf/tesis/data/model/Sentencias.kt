package mx.sjf.tesis.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Una sentencia del Buscador de Sentencias (SISE) del Poder Judicial de la Federación. */
data class Sentencia(
    /** Número de Expediente Único Nacional. */
    val neun: Long,
    val sintesisOrden: Long,
    val numeroOrden: Long,
    val expediente: String,
    val tipoAsunto: String = "",
    val organo: String = "",
    val titular: String = "",
    val organoTipo: String = "",
    val circuito: String = "",
    val especialidad: String = "",
    val materia: String = "",
    /** dd-MM-yyyy, como la entrega el SISE. */
    val fecha: String = "",
    val tema: String = "",
    val sintesis: String = "",
    val conDocumento: Boolean = true,
    /** Trozos con las palabras buscadas entre `<em>` (solo en búsquedas por texto). */
    val fragmentos: List<String> = emptyList()
) {
    /** Un expediente puede tener varias sentencias: el NEUN solo no basta. */
    val id: String get() = "$neun-$sintesisOrden-$numeroOrden"
    val url: String get() = "https://ejusticia.cjf.gob.mx/BuscadorSISE/#/Detalle/$neun"
    val titulo: String get() = listOf(tipoAsunto, expediente).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "NEUN $neun" }
    val esLaboral: Boolean get() = organoTipo.equals("Tribunales Laborales", ignoreCase = true)

    fun toJson(): JSONObject = JSONObject()
        .put("neun", neun).put("sintesisOrden", sintesisOrden).put("numeroOrden", numeroOrden)
        .put("expediente", expediente).put("tipoAsunto", tipoAsunto).put("organo", organo)
        .put("titular", titular).put("organoTipo", organoTipo).put("circuito", circuito)
        .put("especialidad", especialidad).put("materia", materia).put("fecha", fecha)
        .put("tema", tema).put("sintesis", sintesis).put("conDocumento", conDocumento)

    companion object {
        fun fromJson(o: JSONObject): Sentencia? {
            val neun = o.optLong("neun").takeIf { it > 0 } ?: return null
            return Sentencia(
                neun, o.optLong("sintesisOrden"), o.optLong("numeroOrden"), o.optString("expediente"),
                o.optString("tipoAsunto"), o.optString("organo"), o.optString("titular"), o.optString("organoTipo"),
                o.optString("circuito"), o.optString("especialidad"), o.optString("materia"), o.optString("fecha"),
                o.optString("tema"), o.optString("sintesis"), o.optBoolean("conDocumento", true)
            )
        }
    }
}

/** Filtros del buscador: nombre en la consulta, nombre en el catálogo y título visible. */
enum class CampoSise(val clave: String, val catalogo: String, val titulo: String, val cualquiera: String) {
    MATERIA("Materia", "materia", "Materia", "Todas"),
    TIPO_ASUNTO("TipoAsunto", "tipo_asunto", "Tipo de asunto", "Todos"),
    TIPO_ORGANO("OrganoTipo", "tipo_de_organo", "Tipo de órgano", "Todos"),
    CIRCUITO("CircuitoRegion", "circuito", "Circuito o región", "Todos"),
    ESTADO("Estado", "estado", "Estado", "Todos"),
    CIUDAD("Ciudad", "ciudad", "Ciudad", "Todas"),
    ESPECIALIDAD("EspecialidadOrgano", "especialidad", "Especialidad del órgano", "Todas"),
    ORGANO("OrganoNombreOficial", "organo", "Órgano jurisdiccional", "Todos")
}

/** Cómo se busca el texto (los mismos operadores del sitio). */
enum class ModoTexto(val codigo: Int, val etiqueta: String, val explicacion: String) {
    FRASE(1, "Frase exacta", "Las palabras juntas y en ese orden"),
    CUALQUIERA(2, "Cualquier palabra", "Al menos una de las palabras"),
    CERCANAS(4, "Palabras cercanas", "Todas, a pocas palabras de distancia"),
    EXCEPTO(3, "Que no contenga", "Sentencias sin esas palabras")
}

enum class OrdenSentencias(val etiqueta: String, val campo: String?) {
    PREDETERMINADO("Orden del sitio", null),
    EXPEDIENTE("Expediente", "NumeroAlias"),
    ORGANO("Órgano", "OrganoNombreOficial"),
    MATERIA("Materia", "Materia"),
    TIPO("Tipo de asunto", "TipoAsunto")
}

/** Una opción de un filtro, con cuántas sentencias le corresponden. */
data class OpcionSise(val valor: String, val cuantas: Int)

private val RX_EXPEDIENTE = Regex("""\d{1,6}/\d{4}""")

/** Lo que se busca: texto (o número de expediente) más filtros. */
data class ConsultaSentencias(
    val texto: String = "",
    val modo: ModoTexto = ModoTexto.FRASE,
    /** Distancia máxima entre palabras en [ModoTexto.CERCANAS]. */
    val distancia: Int = 10,
    val filtros: Map<CampoSise, Set<String>> = emptyMap(),
    val desde: LocalDate? = null,
    val hasta: LocalDate? = null,
    val orden: OrdenSentencias = OrdenSentencias.PREDETERMINADO
) {
    /** «123/2024» escrito en el buscador se busca como número de expediente. */
    val expediente: String? get() = texto.replace(" ", "").takeIf { RX_EXPEDIENTE.matches(it) }
    val frase: String? get() = texto.trim().takeIf { it.isNotEmpty() && expediente == null }
    val cuantosFiltros: Int get() = filtros.count { it.value.isNotEmpty() } + (if (desde != null || hasta != null) 1 else 0)
    val vacia: Boolean get() = texto.isBlank() && cuantosFiltros == 0

    fun con(campo: CampoSise, valores: Set<String>) =
        copy(filtros = if (valores.isEmpty()) filtros - campo else filtros + (campo to valores))
    fun sinFiltros() = copy(filtros = emptyMap(), desde = null, hasta = null)
}

data class PaginaSentencias(val sentencias: List<Sentencia>, val total: Int, val pagina: Int, val paginas: Int)

/** Renglón de «Listado de Resoluciones» de un expediente. */
data class Resolucion(
    val sintesisOrden: Long,
    val numeroOrden: Long,
    val fecha: String,
    val tema: String,
    val conDocumento: Boolean
)

/** Acuerdo publicado en el expediente. */
data class Acuerdo(
    val numero: Int,
    val fecha: String,
    val publicacion: String,
    val cuaderno: String,
    val resumen: String,
    val sintesisOrden: Long
) {
    /** El SISE entrega recortados los resúmenes largos. */
    val recortado: Boolean get() = resumen.endsWith("...") || resumen.endsWith("…")
}

data class SeccionRegistro(val titulo: String, val datos: List<Pair<String, String>>)

/** Lo que entrega el sitio al pedir la versión pública. */
sealed interface DocumentoSise {
    data class Enlace(val url: String) : DocumentoSise
    class Archivo(val bytes: ByteArray) : DocumentoSise
}

private val FORMATO_SISE = DateTimeFormatter.ofPattern("dd-MM-yyyy")
private val MESES = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio",
    "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
)

fun LocalDate.paraSise(): String = format(FORMATO_SISE)
fun LocalDate.larga(): String = "$dayOfMonth de ${MESES[monthValue - 1]} de $year"

/** «12-03-2025» (o con diagonales) → «12 de marzo de 2025». Lo que no es fecha se deja igual. */
fun fechaSiseLarga(s: String): String =
    runCatching { LocalDate.parse(s.trim().take(10).replace('/', '-'), FORMATO_SISE).larga() }.getOrDefault(s.trim())

fun List<Sentencia>.sentenciasAJson(): String = JSONArray().also { a -> forEach { a.put(it.toJson()) } }.toString()
fun sentenciasDeJson(s: String?): List<Sentencia> = runCatching {
    val a = JSONArray(s ?: "[]")
    (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(Sentencia::fromJson) }
}.getOrDefault(emptyList())
