package mx.sjf.tesis.data.remote.sise

import android.webkit.WebView
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import mx.sjf.tesis.data.model.DocumentoSise
import org.json.JSONArray
import org.json.JSONObject

/** Responde como el servicio, con expedientes y órganos inventados. */
class TransporteDePrueba : TransporteSise {
    override val vista = MutableStateFlow<WebView?>(null)

    /** Ruta y cuerpo de cada consulta recibida. */
    val pedidos = mutableListOf<Pair<String, JSONObject?>>()
    /** Estado HTTP con que falla una ruta. */
    val fallas = mutableMapOf<String, Int>()
    var total = 60
    var posicionPedida: Int? = null
    /** Si la página necesita que el usuario toque algo. */
    var pideAyuda = false

    fun cuerpos(parte: String) = pedidos.filter { parte in it.first }.mapNotNull { it.second }

    override suspend fun pedir(metodo: String, ruta: String, cuerpo: String?): String {
        val c = cuerpo?.let(::JSONObject)
        pedidos += ruta to c
        fallas.entries.firstOrNull { it.key in ruta }?.let { throw SiseException(it.value, "Falla ${it.value}") }
        return sobre(
            when {
                "sentencias-total" in ruta -> JSONObject().put("TotalSentenciasRegistradas", "11,000,000")
                "catalogos" in ruta -> catalogos()
                "buscar" in ruta -> pagina(c!!.getJSONObject("Paginate").getInt("page"), c)
                "lista-resoluciones" in ruta -> {
                    val n = c!!.getJSONObject("paginate").getInt("page")
                    tabla(listas.getOrElse(n - 1) { emptyList() }, n, listas.size)
                }
                "sintesis-acuerdos" in ruta -> tabla(
                    listOf(
                        JSONObject().put("Numero", 1).put("FechaDelAuto", "05/01/2024").put("TipoCuaderno", "Principal")
                            .put("FechaPublicacion", "06/01/2024").put("Resumen", "Se admite la demanda de amparo promovida por la parte quejosa…").put("SintesisOrden", 9)
                    )
                )
                "registro-info" in ruta -> JSONObject().put(
                    "tabla", JSONArray().put(
                        JSONObject().put("Seccion", "Datos generales").put(
                            "dataSource", JSONArray()
                                .put(JSONObject().put("Etiqueta", "Fecha de ingreso:").put("Valor", "05/01/2024"))
                                .put(JSONObject().put("Etiqueta", "").put("Valor", ""))
                                .put(JSONObject().put("Etiqueta", "Sentido de la resolución").put("Valor", "Ampara"))
                        )
                    )
                )
                "bss/sintesis" in ruta -> SINTESIS
                else -> error(ruta)
            }
        )
    }

    override suspend fun documento(
        neun: Long, sintesisOrden: Long, numeroOrden: Long, posicion: Int?, alNecesitarAyuda: () -> Unit
    ): DocumentoSise {
        posicionPedida = posicion
        if (pideAyuda) { alNecesitarAyuda(); awaitCancellation() }
        return DocumentoSise.Archivo("%PDF-1.4 prueba".toByteArray())
    }

    override fun cerrar() = Unit

    private fun sobre(data: Any) = JSONObject().put("success", true).put("message", "ok").put("data", data).toString()

    /** Páginas del listado de resoluciones. */
    var listas = listOf(listOf(resolucion(1, 2), resolucion(3, 1)))

    private fun tabla(filas: List<JSONObject>, pagina: Int = 1, paginas: Int = 1) = JSONObject()
        .put("tabla", JSONObject().put("datosTabla", JSONArray(filas)))
        .put("paginate", JSONObject().put("page", pagina).put("total_pages", paginas))

    fun resolucion(sintesis: Int, numero: Int) = JSONObject()
        .put("Asunto", 40000001).put("FechaIngreso", "12/03/2024").put("Tema", "Suspensión definitiva").put("Archivo", 1)
        .put("SintesisOrden", sintesis).put("NumeroOrden", numero)

    private fun catalogos() = JSONObject().apply {
        put("materia", opciones("Civil" to 3_100_000, "Penal" to 2_400_000, "Administrativa" to 2_050_000, "Trabajo" to 1_900_000, "Mercantil" to 800_000))
        put("tipo_asunto", opciones("Amparo Indirecto" to 6_000_000, "Amparo Directo" to 2_000_000, "Queja" to 400_000))
        put("organo", opciones(*(1..20).map { "Juzgado ${it}º de Distrito en Materia Civil de prueba" to 1000 * it }.toTypedArray()))
    }

    private fun opciones(vararg v: Pair<String, Int>) =
        JSONArray(v.map { JSONObject().put("value", it.first).put("doc_count", it.second) })

    private fun pagina(n: Int, c: JSONObject): JSONObject {
        val conTexto = c.getJSONObject("FiltrosPrimarios").has("Contenido")
        val desde = (n - 1) * 25
        return JSONObject()
            .put("paginate", JSONObject().put("size", 25).put("page", n).put("total_hits", total).put("total_pages", (total + 24) / 25))
            .put("datosTabla", JSONArray((desde until minOf(desde + 25, total)).map { fila(it, conTexto) }))
    }

    private fun fila(i: Int, conTexto: Boolean) = JSONObject()
        .put("NumeroAlias", "${100 + i}/2024")
        .put("DatosGenerales", JSONObject().put("NEUN", 40000001 + i).put("NombreOrgano", ORGANOS[i % 3]).put("Titular", "Persona Juzgadora de Prueba"))
        .put("Documento", if (i == 2) 0 else 1)
        .put("TipoAsunto", listOf("Amparo Directo", "Amparo Indirecto", "Amparo en revisión")[i % 3])
        .put("OrganoTipo", "Tribunales Colegiados de Circuito").put("CircuitoRegion", "Primer Circuito")
        .put("EspecialidadOrgano", "Civil").put("Materia", listOf("Civil", "Penal", "Administrativa")[i % 3])
        .put("FechaDeLaSentencia", "12-03-2024")
        .put("Tema", TEMAS[i % 3]).put("Sintesis", SINTESIS)
        .put("AsuntoNeunId", 40000001 + i).put("OrganoNombreOficial", ORGANOS[i % 3])
        .put("SintesisOrden", 3).put("NumeroOrden", 1)
        .apply {
            if (conTexto) put("highlight", JSONObject().put("Sintesis", JSONArray().put("resulta procedente fijar la <em>pensión</em> <em>alimenticia</em> provisional a favor de la niña, atendiendo a su interés superior")))
        }

    companion object {
        const val SINTESIS = "La parte quejosa reclamó la resolución que fijó la pensión alimenticia provisional. El órgano concede el amparo, porque la autoridad responsable omitió valorar las pruebas sobre la capacidad económica de la persona deudora y las necesidades de la niña."
        val ORGANOS = listOf(
            "Primer Tribunal Colegiado en Materia Civil de prueba", "Juzgado Segundo de Distrito en Materia Penal de prueba",
            "Tercer Tribunal Colegiado en Materia Administrativa de prueba"
        )
        val TEMAS = listOf(
            "Pensión alimenticia provisional. Valoración de la capacidad económica de la persona deudora.",
            "Prisión preventiva justificada. Revisión de la medida cautelar.",
            "Crédito fiscal. Notificación por buzón tributario."
        )
    }
}
