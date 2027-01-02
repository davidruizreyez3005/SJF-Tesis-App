package mx.sjf.tesis.data.util

import mx.sjf.tesis.data.model.AsuntoClaude
import mx.sjf.tesis.data.model.BusquedaSugerida
import mx.sjf.tesis.data.model.HallazgosClaude
import mx.sjf.tesis.data.model.MateriaSugerida
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.Tesis
import mx.sjf.tesis.data.model.fechaSiseLarga

/**
 * Textos que viajan entre esta app y la de Claude. Aquí no hay conexión con
 * Anthropic: el usuario los envía con su propia cuenta, al compartirlos.
 */
object MensajesClaude {

    /** Con estas líneas empiezan los textos propios; sirven para reconocerlos si se pegan de vuelta. */
    private const val TITULO_PREGUNTA = "Ayúdame a saber qué buscar en SJF Tesis"
    private const val TITULO_RESULTADOS = "Resultados de mis búsquedas en SJF Tesis"

    private const val MAX_BUSQUEDAS = 24
    private const val MAX_FRASE = 120
    /** Largo del texto con resultados: cabe de sobra al compartir y en una conversación. */
    private const val MAX_TEXTO = 45_000
    private const val MAX_POR_RESULTADO = 1_500

    private val FORMATO = """
        Dame las búsquedas dentro de un solo bloque de código, una por línea, con este formato exacto y sin encabezado:

        FUENTE | FRASE | MODO | MATERIA | PARA QUÉ SIRVE

        - FUENTE: TESIS (criterios y jurisprudencia del Semanario Judicial) o SENTENCIAS (resoluciones de juzgados y tribunales federales).
        - FRASE: de 2 a 4 palabras en español, como las escriben los tribunales. Sin comillas.
        - MODO: EXACTA o CERCANAS (todas las palabras, a poca distancia).
        - MATERIA: Civil (incluye familiar), Penal, Administrativa, Laboral, Mercantil, Constitucional o Todas.
        - PARA QUÉ SIRVE: una frase corta y sencilla.
    """.trimIndent()

    private fun situacion(a: AsuntoClaude) = buildString {
        appendLine("MI SITUACIÓN")
        appendLine(a.hechos.trim().ifEmpty { "(sin describir)" })
        listOf("Lo que quiero lograr" to a.objetivo, "Estado" to a.lugar, "Etapa del asunto" to a.etapa)
            .filter { it.second.isNotBlank() }
            .forEach { (nombre, valor) -> append("\n$nombre: ${valor.trim()}") }
    }.trim()

    /** Primera parte: qué conviene buscar. */
    fun pregunta(a: AsuntoClaude): String = """
$TITULO_PREGUNTA

Busco precedentes mexicanos para un asunto y no sé qué términos usar. Contesta en el idioma en que escribí mi situación, con palabras sencillas.

${situacion(a)}

QUÉ NECESITO
1. Si falta algo importante, hazme primero hasta 5 preguntas y espera mi respuesta.
2. Explícame en una frase cada uno de los problemas jurídicos del asunto.
3. Dime qué argumentaría la otra parte.
4. Dame de 6 a 12 búsquedas, de la más específica a la más general, en tesis y en sentencias. Incluye algunas que puedan encontrar criterios en mi contra.

No cites de memoria ninguna tesis, sentencia ni número de registro: los voy a buscar yo en las fuentes oficiales.

$FORMATO
""".trim()

    /** Texto con los resultados reales, y cuántos entraron de los que había. */
    class Resultados(val texto: String, val incluidos: Int, val disponibles: Int)

    /**
     * Segunda parte: los resultados, para que Claude diga cuáles sirven. Lleva
     * otra vez la situación porque al compartir se puede abrir otra conversación.
     */
    fun resultados(a: AsuntoClaude, hallazgos: List<Pair<BusquedaSugerida, HallazgosClaude>>): Resultados {
        // Un resultado que sale en varias búsquedas se escribe una sola vez.
        val vistos = mutableSetOf<String>()
        val fichas = hallazgos.map { (_, h) ->
            (h.tesis.map { "t${it.registro}" to ficha(it) } + h.sentencias.map { "s${it.id}" to ficha(it) })
                .filter { vistos.add(it.first) }.map { it.second }
        }
        // Por turnos: si no cabe todo, cada búsqueda conserva sus primeros resultados.
        val elegidas = fichas.map { mutableListOf<String>() }
        var espacio = MAX_TEXTO
        var lleno = false
        for (i in 0 until (fichas.maxOfOrNull { it.size } ?: 0)) fichas.forEachIndexed { j, f ->
            val t = f.getOrNull(i) ?: return@forEachIndexed
            if (!lleno && t.length <= espacio) { elegidas[j] += t; espacio -= t.length } else lleno = true
        }
        val lista = hallazgos.mapIndexed { i, (b, h) ->
            buildString {
                append("## Búsqueda: «${b.frase}» en ${if (b.enSentencias) "sentencias" else "tesis"}")
                b.materiaAplicada?.let { append(", materia $it") }
                append(" · ${h.total} ${if (h.total == 1) "resultado" else "resultados"}")
                if (h.total > 0 && elegidas[i].isEmpty()) append("\n(Los primeros ya aparecen en otra búsqueda o no cupieron.)")
                elegidas[i].forEach { append("\n\n").append(it) }
            }
        }.joinToString("\n\n")
        val texto = """
$TITULO_RESULTADOS

Estos son resultados reales de las fuentes oficiales mexicanas. Ayúdame a saber cuáles me sirven. Contesta en el idioma en que escribí mi situación, con palabras sencillas.

${situacion(a)}

QUÉ NECESITO
1. Una tabla con los más útiles: registro o expediente y NEUN, órgano, fecha, qué decidió, y si me ayuda o me perjudica.
2. Para los 3 mejores, una cita literal corta y cómo usarla en mi argumento.
3. Los que van en mi contra y cómo responderlos.
4. Cuáles debo abrir y leer completos antes de citarlos.
5. Si falta algo, nuevas búsquedas con el formato del final.

Usa solo lo que aparece abajo y copia igual los números de registro, expediente y NEUN. Si un dato no está, dilo. Distingue la jurisprudencia, que obliga, de las tesis aisladas y las sentencias, que solo orientan. Las síntesis son resúmenes, no el texto de la sentencia.

RESULTADOS

$lista

FORMATO PARA NUEVAS BÚSQUEDAS
$FORMATO
""".trim()
        return Resultados(texto, elegidas.sumOf { it.size }, fichas.sumOf { it.size })
    }

    private fun recortar(t: String) =
        if (t.length <= MAX_POR_RESULTADO) t else t.take(MAX_POR_RESULTADO).substringBeforeLast(' ') + " […]"

    private fun ficha(t: Tesis): String = buildString {
        append("### Tesis, registro ${t.registro}")
        append("\n").append(textoPlano(t.rubro).trim())
        listOf(t.tipo, t.clave, t.epoca, t.instancia, t.materia, t.fecha).filter { it.isNotBlank() }
            .joinToString(" · ").takeIf { it.isNotEmpty() }?.let { append("\n").append(it) }
        textoPlano(t.texto).trim().takeIf { it.isNotEmpty() }?.let { append("\n").append(recortar(it)) }
        append("\nhttps://sjf2.scjn.gob.mx/detalle/tesis/${t.registro}")
    }

    private fun ficha(s: Sentencia): String = buildString {
        append("### Sentencia, ${s.titulo}, NEUN ${s.neun}")
        listOf(s.organo, fechaSiseLarga(s.fecha), s.materia).filter { it.isNotBlank() }
            .joinToString(" · ").takeIf { it.isNotEmpty() }?.let { append("\n").append(it) }
        textoPlano(s.tema).trim().takeIf { it.isNotEmpty() }?.let { append("\nTema: ").append(recortar(it)) }
        textoPlano(s.sintesis).trim().takeIf { it.isNotEmpty() }?.let { append("\nSíntesis: ").append(recortar(it)) }
        s.fragmentos.take(2).map { textoPlano(it).trim() }.filter { it.isNotEmpty() }
            .forEach { append("\nFragmento: … ").append(it).append(" …") }
    }

    // ── Respuesta de Claude ──

    /** True si [texto] lo escribió esta app: el portapapeles conserva la pregunta después de enviarla. */
    fun esPropio(texto: String): Boolean =
        texto.trimStart().let { it.startsWith(TITULO_PREGUNTA) || it.startsWith(TITULO_RESULTADOS) }

    /** Búsquedas que trae una respuesta de Claude; lo demás del mensaje se ignora. */
    fun busquedas(texto: String): List<BusquedaSugerida> =
        if (esPropio(texto)) emptyList()
        else texto.lineSequence().mapNotNull(::renglon).distinctBy { it.clave }.take(MAX_BUSQUEDAS).toList()

    private val RX_VINETA = Regex("""^(?:[-•*>]|\d+[.)])\s+""")

    private fun simple(t: String) = t.foldAccents().lowercase().trim(' ', '.', ':', '*', '_', '`')

    /** «SENTENCIAS | daño moral | CERCANAS | Civil | para qué sirve», con viñetas, negritas o como tabla. */
    private fun renglon(linea: String): BusquedaSugerida? {
        val campos = linea.replace("`", "").replace("**", "").trim().replace(RX_VINETA, "").trim('|', ' ')
            .split('|').map { it.trim() }
        if (campos.size < 2) return null
        val enSentencias = when (simple(campos[0])) {
            "sentencia", "sentencias" -> true
            "tesis", "jurisprudencia" -> false
            else -> return null
        }
        val frase = campos[1].trim(' ', '"', '“', '”', '«', '»', '\'').replace(Regex("\\s+"), " ")
        if (frase.length !in 2..MAX_FRASE || simple(frase) == "frase") return null
        var modo: ModoTexto? = null
        var materia: MateriaSugerida? = null
        val resto = campos.drop(2).filter { campo ->
            val v = simple(campo)
            val m = when (v) {
                "exacta", "frase exacta" -> ModoTexto.FRASE
                "cercanas", "palabras cercanas" -> ModoTexto.CERCANAS
                else -> null
            }
            val mat = when {
                v.startsWith("civil") || v == "familiar" -> MateriaSugerida.CIVIL
                v == "trabajo" -> MateriaSugerida.LABORAL
                else -> MateriaSugerida.entries.find { simple(it.nombre) == v }
            }.takeIf { v.length <= 30 }
            when {
                m != null && modo == null -> { modo = m; false }
                mat != null && materia == null -> { materia = mat; false }
                else -> v.isNotEmpty() && v != "todas" && v != "-"
            }
        }
        return BusquedaSugerida(
            enSentencias, frase,
            (modo ?: ModoTexto.FRASE).takeIf { ' ' in frase } ?: ModoTexto.FRASE,
            materia, resto.lastOrNull().orEmpty().take(200)
        )
    }
}
