package com.example.chatbotdowngrade

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.chatbotdowngrade.conversacion.ContextoChat
import com.example.chatbotdowngrade.conversacion.InstantaneaContextoChat
import com.example.chatbotdowngrade.conversacion.GestorDialogo
import com.example.chatbotdowngrade.conversacion.PreguntaPendiente
import com.example.chatbotdowngrade.datos.BaseDatosChatBot
import com.example.chatbotdowngrade.datos.RepositorioChat
import com.example.chatbotdowngrade.datos.EntidadConsulta
import com.example.chatbotdowngrade.datos.EntidadConversacion
import com.example.chatbotdowngrade.datos.IntercambioPendiente
import com.example.chatbotdowngrade.datos.PreguntaConRespuestas
import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.dominio.TurnoConversacion
import com.example.chatbotdowngrade.dominio.EntradaConocimiento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

internal data class Mensaje(
    val turnoId: String,
    val esUsuario: Boolean,
    val texto: String,
    val consultaId: Long? = null,
    val categoriaSeleccionada: String? = null,
    val contexto: ContextoChat? = null
)

internal data class EstadoInterfazChat(
    val mensajes: List<Mensaje> = emptyList(),
    val contexto: ContextoChat = ContextoChat(),
    val categoria: String = "Celulares",
    val texto: String = "",
    val turnoEnEdicion: String? = null,
    val cargado: Boolean = false,
    val procesando: Boolean = false,
    val error: String? = null,
    val productos: List<ProductoCatalogo> = emptyList(),
    val conocimiento: List<PreguntaConRespuestas> = emptyList(),
    val historial: List<EntidadConsulta> = emptyList(),
    val conversaciones: List<EntidadConversacion> = emptyList()
)

/** Administra la base de datos y las operaciones secuenciales del chat al recrear la actividad. */
internal class ModeloVistaChat @JvmOverloads constructor(
    application: Application,
    private val baseDatos: BaseDatosChatBot = Room.databaseBuilder(application, BaseDatosChatBot::class.java, "tecnopunto.db")
        .addMigrations(BaseDatosChatBot.MIGRACION_1_2, BaseDatosChatBot.MIGRACION_2_3, BaseDatosChatBot.MIGRACION_3_4, BaseDatosChatBot.MIGRACION_4_5)
        .build()
) : AndroidViewModel(application) {
    private val repositorio = RepositorioChat(baseDatos.daoChatBot())
    private val dialogo = GestorDialogo()
    private val operaciones = Mutex()
    private val estadoMutable = MutableStateFlow(EstadoInterfazChat())
    val estado = estadoMutable.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                baseDatos.daoChatBot().cargarPreguntasIniciales()
                val productos = repositorio.observarProductos().first()
                val conocimiento = repositorio.observarBaseConocimiento().first()
                val restaurado = repositorio.cargarConversacionMasReciente()
                val conversacion = restaurado?.first ?: repositorio.crearConversacion()
                val turnos = restaurado?.second.orEmpty()
                val cargado = withContext(Dispatchers.Default) { restaurar(conversacion.id, turnos) }
                estadoMutable.update { it.copy(contexto = cargado.first, mensajes = cargado.second, categoria = turnos.lastOrNull()?.categoriaSeleccionada ?: "Celulares", productos = productos, conocimiento = conocimiento, cargado = true) }
                combine(repositorio.observarProductos(), repositorio.observarBaseConocimiento(), repositorio.observarHistorial(), repositorio.observarConversaciones()) {
                    productosActuales, conocimientoActual, historial, conversaciones ->
                    estadoMutable.update { it.copy(productos = productosActuales, conocimiento = conocimientoActual, historial = historial, conversaciones = conversaciones) }
                }.collect { }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                estadoMutable.update { it.copy(error = "No se pudieron cargar los datos: ${error.localizedMessage}") }
            }
        }
    }

    fun texto(valor: String) = estadoMutable.update { if (it.procesando) it else it.copy(texto = valor) }
    fun editar(mensaje: Mensaje) = estadoMutable.update { if (it.procesando) it else it.copy(turnoEnEdicion = mensaje.turnoId, texto = mensaje.texto) }
    fun cancelarEdicion() = estadoMutable.update { if (it.procesando) it else it.copy(turnoEnEdicion = null, texto = "") }
    fun cerrarError() = estadoMutable.update { it.copy(error = null) }

    fun categoria(valor: String) = estadoMutable.update { actual ->
        if (actual.categoria == valor || actual.procesando) actual else actual.copy(categoria = valor, contexto = actual.contexto.copy(
            categoria = valor.takeIf { it in setOf("Celulares", "Computadores", "Accesorios") },
            presupuesto = null, marca = null, marcasSolicitadas = emptySet(), marcasExcluidas = emptySet(),
            prioridades = emptySet(), caracteristicasRequeridas = emptySet(), caracteristicasExcluidas = emptySet(), restriccionesTecnicas = emptyList(),
            productosMostrados = emptyList(), productoSeleccionado = null, preguntaPendiente = PreguntaPendiente.NONE, solicitudPendiente = null
        ))
    }

    fun enviar(texto: String) {
        val contenido = texto.trim()
        if (contenido.isEmpty()) return
        operacion {
            val actual = estado.value
            val turnos = turnos(actual.mensajes)
            val editado = turnos.indexOfFirst { it.first.turnoId == actual.turnoEnEdicion }
            if (editado >= 0) {
                val actualizado = withContext(Dispatchers.Default) {
                    recalcular(actual, turnos, editado, reemplazo = contenido)
                }
                val ids = persistir(actual.contexto.conversacionId, actualizado.actualizaciones)
                estadoMutable.update { it.copy(contexto = actualizado.contexto, mensajes = conIdentificadores(actualizado.mensajes, ids), texto = "", turnoEnEdicion = null) }
            } else {
                val resultado = withContext(Dispatchers.Default) {
                    dialogo.responder(contenido, actual.contexto, actual.productos, entradas(actual.conocimiento), actual.categoria)
                }
                val id = UUID.randomUUID().toString()
                val usuario = Mensaje(id, true, contenido, categoriaSeleccionada = actual.categoria)
                val actualizacion = ActualizacionTurno(usuario, resultado.texto, resultado.categoria, resultado.contexto)
                val ids = persistir(actual.contexto.conversacionId, listOf(actualizacion))
                estadoMutable.update { it.copy(contexto = resultado.contexto, mensajes = it.mensajes + usuario.copy(consultaId = ids[id]) + Mensaje(id, false, resultado.texto, contexto = resultado.contexto), texto = "", turnoEnEdicion = null) }
            }
        }
    }

    fun borrarTurno(id: String) = operacion {
        val actual = estado.value
        val todos = turnos(actual.mensajes)
        val posicion = todos.indexOfFirst { it.first.turnoId == id }
        if (posicion < 0) return@operacion
        val restantes = todos.filterNot { it.first.turnoId == id }
        val actualizado = withContext(Dispatchers.Default) { recalcular(actual, restantes, posicion, eliminado = id) }
        val ids = persistir(actual.contexto.conversacionId, actualizado.actualizaciones, id)
        estadoMutable.update { it.copy(contexto = actualizado.contexto, mensajes = conIdentificadores(actualizado.mensajes, ids), texto = if (it.turnoEnEdicion == id) "" else it.texto, turnoEnEdicion = it.turnoEnEdicion?.takeUnless { edicion -> edicion == id }) }
    }

    fun nuevaConversacion() = operacion {
        val id = UUID.randomUUID().toString()
        repositorio.crearConversacion(id)
        estadoMutable.update { it.copy(contexto = ContextoChat(conversacionId = id), categoria = "Celulares", mensajes = listOf(bienvenida(id)), texto = "", turnoEnEdicion = null) }
    }

    fun abrirConversacion(id: String) = operacion {
        if (id == estado.value.contexto.conversacionId) return@operacion
        val guardado = repositorio.cargarConversacion(id) ?: return@operacion
        val restaurado = withContext(Dispatchers.Default) { restaurar(id, guardado.second) }
        estadoMutable.update { it.copy(contexto = restaurado.first, mensajes = restaurado.second, categoria = guardado.second.lastOrNull()?.categoriaSeleccionada ?: "Celulares", texto = "", turnoEnEdicion = null) }
    }

    fun borrarConversacion(id: String) = operacion {
        val activo = id == estado.value.contexto.conversacionId
        repositorio.eliminarConversacion(id)
        if (activo) {
            val idNuevo = UUID.randomUUID().toString()
            repositorio.crearConversacion(idNuevo)
            estadoMutable.update { it.copy(contexto = ContextoChat(conversacionId = idNuevo), categoria = "Celulares", mensajes = listOf(bienvenida(idNuevo)), texto = "", turnoEnEdicion = null) }
        }
    }

    fun vaciarHistorial() = operacion { repositorio.vaciarHistorial() }
    fun guardarFaq(id: Long?, categoria: String, pregunta: String, respuesta: String, claves: String) = operacion {
        repositorio.guardarFaq(id, categoria, pregunta, respuesta, claves)
    }
    fun eliminarFaq(id: Long) = operacion { repositorio.eliminarPregunta(id) }

    private fun operacion(bloque: suspend () -> Unit) {
        while (true) {
            val actual = estadoMutable.value
            if (!actual.cargado || actual.procesando) return
            if (estadoMutable.compareAndSet(actual, actual.copy(procesando = true))) break
        }
        viewModelScope.launch {
            operaciones.withLock {
                try { bloque() } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    estadoMutable.update { it.copy(error = "No se pudo completar la operación: ${error.localizedMessage}") }
                } finally { estadoMutable.update { it.copy(procesando = false) } }
            }
        }
    }

    private data class ActualizacionTurno(val usuario: Mensaje, val respuesta: String, val categoria: String, val contexto: ContextoChat)
    private data class Recalculado(val contexto: ContextoChat, val actualizaciones: List<ActualizacionTurno>, val mensajes: List<Mensaje>)

    private fun recalcular(estadoActual: EstadoInterfazChat, turnos: List<Pair<Mensaje, Mensaje?>>, posicion: Int, reemplazo: String? = null, eliminado: String? = null): Recalculado {
        val prefijo = turnos.take(posicion)
        var contexto = if (prefijo.isEmpty()) ContextoChat(conversacionId = estadoActual.contexto.conversacionId)
        else requireNotNull(prefijo.last().second?.contexto) {
            "No se puede recalcular esta parte de la conversación porque falta su contexto guardado."
        }
        val mensajes = estadoActual.mensajes.filterNot { it.turnoId == eliminado }.toMutableList()
        val actualizaciones = mutableListOf<ActualizacionTurno>()
        turnos.drop(posicion).forEachIndexed { indice, (usuario, _) ->
            val actual = if (indice == 0 && reemplazo != null) usuario.copy(texto = reemplazo, categoriaSeleccionada = estadoActual.categoria) else usuario
            val resultado = dialogo.responder(actual.texto, contexto, estadoActual.productos, entradas(estadoActual.conocimiento), actual.categoriaSeleccionada)
            contexto = resultado.contexto
            val indiceUsuario = mensajes.indexOfFirst { it.turnoId == actual.turnoId && it.esUsuario }
            val indiceBot = mensajes.indexOfFirst { it.turnoId == actual.turnoId && !it.esUsuario }
            if (indiceUsuario >= 0) mensajes[indiceUsuario] = actual
            if (indiceBot >= 0) mensajes[indiceBot] = mensajes[indiceBot].copy(texto = resultado.texto, contexto = resultado.contexto)
            actualizaciones += ActualizacionTurno(actual, resultado.texto, resultado.categoria, resultado.contexto)
        }
        return Recalculado(contexto, actualizaciones, mensajes)
    }

    private suspend fun persistir(conversacionId: String, actualizaciones: List<ActualizacionTurno>, eliminado: String? = null): Map<String, Long> =
        repositorio.actualizarConversacionAtomica(conversacionId, actualizaciones.map {
            IntercambioPendiente(it.usuario.turnoId, it.usuario.texto, it.respuesta, it.categoria, it.usuario.categoriaSeleccionada,
                it.usuario.consultaId, InstantaneaContextoChat.codificar(it.contexto))
        }, eliminado)

    private fun restaurar(id: String, turnos: List<TurnoConversacion>): Pair<ContextoChat, List<Mensaje>> {
        val restaurado = turnos.lastOrNull()?.instantaneaContexto?.let(InstantaneaContextoChat::decodificar)?.takeIf { it.conversacionId == id }
        val contexto = restaurado ?: ContextoChat(conversacionId = id)
        val mensajesOriginales = turnos.flatMap { turno -> listOf(
            Mensaje(turno.turnoId, true, turno.textoUsuario, turno.consultaId, turno.categoriaSeleccionada),
            Mensaje(turno.turnoId, false, turno.textoBot, contexto = InstantaneaContextoChat.decodificar(turno.instantaneaContexto))
        ) }.ifEmpty { listOf(bienvenida(id)) }
        val mensajes = if (turnos.isNotEmpty() && restaurado == null) mensajesOriginales + Mensaje(
            "aviso-contexto-$id", false,
            "Conservé los mensajes, pero no pude restaurar el contexto de esta conversación. Para continuar, indica de nuevo el producto o los requisitos que quieres consultar."
        ) else mensajesOriginales
        return contexto to mensajes
    }

    private fun turnos(mensajes: List<Mensaje>): List<Pair<Mensaje, Mensaje?>> = mensajes.filter { it.esUsuario }
        .map { usuario -> usuario to mensajes.firstOrNull { !it.esUsuario && it.turnoId == usuario.turnoId } }
    private fun conIdentificadores(mensajes: List<Mensaje>, ids: Map<String, Long>): List<Mensaje> = mensajes.map { mensaje ->
        if (mensaje.esUsuario && mensaje.turnoId in ids) mensaje.copy(consultaId = ids[mensaje.turnoId]) else mensaje
    }
    private fun entradas(conocimiento: List<PreguntaConRespuestas>) = conocimiento.mapNotNull { elemento ->
        elemento.respuestas.firstOrNull()?.let { EntradaConocimiento(elemento.pregunta.categoria, elemento.pregunta.texto, it.texto, elemento.pregunta.palabrasClave) }
    }
    private fun bienvenida(id: String) = Mensaje("bienvenida-$id", false, "¡Hola! Soy TecnoBot, tu asesor de tecnología. ¿Qué estás buscando hoy?")

    override fun onCleared() { baseDatos.close() }
}
