package com.example.chatbotdowngrade.pln

import java.math.BigDecimal
import java.text.Normalizer
import java.util.Locale

/** Extrae los montos de una representación con posiciones coherentes antes de interpretar los límites. */
class AnalizadorMontos {
    private data class Monto(val rango: IntRange, val valor: Long)

    fun analizar(mensaje: String, permitirPreguntaPrecio: Boolean = false): RestriccionPresupuesto? {
        val texto = Normalizer.normalize(mensaje.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        if (Regex("(?<!\\w)-\\s*\\$?\\s*\\d").containsMatchIn(texto)) return null
        val presupuestoExplicito = Regex("\\b(presupuesto|hasta|maxim[oa]|minim[oa]|tope|entre|desde|menos de|mas de|al menos)\\b").containsMatchIn(texto)
        if (!permitirPreguntaPrecio && !presupuestoExplicito && Regex("\\b(cuesta|cuestan|vale|precio|valor)\\b").containsMatchIn(texto) &&
            (texto.contains('?') || Regex("\\b(cuanto|cuanta|cuesta|vale)\\b").containsMatchIn(texto))) return null

        val montos = patronMonto.findAll(texto).mapNotNull { coincidencia ->
            val antes = texto.substring(0, coincidencia.range.first)
            val despues = texto.substring(coincidencia.range.last + 1)
            if (antes.lastOrNull()?.isLetterOrDigit() == true ||
                Regex("^\\s*(gb|tb|mb|mhz|mp|mah|w|ram|rom|hz|kg|pulgadas?|g)\\b").containsMatchIn(despues)) return@mapNotNull null
            val valor = analizarMonto(coincidencia.value.trim()) ?: return@mapNotNull null
            if (valor < 0 || (valor < 100_000 && !coincidencia.value.contains('$') &&
                    !Regex("\\b(mil|millon(?:es)?)\\b|k\\b").containsMatchIn(coincidencia.value))) return@mapNotNull null
            Monto(coincidencia.range, valor)
        }.toList()
        if (montos.isEmpty()) return null

        if (Regex("\\b(entre|desde)\\b").containsMatchIn(texto) && montos.size >= 2) {
            val minimo = montos[0].valor
            val maximo = montos[1].valor
            if (minimo > maximo) return null
            return RestriccionPresupuesto(minimo = minimo, maximo = maximo)
        }
        val correccion = if (montos.size > 1) Regex("\\b(?:pero|aunque|ahora)\\b").findAll(texto).lastOrNull() else null
        val elegido = correccion?.let { marker -> montos.lastOrNull { it.rango.first > marker.range.last } } ?: montos.first()
        val monto = elegido.valor
        val prefijo = texto.substring(0, elegido.rango.first).let { antes ->
            correccion?.takeIf { elegido.rango.first > it.range.last }?.let { antes.substring(it.range.last + 1) } ?: antes
        }
        val sufijo = texto.substring(elegido.rango.last + 1)
        return when {
            Regex("\\bno menos de\\b").containsMatchIn(prefijo) -> RestriccionPresupuesto(minimo = monto)
            Regex("\\b(no mas de|no (?:puedo|quiero|debo) (?:gastar|pagar|invertir) mas de|como maximo|menor o igual que|hasta|maxim[oa]|tope)\\b").containsMatchIn(prefijo) ||
                Regex("^\\s*(o menos|o menos pesos)\\b").containsMatchIn(sufijo) -> RestriccionPresupuesto(maximo = monto)
            Regex("\\b(menos de|menor que|por debajo de)\\b").containsMatchIn(prefijo) ->
                RestriccionPresupuesto(maximo = monto, maximoInclusivo = false)
            Regex("\\b(mayor o igual que|al menos|como minimo|desde|minim[oa])\\b").containsMatchIn(prefijo) ||
                Regex("^\\s*o mas\\b").containsMatchIn(sufijo) -> RestriccionPresupuesto(minimo = monto)
            Regex("\\b(mayor que|mas de|superior a)\\b").containsMatchIn(prefijo) ->
                RestriccionPresupuesto(minimo = monto, minimoInclusivo = false)
            else -> RestriccionPresupuesto(maximo = monto)
        }
    }

    private fun analizarMonto(entrada: String): Long? {
        val texto = entrada.removePrefix("$").trim()
        val millon = Regex("^($ALTERNATIVAS_NUMERO)\\s*millon(?:es)?(?:\\s+(?:y\\s+)?(medio|cien|ciento|doscientos|trescientos|cuatrocientos|quinientos|seiscientos|setecientos|ochocientos|novecientos)(?:\\s+mil)?)?$").matchEntire(texto)
        val resultado = if (millon != null) {
            val primero = numero(millon.groupValues[1]) ?: return null
            val resto = millon.groupValues[2]
            primero.multiply(BigDecimal(1_000_000)).add(
                when (resto) {
                    "" -> BigDecimal.ZERO
                    "medio" -> BigDecimal(500_000)
                    else -> (numero(resto) ?: return null).multiply(BigDecimal(1_000))
                }
            )
        } else {
            val compacto = Regex("^(.*?)\\s*(mil|k)?$").matchEntire(texto) ?: return null
            val sinProcesar = compacto.groupValues[1].trim()
            val valor = numero(sinProcesar) ?: return null
            valor.multiply(if (compacto.groupValues[2].isNotEmpty()) BigDecimal(1_000) else BigDecimal.ONE)
        }
        return try { resultado.longValueExact() } catch (_: ArithmeticException) { null }
    }

    private fun numero(texto: String): BigDecimal? {
        val palabras = mapOf("medio" to "0.5", "un" to "1", "uno" to "1", "una" to "1", "dos" to "2", "tres" to "3", "cuatro" to "4", "cinco" to "5", "seis" to "6", "siete" to "7", "ocho" to "8", "nueve" to "9", "diez" to "10", "cien" to "100", "ciento" to "100", "doscientos" to "200", "trescientos" to "300", "cuatrocientos" to "400", "quinientos" to "500", "seiscientos" to "600", "setecientos" to "700", "ochocientos" to "800", "novecientos" to "900")
        val normalizado = palabras[texto] ?: if (Regex("\\d{1,3}(?:[.,]\\d{3})+").matches(texto)) texto.replace(".", "").replace(",", "") else texto.replace(',', '.')
        return normalizado.toBigDecimalOrNull()
    }

    private companion object {
        const val PALABRA = "(?:un|uno|una|medio|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|cien|ciento|doscientos|trescientos|cuatrocientos|quinientos|seiscientos|setecientos|ochocientos|novecientos)"
        const val ALTERNATIVAS_NUMERO = "$PALABRA|\\d{1,3}(?:[.,]\\d{3})+|\\d+(?:[.,]\\d+)?"
        const val NUMERO = "(?:$ALTERNATIVAS_NUMERO)"
        const val RESTO_MILLON = "(?:medio|cien|ciento|doscientos|trescientos|cuatrocientos|quinientos|seiscientos|setecientos|ochocientos|novecientos)"
        val patronMonto = Regex(
            "(?<![a-z0-9])(?:\\$\\s*)?$NUMERO(?:\\s+millon(?:es)?(?:\\s+(?:y\\s+)?$RESTO_MILLON(?:\\s+mil)?)?|\\s+mil|\\s*k)?(?![a-z0-9])"
        )
    }
}
