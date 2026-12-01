package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.pln.VocabularioCaracteristicas
import com.example.chatbotdowngrade.pln.OperadorComparacion
import com.example.chatbotdowngrade.pln.RestriccionTecnica
import java.math.BigDecimal
import java.math.BigInteger

/** Estas relaciones describen datos registrados y no afirman una calidad general. */
enum class RelacionComparacion {
    FIRST_GREATER, SECOND_GREATER, EQUAL,
    FIRST_PRESENT, SECOND_PRESENT, BOTH_PRESENT, BOTH_ABSENT,
    INSUFFICIENT_DATA, CONFLICTING
}

data class ComparacionCaracteristica(
    val caracteristica: String,
    val primero: EvidenciaCaracteristica,
    val segundo: EvidenciaCaracteristica,
    val relacion: RelacionComparacion
)

data class ComparacionProductos(
    val primero: ProductoCatalogo,
    val segundo: ProductoCatalogo,
    val relacionPrecio: RelacionComparacion,
    val diferenciaPrecio: BigInteger,
    val caracteristicas: List<ComparacionCaracteristica>
)

data class ResultadoExtremo(val ganadores: List<Pair<ProductoCatalogo, EvidenciaCaracteristica>>, val cantidadFaltante: Int)

class MotorComparacionProductos(private val verificador: VerificadorCaracteristicasProducto = VerificadorCaracteristicasProducto()) {
    fun extremo(productos: List<ProductoCatalogo>, caracteristica: String, maximo: Boolean): ResultadoExtremo {
        val unidad = VocabularioCaracteristicas.unidad(caracteristica) ?: return ResultadoExtremo(emptyList(), productos.size)
        val datos = productos.map { it to evidencia(it, caracteristica, unidad) }
        val conocido = datos.filter { it.second.estado == EstadoCaracteristica.CONFIRMED && it.second.valor != null }
        val mejor = if (maximo) conocido.maxOfOrNull { it.second.valor!! } else conocido.minOfOrNull { it.second.valor!! }
        return ResultadoExtremo(if (mejor == null) emptyList() else conocido.filter { it.second.valor?.compareTo(mejor) == 0 }, datos.size - conocido.size)
    }

    fun comparar(primero: ProductoCatalogo, segundo: ProductoCatalogo, caracteristicas: Set<String>): ComparacionProductos {
        val relacionPrecio = when {
            primero.precio > segundo.precio -> RelacionComparacion.FIRST_GREATER
            primero.precio < segundo.precio -> RelacionComparacion.SECOND_GREATER
            else -> RelacionComparacion.EQUAL
        }
        val diferencia = BigInteger.valueOf(primero.precio).subtract(BigInteger.valueOf(segundo.precio)).abs()
        val comparaciones = caracteristicas.map { caracteristica ->
            val unidad = VocabularioCaracteristicas.unidad(caracteristica)
            val primeraEvidencia = evidencia(primero, caracteristica, unidad)
            val segundaEvidencia = evidencia(segundo, caracteristica, unidad)
            val relacion = when {
                primeraEvidencia.estado == EstadoCaracteristica.CONFLICTING || segundaEvidencia.estado == EstadoCaracteristica.CONFLICTING -> RelacionComparacion.CONFLICTING
                unidad != null -> compararCantidades(primeraEvidencia, segundaEvidencia)
                else -> compararPresencia(primeraEvidencia, segundaEvidencia)
            }
            ComparacionCaracteristica(caracteristica, primeraEvidencia, segundaEvidencia, relacion)
        }
        return ComparacionProductos(primero, segundo, relacionPrecio, diferencia, comparaciones)
    }

    private fun evidencia(producto: ProductoCatalogo, caracteristica: String, unidad: String?): EvidenciaCaracteristica =
        if (unidad == null) verificador.comprobar(producto, caracteristica)
        else verificador.comprobar(producto, RestriccionTecnica(caracteristica, BigDecimal.ZERO, unidad, OperadorComparacion.GREATER_OR_EQUAL))

    private fun compararCantidades(primero: EvidenciaCaracteristica, segundo: EvidenciaCaracteristica): RelacionComparacion {
        val primerValor = primero.valor
        val segundoValor = segundo.valor
        if (primero.estado != EstadoCaracteristica.CONFIRMED || segundo.estado != EstadoCaracteristica.CONFIRMED ||
            primerValor == null || segundoValor == null || primero.unidad != segundo.unidad) return RelacionComparacion.INSUFFICIENT_DATA
        return when (primerValor.compareTo(segundoValor)) {
            1 -> RelacionComparacion.FIRST_GREATER
            -1 -> RelacionComparacion.SECOND_GREATER
            else -> RelacionComparacion.EQUAL
        }
    }

    private fun compararPresencia(primero: EvidenciaCaracteristica, segundo: EvidenciaCaracteristica): RelacionComparacion {
        if (primero.estado !in presenciaConocida || segundo.estado !in presenciaConocida) return RelacionComparacion.INSUFFICIENT_DATA
        return when (primero.estado) {
            EstadoCaracteristica.CONFIRMED -> if (segundo.estado == EstadoCaracteristica.CONFIRMED) {
                RelacionComparacion.BOTH_PRESENT
            } else RelacionComparacion.FIRST_PRESENT
            EstadoCaracteristica.NOT_PRESENT -> if (segundo.estado == EstadoCaracteristica.NOT_PRESENT) {
                RelacionComparacion.BOTH_ABSENT
            } else RelacionComparacion.SECOND_PRESENT
            else -> RelacionComparacion.INSUFFICIENT_DATA
        }
    }

    private companion object {

        val presenciaConocida = setOf(EstadoCaracteristica.CONFIRMED, EstadoCaracteristica.NOT_PRESENT)
    }
}
