package com.example.chatbotdowngrade.datos

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.dominio.TurnoConversacion
import com.example.chatbotdowngrade.dominio.EstadoEspecificacion
import com.example.chatbotdowngrade.dominio.EspecificacionTecnica
import com.example.chatbotdowngrade.pln.VocabularioCaracteristicas
import com.example.chatbotdowngrade.pln.NormalizadorUnidades
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class IntercambioPendiente(
    val turnoId: String,
    val textoUsuario: String,
    val textoBot: String,
    val categoria: String,
    val categoriaSeleccionada: String?,
    val consultaId: Long?,
    val instantaneaContexto: String
)

/** Adaptador de datos de la aplicación. La conversación usa registros del catálogo y Room conserva los datos. */
class RepositorioChat(private val dao: DaoChatBot) {
    fun observarBaseConocimiento(): Flow<List<PreguntaConRespuestas>> = dao.observarBaseConocimiento()

    fun observarConversaciones(): Flow<List<EntidadConversacion>> = dao.observarConversaciones()

    fun observarHistorial(): Flow<List<EntidadConsulta>> = dao.observarHistorial()

    fun observarProductos(): Flow<List<ProductoCatalogo>> = dao.observarProductosConEspecificaciones().map { productos ->
        productos.map { registro ->
            val producto = registro.producto
            ProductoCatalogo(
                id = producto.id,
                nombre = producto.nombre,
                categoria = producto.categoria,
                descripcion = producto.descripcion,
                precio = producto.precio,
                palabrasClave = producto.palabrasClave,
                marca = producto.marca,
                especificaciones = registro.especificaciones.map { ficha -> EspecificacionTecnica(
                    ficha.caracteristica, ficha.valorNumerico, ficha.valorBooleano, ficha.valorTexto, ficha.unidad,
                    runCatching { EstadoEspecificacion.valueOf(ficha.estado) }.getOrDefault(EstadoEspecificacion.UNKNOWN),
                    ficha.fuente, ficha.condicion, ficha.variante
                ) }
            )
        }
    }

    @Suppress("unused") // API de integración para administrar especificaciones del catálogo.
    suspend fun guardarEspecificacion(especificacion: EntidadEspecificacionProducto): Long {
        require(especificacion.caracteristica in VocabularioCaracteristicas.definiciones || especificacion.caracteristica == "ram_virtual")
        require(especificacion.estado in EstadoEspecificacion.entries.map { it.name })
        val unidadEsperada = if (especificacion.caracteristica == "ram_virtual") "GB" else VocabularioCaracteristicas.unidad(especificacion.caracteristica)
        val numerico = especificacion.valorNumerico?.let { requireNotNull(it.toBigDecimalOrNull()) { "El valor numérico no es válido." } }
        require(numerico == null || especificacion.valorBooleano == null) { "Una especificación no puede ser numérica y booleana a la vez." }
        require(especificacion.valorBooleano == null || unidadEsperada == null) { "Esta característica requiere un valor numérico." }
        if (numerico != null) {
            require(numerico.signum() > 0) { "El valor numérico debe ser positivo." }
            requireNotNull(unidadEsperada) { "Esta característica no admite valores numéricos." }
            val normalizado = especificacion.unidad?.let { NormalizadorUnidades.normalizar(numerico, it) }
            require(normalizado != null && normalizado.second.equals(unidadEsperada, ignoreCase = true)) { "La unidad no corresponde a la característica." }
        } else require(especificacion.unidad == null) { "La unidad requiere un valor numérico." }
        if (especificacion.estado == EstadoEspecificacion.UNKNOWN.name) {
            require(numerico == null && especificacion.valorBooleano == null) { "Un dato desconocido no puede tener un valor confirmado." }
        }
        if (especificacion.estado == EstadoEspecificacion.VERIFIED.name) {
            require(numerico != null || especificacion.valorBooleano != null || !especificacion.valorTexto.isNullOrBlank()) { "Una especificación verificada necesita un valor." }
            require(especificacion.fuente.isNotBlank()) { "Indica la fuente del dato verificado." }
        }
        return dao.guardarEspecificacion(especificacion)
    }

    /** Permite eliminar especificaciones desde los puntos de integración del catálogo. */
    @Suppress("unused")
    suspend fun eliminarEspecificacion(id: Long) = dao.eliminarEspecificacion(id)

    suspend fun cargarConversacionMasReciente(): Pair<EntidadConversacion, List<TurnoConversacion>>? {
        val conversacion = dao.listarConversaciones().firstOrNull() ?: return null
        val turnos = dao.cargarTurnos(conversacion.id).map {
            TurnoConversacion(it.turnoId, it.preguntaUsuario, it.respuestaBot, it.categoria, it.categoriaSeleccionada, it.orden, it.consultaId, it.contextoJson)
        }
        return conversacion to turnos
    }

    suspend fun cargarConversacion(conversacionId: String): Pair<EntidadConversacion, List<TurnoConversacion>>? {
        val conversacion = dao.buscarConversacion(conversacionId) ?: return null
        val turnos = dao.cargarTurnos(conversacion.id).map {
            TurnoConversacion(it.turnoId, it.preguntaUsuario, it.respuestaBot, it.categoria, it.categoriaSeleccionada, it.orden, it.consultaId, it.contextoJson)
        }
        return conversacion to turnos
    }

    suspend fun crearConversacion(id: String = UUID.randomUUID().toString(), titulo: String = "Nueva conversación"): EntidadConversacion {
        val ahora = System.currentTimeMillis()
        val conversacion = EntidadConversacion(id, titulo, ahora, ahora)
        dao.guardarConversacion(conversacion)
        return conversacion
    }

    @Suppress("unused") // API para guardar un turno individual.
    suspend fun guardarTurnoConversacion(
        conversacionId: String,
        turnoId: String,
        textoUsuario: String,
        textoBot: String,
        categoria: String,
        categoriaSeleccionada: String?,
        consultaId: Long? = null
    ) {
        dao.guardarTurnoSeguro(
            EntidadTurnoConversacion(
                conversacionId = conversacionId,
                turnoId = turnoId,
                preguntaUsuario = textoUsuario,
                respuestaBot = textoBot,
                categoria = categoria,
                categoriaSeleccionada = categoriaSeleccionada,
                orden = 0,
                consultaId = consultaId
            )
        )
    }

    /** Guarda juntos el turno visible y su entrada en el historial si la conversación todavía existe. */
    @Suppress("unused")
    suspend fun guardarIntercambio(
        conversacionId: String,
        turnoId: String,
        textoUsuario: String,
        textoBot: String,
        categoria: String,
        categoriaSeleccionada: String?,
        consultaId: Long? = null,
        instantaneaContexto: String? = null
    ): Long? = dao.guardarIntercambio(
        EntidadTurnoConversacion(
            conversacionId = conversacionId, turnoId = turnoId, preguntaUsuario = textoUsuario,
            respuestaBot = textoBot, categoria = categoria, categoriaSeleccionada = categoriaSeleccionada,
            orden = 0, consultaId = consultaId, contextoJson = instantaneaContexto
        )
    )

    suspend fun actualizarConversacionAtomica(
        conversacionId: String,
        turnos: List<IntercambioPendiente>,
        turnoPorEliminar: String? = null
    ): Map<String, Long> = dao.actualizarConversacionAtomica(
        conversacionId,
        turnos.map { turno -> EntidadTurnoConversacion(
            conversacionId = conversacionId, turnoId = turno.turnoId, preguntaUsuario = turno.textoUsuario,
            respuestaBot = turno.textoBot, categoria = turno.categoria, categoriaSeleccionada = turno.categoriaSeleccionada,
            orden = 0, consultaId = turno.consultaId, contextoJson = turno.instantaneaContexto
        ) },
        turnoPorEliminar
    )

    @Suppress("unused") // API para eliminar un turno individual de forma segura.
    suspend fun eliminarTurnoConversacion(conversacionId: String, turnoId: String) =
        dao.eliminarTurnoSeguro(conversacionId, turnoId)

    suspend fun eliminarConversacion(conversacionId: String) {
        dao.eliminarConversacionSegura(conversacionId)
    }

    @Suppress("unused") // API para registrar una consulta directamente.
    suspend fun registrarConsulta(consulta: EntidadConsulta): Long = dao.registrarConsulta(consulta)
    suspend fun vaciarHistorial() = dao.vaciarHistorialSeguro()
    suspend fun guardarFaq(id: Long?, categoria: String, pregunta: String, respuesta: String, palabrasClave: String) =
        dao.guardarFaq(id, categoria, pregunta, respuesta, palabrasClave)
    suspend fun eliminarPregunta(id: Long) = dao.eliminarPregunta(id)
}
