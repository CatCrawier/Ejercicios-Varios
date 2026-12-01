package com.example.chatbotdowngrade.dominio

enum class EstadoEspecificacion { VERIFIED, UNKNOWN, CONDITIONAL }

data class EspecificacionTecnica(
    val caracteristica: String,
    val valorNumerico: String? = null,
    val valorBooleano: Boolean? = null,
    val valorTexto: String? = null,
    val unidad: String? = null,
    val estado: EstadoEspecificacion = EstadoEspecificacion.UNKNOWN,
    val fuente: String = "",
    val condicion: String? = null,
    val variante: String? = null
)

data class ProductoCatalogo(
    val id: Long,
    val nombre: String,
    val categoria: String,
    val descripcion: String,
    val precio: Long,
    val palabrasClave: String,
    val marca: String? = null,
    val especificaciones: List<EspecificacionTecnica> = emptyList()
)

data class EntradaConocimiento(
    val categoria: String,
    val pregunta: String,
    val respuesta: String,
    val palabrasClave: String
)

data class IntercambioConversacion(
    val textoUsuario: String,
    val textoBot: String,
    val categoriaSeleccionada: String? = null,
    val turnoId: String? = null
)

data class TurnoConversacion(
    val turnoId: String,
    val textoUsuario: String,
    val textoBot: String,
    val categoria: String,
    val categoriaSeleccionada: String?,
    val orden: Long,
    val consultaId: Long? = null,
    val instantaneaContexto: String? = null
)

data class ProductoClasificado(
    val producto: ProductoCatalogo,
    val puntuacion: Int,
    val preferenciasCoincidentes: Set<String>,
    val evidencia: Map<String, String> = emptyMap(),
    val preferenciasParciales: Set<String> = emptySet()
)
