package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.pln.RestriccionPresupuesto
import com.example.chatbotdowngrade.pln.EntidadesExtraidas
import com.example.chatbotdowngrade.pln.TipoIntencion
import com.example.chatbotdowngrade.pln.RestriccionTecnica

enum class PreguntaPendiente { NONE, ASK_CATEGORY, ASK_BUDGET, ASK_PRIORITY, OFFER_DETAILS, OFFER_COMPARISON, ASK_PRODUCT }

data class AccionPendiente(
    val intencion: TipoIntencion,
    val mensaje: String,
    val caracteristicas: Set<String> = emptySet(),
    val restricciones: List<RestriccionTecnica> = emptyList(),
    val consultaCantidad: Boolean = false,
    val condicionPrecio: RestriccionPresupuesto? = null,
    val tieneParametrosEstructurados: Boolean = false
)

data class SolicitudPendiente(
    val intencion: TipoIntencion,
    val mensaje: String,
    val caracteristicas: Set<String> = emptySet(),
    val acciones: List<AccionPendiente> = emptyList()
) {
    fun accionesEfectivas(): List<AccionPendiente> = acciones.ifEmpty { listOf(AccionPendiente(intencion, mensaje, caracteristicas)) }
}

data class ContextoChat(
    val conversacionId: String = "active",
    val cantidadTurnos: Int = 0,
    val intencion: TipoIntencion? = null,
    val categoria: String? = null,
    val presupuesto: RestriccionPresupuesto? = null,
    val marca: String? = null,
    val marcasSolicitadas: Set<String> = emptySet(),
    val marcasExcluidas: Set<String> = emptySet(),
    val prioridades: Set<String> = emptySet(),
    val caracteristicasRequeridas: Set<String> = emptySet(),
    val caracteristicasExcluidas: Set<String> = emptySet(),
    val restriccionesTecnicas: List<RestriccionTecnica> = emptyList(),
    val productosMostrados: List<ProductoCatalogo> = emptyList(),
    val productoSeleccionado: ProductoCatalogo? = null,
    val ultimaPregunta: String? = null,
    val preguntaPendiente: PreguntaPendiente = PreguntaPendiente.NONE,
    val solicitudPendiente: SolicitudPendiente? = null,
    val respuestaAnterior: String? = null,
    val ultimasAccionesProducto: List<AccionPendiente> = emptyList()
)

/** Las transiciones puras del contexto hacen deterministas los seguimientos y la reconstrucción tras editar mensajes. */
class GestorContexto {
    fun aplicarMensajeUsuario(
        anterior: ContextoChat,
        mensaje: String,
        intencion: TipoIntencion,
        entidades: EntidadesExtraidas
    ): ContextoChat {
        val esInformativo = intencion in setOf(TipoIntencion.FAQ_QUERY, TipoIntencion.WARRANTY_QUERY, TipoIntencion.PAYMENT_QUERY,
            TipoIntencion.SHIPPING_QUERY, TipoIntencion.TECHNICAL_SUPPORT)
        val cambioCategoria = !esInformativo && anterior.categoria != null && entidades.categoria != null && entidades.categoria != anterior.categoria
        val rechazaCategoriaActual = !esInformativo && anterior.categoria != null && anterior.categoria in entidades.categoriasNegadas
        val base = if (cambioCategoria || rechazaCategoriaActual) anterior.copy(
            categoria = entidades.categoria,
            presupuesto = null,
            marca = null,
            marcasSolicitadas = emptySet(),
            marcasExcluidas = emptySet(),
            prioridades = emptySet(),
            caracteristicasRequeridas = emptySet(),
            caracteristicasExcluidas = emptySet(),
            restriccionesTecnicas = emptyList(),
            productosMostrados = emptyList(),
            productoSeleccionado = null,
            solicitudPendiente = null,
            ultimasAccionesProducto = emptyList()
        ) else anterior

        return base.copy(
            intencion = intencion,
            categoria = if (esInformativo) base.categoria else entidades.categoria ?: base.categoria,
            presupuesto = entidades.presupuesto ?: base.presupuesto,
            prioridades = if (entidades.reemplazaPrioridades) entidades.prioridades else
                (base.prioridades - entidades.prioridadesEliminadas) + entidades.prioridades,
            marca = when {
                entidades.marca != null -> entidades.marca
                entidades.limpiarFiltroMarca || entidades.marcasExcluidas.any { it.equals(base.marca, ignoreCase = true) } -> null
                else -> base.marca
            },
            marcasSolicitadas = when {
                entidades.marcasSolicitadas.isNotEmpty() -> entidades.marcasSolicitadas
                entidades.limpiarFiltroMarca -> emptySet()
                else -> base.marcasSolicitadas.filterNot { solicitados -> entidades.marcasExcluidas.any { it.equals(solicitados, ignoreCase = true) } }.toSet()
            },
            marcasExcluidas = if (entidades.limpiarFiltroMarca) entidades.marcasExcluidas else
                base.marcasExcluidas.filterNot { old -> entidades.marcasSolicitadas.any { it.equals(old, ignoreCase = true) } }.toSet() + entidades.marcasExcluidas,
            caracteristicasRequeridas = (base.caracteristicasRequeridas - entidades.prioridadesEliminadas - entidades.caracteristicasExcluidas) + entidades.caracteristicasRequeridas,
            caracteristicasExcluidas = (base.caracteristicasExcluidas - entidades.prioridadesEliminadas - entidades.caracteristicasRequeridas) + entidades.caracteristicasExcluidas,
            restriccionesTecnicas = base.restriccionesTecnicas.filterNot { old ->
                old.caracteristica in entidades.prioridadesEliminadas || old.caracteristica in entidades.caracteristicasExcluidas ||
                    entidades.restriccionesTecnicas.any { it.caracteristica == old.caracteristica }
            } + entidades.restriccionesTecnicas,
            productoSeleccionado = entidades.productoMencionado ?: base.productoSeleccionado,
            ultimaPregunta = mensaje,
            preguntaPendiente = PreguntaPendiente.NONE,
            solicitudPendiente = if (intencion in setOf(
                    TipoIntencion.WARRANTY_QUERY, TipoIntencion.PAYMENT_QUERY, TipoIntencion.SHIPPING_QUERY,
                    TipoIntencion.TECHNICAL_SUPPORT, TipoIntencion.FAQ_QUERY, TipoIntencion.THANKS, TipoIntencion.GREETING
                )) base.solicitudPendiente else null,
            cantidadTurnos = anterior.cantidadTurnos + 1
        )
    }

    fun aplicarResultadoAsistente(
        contexto: ContextoChat,
        respuesta: String,
        productosMostrados: List<ProductoCatalogo> = contexto.productosMostrados,
        productoSeleccionado: ProductoCatalogo? = contexto.productoSeleccionado,
        preguntaPendiente: PreguntaPendiente = PreguntaPendiente.NONE
    ): ContextoChat = contexto.copy(
        productosMostrados = productosMostrados,
        productoSeleccionado = productoSeleccionado,
        respuestaAnterior = respuesta,
        preguntaPendiente = preguntaPendiente
    )

    @Suppress("unused") // Punto de entrada para iniciar un contexto independiente.
    fun iniciarConversacion(conversacionId: String): ContextoChat = ContextoChat(conversacionId = conversacionId)
}
