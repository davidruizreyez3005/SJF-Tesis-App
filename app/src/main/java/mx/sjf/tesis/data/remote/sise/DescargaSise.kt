package mx.sjf.tesis.data.remote.sise

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import mx.sjf.tesis.core.Constants
import mx.sjf.tesis.core.NetLog
import mx.sjf.tesis.data.model.DocumentoSise
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Formato real de un archivo, por sus primeros bytes. */
enum class FormatoSentencia(val extension: String, val mime: String) {
    PDF("pdf", "application/pdf"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    DOC("doc", "application/msword");

    companion object {
        fun de(b: ByteArray): FormatoSentencia? {
            fun empieza(vararg x: Int) = b.size > x.size && x.withIndex().all { (i, v) -> b[i] == v.toByte() }
            return when {
                empieza(0x25, 0x50, 0x44, 0x46) -> PDF
                empieza(0x50, 0x4B, 0x03, 0x04) -> DOCX
                empieza(0xD0, 0xCF, 0x11, 0xE0) -> DOC
                else -> null
            }
        }
    }
}

/**
 * Dirección de la que se acepta descargar: solo HTTPS y solo servidores del
 * Poder Judicial de la Federación. Una dirección `http` se pide por `https`.
 */
fun direccionOficial(url: String): HttpUrl? {
    val u = url.trim().toHttpUrlOrNull() ?: return null
    if (listOf("cjf.gob.mx", "oaj.gob.mx", "pjf.gob.mx").none { u.host == it || u.host.endsWith(".$it") }) return null
    return if (u.isHttps) u else u.newBuilder().scheme("https").apply { if (u.port == 80) port(443) }.build()
}

/** Descarga de versiones públicas de sentencias. */
object DescargaSise {

    private const val MAXIMO = 80L * 1024 * 1024

    private val cliente by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).callTimeout(4, TimeUnit.MINUTES)
            // Ninguna redirección puede salir de los servidores oficiales.
            .addNetworkInterceptor { chain ->
                if (direccionOficial(chain.request().url.toString()) == null) throw IOException("dirección no oficial")
                chain.proceed(chain.request())
            }
            .build()
    }

    private suspend fun traer(url: HttpUrl, autorizacion: String? = null): ByteArray = runInterruptible(Dispatchers.IO) {
        val inicio = System.currentTimeMillis()
        val ruta = url.host + url.encodedPath
        try {
            val r = Request.Builder().url(url).header("User-Agent", Constants.UA_MOBILE)
                .apply { if (autorizacion != null) header("Authorization", autorizacion) }.build()
            cliente.newCall(r).execute().use { resp ->
                if (!resp.isSuccessful) throw SiseException(resp.code, "El servidor de sentencias respondió con un error (${resp.code})")
                val cuerpo = resp.body ?: throw SiseException(0, "El servidor no envió el archivo")
                if (cuerpo.contentLength() > MAXIMO) throw SiseException(0, "El archivo es demasiado grande")
                cuerpo.bytes().also {
                    NetLog.log("SISE GET $ruta ✓ ${it.size / 1024} KB · ${System.currentTimeMillis() - inicio} ms")
                }
            }
        } catch (e: SiseException) {
            NetLog.log("SISE GET $ruta ✗ ${e.estado}")
            throw e
        } catch (e: IOException) {
            NetLog.log("SISE GET $ruta ✗ ${e.message}")
            throw SiseException(0, "No se pudo descargar la sentencia. Revisa tu conexión.")
        }
    }

    suspend fun bytes(doc: DocumentoSise): ByteArray = when (doc) {
        is DocumentoSise.Archivo -> doc.bytes
        is DocumentoSise.Enlace -> traer(
            direccionOficial(doc.url) ?: throw SiseException(0, "El sitio dio una dirección que no es oficial")
        )
    }

    private const val LABORAL = "https://serviciossige.cjf.gob.mx/wsfilemanager/api"

    /** Sentencia de un tribunal laboral: primero su número de documento y luego el archivo. */
    suspend fun laboral(numeroOrden: Long, pase: String): DocumentoSise {
        fun json(b: ByteArray) = runCatching { JSONObject(String(b)) }.getOrNull()
        val id = json(traer(direccionOficial("$LABORAL/viewCatchOpen/createVP/$numeroOrden/27")!!, pase))
            ?.optJSONArray("data")?.optJSONObject(0)?.opt("idDocument")?.toString()
            ?.takeIf { it.isNotBlank() && it.all { c -> c.isLetterOrDigit() || c == '-' } }
            ?: throw SiseException(200, "La versión pública no está disponible")
        return SiseJson.archivo(
            json(traer(direccionOficial("$LABORAL/files/Download/$id")!!, pase))
                ?.optJSONObject("data")?.optString("base64File").orEmpty()
        )
    }
}
