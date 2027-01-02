package mx.sjf.tesis.data.util

import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.fechaSiseLarga

/** Formatos para citar una sentencia en un escrito. */
enum class EstiloCitaSentencia(val etiqueta: String, val descripcion: String) {
    ESCRITO("Para escrito", "Frase de apoyo para demandas y promociones. Una sentencia orienta, pero no obliga como la jurisprudencia"),
    BREVE("Breve", "Datos del asunto en una sola línea"),
    FICHA("Ficha", "Un dato por renglón, para tus notas del caso")
}

object CitaSentencia {

    private const val FUENTE = "Buscador de Sentencias del Poder Judicial de la Federación (SISE)"

    fun construir(s: Sentencia, estilo: EstiloCitaSentencia): String = when (estilo) {
        EstiloCitaSentencia.ESCRITO -> buildString {
            append("Sirve de apoyo, como criterio orientador, la sentencia dictada en el expediente ")
            append(asunto(s))
            if (s.organo.isNotBlank()) append(", del índice del ").append(s.organo)
            if (s.fecha.isNotBlank()) append(", de fecha ").append(fechaSiseLarga(s.fecha))
            append(", cuya versión pública puede consultarse en el ").append(FUENTE)
            append(", con el Número de Expediente Único Nacional (NEUN) ").append(s.neun).append(".")
            tema(s)?.let { append("\n\nTema: ").append(it) }
        }
        EstiloCitaSentencia.BREVE -> listOf(
            s.titulo, s.organo, fechaSiseLarga(s.fecha), "NEUN ${s.neun}"
        ).filter { it.isNotBlank() }.joinToString(", ") + "."
        EstiloCitaSentencia.FICHA -> listOf(
            "Expediente" to s.expediente,
            "Tipo de asunto" to s.tipoAsunto,
            "Órgano" to s.organo,
            "Titular" to s.titular,
            "Materia" to s.materia,
            "Fecha de la sentencia" to fechaSiseLarga(s.fecha),
            "NEUN" to s.neun.toString(),
            "Tema" to tema(s).orEmpty(),
            "Consulta" to s.url
        ).filter { it.second.isNotBlank() }.joinToString("\n") { "${it.first}: ${it.second}" }
    }

    /** «de amparo directo 123/2024». */
    private fun asunto(s: Sentencia): String =
        (if (s.tipoAsunto.isBlank()) "" else "de ${s.tipoAsunto.lowercase()} ") + s.expediente

    private fun tema(s: Sentencia): String? = limpiarHtml(s.tema).replace(Regex("\\s+"), " ").trim().ifBlank { null }
}
