package com.example.chatbotdowngrade.pln

import kotlin.math.ln

/** Bayes ingenuo multinomial. Las puntuaciones son clasificaciones heurísticas, no probabilidades calibradas. */
class ClasificadorEstadisticoIntenciones(
    ejemplos: List<EjemploIntencion> = ENTRENAMIENTO_PREDETERMINADO
) {
    private val clases = ejemplos.groupBy { it.intencion }
    private val cantidades = clases.mapValues { (_, elementos) ->
        elementos.flatMap { tokens(it.texto) }.groupingBy { it }.eachCount()
    }
    private val vocabulario = cantidades.values.flatMap { it.keys }.toSet()
    private val totales = cantidades.mapValues { (_, palabras) -> palabras.values.sum() }
    private val documentos = ejemplos.size

    fun clasificar(mensaje: String): CoincidenciaIntencion {
        val palabras = tokens(mensaje)
        if (palabras.isEmpty() || vocabulario.isEmpty() || clases.isEmpty()) return CoincidenciaIntencion(TipoIntencion.UNKNOWN, 0.0)
        val conocido = palabras.count { it in vocabulario }
        // Rechaza mensajes sin evidencia para evitar una predicción arbitraria.
        if (conocido == 0 || conocido.toDouble() / palabras.size < 0.34) return CoincidenciaIntencion(TipoIntencion.UNKNOWN, 0.0)
        val clasificados = clases.keys.map { intencion ->
            val cantidadesIntencion = cantidades.getValue(intencion)
            val denominador = totales.getValue(intencion) + vocabulario.size
            val previo = ln(clases.getValue(intencion).size.toDouble() / documentos)
            intencion to (previo + palabras.filter { it in vocabulario }.sumOf { word ->
                ln((cantidadesIntencion.getOrDefault(word, 0) + 1.0) / denominador)
            })
        }.sortedByDescending { it.second }
        val margen = clasificados[0].second - (clasificados.getOrNull(1)?.second ?: clasificados[0].second)
        val evidencia = conocido.toDouble() / palabras.size
        val puntuacion = (evidencia * 0.7 + (margen / (1.0 + margen)) * 0.3).coerceIn(0.0, 1.0)
        return CoincidenciaIntencion(clasificados[0].first, puntuacion, palabras.filter { it in vocabulario }.distinct(),
            clasificados.drop(1).take(2).map { it.first }, margen < 0.15)
    }

    private fun tokens(texto: String): List<String> = ProcesadorTexto.procesar(texto).tokensSignificativos

    companion object {
        /** Los ejemplos se cargan desde un recurso local independiente del código del clasificador. */
        val ENTRENAMIENTO_PREDETERMINADO: List<EjemploIntencion> by lazy {
            requireNotNull(ClasificadorEstadisticoIntenciones::class.java.classLoader?.getResourceAsStream("entrenamiento_intenciones.tsv")) {
                "Missing local intent training resource"
            }.bufferedReader(Charsets.UTF_8).useLines { lineas ->
                lineas.filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
                    val campos = line.split('\t', limit = 2)
                    require(campos.size == 2) { "Invalid intent training entry" }
                    EjemploIntencion(TipoIntencion.valueOf(campos[0]), campos[1])
                }.toList()
            }
        }
    }
}

data class EjemploIntencion(val intencion: TipoIntencion, val texto: String)
