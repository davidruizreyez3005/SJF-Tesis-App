package mx.sjf.tesis.data.model

import org.json.JSONArray
import org.json.JSONObject

/** Lo que el usuario cuenta de su asunto para que Claude le diga qué buscar. */
data class AsuntoClaude(
    val hechos: String = "",
    val objetivo: String = "",
    val lugar: String = "",
    val etapa: String = ""
) {
    val vacio: Boolean get() = listOf(hechos, objetivo, lugar, etapa).all { it.isBlank() }
}

/** Materias que entienden los dos buscadores, con el nombre que usa cada uno (null: ahí no se filtra). */
enum class MateriaSugerida(val nombre: String, val enTesis: String?, val enSentencias: String?) {
    CIVIL("Civil", "Civil", "Civil"),
    PENAL("Penal", "Penal", "Penal"),
    ADMINISTRATIVA("Administrativa", null, "Administrativa"),
    LABORAL("Laboral", "Laboral", "Trabajo"),
    MERCANTIL("Mercantil", null, "Mercantil"),
    CONSTITUCIONAL("Constitucional", "Constitucional", null)
}

/** Una búsqueda de la lista que propone Claude. */
data class BusquedaSugerida(
    val enSentencias: Boolean,
    val frase: String,
    val modo: ModoTexto = ModoTexto.FRASE,
    val materia: MateriaSugerida? = null,
    val motivo: String = ""
) {
    val clave: String get() = "$enSentencias|${frase.lowercase()}|$materia"

    /** Nombre de la materia, solo si el buscador de esta fuente la puede filtrar. */
    val materiaAplicada: String? get() = if (enSentencias) materia?.enSentencias else materia?.enTesis

    fun consulta(modo: ModoTexto = this.modo): ConsultaSentencias = ConsultaSentencias(
        texto = frase, modo = modo,
        filtros = materia?.enSentencias?.let { mapOf(CampoSise.MATERIA to setOf(it)) }.orEmpty()
    )
}

/** Lo que encontró una búsqueda sugerida: los primeros resultados y cuántos hay en total. */
data class HallazgosClaude(
    val total: Int,
    val tesis: List<Tesis> = emptyList(),
    val sentencias: List<Sentencia> = emptyList(),
    /** Cómo se buscó al final: sin frase exacta se prueba con las palabras cercanas. */
    val modo: ModoTexto = ModoTexto.FRASE
)

fun asuntoAJson(a: AsuntoClaude, busquedas: List<BusquedaSugerida>): String = JSONObject()
    .put("hechos", a.hechos).put("objetivo", a.objetivo).put("lugar", a.lugar).put("etapa", a.etapa)
    .put("busquedas", JSONArray(busquedas.map {
        JSONObject().put("sentencias", it.enSentencias).put("frase", it.frase).put("modo", it.modo.name)
            .put("materia", it.materia?.name.orEmpty()).put("motivo", it.motivo)
    }))
    .toString()

fun asuntoDeJson(texto: String): Pair<AsuntoClaude, List<BusquedaSugerida>> = runCatching {
    val o = JSONObject(texto)
    val lista = o.optJSONArray("busquedas") ?: JSONArray()
    AsuntoClaude(o.optString("hechos"), o.optString("objetivo"), o.optString("lugar"), o.optString("etapa")) to
        (0 until lista.length()).map { lista.getJSONObject(it) }.map { b ->
            BusquedaSugerida(
                b.optBoolean("sentencias"), b.optString("frase"),
                ModoTexto.entries.find { it.name == b.optString("modo") } ?: ModoTexto.FRASE,
                MateriaSugerida.entries.find { it.name == b.optString("materia") }, b.optString("motivo")
            )
        }
}.getOrDefault(AsuntoClaude() to emptyList())
