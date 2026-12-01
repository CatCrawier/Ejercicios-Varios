package com.example.chatbotdowngrade.pln

import java.math.BigDecimal
import java.util.Locale

/** Convierte las unidades compatibles a una escala común antes de comparar datos del catálogo. */
object NormalizadorUnidades {
    const val PATRON_NUMERO = "\\d+(?:[.,]\\d+)*"

    fun analizarNumero(sinProcesar: String): BigDecimal? {
        val valor = sinProcesar.trim()
        val normalizado = when {
            Regex("\\d{1,3}(?:\\.\\d{3})+").matches(valor) -> valor.replace(".", "")
            Regex("\\d+(?:[.,]\\d+)?").matches(valor) -> valor.replace(',', '.')
            else -> return null
        }
        return normalizado.toBigDecimalOrNull()
    }

    fun normalizar(valor: BigDecimal, unidad: String): Pair<BigDecimal, String>? = when (unidad.lowercase(Locale.ROOT)) {
        "tb" -> valor.multiply(BigDecimal(1000)) to "GB"
        "gb" -> valor to "GB"
        "tib" -> valor.multiply(BigDecimal("1099.511627776")) to "GB"
        "gib" -> valor.multiply(BigDecimal("1.073741824")) to "GB"
        "mah" -> valor to "mAh"
        "g", "gramos" -> valor.movePointLeft(3) to "kg"
        "kg", "kilos" -> valor to "kg"
        "pulgadas", "pulgada", "in" -> valor to "in"
        else -> null
    }
}
