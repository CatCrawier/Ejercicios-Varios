package com.example.chatbotdowngrade.pln

import java.text.Normalizer
import java.util.Locale

data class TextoProcesado(
    val original: String,
    val normalizado: String,
    val canonico: String,
    val tokens: List<String>,
    val tokensSignificativos: List<String>,
    val segmentos: List<String> = emptyList(),
    val entidadesProtegidas: Set<String> = emptySet()
)

/** Normalización local del español y tratamiento sencillo de errores tipográficos y sinónimos. */
object ProcesadorTexto {
    private val memoriaTemporal = object : LinkedHashMap<String, TextoProcesado>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TextoProcesado>?): Boolean = size > 256
    }
    private val palabrasVacias = setOf(
        "a", "al", "algun", "alguna", "algunos", "algunas", "alguien", "algo", "como", "con", "cual",
        "cuales", "cuando", "de", "del", "donde", "el", "ella", "ellas", "ellos", "en", "es", "eso",
        "esta", "este", "esto", "la", "las", "le", "les", "lo", "los", "me", "mi", "mis", "muy",
        "o", "para", "pero", "por", "que", "se", "su", "sus", "te", "tu", "tus", "un", "una",
        "unas", "unos", "y", "yo"
    )

    private val sinonimos = mapOf(
        "telefono" to "celular", "telefonos" to "celular", "movil" to "celular", "moviles" to "celular",
        "smartphone" to "celular", "smartphones" to "celular", "celulares" to "celular",
        "ordenador" to "computador", "ordenadores" to "computador", "computadora" to "computador",
        "computadoras" to "computador", "computadores" to "computador", "laptop" to "computador", "laptops" to "computador",
        "portatiles" to "computador", "pc" to "computador", "pcs" to "computador",
        "accesorios" to "accesorio", "auriculares" to "audifono", "audifonos" to "audifono", "headphones" to "audifono",
        "barato" to "economico", "barata" to "economico", "economica" to "economico", "economicos" to "economico",
        "costo" to "precio", "cuesta" to "precio", "cuestan" to "precio", "precios" to "precio", "valor" to "precio",
        "pago" to "pago", "pagos" to "pago", "despacho" to "envio", "despachos" to "envio", "envios" to "envio", "domicilio" to "envio",
        "garantias" to "garantia", "fotografia" to "camara", "fotos" to "camara", "fotografias" to "camara", "camaras" to "camara",
        "autonomia" to "bateria", "baterias" to "bateria", "videojuegos" to "juegos", "gaming" to "juegos", "jugar" to "juegos",
        "eficiencia" to "rendimiento", "eficiente" to "rendimiento",
        "balanceado" to "equilibrado", "balanceada" to "equilibrado", "equilibrada" to "equilibrado"
    )

    private val vocabularioErrores = setOf(
        "celular", "computador", "accesorios", "audifonos", "garantia", "envio", "camara", "bateria",
        "precio", "presupuesto", "rendimiento", "productividad", "portabilidad", "almacenamiento", "juegos",
        "comparar", "recomendar", "tecnico", "producto", "detalles", "especificaciones"
    )

    fun procesar(texto: String, terminosProtegidos: Set<String> = emptySet()): TextoProcesado {
        if (terminosProtegidos.isEmpty()) synchronized(memoriaTemporal) { memoriaTemporal[texto]?.let { return it } }
        val normalizado = normalizar(texto)
        val protegido = terminosProtegidos.flatMap { normalizar(it).split(' ') }.toSet()
        val corregido = normalizado.split(' ').joinToString(" ") { token ->
            if (token.length < 5 || token.any(Char::isDigit) || token in protegido) token else corregirErrorSimple(token)
        }
        val canonico = corregido.split(' ').joinToString(" ") { sinonimos[it] ?: it }
            .replace(Regex("\\s+"), " ").trim()
        val tokens = Regex("[a-z0-9]+").findAll(canonico).map { it.value }.toList()
        val resultado = TextoProcesado(
            texto, normalizado, canonico, tokens, tokens.filterNot { it in palabrasVacias },
            texto.split(Regex("[,;.!?¿¡]|\\b(?:pero|aunque|sino)\\b", RegexOption.IGNORE_CASE))
                .map(::normalizar).filter(String::isNotBlank),
            protegido
        )
        if (terminosProtegidos.isEmpty()) synchronized(memoriaTemporal) { memoriaTemporal[texto] = resultado }
        return resultado
    }

    fun normalizar(texto: String): String = Normalizer.normalize(texto.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9$]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun similitud(primero: String, segundo: String): Double {
        val ordenadoA = procesar(primero).tokensSignificativos
        val ordenadoB = procesar(segundo).tokensSignificativos
        val a = ordenadoA.distinct().sorted()
        val b = ordenadoB.distinct().sorted()
        if (a.isEmpty() || b.isEmpty()) return 0.0

        val directo = similitudDireccionalTokens(a, b)
        val inverso = similitudDireccionalTokens(b, a)
        val fraseA = ordenadoA.zipWithNext().map { "${it.first} ${it.second}" }.toSet()
        val fraseB = ordenadoB.zipWithNext().map { "${it.first} ${it.second}" }.toSet()
        val puntuacionFrase = if (fraseA.isEmpty() || fraseB.isEmpty()) 0.0 else
            fraseA.intersect(fraseB).size.toDouble() / fraseA.union(fraseB).size
        return (((directo + inverso) / 2.0) * 0.85 + puntuacionFrase * 0.15).coerceIn(0.0, 1.0)
    }

    private fun similitudDireccionalTokens(a: List<String>, b: List<String>): Double {
        val pesosA = a.associateWith(::pesoTermino)
        val pesosB = b.associateWith(::pesoTermino)
        val exacto = a.intersect(b.toSet()).sumOf { minOf(pesosA.getValue(it), pesosB.getValue(it)) }
        val candidatosAproximados = a.flatMap { izquierda ->
            b.filter { derecha -> izquierda !in pesosB.keys || derecha !in pesosA.keys }
                .filter { derecha -> izquierda != derecha && tokenCercano(izquierda, derecha) }
                .map { derecha -> Triple(minOf(pesosA.getValue(izquierda), pesosB.getValue(derecha)), izquierda, derecha) }
        }.sortedWith(compareByDescending<Triple<Double, String, String>> { it.first }.thenBy { it.second }.thenBy { it.third })
        val usadosA = a.intersect(b.toSet()).toMutableSet()
        val usadosB = usadosA.toMutableSet()
        var aproximado = 0.0
        candidatosAproximados.forEach { (peso, izquierda, derecha) ->
            if (izquierda !in usadosA && derecha !in usadosB) {
                usadosA += izquierda
                usadosB += derecha
                aproximado += peso * 0.72
            }
        }
        val union = a.sumOf { pesosA.getValue(it) } + b.sumOf { pesosB.getValue(it) } - exacto - aproximado
        if (union <= 0.0) return 1.0
        return ((exacto + aproximado) / union).coerceIn(0.0, 1.0)
    }

    fun contieneFrase(texto: String, frase: String): Boolean {
        val textoBusqueda = " ${procesar(texto).canonico} "
        val terminoBuscado = " ${procesar(frase).canonico} "
        return textoBusqueda.contains(terminoBuscado)
    }

    fun tokenCercano(primero: String, segundo: String): Boolean {
        if (primero.length < 5 || segundo.length < 5 || kotlin.math.abs(primero.length - segundo.length) > 1) return false
        if (primero == segundo) return true
        return distanciaEdicionMaximaUno(primero, segundo)
    }

    private fun corregirErrorSimple(token: String): String {
        if (token in vocabularioErrores || token in sinonimos || token in sinonimos.values || token in palabrasVacias) return token
        val candidatos = vocabularioErrores.filter { candidato -> candidato.length >= 5 && distanciaEdicionMaximaUno(token, candidato) }
        return candidatos.singleOrNull() ?: token
    }

    private fun pesoTermino(token: String): Double = when (token) {
        "no", "sin", "tampoco" -> 2.5
        "celular", "computador", "accesorio", "precio", "presupuesto", "garantia", "envio" -> 1.5
        else -> 1.0
    }

    private fun distanciaEdicionMaximaUno(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length == b.length) {
            val diferencias = a.indices.filter { a[it] != b[it] }
            if (diferencias.size == 2 && diferencias[1] == diferencias[0] + 1 &&
                a[diferencias[0]] == b[diferencias[1]] && a[diferencias[1]] == b[diferencias[0]]) return true
        }
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var izquierda = 0
        var derecha = 0
        var ediciones = 0
        while (izquierda < a.length && derecha < b.length) {
            if (a[izquierda] == b[derecha]) {
                izquierda++
                derecha++
            } else {
                if (++ediciones > 1) return false
                if (a.length > b.length) izquierda++ else if (b.length > a.length) derecha++ else {
                    izquierda++
                    derecha++
                }
            }
        }
        if (izquierda < a.length || derecha < b.length) ediciones++
        return ediciones <= 1
    }
}
