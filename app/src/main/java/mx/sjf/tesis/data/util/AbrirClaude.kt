package mx.sjf.tesis.data.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Entrega de textos a la app de Claude, con la cuenta que el usuario tenga en ella. */
object AbrirClaude {
    const val PAQUETE = "com.anthropic.claude"
    const val SITIO = "https://claude.ai/new"

    enum class Destino { APP, NAVEGADOR, NINGUNO }

    fun copiar(context: Context, texto: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("SJF Tesis", texto))
    }

    fun portapapeles(context: Context): String = runCatching {
        context.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString()
    }.getOrNull().orEmpty()

    /**
     * Comparte [texto] con la app de Claude o, si no está instalada, abre su
     * sitio. El texto también queda copiado, por si hay que pegarlo.
     */
    fun enviar(context: Context, texto: String): Destino {
        runCatching { copiar(context, texto) }
        val app = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(PAQUETE).putExtra(Intent.EXTRA_TEXT, texto)
        if (runCatching { context.startActivity(app) }.isSuccess) return Destino.APP
        val sitio = Intent(Intent.ACTION_VIEW, Uri.parse(SITIO))
        return if (runCatching { context.startActivity(sitio) }.isSuccess) Destino.NAVEGADOR else Destino.NINGUNO
    }
}
