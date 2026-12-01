package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.dominio.EstadoEspecificacion
import com.example.chatbotdowngrade.pln.VocabularioCaracteristicas
import com.example.chatbotdowngrade.pln.OperadorComparacion
import com.example.chatbotdowngrade.pln.RestriccionTecnica
import com.example.chatbotdowngrade.pln.ProcesadorTexto
import com.example.chatbotdowngrade.pln.NormalizadorUnidades
import java.math.BigDecimal

enum class EstadoCaracteristica { CONFIRMED, NOT_PRESENT, NOT_DOCUMENTED, NOT_MATCHING, CONFLICTING }

data class EvidenciaCaracteristica(
    val caracteristica: String,
    val estado: EstadoCaracteristica,
    val valor: BigDecimal? = null,
    val unidad: String? = null,
    val fragmento: String? = null,
    val fuente: String? = null
)

/** Responde preguntas sobre características con el texto del catálogo; la ausencia de datos no constituye una confirmación. */
class VerificadorCaracteristicasProducto {
    fun comprobar(producto: ProductoCatalogo, caracteristica: String): EvidenciaCaracteristica {
        val textual = comprobarDescripcion(producto, caracteristica)
        val fichas = producto.especificaciones.filter { it.caracteristica == caracteristica }
        if (fichas.isEmpty()) return textual
        val verificados = fichas.filter { it.estado == EstadoEspecificacion.VERIFIED && it.condicion == null && it.variante == null }
        val presencia = verificados.mapNotNull { ficha -> ficha.valorBooleano ?: ficha.valorNumerico?.let { true } }.distinct()
        if (presencia.size > 1) return EvidenciaCaracteristica(caracteristica, EstadoCaracteristica.CONFLICTING, fuente = "especificaciones")
        val presente = presencia.singleOrNull() ?: return EvidenciaCaracteristica(caracteristica, EstadoCaracteristica.NOT_DOCUMENTED, fuente = "especificaciones")
        if ((presente && textual.estado == EstadoCaracteristica.NOT_PRESENT) || (!presente && textual.estado == EstadoCaracteristica.CONFIRMED) ||
            textual.estado == EstadoCaracteristica.CONFLICTING) return EvidenciaCaracteristica(caracteristica, EstadoCaracteristica.CONFLICTING, fuente = "especificaciones y descripción")
        val ficha = verificados.first()
        return EvidenciaCaracteristica(caracteristica, if (presente) EstadoCaracteristica.CONFIRMED else EstadoCaracteristica.NOT_PRESENT,
            fragmento = ficha.valorTexto, fuente = ficha.fuente.ifBlank { "especificaciones" })
    }

    private fun comprobarDescripcion(producto: ProductoCatalogo, caracteristica: String): EvidenciaCaracteristica {
        val terminos = VocabularioCaracteristicas.terminosEvidencia(caracteristica)
        val segmentos = producto.descripcion.replace(limiteCalificador, " ").split(limiteEnunciado)
        val evidencia = segmentos.mapNotNull { segmento ->
            val normalizado = ProcesadorTexto.normalizar(segmento)
            val apariciones = terminos.flatMap { term ->
                Regex("(?<![a-z0-9])${Regex.escape(term)}(?![a-z0-9])").findAll(normalizado).toList()
            }
            if (apariciones.isEmpty()) return@mapNotNull null
            // Una expresión como "sin buena cámara" rechaza la calidad, no la existencia de una cámara.
            val aparicionesDatos = apariciones.filterNot { occurrence ->
                val prefijo = normalizado.substring(0, occurrence.range.first)
                Regex("\\bsin\\s+(?:una?\\s+)?(?:buena|bueno|excelente)\\s*$").containsMatchIn(prefijo) ||
                    (caracteristica == "carga_rapida" && Regex("\\bcompatible con (?:los )?cargadores? de\\s*$").containsMatchIn(prefijo))
            }
            val estados = aparicionesDatos.map { occurrence ->
                val prefijo = normalizado.substring(0, occurrence.range.first)
                val sufijo = normalizado.substring(occurrence.range.last + 1)
                val tieneCantidad = Regex("\\b\\d+(?:[.,]\\d+)?\\s*(?:gb|gib|tb|mah)(?:\\s+de)?\\s*$").containsMatchIn(prefijo) ||
                    Regex("^\\s*(?:de\\s+)?\\d+(?:[.,]\\d+)?\\s*(?:gb|gib|tb|mah)\\b").containsMatchIn(sufijo)
                estadoAfirmacion(prefijo, sufijo, caracteristica, tieneCantidad)
            }
            val negativo = EstadoCaracteristica.NOT_PRESENT in estados
            val positivo = EstadoCaracteristica.CONFIRMED in estados
            Triple(negativo, positivo, segmento.trim())
        }
        val tieneNegativo = evidencia.any { it.first }
        val tienePositivo = evidencia.any { it.second }
        val estado = when {
            tieneNegativo && tienePositivo -> EstadoCaracteristica.CONFLICTING
            tieneNegativo -> EstadoCaracteristica.NOT_PRESENT
            tienePositivo -> EstadoCaracteristica.CONFIRMED
            else -> EstadoCaracteristica.NOT_DOCUMENTED
        }
        return EvidenciaCaracteristica(caracteristica, estado, fragmento = evidencia.firstOrNull()?.third, fuente = if (evidencia.isEmpty()) null else "descripción")
    }

    /** Evalúa datos numéricos explícitos de la descripción; las palabras de búsqueda no son especificaciones. */
    fun comprobar(producto: ProductoCatalogo, restriccion: RestriccionTecnica): EvidenciaCaracteristica {
        val fichas = producto.especificaciones.filter { it.caracteristica == restriccion.caracteristica }
        if (fichas.isEmpty()) return comprobarCantidadDescripcion(producto, restriccion)
        val presencia = comprobar(producto, restriccion.caracteristica)
        if (presencia.estado in setOf(EstadoCaracteristica.NOT_PRESENT, EstadoCaracteristica.CONFLICTING)) return presencia
        val verificados = fichas.filter { it.estado == EstadoEspecificacion.VERIFIED && it.condicion == null && it.variante == null }
        val valores = verificados.mapNotNull { ficha ->
            val numero = ficha.valorNumerico?.toBigDecimalOrNull() ?: return@mapNotNull null
            NormalizadorUnidades.normalizar(numero, ficha.unidad ?: return@mapNotNull null)
        }.distinctBy { it.first.stripTrailingZeros() to it.second }
        if (valores.size > 1) return EvidenciaCaracteristica(restriccion.caracteristica, EstadoCaracteristica.CONFLICTING, fuente = "especificaciones")
        val (valor, unidad) = valores.singleOrNull() ?: return EvidenciaCaracteristica(restriccion.caracteristica, EstadoCaracteristica.NOT_DOCUMENTED, fuente = "especificaciones")
        if (!unidad.equals(restriccion.unidad, ignoreCase = true)) return EvidenciaCaracteristica(restriccion.caracteristica, EstadoCaracteristica.NOT_DOCUMENTED, fuente = "especificaciones")
        val textual = comprobarCantidadDescripcion(producto, restriccion)
        if (textual.estado == EstadoCaracteristica.CONFLICTING ||
            (textual.valor != null && (textual.unidad != unidad || textual.valor.compareTo(valor) != 0))) {
            return EvidenciaCaracteristica(restriccion.caracteristica, EstadoCaracteristica.CONFLICTING, fuente = "especificaciones y descripción")
        }
        val comparacion = valor.compareTo(restriccion.valor)
        val coincide = when (restriccion.operador) {
            OperadorComparacion.LESS_THAN -> comparacion < 0
            OperadorComparacion.LESS_OR_EQUAL -> comparacion <= 0
            OperadorComparacion.EQUAL -> comparacion == 0
            OperadorComparacion.GREATER_OR_EQUAL -> comparacion >= 0
            OperadorComparacion.GREATER_THAN -> comparacion > 0
        }
        return EvidenciaCaracteristica(restriccion.caracteristica, if (coincide) EstadoCaracteristica.CONFIRMED else EstadoCaracteristica.NOT_MATCHING,
            valor, unidad, fuente = verificados.first().fuente.ifBlank { "especificaciones" })
    }

    private fun comprobarCantidadDescripcion(producto: ProductoCatalogo, restriccion: RestriccionTecnica): EvidenciaCaracteristica {
        val textual = comprobarDescripcion(producto, restriccion.caracteristica)
        if (textual.estado == EstadoCaracteristica.NOT_PRESENT || textual.estado == EstadoCaracteristica.CONFLICTING) return textual
        val datos = patronesCantidad[restriccion.caracteristica].orEmpty().flatMap { patron ->
            patron.findAll(producto.descripcion).mapNotNull { coincidencia ->
                val prefijoOriginal = producto.descripcion.substring(0, coincidencia.range.first).takeLast(80)
                    .substringAfterLast('.').substringAfterLast(';').substringAfterLast(',')
                val prefijo = ProcesadorTexto.normalizar(prefijoOriginal)
                val textoSufijo = producto.descripcion.substring(coincidencia.range.last + 1).take(80).replace(limiteCalificador, " ")
                val sufijo = ProcesadorTexto.normalizar(limiteEnunciado.split(textoSufijo, limit = 2).first())
                if (estadoAfirmacion(prefijo, sufijo, restriccion.caracteristica, tieneCantidad = true) != EstadoCaracteristica.CONFIRMED) return@mapNotNull null
                val monto = coincidencia.groupValues.getOrNull(1)?.let(NormalizadorUnidades::analizarNumero) ?: return@mapNotNull null
                val unidadOrigen = coincidencia.groupValues.getOrNull(2)?.lowercase() ?: return@mapNotNull null
                val normalizado = NormalizadorUnidades.normalizar(monto, unidadOrigen) ?: return@mapNotNull null
                Triple(normalizado.first, normalizado.second, coincidencia.value)
            }.toList()
        }.distinctBy { it.first.stripTrailingZeros() to it.second }
        if (datos.isEmpty()) return EvidenciaCaracteristica(restriccion.caracteristica, EstadoCaracteristica.NOT_DOCUMENTED)
        if (datos.size > 1) return EvidenciaCaracteristica(restriccion.caracteristica, EstadoCaracteristica.CONFLICTING, fuente = "descripción")
        val (valor, unidad, fragmento) = datos.single()
        if (!unidad.equals(restriccion.unidad, ignoreCase = true)) return EvidenciaCaracteristica(restriccion.caracteristica, EstadoCaracteristica.NOT_DOCUMENTED)
        val comparacion = valor.compareTo(restriccion.valor)
        val coincide = when (restriccion.operador) {
            OperadorComparacion.LESS_THAN -> comparacion < 0
            OperadorComparacion.LESS_OR_EQUAL -> comparacion <= 0
            OperadorComparacion.EQUAL -> comparacion == 0
            OperadorComparacion.GREATER_OR_EQUAL -> comparacion >= 0
            OperadorComparacion.GREATER_THAN -> comparacion > 0
        }
        return EvidenciaCaracteristica(restriccion.caracteristica, if (coincide) EstadoCaracteristica.CONFIRMED else EstadoCaracteristica.NOT_MATCHING, valor, unidad, fragmento, "descripción")
    }

    fun etiqueta(caracteristica: String): String = VocabularioCaracteristicas.etiqueta(caracteristica)

    /** Una cantidad condicionada o negada no confirma la presencia ni la capacidad instalada. */
    private fun estadoAfirmacion(prefijo: String, sufijo: String, caracteristica: String, tieneCantidad: Boolean): EstadoCaracteristica {
        val prefijoIncierto = Regex("\\b(?:no se (?:especifica|indica|confirma|conoce|sabe)|no confirma|sin informacion|sin especificar|pendiente de confirmar|por confirmar|puede|podria|posibilidad|opcional|hasta|maxim[oa]|ampliables? a|versiones|variantes|opciones de)\\b")
        val sufijoIncierto = Regex("^\\s*(?:no se (?:especifica|indica|confirma|conoce)|no confirmad[oa]|sin confirmar|sin especificar|pendiente de confirmar|por confirmar|opcional|no especificad[oa]|en algunos modelos|puede variar|maxim[oa])\\b")
        if (prefijoIncierto.containsMatchIn(prefijo) || sufijoIncierto.containsMatchIn(sufijo) ||
            (caracteristica == "ram" && Regex("^\\s*(?:\\d+\\s*(?:gb|gib)\\s*)?(?:virtual|virtuales)\\b").containsMatchIn(sufijo)) ||
            (Regex("\\bcompatible con\\b").containsMatchIn(prefijo) && Regex("\\b(?:accesorio|externo|opcional)\\b").containsMatchIn(sufijo))) {
            return EstadoCaracteristica.NOT_DOCUMENTED
        }
        val negativo = estaNegado(prefijo) ||
            Regex("^\\s*(?:no incluido|no incluida|no disponible|ausente|no se incluye|no\\b)").containsMatchIn(sufijo) ||
            (tieneCantidad && Regex("\\b(?:no (?:tiene|incluye|cuenta con|dispone de|incorpora|ofrece|posee)|sin)\\b").containsMatchIn(prefijo))
        return if (negativo && tieneCantidad) EstadoCaracteristica.NOT_DOCUMENTED else if (negativo) EstadoCaracteristica.NOT_PRESENT else EstadoCaracteristica.CONFIRMED
    }

    private fun estaNegado(prefijo: String): Boolean =
        Regex("\\b(?:sin|carece de|no (?:tiene|incluye|cuenta con|dispone de|incorpora|ofrece|posee|es compatible con))\\s+(?:(?:la|el|un|una|de|ni)\\s+)*$").containsMatchIn(prefijo) ||
            Regex("\\b(?:sin|carece de|no (?:tiene|incluye|cuenta con|dispone de|incorpora|ofrece|posee|es compatible con))\\b.{0,60}\\b(?:ni|y)\\s*$").containsMatchIn(prefijo)

    /** Una mención general por sí sola no confirma que una cámara o batería sea buena. */
    fun preferencia(producto: ProductoCatalogo, caracteristica: String): EvidenciaCaracteristica {
        val evidencia = comprobar(producto, caracteristica)
        if (evidencia.estado != EstadoCaracteristica.CONFIRMED) return evidencia
        if (caracteristica !in setOf("camara", "bateria")) return evidencia
        return EvidenciaCaracteristica(caracteristica, EstadoCaracteristica.NOT_DOCUMENTED, fragmento = evidencia.fragmento, fuente = evidencia.fuente)
    }

    private companion object {
        val limiteEnunciado = Regex("(?<!\\d)[.,]|[.,](?!\\d)|[;!?]|\\b(?:pero|aunque)\\b", RegexOption.IGNORE_CASE)
        val limiteCalificador = Regex("[.,;]\\s*(?=(?:no confirmad[oa]|sin confirmar|pendiente de confirmar|por confirmar|opcional)\\b)", RegexOption.IGNORE_CASE)
        val patronesCantidad = mapOf(
            "ram" to listOf(
                Regex("(?<amount>${NormalizadorUnidades.PATRON_NUMERO})\\s*(?<unit>GiB|GB)\\s*(?:de\\s+)?(?:memoria\\s+)?RAM\\b", RegexOption.IGNORE_CASE),
                Regex("\\bRAM\\s*(?:de|:)\\s*(?<amount>${NormalizadorUnidades.PATRON_NUMERO})\\s*(?<unit>GiB|GB)\\b", RegexOption.IGNORE_CASE)
            ),
            "almacenamiento" to listOf(
                Regex("(?<amount>\\d+(?:[.,]\\d+)?)\\s*(?<unit>GB|TB)\\s*(?:de\\s+)?(?:almacenamiento|SSD|disco)\\b", RegexOption.IGNORE_CASE),
                Regex("\\b(?:almacenamiento|SSD|disco)\\s*(?:de|:)\\s*(?<amount>\\d+(?:[.,]\\d+)?)\\s*(?<unit>GB|TB)\\b", RegexOption.IGNORE_CASE)
            ),
            "bateria" to listOf(Regex("(?<amount>${NormalizadorUnidades.PATRON_NUMERO})\\s*(?<unit>mAh)\\b", RegexOption.IGNORE_CASE)),
            "pantalla" to listOf(Regex("\\bpantalla\\s*(?:de|:)\\s*(?<amount>\\d+(?:[.,]\\d+)?)\\s*(?<unit>pulgadas|pulgada|in)\\b", RegexOption.IGNORE_CASE)),
            "peso" to listOf(Regex("\\b(?:peso|pesa)\\s*(?:de|:)??\\s*(?<amount>\\d+(?:[.,]\\d+)?)\\s*(?<unit>kg|kilos|g|gramos)\\b", RegexOption.IGNORE_CASE))
        )


    }
}
