package mx.sjf.tesis.data.local

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.sentenciasAJson
import mx.sjf.tesis.data.model.sentenciasDeJson
import org.json.JSONArray
import org.json.JSONObject

/** Sentencias guardadas, búsquedas recientes de sentencias y archivos ya descargados. */
class SentenciasStore(context: Context) {
    private val prefs = context.getSharedPreferences("sjf_sentencias", Context.MODE_PRIVATE)

    private val _guardadas = MutableStateFlow(sentenciasDeJson(prefs.getString("guardadas", null)))
    val guardadas = _guardadas.asStateFlow()

    private val _recientes = MutableStateFlow(leerRecientes())
    val recientes = _recientes.asStateFlow()

    fun guardar(lista: List<Sentencia>) {
        _guardadas.value = lista
        prefs.edit().putString("guardadas", lista.sentenciasAJson()).apply()
    }

    /** Devuelve true si quedó guardada. */
    fun alternar(s: Sentencia): Boolean {
        val estaba = _guardadas.value.any { it.id == s.id }
        guardar(if (estaba) _guardadas.value.filterNot { it.id == s.id } else listOf(s) + _guardadas.value)
        return !estaba
    }

    fun actualizar(s: Sentencia) {
        val i = _guardadas.value.indexOfFirst { it.id == s.id }
        if (i >= 0 && _guardadas.value[i] != s) guardar(_guardadas.value.toMutableList().apply { this[i] = s })
    }

    private fun leerRecientes(): List<String> = runCatching {
        val a = JSONArray(prefs.getString("recientes", "[]"))
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    fun anotar(texto: String) {
        val t = texto.trim().ifEmpty { return }
        _recientes.value = (listOf(t) + _recientes.value.filterNot { it.equals(t, ignoreCase = true) }).take(8)
        prefs.edit().putString("recientes", JSONArray(_recientes.value).toString()).apply()
    }

    fun borrarRecientes() {
        _recientes.value = emptyList()
        prefs.edit().remove("recientes").apply()
    }

    // ── Archivos descargados ──

    private fun archivos() = runCatching { JSONObject(prefs.getString("archivos", "{}")!!) }.getOrDefault(JSONObject())

    fun archivo(id: String): Pair<Uri, String>? = archivos().optJSONObject(id)?.let {
        Uri.parse(it.optString("uri")) to it.optString("mime")
    }

    fun anotarArchivo(id: String, uri: Uri, mime: String) {
        prefs.edit().putString("archivos", archivos().put(id, JSONObject().put("uri", uri.toString()).put("mime", mime)).toString()).apply()
    }

    fun olvidarArchivo(id: String) {
        prefs.edit().putString("archivos", archivos().apply { remove(id) }.toString()).apply()
    }
}
