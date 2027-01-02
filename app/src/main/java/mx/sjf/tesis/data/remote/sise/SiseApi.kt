package mx.sjf.tesis.data.remote.sise

import android.webkit.WebView
import kotlinx.coroutines.flow.StateFlow
import mx.sjf.tesis.data.model.Acuerdo
import mx.sjf.tesis.data.model.CampoSise
import mx.sjf.tesis.data.model.ConsultaSentencias
import mx.sjf.tesis.data.model.DocumentoSise
import mx.sjf.tesis.data.model.OpcionSise
import mx.sjf.tesis.data.model.PaginaSentencias
import mx.sjf.tesis.data.model.Resolucion
import mx.sjf.tesis.data.model.SeccionRegistro
import org.json.JSONObject
import java.io.IOException

/** [estado]: código HTTP, o 0 si no hubo respuesta. El mensaje es legible para el usuario. */
class SiseException(val estado: Int, mensaje: String) : IOException(mensaje)

/** Por dónde viajan las consultas. En la app es la página oficial ([SesionSise]); en las pruebas, datos fijos. */
interface TransporteSise {
    /** La página oficial, para mostrarla cuando hace falta que el usuario toque algo en ella. */
    val vista: StateFlow<WebView?>

    /** Devuelve el cuerpo de la respuesta; lanza [SiseException] si no fue exitosa. */
    suspend fun pedir(metodo: String, ruta: String, cuerpo: String?): String

    /**
     * Pide la versión pública del renglón [fila] (desde 0) del listado de
     * resoluciones. Si la página no responde sola, llama a [alNecesitarAyuda]
     * y sigue esperando a que el usuario toque el botón en el sitio.
     */
    suspend fun documento(
        neun: Long, sintesisOrden: Long, numeroOrden: Long, posicion: Int?, alNecesitarAyuda: () -> Unit
    ): DocumentoSise

    fun cerrar()
}

/** Operaciones del Buscador de Sentencias (SISE). */
class SiseApi(private val transporte: TransporteSise) {

    private suspend fun post(ruta: String, cuerpo: JSONObject): Any? =
        SiseJson.datos(transporte.pedir("POST", ruta, cuerpo.toString()))

    /** El servicio responde 404 cuando no hay nada, y 451 si el asunto no tiene datos públicos. */
    private suspend fun <T> siHay(vacio: T, bloque: suspend () -> T): T = try {
        bloque()
    } catch (e: SiseException) {
        if (e.estado == 404 || e.estado == 451) vacio else throw e
    }

    suspend fun totalRegistradas(): String =
        SiseJson.total(SiseJson.datos(transporte.pedir("GET", "bss/sentencias-total/", null)))

    suspend fun opciones(c: ConsultaSentencias): Map<CampoSise, List<OpcionSise>> =
        SiseJson.opciones(post("bss/por-sentencia/catalogos/", SiseJson.catalogos(c)))

    suspend fun buscar(c: ConsultaSentencias, pagina: Int = 1): PaginaSentencias =
        siHay(PaginaSentencias(emptyList(), 0, 1, 0)) {
            SiseJson.pagina(post("bss/por-sentencia/buscar/", SiseJson.busqueda(c, pagina)))
        }

    suspend fun sintesis(neun: Long, orden: Long): String =
        siHay("") { (post("bss/sintesis/", SiseJson.sintesis(neun, orden)) as? String).orEmpty().trim() }

    suspend fun registro(neun: Long): List<SeccionRegistro> =
        siHay(emptyList()) { SiseJson.registro(post(EXPEDIENTE + "registro-info/", SiseJson.expediente(neun))) }

    /** Todas las resoluciones del expediente, en el orden del sitio. */
    suspend fun resoluciones(neun: Long): List<Resolucion> = siHay(emptyList()) {
        val todas = mutableListOf<Resolucion>()
        var pagina = 1
        do {
            val d = post(EXPEDIENTE + "lista-resoluciones/", SiseJson.expediente(neun, pagina))
            val nuevas = SiseJson.resoluciones(d)
            todas += nuevas
            // Una página incompleta a la mitad movería las posiciones: no se sigue.
        } while (nuevas.size == POR_PAGINA && pagina++ < minOf(SiseJson.paginas(d), MAX_PAGINAS))
        todas
    }

    /** Acuerdos de la página [pagina] y cuántas páginas hay. */
    suspend fun acuerdos(neun: Long, pagina: Int): Pair<List<Acuerdo>, Int> = siHay(emptyList<Acuerdo>() to 1) {
        val d = post(EXPEDIENTE + "sintesis-acuerdos/", SiseJson.expediente(neun, pagina))
        SiseJson.acuerdos(d) to SiseJson.paginas(d)
    }

    /** Los tribunales laborales publican sus sentencias en otro servicio, con su propio pase. */
    suspend fun paseLaboral(): String =
        (SiseJson.datos(transporte.pedir("GET", "bss/token-laborales/", null)) as? String).orEmpty()

    companion object {
        /** Renglones por página en las tablas de un expediente; el sitio usa el mismo número. */
        const val POR_PAGINA = 10
        private const val MAX_PAGINAS = 20
        private const val EXPEDIENTE = "bss/por-numero-expediente/"
    }
}
