package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.dominio.ProductoClasificado
import com.example.chatbotdowngrade.pln.RestriccionPresupuesto
import com.example.chatbotdowngrade.pln.RestriccionTecnica
import com.example.chatbotdowngrade.pln.ProcesadorTexto

enum class CoincidenciaRequisito { CONFIRMED, UNKNOWN, FAILED }

data class EvaluacionProducto(
    val producto: ProductoCatalogo,
    val coincidencia: CoincidenciaRequisito,
    val evidencia: List<EvidenciaCaracteristica>
)

/** Usa el mismo verificador de datos para evaluar requisitos y preferencias. */
class ClasificadorProductos(private val verificador: VerificadorCaracteristicasProducto = VerificadorCaracteristicasProducto()) {
    fun clasificar(
        productos: List<ProductoCatalogo>,
        categoria: String,
        presupuesto: RestriccionPresupuesto?,
        marca: String?,
        preferences: Set<String>,
        caracteristicasRequeridas: Set<String> = emptySet(),
        caracteristicasExcluidas: Set<String> = emptySet(),
        restriccionesTecnicas: List<RestriccionTecnica> = emptyList()
    ): List<ProductoClasificado> {
        val candidatos = productos.filter { producto ->
            producto.categoria == categoria &&
                (presupuesto == null || presupuesto.contiene(producto.precio)) &&
                (marca == null || producto.marca?.let { ProcesadorTexto.normalizar(it) == ProcesadorTexto.normalizar(marca) } == true)
        }.filter { producto ->
            evaluar(producto, caracteristicasRequeridas, caracteristicasExcluidas, restriccionesTecnicas).coincidencia == CoincidenciaRequisito.CONFIRMED
        }
        val masEconomico = candidatos.minOfOrNull { it.precio }
        return candidatos.map { producto ->
            val motivos = linkedMapOf<String, String>()
            val parcial = linkedSetOf<String>()
            preferences.forEach { preferencia ->
                if (preferencia == "economico") {
                    if (producto.precio == masEconomico) motivos[preferencia] = "Precio registrado: ${producto.precio} COP"
                } else {
                    val resultado = verificador.preferencia(producto, preferencia)
                    if (resultado.estado == EstadoCaracteristica.CONFIRMED && resultado.fragmento != null) {
                        motivos[preferencia] = resultado.fragmento
                    } else if (preferencia in setOf("bateria", "camara")) {
                        val dato = verificador.comprobar(producto, preferencia)
                        if (dato.estado == EstadoCaracteristica.CONFIRMED && dato.fragmento != null) {
                            parcial += preferencia
                            motivos[preferencia] = "${dato.fragmento} (no demuestra por sí sola la calidad o autonomía)"
                        }
                    }
                }
            }
            restriccionesTecnicas.filterNot { it.obligatoria }.forEach { restriccion ->
                val resultado = verificador.comprobar(producto, restriccion)
                if (resultado.estado == EstadoCaracteristica.CONFIRMED && resultado.fragmento != null) {
                    motivos[restriccion.caracteristica] = resultado.fragmento
                }
            }
            ProductoClasificado(producto, motivos.size, motivos.keys.toSet() - parcial, motivos, parcial)
        }.sortedWith(compareByDescending<ProductoClasificado> { it.puntuacion }.thenBy { it.producto.precio }.thenBy { it.producto.nombre })
    }

    /** Separa los requisitos desconocidos de los resultados confirmados para permitir su verificación. */
    fun evaluar(
        producto: ProductoCatalogo,
        caracteristicasRequeridas: Set<String> = emptySet(),
        caracteristicasExcluidas: Set<String> = emptySet(),
        restriccionesTecnicas: List<RestriccionTecnica> = emptyList()
    ): EvaluacionProducto {
        val requeridos = caracteristicasRequeridas.map { verificador.comprobar(producto, it) } +
            restriccionesTecnicas.filter { it.obligatoria }.map { verificador.comprobar(producto, it) }
        val excluidos = caracteristicasExcluidas.map { verificador.comprobar(producto, it) }
        val fallido = requeridos.any { it.estado == EstadoCaracteristica.NOT_PRESENT || it.estado == EstadoCaracteristica.NOT_MATCHING } ||
            excluidos.any { it.estado == EstadoCaracteristica.CONFIRMED }
        val desconocido = requeridos.any { it.estado == EstadoCaracteristica.NOT_DOCUMENTED || it.estado == EstadoCaracteristica.CONFLICTING } ||
            excluidos.any { it.estado == EstadoCaracteristica.NOT_DOCUMENTED || it.estado == EstadoCaracteristica.CONFLICTING }
        return EvaluacionProducto(producto, when {
            fallido -> CoincidenciaRequisito.FAILED
            desconocido -> CoincidenciaRequisito.UNKNOWN
            else -> CoincidenciaRequisito.CONFIRMED
        }, requeridos + excluidos)
    }
}
