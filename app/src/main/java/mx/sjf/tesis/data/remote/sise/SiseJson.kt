package mx.sjf.tesis.data.remote.sise

import mx.sjf.tesis.data.model.Acuerdo
import mx.sjf.tesis.data.model.CampoSise
import mx.sjf.tesis.data.model.ConsultaSentencias
import mx.sjf.tesis.data.model.DocumentoSise
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.OpcionSise
import mx.sjf.tesis.data.model.PaginaSentencias
import mx.sjf.tesis.data.model.Resolucion
import mx.sjf.tesis.data.model.SeccionRegistro
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.paraSise
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/** Consultas y respuestas del servicio del Buscador de Sentencias (SISE). */
object SiseJson {

    const val POR_PAGINA = 25

    // ── Consultas ──

    fun busqueda(c: ConsultaSentencias, pagina: Int): JSONObject {
        val f = JSONObject()
        CampoSise.entries.forEach { campo ->
            c.filtros[campo]?.takeIf { it.isNotEmpty() }?.let { f.put(campo.clave, JSONArray(it.toList())) }
        }
        c.expediente?.let { f.put("AsuntoExpediente", it) }
        c.desde?.let { f.put("FechaInicio", it.paraSise()) }
        c.hasta?.let { f.put("FechaFinal", it.paraSise()) }
        c.frase?.let { frase ->
            // El sitio busca el mismo texto en el tema y en el contenido.
            fun condicion() = JSONObject()
                .put("ValorCondicion", frase)
                .put("IdTipoCampo", 1)
                .put("CondicionOperador", c.modo.codigo)
                .apply { if (c.modo == ModoTexto.CERCANAS) put("RangoPalabras", c.distancia) }
            f.put("Tema", condicion()).put("Contenido", condicion())
        }
        val paginate = JSONObject().put("page", pagina).put("size", POR_PAGINA)
        c.orden.campo?.let { paginate.put("order", JSONObject().put("field", it).put("value", "asc")) }
        return JSONObject().put("FiltrosPrimarios", f).put("Paginate", paginate)
    }

    /** Opciones de los filtros que quedan con la selección actual (-1 = cualquiera). */
    fun catalogos(c: ConsultaSentencias): JSONObject {
        val o = JSONObject()
        CampoSise.entries.forEach { campo ->
            val v = c.filtros[campo].orEmpty()
            o.put(campo.clave, if (v.isEmpty()) -1 else JSONArray(v.toList()))
        }
        c.expediente?.let { o.put("AsuntoExpediente", it) }
        return o
    }

    fun expediente(neun: Long, pagina: Int? = null): JSONObject = JSONObject()
        .put("AsuntoNeunId", neun).put("IdFlujo", 1)
        .apply { if (pagina != null) put("paginate", JSONObject().put("size", SiseApi.POR_PAGINA).put("page", pagina)) }

    fun sintesis(neun: Long, orden: Long): JSONObject =
        JSONObject().put("AsuntoNeunId", neun).put("SintesisOrden", orden)

    // ── Respuestas ──

    /** Saca `data` del sobre `{message, success, data}`. */
    fun datos(respuesta: String): Any? {
        val o = runCatching { JSONObject(respuesta) }.getOrNull()
            ?: throw SiseException(0, "El buscador respondió algo inesperado")
        if (!o.optBoolean("success", true)) throw SiseException(200, o.texto("message").ifBlank { "El buscador rechazó la consulta" })
        return o.opt("data")
    }

    fun pagina(data: Any?): PaginaSentencias {
        val o = data as? JSONObject ?: return PaginaSentencias(emptyList(), 0, 1, 0)
        val p = o.optJSONObject("paginate") ?: JSONObject()
        val lista = o.optJSONArray("datosTabla").objetos().mapNotNull(::sentencia)
        return PaginaSentencias(lista, p.optInt("total_hits", lista.size), p.optInt("page", 1), p.optInt("total_pages", 1))
    }

    private fun sentencia(o: JSONObject): Sentencia? {
        val g = o.optJSONObject("DatosGenerales") ?: JSONObject()
        val neun = o.optLong("AsuntoNeunId").takeIf { it > 0 } ?: g.optLong("NEUN").takeIf { it > 0 } ?: return null
        val h = o.optJSONObject("highlight")
        return Sentencia(
            neun = neun,
            sintesisOrden = o.optLong("SintesisOrden"),
            numeroOrden = o.optLong("NumeroOrden"),
            expediente = o.texto("NumeroAlias"),
            tipoAsunto = o.texto("TipoAsunto"),
            organo = o.texto("OrganoNombreOficial").ifBlank { g.texto("NombreOrgano") },
            titular = g.texto("Titular"),
            organoTipo = o.texto("OrganoTipo"),
            circuito = o.texto("CircuitoRegion"),
            especialidad = o.texto("EspecialidadOrgano"),
            materia = o.texto("Materia"),
            fecha = o.texto("FechaDeLaSentencia"),
            tema = o.texto("Tema"),
            sintesis = o.texto("Sintesis"),
            conDocumento = o.optInt("Documento", 1) != 0,
            fragmentos = h?.keys()?.asSequence().orEmpty()
                .filterNot { it == "Tema" }
                .flatMap { clave ->
                    when (val v = h?.opt(clave)) {
                        is JSONArray -> (0 until v.length()).map { v.optString(it) }
                        is String -> listOf(v)
                        else -> emptyList()
                    }
                }
                .filter { "<em" in it }.distinct().toList()
        )
    }

    fun opciones(data: Any?): Map<CampoSise, List<OpcionSise>> {
        val o = data as? JSONObject ?: return emptyMap()
        return CampoSise.entries.associateWith { campo ->
            o.optJSONArray(campo.catalogo).objetos()
                .map { OpcionSise(it.texto("value"), it.optInt("doc_count")) }
                .filter { it.valor.isNotBlank() }
        }
    }

    fun total(data: Any?): String = (data as? JSONObject)?.texto("TotalSentenciasRegistradas").orEmpty()

    fun resoluciones(data: Any?): List<Resolucion> = filas(data).map {
        Resolucion(
            it.optLong("SintesisOrden"), it.optLong("NumeroOrden"),
            it.texto("FechaIngreso"), it.texto("Tema"), it.optInt("Archivo", 1) != 0
        )
    }

    fun acuerdos(data: Any?): List<Acuerdo> = filas(data).map {
        Acuerdo(
            it.optInt("Numero"), it.texto("FechaDelAuto"), it.texto("FechaPublicacion"),
            it.texto("TipoCuaderno"), it.texto("Resumen"), it.optLong("SintesisOrden")
        )
    }

    /** Páginas que tiene la tabla de un expediente. */
    fun paginas(data: Any?): Int {
        val o = data as? JSONObject ?: return 1
        val p = o.optJSONObject("paginate") ?: o.optJSONObject("tabla")?.optJSONObject("paginate")
        return p?.optInt("total_pages", 1) ?: 1
    }

    private fun filas(data: Any?): List<JSONObject> =
        (data as? JSONObject)?.optJSONObject("tabla")?.optJSONArray("datosTabla").objetos()

    /** «Registro de información»: los renglones vacíos solo separan grupos en el sitio. */
    fun registro(data: Any?): List<SeccionRegistro> =
        (data as? JSONObject)?.optJSONArray("tabla").objetos().map { s ->
            SeccionRegistro(
                s.texto("Seccion"),
                s.optJSONArray("dataSource").objetos()
                    .map { it.texto("Etiqueta").trimEnd(':', ' ') to it.texto("Valor") }
                    .filter { it.first.isNotBlank() && it.second.isNotBlank() }
            )
        }.filter { it.datos.isNotEmpty() }

    /** Respuesta de la versión pública: una dirección del SISE o el archivo mismo. */
    fun documento(respuesta: String): DocumentoSise {
        val o = runCatching { JSONObject(respuesta) }.getOrNull()
            ?: throw SiseException(0, "El sitio no entregó la sentencia")
        val d = o.optJSONObject("data")
        if (!o.optBoolean("success", true) || d == null)
            throw SiseException(200, o.texto("message").ifBlank { "La versión pública no está disponible" })
        d.texto("sURLVesionPublica").takeIf { it.isNotBlank() }?.let { return DocumentoSise.Enlace(it) }
        return archivo(d.texto("fileBase64"))
    }

    fun archivo(base64: String): DocumentoSise.Archivo {
        if (base64.isBlank()) throw SiseException(200, "La versión pública no está disponible")
        return runCatching { DocumentoSise.Archivo(Base64.getMimeDecoder().decode(base64)) }
            .getOrElse { throw SiseException(200, "El archivo llegó dañado") }
    }

    private fun JSONObject.texto(clave: String): String =
        if (isNull(clave)) "" else opt(clave)?.toString().orEmpty().trim()

    private fun JSONArray?.objetos(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
