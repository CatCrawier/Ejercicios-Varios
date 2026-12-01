package com.example.chatbotdowngrade.conocimiento

import com.example.chatbotdowngrade.dominio.EntradaConocimiento
import com.example.chatbotdowngrade.pln.TipoIntencion
import com.example.chatbotdowngrade.pln.ProcesadorTexto
import kotlin.math.ln

/** Recuperación local BM25; el índice se construye con la versión actual de las preguntas. */
class BuscadorConocimiento {
    fun recuperar(mensaje: String, intencion: TipoIntencion, entradas: List<EntradaConocimiento>): EntradaConocimiento? {
        val consulta = tokens(mensaje)
        if (consulta.isEmpty()) return null
        val esPreguntaConceptual = Regex("\\b(que es|que significa|explicame|diferencia entre)\\b")
            .containsMatchIn(ProcesadorTexto.normalizar(mensaje))
        val tema = when (intencion) {
            TipoIntencion.WARRANTY_QUERY -> setOf("garantia", "devolucion", "defecto")
            TipoIntencion.PAYMENT_QUERY -> setOf("pago", "pagar", "tarjeta", "cuotas", "transferencia")
            TipoIntencion.SHIPPING_QUERY -> setOf("envio", "entrega", "domicilio", "despacho")
            TipoIntencion.TECHNICAL_SUPPORT -> setOf("soporte", "tecnico", "falla", "error", "reparacion")
            else -> emptySet()
        }
        val candidatos = entradas.filter { entrada ->
            !esPreguntaConceptual || Regex("\\b(que es|que significa|diferencia entre|como influye)\\b")
                .containsMatchIn(ProcesadorTexto.normalizar(entrada.pregunta))
        }.map { entrada -> entrada to tokens("${entrada.pregunta} ${entrada.palabrasClave}") }
            .filter { (_, palabras) -> tema.isEmpty() || palabras.any { it in tema } }
        if (candidatos.isEmpty()) return null
        val cantidadDocumentos = candidatos.size.toDouble()
        val longitudPromedio = candidatos.map { it.second.size }.average().coerceAtLeast(1.0)
        val puntuaciones = candidatos.mapNotNull { (entrada, palabras) ->
            val superposicion = consulta.intersect(palabras.toSet())
            if (superposicion.isEmpty() || (tema.isEmpty() && superposicion.size < 2 && !esPreguntaConceptual)) return@mapNotNull null
            val puntuacion = superposicion.sumOf { term ->
                val frecuenciaDocumento = candidatos.count { term in it.second }.toDouble()
                val idf = ln(1.0 + (cantidadDocumentos - frecuenciaDocumento + 0.5) / (frecuenciaDocumento + 0.5))
                val frecuencia = palabras.count { it == term }.toDouble()
                idf * frecuencia * 2.2 / (frecuencia + 1.2 * (0.25 + 0.75 * palabras.size / longitudPromedio))
            }
            entrada to puntuacion
        }.sortedByDescending { it.second }
        val mejor = puntuaciones.firstOrNull() ?: return null
        val siguiente = puntuaciones.getOrNull(1)
        if (siguiente != null && mejor.second - siguiente.second < 0.08) return null
        return mejor.first
    }

    private fun tokens(texto: String): List<String> = ProcesadorTexto.procesar(texto).tokensSignificativos
}
