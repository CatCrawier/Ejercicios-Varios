package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.pln.EntidadesExtraidas
import com.example.chatbotdowngrade.pln.CoincidenciaIntencion
import com.example.chatbotdowngrade.pln.TipoIntencion
import com.example.chatbotdowngrade.pln.ProcesadorTexto
import com.example.chatbotdowngrade.pln.RestriccionTecnica
import com.example.chatbotdowngrade.pln.RestriccionPresupuesto
import com.example.chatbotdowngrade.pln.AnalizadorMontos

/** Decide qué operación necesita el turno antes de componer una respuesta. */
internal class PlanificadorDialogo {
    sealed interface Accion {
        data object ConsultarPrecio : Accion
        data class ConsultarCaracteristicas(val caracteristicas: Set<String>) : Accion
        data class CompararProductos(val caracteristicas: Set<String>) : Accion
        data class AtenderIntencion(val intencion: TipoIntencion) : Accion
    }

    data class Plan(
        val intencion: TipoIntencion,
        val acciones: List<Accion>,
        val restricciones: List<RestriccionTecnica> = emptyList(),
        val consultaCantidad: Boolean = false,
        val condicionPrecio: RestriccionPresupuesto? = null
    ) {
        fun pendiente(mensaje: String): SolicitudPendiente {
            val accionesPendientes = acciones.mapNotNull { accion ->
                when (accion) {
                    Accion.ConsultarPrecio -> AccionPendiente(TipoIntencion.PRODUCT_PRICE, mensaje, condicionPrecio = condicionPrecio, tieneParametrosEstructurados = true)
                    is Accion.ConsultarCaracteristicas -> AccionPendiente(TipoIntencion.PRODUCT_DETAILS, mensaje, accion.caracteristicas, restricciones, consultaCantidad, tieneParametrosEstructurados = true)
                    is Accion.CompararProductos -> AccionPendiente(TipoIntencion.PRODUCT_COMPARISON, mensaje, accion.caracteristicas)
                    is Accion.AtenderIntencion -> null
                }
            }
            val caracteristicas = accionesPendientes.flatMap { it.caracteristicas }.toSet()
            return SolicitudPendiente(intencion, mensaje, caracteristicas, accionesPendientes)
        }
    }

    fun plan(mensaje: String, coincidencia: CoincidenciaIntencion, entidades: EntidadesExtraidas, contexto: ContextoChat): Plan {
        val normalizado = ProcesadorTexto.procesar(mensaje).canonico
        val preguntaCaracteristica = entidades.caracteristicas.isNotEmpty() &&
            (mensaje.contains('?') || mensaje.contains('¿') ||
                listOf("tiene", "cuanta", "cuanto", "incluye", "soporta").any { ProcesadorTexto.contieneFrase(normalizado, it) })
        val preguntaPrecio = listOf("cuanto cuesta", "cuanto vale", "precio", "que valor", "cuesta", "vale").any { ProcesadorTexto.contieneFrase(mensaje, it) }
        val preguntaComparacion = listOf("compara", "comparar", "comparacion", "diferencia entre").any { ProcesadorTexto.contieneFrase(normalizado, it) } ||
            ((entidades.indicesProducto.size + entidades.productosMencionados.size >= 2 || entidades.productosMencionados.isNotEmpty()) &&
                (Regex("\\b(?:mas|menos|mayor|menor|misma|igual)\\b.*\\bque\\b").containsMatchIn(normalizado) ||
                    Regex("\\bcual\\b.*\\b(?:mas|menos|mayor|menor)\\b").containsMatchIn(normalizado)))
        val intencion = when {
            entidades.caracteristicasExplicacion.isNotEmpty() ||
                Regex("\\b(que es|que significa|explicame|diferencia entre ram y almacenamiento|diferencia entre ssd y hdd)\\b").containsMatchIn(normalizado) -> TipoIntencion.FAQ_QUERY
            preguntaComparacion -> TipoIntencion.PRODUCT_COMPARISON
            preguntaCaracteristica && preguntaPrecio -> TipoIntencion.PRODUCT_PRICE
            preguntaCaracteristica -> TipoIntencion.PRODUCT_DETAILS
            preguntaPrecio && (mensaje.contains('?') || mensaje.contains('¿')) -> TipoIntencion.PRODUCT_PRICE
            entidades.productosMencionados.size >= 2 && coincidencia.intencion == TipoIntencion.PRODUCT_COMPARISON -> TipoIntencion.PRODUCT_COMPARISON
            (entidades.categoria != null || entidades.marca != null) && coincidencia.intencion == TipoIntencion.UNKNOWN -> TipoIntencion.PRODUCT_SEARCH
            entidades.referenciaProducto != null && contexto.productosMostrados.isNotEmpty() && coincidencia.intencion == TipoIntencion.UNKNOWN -> TipoIntencion.PRODUCT_ALTERNATIVES
            (entidades.presupuesto != null || entidades.prioridades.isNotEmpty() || entidades.solicitaMasEconomico) &&
                contexto.categoria in setOf("Celulares", "Computadores", "Accesorios") &&
                coincidencia.intencion in setOf(TipoIntencion.UNKNOWN, TipoIntencion.PRODUCT_SEARCH) -> TipoIntencion.PRODUCT_FILTER
            else -> coincidencia.intencion
        }
        val acciones = when (intencion) {
            TipoIntencion.PRODUCT_PRICE -> buildList {
                add(Accion.ConsultarPrecio)
                if (preguntaCaracteristica) add(Accion.ConsultarCaracteristicas(entidades.caracteristicas))
            }
            TipoIntencion.PRODUCT_DETAILS -> listOf(Accion.ConsultarCaracteristicas(entidades.caracteristicas))
            TipoIntencion.PRODUCT_COMPARISON -> listOf(Accion.CompararProductos(entidades.caracteristicas))
            else -> listOf(Accion.AtenderIntencion(intencion))
        }
        return Plan(intencion, acciones, entidades.restriccionesConsultadas,
            Regex("\\b(cuanto|cuanta|cuantos|cuantas|que bateria|que capacidad)\\b").containsMatchIn(ProcesadorTexto.normalizar(mensaje)),
            AnalizadorMontos().analizar(mensaje, permitirPreguntaPrecio = true))
    }
}
