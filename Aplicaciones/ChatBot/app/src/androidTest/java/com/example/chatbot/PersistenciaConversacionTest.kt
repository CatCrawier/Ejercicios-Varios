package com.example.chatbot

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.chatbot.datos.BaseDatosChatBot
import com.example.chatbot.datos.RepositorioChat
import com.example.chatbot.datos.EntidadConsulta
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersistenciaConversacionTest {
    @Test
    fun migracionDesdeDosConservaHistorialYCreaConversacionesIndependientes() {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val ayudante = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(contexto)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE consultas (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, preguntaUsuario TEXT NOT NULL, respuestaBot TEXT NOT NULL, categoria TEXT NOT NULL, fecha INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE productos (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nombre TEXT NOT NULL, categoria TEXT NOT NULL, descripcion TEXT NOT NULL, precio INTEGER NOT NULL, palabrasClave TEXT NOT NULL)")
                        db.execSQL("CREATE INDEX index_productos_categoria ON productos (categoria)")
                        db.execSQL("INSERT INTO consultas (preguntaUsuario, respuestaBot, categoria, fecha) VALUES ('Busco celular', '¿Cuál es tu presupuesto?', 'Celulares', 100)")
                        db.execSQL("INSERT INTO consultas (preguntaUsuario, respuestaBot, categoria, fecha) VALUES ('Hasta 900 mil', 'Estas son las opciones', 'Celulares', 200)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, versionAnterior: Int, versionNueva: Int) = Unit
                })
                .build()
        )
        try {
            val db = ayudante.writableDatabase
            BaseDatosChatBot.MIGRACION_2_3.migrate(db)

            db.query("SELECT COUNT(*) FROM consultas").use { cursor ->
                assertEquals(2, if (cursor.moveToFirst()) cursor.getInt(0) else 0)
            }
            db.query("SELECT COUNT(*) FROM conversaciones").use { cursor ->
                assertEquals(2, if (cursor.moveToFirst()) cursor.getInt(0) else 0)
            }
            db.query("SELECT COUNT(*) FROM turnos_conversacion WHERE consultaId IS NOT NULL").use { cursor ->
                assertEquals(2, if (cursor.moveToFirst()) cursor.getInt(0) else 0)
            }
        } finally {
            ayudante.close()
        }
    }

    @Test
    fun repositorioRestauraConversacionesYEliminaSoloHistorialAsociado() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val baseDatos = Room.inMemoryDatabaseBuilder(contexto, BaseDatosChatBot::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            val primero = repositorio.crearConversacion("first")
            val segundo = repositorio.crearConversacion("second")
            val consultaId = repositorio.registrarConsulta(
                EntidadConsulta(preguntaUsuario = "Busco celular", respuestaBot = "Opciones", categoria = "Celulares")
            )
            repositorio.guardarTurnoConversacion("first", "turn-1", "Busco celular", "Opciones", "Celulares", "Celulares", consultaId)
            repositorio.guardarTurnoConversacion("second", "turn-2", "Busco computador", "Presupuesto", "Computadores", "Computadores")

            val primerRestaurado = repositorio.cargarConversacion(primero.id)
            val segundoRestaurado = repositorio.cargarConversacion(segundo.id)
            assertEquals("Busco celular", primerRestaurado?.second?.single()?.textoUsuario)
            assertEquals("Busco computador", segundoRestaurado?.second?.single()?.textoUsuario)

            repositorio.guardarTurnoConversacion("first", "turn-1", "Quiero un celular", "Opciones", "Celulares", "Celulares", consultaId)
            assertEquals("Quiero un celular", repositorio.cargarConversacion("first")?.second?.single()?.textoUsuario)

            repositorio.eliminarConversacion(primero.id)
            assertNull(repositorio.cargarConversacion(primero.id))
            assertNotNull(repositorio.cargarConversacion(segundo.id))
            // The linked consultation was removed with its conversation; the other thread remains intact.
            assertEquals(0, repositorio.observarHistorial().first().size)
            assertEquals(setOf("second"), baseDatos.daoChatBot().listarConversaciones().map { it.id }.toSet())
        } finally {
            baseDatos.close()
        }
    }
}
