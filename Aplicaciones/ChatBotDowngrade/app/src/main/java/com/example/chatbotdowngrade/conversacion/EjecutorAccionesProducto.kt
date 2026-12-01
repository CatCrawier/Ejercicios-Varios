package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.pln.RestriccionPresupuesto
import com.example.chatbotdowngrade.pln.OperadorComparacion
import com.example.chatbotdowngrade.pln.ExtractorEntidades
import com.example.chatbotdowngrade.pln.VocabularioCaracteristicas
import com.example.chatbotdowngrade.pln.TipoIntencion
import com.example.chatbotdowngrade.pln.AnalizadorMontos
import com.example.chatbotdowngrade.pln.RestriccionTecnica
import com.example.chatbotdowngrade.pln.ProcesadorTexto
import java.math.BigDecimal

sealed interface ResultadoAccionProducto {
    val productoId: Long

    data class Precio(override val productoId: Long, val monto: Long, val condicion: RestriccionPresupuesto?) : ResultadoAccionProducto
    data class Caracteristica(override val productoId: Long, val evidencia: EvidenciaCaracteristica, val cuantitativa: Boolean, val restriccionComprobada: Boolean) : ResultadoAccionProducto
    data class Detalles(override val productoId: Long) : ResultadoAccionProducto
    data class Comparacion(override val productoId: Long, val comparacion: ComparacionProductos, val operador: String) : ResultadoAccionProducto
}

/** Ejecuta las mismas acciones de producto después de resolver una referencia. */
class EjecutorAccionesProducto(
    private val verificador: VerificadorCaracteristicasProducto = VerificadorCaracteristicasProducto(),
    private val extractor: ExtractorEntidades = ExtractorEntidades()
) {
    fun comparar(primero: ProductoCatalogo, segundo: ProductoCatalogo, caracteristicas: Set<String>, operador: String): ResultadoAccionProducto.Comparacion =
        ResultadoAccionProducto.Comparacion(primero.id, MotorComparacionProductos(verificador).comparar(primero, segundo, caracteristicas), operador)

    fun ejecutar(producto: ProductoCatalogo, acciones: List<AccionPendiente>): List<ResultadoAccionProducto> = buildList {
        acciones.forEach { accion ->
            if (accion.intencion == TipoIntencion.PRODUCT_PRICE) {
                val condicion = if (accion.tieneParametrosEstructurados) accion.condicionPrecio else AnalizadorMontos().analizar(accion.mensaje, permitirPreguntaPrecio = true)
                add(ResultadoAccionProducto.Precio(producto.id, producto.precio, condicion))
            }
            if (accion.intencion == TipoIntencion.PRODUCT_DETAILS || accion.caracteristicas.isNotEmpty()) {
                val extraido = if (accion.tieneParametrosEstructurados) null else extractor.extraer(accion.mensaje)
                val restricciones = if (accion.tieneParametrosEstructurados) accion.restricciones else extraido?.restriccionesConsultadas.orEmpty()
                restricciones.distinct().forEach { add(ResultadoAccionProducto.Caracteristica(producto.id, verificador.comprobar(producto, it), cuantitativa = true, restriccionComprobada = true)) }
                val caracteristicas = accion.caracteristicas.ifEmpty { extraido?.caracteristicas.orEmpty() } - restricciones.map { it.caracteristica }.toSet()
                val preguntaCantidad = if (accion.tieneParametrosEstructurados) accion.consultaCantidad else
                    Regex("\\b(cuanto|cuanta|cuantos|cuantas)\\b").containsMatchIn(ProcesadorTexto.normalizar(accion.mensaje))
                caracteristicas.forEach { caracteristica ->
                    val unidad = VocabularioCaracteristicas.unidad(caracteristica)
                    val evidencia = if (preguntaCantidad && unidad != null)
                        verificador.comprobar(producto, RestriccionTecnica(caracteristica, BigDecimal.ZERO, unidad, OperadorComparacion.GREATER_OR_EQUAL))
                    else verificador.comprobar(producto, caracteristica)
                    add(ResultadoAccionProducto.Caracteristica(producto.id, evidencia, preguntaCantidad && unidad != null, restriccionComprobada = false))
                }
                if (caracteristicas.isEmpty() && restricciones.isEmpty() && accion.intencion == TipoIntencion.PRODUCT_DETAILS) add(ResultadoAccionProducto.Detalles(producto.id))
            }
        }
    }
}
