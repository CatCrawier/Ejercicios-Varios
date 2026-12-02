package com.example.chatbotdowngrade.diagnostico

import com.example.chatbotdowngrade.conversacion.ContextoChat
import com.example.chatbotdowngrade.conversacion.EvidenciaCaracteristica
import com.example.chatbotdowngrade.conversacion.EstadoCaracteristica
import com.example.chatbotdowngrade.conversacion.PreguntaPendiente
import com.example.chatbotdowngrade.pln.EntidadesExtraidas
import com.example.chatbotdowngrade.pln.CoincidenciaIntencion
import com.example.chatbotdowngrade.pln.TipoIntencion

enum class AccionDiagnostico {
    SEARCH, FILTER, RECOMMEND, COMPARE, PRICE, FEATURE, EXPLAIN, KNOWLEDGE,
    CLARIFY, CONTINUE_PENDING, RESOLVE_REFERENCE, SOCIAL, UNKNOWN
}

enum class MotivoDiagnostico {
    AMBIGUOUS_INTENT, AMBIGUOUS_PRODUCT, MISSING_CATEGORY,
    @Suppress("unused") MISSING_INFORMATION,
    MISSING_EVIDENCE, VERIFIED_MATCH, CONSTRAINT_NOT_MET, NONE
}

enum class CategoriaDiagnostico { CELULARES, COMPUTADORES, ACCESORIOS, OTHER, NONE }

data class ResumenEntidades(
    val tieneCategoria: Boolean,
    val tienePresupuesto: Boolean,
    val cantidadPreferencias: Int,
    val cantidadCaracteristicasRequeridas: Int,
    val cantidadCaracteristicasExcluidas: Int,
    val cantidadCaracteristicasConsultadas: Int,
    val cantidadRestriccionesTecnicas: Int,
    val cantidadMarcasSolicitadas: Int,
    val cantidadMarcasExcluidas: Int,
    val cantidadCandidatos: Int,
    val tieneReferencia: Boolean
)

data class ResumenContexto(
    val categoria: CategoriaDiagnostico,
    val tienePresupuesto: Boolean,
    val cantidadPreferencias: Int,
    val cantidadRestricciones: Int,
    val cantidadProductosMostrados: Int,
    val tieneProductoSeleccionado: Boolean,
    val preguntaPendiente: PreguntaPendiente,
    val tieneSolicitudPendiente: Boolean
)

/** Contiene únicamente datos estructurales limitados: nunca textos, nombres de productos, fragmentos de evidencia ni identificadores. */
data class TrazaDialogo(
    val intencionPrincipal: TipoIntencion,
    val intencionesSecundarias: List<TipoIntencion>,
    val puntuacionHeuristica: Double,
    val entidades: ResumenEntidades,
    val accion: AccionDiagnostico,
    val estadosEvidencia: List<EstadoCaracteristica>,
    val antes: ResumenContexto,
    val despues: ResumenContexto,
    val motivo: MotivoDiagnostico,
    val duracionNanos: Long
)

/** Desactivado salvo que desarrollo proporcione explícitamente un consumidor en memoria. */
class DiagnosticoDialogo(private val consumidor: ((TrazaDialogo) -> Unit)? = null) {
    val habilitado: Boolean get() = consumidor != null

    fun registro(
        coincidencia: CoincidenciaIntencion,
        entidades: EntidadesExtraidas,
        accion: AccionDiagnostico,
        evidencia: List<EvidenciaCaracteristica>,
        antes: ContextoChat,
        despues: ContextoChat,
        motivo: MotivoDiagnostico,
        duracionNanos: Long
    ) {
        val objetivo = consumidor ?: return
        objetivo(TrazaDialogo(
            intencionPrincipal = coincidencia.intencion,
            intencionesSecundarias = coincidencia.intencionesSecundarias.distinct().take(TipoIntencion.entries.size),
            puntuacionHeuristica = coincidencia.confianza.coerceIn(0.0, 1.0),
            entidades = ResumenEntidades(
                entidades.categoria != null, entidades.presupuesto != null, entidades.prioridades.size,
                entidades.caracteristicasRequeridas.size, entidades.caracteristicasExcluidas.size, entidades.caracteristicasConsultadas.size,
                entidades.restriccionesTecnicas.size, entidades.marcasSolicitadas.size, entidades.marcasExcluidas.size,
                entidades.productosMencionados.size, entidades.referenciaProducto != null
            ),
            accion = accion,
            estadosEvidencia = evidencia.map { it.estado }.distinct(),
            antes = resumir(antes),
            despues = resumir(despues),
            motivo = motivo,
            duracionNanos = duracionNanos.coerceAtLeast(0)
        ))
    }

    private fun resumir(contexto: ContextoChat) = ResumenContexto(
        categoria = when (contexto.categoria) {
            null -> CategoriaDiagnostico.NONE
            "Celulares" -> CategoriaDiagnostico.CELULARES
            "Computadores" -> CategoriaDiagnostico.COMPUTADORES
            "Accesorios" -> CategoriaDiagnostico.ACCESORIOS
            else -> CategoriaDiagnostico.OTHER
        },
        tienePresupuesto = contexto.presupuesto != null,
        cantidadPreferencias = contexto.prioridades.size,
        cantidadRestricciones = contexto.caracteristicasRequeridas.size + contexto.caracteristicasExcluidas.size + contexto.restriccionesTecnicas.size,
        cantidadProductosMostrados = contexto.productosMostrados.size,
        tieneProductoSeleccionado = contexto.productoSeleccionado != null,
        preguntaPendiente = contexto.preguntaPendiente,
        tieneSolicitudPendiente = contexto.solicitudPendiente != null
    )
}
