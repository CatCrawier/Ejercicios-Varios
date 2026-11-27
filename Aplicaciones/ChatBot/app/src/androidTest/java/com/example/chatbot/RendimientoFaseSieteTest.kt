package com.example.chatbot

import android.app.Application
import android.util.Log
import androidx.room.Room
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.datos.BaseDatosChatBot
import com.example.chatbot.dominio.ProductoCatalogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RendimientoFaseSieteTest {
    @Test fun mideProcesamientoLocalEnEmulador() {
        val catalogo = listOf(ProductoCatalogo(1, "Prisma", "Celulares", "8 GB de RAM. NFC incluido.", 500000, ""))
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = catalogo, productoSeleccionado = catalogo.single())
        val gestor = GestorDialogo()
        repeat(10) { gestor.responder("¿Cuánto cuesta y tiene NFC?", contexto, catalogo, emptyList()) }
        val tiempos = (1..100).map {
            val iniciado = System.nanoTime()
            gestor.responder("¿Cuánto cuesta y tiene NFC?", contexto, catalogo, emptyList())
            System.nanoTime() - iniciado
        }.sorted()
        val linea = "consultas=100 catalogo=1 media_ms=${tiempos.average() / 1e6} mediana_ms=${tiempos[tiempos.size / 2] / 1e6} p95_ms=${tiempos[tiempos.size * 95 / 100] / 1e6}"
        Log.i("TecnoBotBench", linea)
        println("TECNOBOT_PERFORMANCE|$linea")
    }

    @Test fun hiloPrincipalFuncionaMientrasSeProcesaMensaje() = runBlocking {
        val aplicacion = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val baseDatos = Room.inMemoryDatabaseBuilder(aplicacion, BaseDatosChatBot::class.java).build()
        val almacen = ViewModelStore()
        val propietario = object : ViewModelStoreOwner { override val viewModelStore: ViewModelStore = almacen }
        val fabrica = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(claseModelo: Class<T>): T = ModeloVistaChat(aplicacion, baseDatos) as T
        }
        val modelo = ViewModelProvider(propietario, fabrica)[ModeloVistaChat::class.java]
        try {
            withTimeout(15000) { modelo.estado.first { it.cargado } }
            withContext(Dispatchers.Main) {
                modelo.enviar("¿Cuánto cuesta y tiene NFC?")
                assertTrue(modelo.estado.value.procesando)
            }
            val inicio = System.nanoTime()
            withTimeout(5000) { withContext(Dispatchers.Main) { Unit } }
            val transcurrido = (System.nanoTime() - inicio) / 1e6
            Log.i("TecnoBotBench", "main_thread_marker_ms=$transcurrido")
            withTimeout(15000) { modelo.estado.first { !it.procesando } }
            Unit
        } finally { almacen.clear() }
    }
}
