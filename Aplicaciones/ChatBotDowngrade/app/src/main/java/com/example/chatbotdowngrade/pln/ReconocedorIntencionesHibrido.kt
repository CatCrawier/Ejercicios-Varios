package com.example.chatbotdowngrade.pln

/** Prioriza las reglas deterministas y usa el clasificador local para recuperar intenciones desconocidas. */
class ReconocedorIntencionesHibrido(
    private val reglas: ReconocedorIntenciones = ReconocedorIntenciones(),
    private val estadistico: ClasificadorEstadisticoIntenciones = ClasificadorEstadisticoIntenciones(),
    private val umbralAlternativa: Double = 0.55
) {
    fun reconocer(mensaje: String, categoriaActiva: String? = null): CoincidenciaIntencion {
        val coincidenciaReglas = reglas.reconocer(mensaje, categoriaActiva)
        if (coincidenciaReglas.intencion != TipoIntencion.UNKNOWN) return coincidenciaReglas

        val coincidenciaEstadistica = estadistico.clasificar(mensaje)
        return coincidenciaEstadistica.takeIf {
            it.intencion != TipoIntencion.UNKNOWN && it.confianza >= umbralAlternativa
        } ?: coincidenciaReglas
    }
}
