package com.example.chatbot

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.chatbot.datos.BaseDatosChatBot
import com.example.chatbot.datos.RepositorioChat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModeloVistaChatTest {
    @Test
    fun edicionEliminacionYAdministracionUsanEstadoGuardado() = runBlocking {
        val aplicacion = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val baseDatos = Room.inMemoryDatabaseBuilder(aplicacion, BaseDatosChatBot::class.java).build()
        val almacen = ViewModelStore()
        val propietario = object : ViewModelStoreOwner { override val viewModelStore: ViewModelStore = almacen }
        val fabrica = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(claseModelo: Class<T>): T = ModeloVistaChat(aplicacion, baseDatos) as T
        }
        try {
            val modelo = ViewModelProvider(propietario, fabrica)[ModeloVistaChat::class.java]
            withTimeout(15000) { modelo.estado.first { it.cargado } }
            modelo.enviar("Hola")
            val enviado = withTimeout(15000) { modelo.estado.first { !it.procesando && it.mensajes.any { mensaje -> mensaje.esUsuario } } }
            val original = enviado.mensajes.first { it.esUsuario }
            modelo.editar(original)
            modelo.enviar("Buenas tardes")
            val editado = withTimeout(15000) { modelo.estado.first { !it.procesando && it.mensajes.any { mensaje -> mensaje.esUsuario && mensaje.texto == "Buenas tardes" } } }
            assertTrue(editado.mensajes.none { it.esUsuario && it.texto == "Hola" })
            modelo.borrarTurno(original.turnoId)
            val eliminado = withTimeout(15000) { modelo.estado.first { !it.procesando && it.mensajes.none { mensaje -> mensaje.turnoId == original.turnoId } } }
            assertTrue(eliminado.mensajes.none { it.esUsuario })

            modelo.guardarFaq(null, "Garantía", "Pregunta de prueba", "Respuesta de prueba", "prueba")
            val creado = withTimeout(15000) { modelo.estado.first { !it.procesando && it.conocimiento.any { faq -> faq.pregunta.texto == "Pregunta de prueba" } } }
            val id = creado.conocimiento.first { it.pregunta.texto == "Pregunta de prueba" }.pregunta.id
            modelo.guardarFaq(id, "Garantía", "Pregunta editada", "Respuesta editada", "prueba")
            withTimeout(15000) { modelo.estado.first { !it.procesando && it.conocimiento.any { faq -> faq.pregunta.id == id && faq.pregunta.texto == "Pregunta editada" } } }
            modelo.eliminarFaq(id)
            withTimeout(15000) { modelo.estado.first { !it.procesando && it.conocimiento.none { faq -> faq.pregunta.id == id } } }
            Unit
        } finally { almacen.clear() }
    }

    @Test
    fun instantaneaInvalidaConservaHistorialSinInventarReferencias() = runBlocking {
        val aplicacion = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val baseDatos = Room.inMemoryDatabaseBuilder(aplicacion, BaseDatosChatBot::class.java).build()
        val repositorio = RepositorioChat(baseDatos.daoChatBot())
        repositorio.crearConversacion("corrupta")
        repositorio.guardarIntercambio("corrupta", "turno", "¿Cuál era el primero?", "Respuesta original", "Celulares", "Celulares", instantaneaContexto = "{invalido")
        val almacen = ViewModelStore()
        val propietario = object : ViewModelStoreOwner { override val viewModelStore: ViewModelStore = almacen }
        val fabrica = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(claseModelo: Class<T>): T = ModeloVistaChat(aplicacion, baseDatos) as T
        }
        try {
            val modelo = ViewModelProvider(propietario, fabrica)[ModeloVistaChat::class.java]
            val restaurado = withTimeout(15000) { modelo.estado.first { it.cargado } }
            assertTrue(restaurado.mensajes.any { it.texto == "¿Cuál era el primero?" })
            assertTrue(restaurado.mensajes.any { it.texto == "Respuesta original" })
            assertTrue(restaurado.mensajes.any { it.texto.contains("no pude restaurar el contexto") })
            assertTrue(restaurado.contexto.productosMostrados.isEmpty())
            assertEquals(null, restaurado.contexto.productoSeleccionado)
            modelo.enviar("¿Cuánto cuesta el primero?")
            val continuado = withTimeout(15000) { modelo.estado.first { !it.procesando && it.mensajes.any { mensaje -> mensaje.texto == "¿Cuánto cuesta el primero?" } } }
            assertTrue(continuado.contexto.productosMostrados.isEmpty())
            assertEquals("Respuesta original", repositorio.cargarConversacion("corrupta")!!.second.first().textoBot)
        } finally { almacen.clear() }
    }

    @Test
    fun conservaConversacionTrasRecrearPropietarioYEvitaEnviosDuplicados() = runBlocking {
        val aplicacion = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val baseDatos = Room.inMemoryDatabaseBuilder(aplicacion, BaseDatosChatBot::class.java).build()
        val almacen = ViewModelStore()
        val propietario = object : ViewModelStoreOwner { override val viewModelStore: ViewModelStore = almacen }
        val fabrica = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(claseModelo: Class<T>): T = ModeloVistaChat(aplicacion, baseDatos) as T
        }
        try {
            val original = ViewModelProvider(propietario, fabrica)[ModeloVistaChat::class.java]
            withTimeout(15000) { original.estado.first { it.cargado } }
            original.enviar("Hola")
            original.enviar("Hola")
            val enviado = withTimeout(15000) { original.estado.first { !it.procesando && it.mensajes.any { mensaje -> mensaje.esUsuario } } }
            assertEquals(1, enviado.mensajes.count { it.esUsuario })
            val propietarioRecreado = object : ViewModelStoreOwner { override val viewModelStore: ViewModelStore = almacen }
            val restaurado = ViewModelProvider(propietarioRecreado, fabrica)[ModeloVistaChat::class.java]
            assertSame(original, restaurado)
            assertEquals(enviado.contexto.conversacionId, restaurado.estado.value.contexto.conversacionId)
            assertEquals("Hola", restaurado.estado.value.mensajes.first { it.esUsuario }.texto)
        } finally { almacen.clear() }
    }
}
