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
import com.example.chatbot.datos.EntidadProducto
import com.example.chatbot.datos.EntidadEspecificacionProducto
import com.example.chatbot.datos.IntercambioPendiente
import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.InstantaneaContextoChat
import com.example.chatbot.conversacion.PreguntaPendiente
import com.example.chatbot.conversacion.SolicitudPendiente
import com.example.chatbot.conversacion.AccionPendiente
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.RestriccionPresupuesto
import com.example.chatbot.pln.OperadorComparacion
import com.example.chatbot.pln.TipoIntencion
import com.example.chatbot.pln.RestriccionTecnica
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ConsistenciaConversacionTest {
    @Test
    fun migracionDesdeCuatroConservaProductosYConversaciones() {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val ayudante = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(contexto).name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE productos (id INTEGER PRIMARY KEY NOT NULL, nombre TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE conversaciones (id TEXT PRIMARY KEY NOT NULL, titulo TEXT NOT NULL)")
                        db.execSQL("INSERT INTO productos VALUES (1, 'Equipo previo')")
                        db.execSQL("INSERT INTO conversaciones VALUES ('hilo', 'Conversación previa')")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, versionAnterior: Int, versionNueva: Int) = Unit
                }).build()
        )
        try {
            val db = ayudante.writableDatabase
            BaseDatosChatBot.MIGRACION_4_5.migrate(db)
            db.query("SELECT nombre FROM productos WHERE id = 1").use { assertTrue(it.moveToFirst()); assertEquals("Equipo previo", it.getString(0)) }
            db.query("SELECT titulo FROM conversaciones WHERE id = 'hilo'").use { assertTrue(it.moveToFirst()); assertEquals("Conversación previa", it.getString(0)) }
            db.query("SELECT COUNT(*) FROM especificaciones_producto").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
        } finally { ayudante.close() }
    }

    @Test
    fun especificacionesEstructuradasSeCarganYGuardanEnInstantaneas() = runBlocking {
        conBaseDatos { baseDatos ->
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            baseDatos.daoChatBot().insertarProducto(EntidadProducto("Equipo", "Celulares", "", 500000, "", 51))
            repositorio.guardarEspecificacion(EntidadEspecificacionProducto(productoId = 51, caracteristica = "ram",
                valorNumerico = "8", unidad = "GB", estado = "VERIFIED", fuente = "Ficha técnica"))
            repositorio.guardarEspecificacion(EntidadEspecificacionProducto(productoId = 51, caracteristica = "ram_virtual",
                valorNumerico = "8", unidad = "GB", estado = "VERIFIED", fuente = "Ficha técnica"))
            val producto = repositorio.observarProductos().first().single { it.id == 51L }
            assertEquals(setOf("ram", "ram_virtual"), producto.especificaciones.map { it.caracteristica }.toSet())
            val contexto = ContextoChat(conversacionId = "specs", productosMostrados = listOf(producto), productoSeleccionado = producto)
            assertEquals(contexto, InstantaneaContextoChat.decodificar(InstantaneaContextoChat.codificar(contexto)))
        }
    }

    @Test
    fun validacionYCascadaDeEspecificacionesConservanIntegridad() = runBlocking {
        conBaseDatos { baseDatos ->
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            baseDatos.daoChatBot().insertarProducto(EntidadProducto("Equipo", "Celulares", "", 500000, "", 52))
            val valido = EntidadEspecificacionProducto(productoId = 52, caracteristica = "ram", valorNumerico = "8", unidad = "GB", estado = "VERIFIED", fuente = "Ficha")
            val invalido = listOf(
                valido.copy(valorNumerico = "-8"), valido.copy(valorNumerico = "0"), valido.copy(valorNumerico = "texto"),
                valido.copy(unidad = "mAh"), valido.copy(valorBooleano = true), valido.copy(fuente = ""),
                valido.copy(estado = "UNKNOWN"), valido.copy(caracteristica = "nfc")
            )
            invalido.forEach { candidato -> assertTrue("Debe rechazarse $candidato", runCatching { repositorio.guardarEspecificacion(candidato) }.isFailure) }
            repositorio.guardarEspecificacion(valido)
            assertEquals(1, repositorio.observarProductos().first().single { it.id == 52L }.especificaciones.size)
            baseDatos.openHelper.writableDatabase.execSQL("DELETE FROM productos WHERE id = 52")
            baseDatos.openHelper.readableDatabase.query("SELECT COUNT(*) FROM especificaciones_producto WHERE productoId = 52").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }

    @Test
    fun instantaneaConservaAccionParaCorregirReferencia() {
        val productos = listOf(
            ProductoCatalogo(1, "Primero", "Celulares", "8 GB de RAM", 500000, ""),
            ProductoCatalogo(2, "Segundo", "Celulares", "16 GB de RAM", 700000, "")
        )
        val gestor = GestorDialogo()
        val inicial = ContextoChat(conversacionId = "repair", categoria = "Celulares", productosMostrados = productos)
        val primero = gestor.responder("¿Cuánto cuesta el segundo?", inicial, productos, emptyList())
        val restaurado = InstantaneaContextoChat.decodificar(InstantaneaContextoChat.codificar(primero.contexto))!!
        val corregido = gestor.responder("No, me refería al primero", restaurado, productos, emptyList())
        assertTrue(corregido.texto, corregido.texto.contains("500.000") && corregido.texto.contains("Primero"))
    }

    @Test
    fun instantaneasConservanAccionesPendientesYLeenVersionUno() {
        val pendiente = SolicitudPendiente(
            TipoIntencion.PRODUCT_PRICE, "¿Cuánto cuesta?", emptySet(), listOf(
                AccionPendiente(TipoIntencion.PRODUCT_PRICE, "¿Cuánto cuesta?"),
                AccionPendiente(TipoIntencion.PRODUCT_DETAILS, "¿Cuánta RAM tiene?", setOf("ram"))
            )
        )
        val productos = listOf(
            ProductoCatalogo(1, "Primero", "Celulares", "8 GB de RAM", 500000, ""),
            ProductoCatalogo(2, "Segundo", "Celulares", "16 GB de RAM", 700000, "")
        )
        val contexto = ContextoChat(conversacionId = "pending", categoria = "Celulares", productosMostrados = productos,
            preguntaPendiente = PreguntaPendiente.ASK_PRODUCT, solicitudPendiente = pendiente)
        val decodificado = InstantaneaContextoChat.decodificar(InstantaneaContextoChat.codificar(contexto))!!
        assertEquals(contexto, decodificado)
        val respuesta = GestorDialogo().responder("El segundo", decodificado, productos, emptyList())
        assertTrue(respuesta.texto, respuesta.texto.contains("700.000") && respuesta.texto.contains("16 GB"))
        val anterior = org.json.JSONObject(InstantaneaContextoChat.codificar(contexto)).apply {
            put("version", 1)
            getJSONObject("pendingRequest").remove("actions")
        }
        val restaurado = InstantaneaContextoChat.decodificar(anterior.toString())!!
        assertEquals(pendiente.intencion, restaurado.solicitudPendiente?.intencion)
        assertEquals(1, restaurado.solicitudPendiente?.accionesEfectivas()?.size)
    }

    @Test
    fun instantaneaConservaParametrosYLeeVersionesAnteriores() {
        val restriccion = com.example.chatbot.pln.RestriccionTecnica(
            "ram", java.math.BigDecimal("16"), "GB", com.example.chatbot.pln.OperadorComparacion.GREATER_OR_EQUAL, true)
        val accion = AccionPendiente(TipoIntencion.PRODUCT_DETAILS, "texto original", setOf("ram"), listOf(restriccion),
            consultaCantidad = true, tieneParametrosEstructurados = true)
        val contexto = ContextoChat(conversacionId = "parameters", preguntaPendiente = PreguntaPendiente.ASK_PRODUCT,
            solicitudPendiente = SolicitudPendiente(TipoIntencion.PRODUCT_DETAILS, "texto original", setOf("ram"), listOf(accion)),
            ultimasAccionesProducto = listOf(accion))
        val codificado = InstantaneaContextoChat.codificar(contexto)
        assertEquals(contexto, InstantaneaContextoChat.decodificar(codificado))
        for (version in 1..4) {
            val anterior = org.json.JSONObject(codificado).apply {
                put("version", version)
                getJSONObject("pendingRequest").getJSONArray("actions").getJSONObject(0).apply {
                    remove("constraints"); remove("hasStructuredParameters"); remove("quantityQuery")
                }
            }
            val restaurado = InstantaneaContextoChat.decodificar(anterior.toString())!!
            assertTrue("La versión $version debe conservar la solicitud", restaurado.solicitudPendiente != null)
            assertEquals(false, restaurado.solicitudPendiente!!.acciones.single().tieneParametrosEstructurados)
        }
    }

    @Test
    fun roomAbreBaseDeVersionTresSinPerderConversacionesNiHistorial() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val nombre = "migration-${UUID.randomUUID()}.db"
        val ayudante = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(contexto).name(nombre)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE preguntas (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoria TEXT NOT NULL, texto TEXT NOT NULL, palabrasClave TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE respuestas (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, preguntaId INTEGER NOT NULL, texto TEXT NOT NULL, FOREIGN KEY(preguntaId) REFERENCES preguntas(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX index_respuestas_preguntaId ON respuestas (preguntaId)")
                        db.execSQL("INSERT INTO preguntas VALUES (1, 'Productos', '¿Qué significa NFC?', 'nfc')")
                        db.execSQL("INSERT INTO respuestas VALUES (1, 1, 'Respuesta personalizada')")
                        db.execSQL("CREATE TABLE consultas (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, preguntaUsuario TEXT NOT NULL, respuestaBot TEXT NOT NULL, categoria TEXT NOT NULL, fecha INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE productos (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nombre TEXT NOT NULL, categoria TEXT NOT NULL, descripcion TEXT NOT NULL, precio INTEGER NOT NULL, palabrasClave TEXT NOT NULL, marca TEXT)")
                        db.execSQL("CREATE INDEX index_productos_categoria ON productos (categoria)")
                        db.execSQL("CREATE TABLE conversaciones (id TEXT NOT NULL PRIMARY KEY, titulo TEXT NOT NULL, creada INTEGER NOT NULL, actualizada INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE turnos_conversacion (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, conversacionId TEXT NOT NULL, turnoId TEXT NOT NULL, preguntaUsuario TEXT NOT NULL, respuestaBot TEXT NOT NULL, categoria TEXT NOT NULL, categoriaSeleccionada TEXT, orden INTEGER NOT NULL, consultaId INTEGER, fecha INTEGER NOT NULL, FOREIGN KEY(conversacionId) REFERENCES conversaciones(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX index_turnos_conversacion_conversacionId ON turnos_conversacion (conversacionId)")
                        db.execSQL("CREATE UNIQUE INDEX index_turnos_conversacion_conversacionId_turnoId ON turnos_conversacion (conversacionId, turnoId)")
                        db.execSQL("INSERT INTO conversaciones VALUES ('thread', 'Consulta previa', 100, 100)")
                        db.execSQL("INSERT INTO consultas VALUES (1, 'Pregunta previa', 'Respuesta previa', 'Celulares', 100)")
                        db.execSQL("INSERT INTO turnos_conversacion VALUES (1, 'thread', 'turn', 'Pregunta previa', 'Respuesta previa', 'Celulares', 'Celulares', 0, 1, 100)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, versionAnterior: Int, versionNueva: Int) = Unit
                }).build()
        )
        try {
            ayudante.writableDatabase
            ayudante.close()
            val baseDatos = Room.databaseBuilder(contexto, BaseDatosChatBot::class.java, nombre)
                .addMigrations(BaseDatosChatBot.MIGRACION_3_4, BaseDatosChatBot.MIGRACION_4_5).build()
            try {
                val repositorio = RepositorioChat(baseDatos.daoChatBot())
                val turno = repositorio.cargarConversacion("thread")!!.second.single()
                assertEquals("Pregunta previa", turno.textoUsuario)
                assertEquals("Respuesta previa", turno.textoBot)
                assertEquals(1L, turno.consultaId)
                assertNull(turno.instantaneaContexto)
                assertEquals("Pregunta previa", repositorio.observarHistorial().first().single().preguntaUsuario)
                val faqs = baseDatos.daoChatBot().observarBaseConocimiento().first()
                assertEquals(7, faqs.size)
                val nfc = faqs.filter { it.pregunta.texto.contains("NFC") }
                assertEquals(1, nfc.size)
                assertEquals("Respuesta personalizada", nfc.single().respuestas.single().texto)
            } finally { baseDatos.close() }
        } finally {
            ayudante.close()
            contexto.deleteDatabase(nombre)
        }
    }

    @Test
    fun eliminarYRecalcularTurnoGuardaSuInstantanea() = runBlocking {
        conBaseDatos { baseDatos ->
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            repositorio.crearConversacion("thread")
            repositorio.guardarIntercambio("thread", "one", "Uno", "Respuesta uno", "Celulares", null)
            repositorio.guardarIntercambio("thread", "two", "Dos", "Respuesta dos", "Celulares", null)
            repositorio.guardarIntercambio("thread", "three", "Tres", "Respuesta antigua", "Celulares", null)
            val actualizado = ContextoChat(conversacionId = "thread", cantidadTurnos = 2, respuestaAnterior = "Respuesta nueva")
            repositorio.actualizarConversacionAtomica("thread", listOf(
                IntercambioPendiente("three", "Tres", "Respuesta nueva", "Celulares", null, null, InstantaneaContextoChat.codificar(actualizado))
            ), "two")
            val turnos = repositorio.cargarConversacion("thread")!!.second
            assertEquals(listOf("one", "three"), turnos.map { it.turnoId })
            assertEquals("Respuesta nueva", turnos.last().textoBot)
            assertEquals(actualizado, InstantaneaContextoChat.decodificar(turnos.last().instantaneaContexto))
            assertEquals(2, repositorio.observarHistorial().first().size)
        }
    }

    @Test
    fun migracionDesdeTresConservaTurnosExistentes() {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val ayudante = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(contexto).name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE turnos_conversacion (id INTEGER PRIMARY KEY, preguntaUsuario TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE preguntas (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoria TEXT NOT NULL, texto TEXT NOT NULL, palabrasClave TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE respuestas (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, preguntaId INTEGER NOT NULL, texto TEXT NOT NULL)")
                        db.execSQL("INSERT INTO turnos_conversacion VALUES (1, 'Consulta anterior')")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, versionAnterior: Int, versionNueva: Int) = Unit
                }).build()
        )
        try {
            val db = ayudante.writableDatabase
            BaseDatosChatBot.MIGRACION_3_4.migrate(db)
            db.query("SELECT preguntaUsuario, contextoJson FROM turnos_conversacion WHERE id = 1").use {
                it.moveToFirst()
                assertEquals("Consulta anterior", it.getString(0))
                assertEquals(true, it.isNull(1))
            }
        } finally { ayudante.close() }
    }

    @Test
    fun baseNuevaInicializaConceptosUnaVezYPermiteEditarlos() = runBlocking {
        conBaseDatos { baseDatos ->
            val dao = baseDatos.daoChatBot()
            dao.cargarPreguntasIniciales()
            val antes = dao.observarBaseConocimiento().first()
            assertTrue(antes.any { it.pregunta.texto == "¿Qué es NFC?" })
            assertTrue(antes.any { it.pregunta.texto == "¿Qué es la RAM?" })
            dao.cargarPreguntasIniciales()
            assertEquals(antes.size, dao.observarBaseConocimiento().first().size)
            val nfc = antes.single { it.pregunta.texto == "¿Qué es NFC?" }
            dao.eliminarPregunta(nfc.pregunta.id)
            dao.cargarPreguntasIniciales()
            assertTrue(dao.observarBaseConocimiento().first().none { it.pregunta.texto == "¿Qué es NFC?" })
        }
    }

    @Test
    fun instantaneasRestauranProductosYPreguntaTrasCambiarCatalogo() = runBlocking {
        conBaseDatos { baseDatos ->
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            repositorio.crearConversacion("thread")
            val primero = ProductoCatalogo(10, "Primero", "Celulares", "8 GB de RAM", 800000, "", "Marca")
            val segundo = ProductoCatalogo(11, "Segundo", "Celulares", "16 GB de RAM", 900000, "", null)
            baseDatos.daoChatBot().insertarProducto(EntidadProducto("Primero", "Celulares", "8 GB de RAM", 800000, "", 10, "Marca"))
            baseDatos.daoChatBot().insertarProducto(EntidadProducto("Segundo", "Celulares", "16 GB de RAM", 900000, "", 11))
            val original = ContextoChat(
                conversacionId = "thread", cantidadTurnos = 2, categoria = "Celulares",
                presupuesto = RestriccionPresupuesto(maximo = 1000000), prioridades = setOf("bateria"),
                caracteristicasRequeridas = setOf("nfc"), marcasExcluidas = setOf("Samsung"),
                restriccionesTecnicas = listOf(RestriccionTecnica("ram", BigDecimal("16"), "GB", OperadorComparacion.GREATER_OR_EQUAL)),
                productosMostrados = listOf(primero, segundo), productoSeleccionado = segundo,
                preguntaPendiente = PreguntaPendiente.ASK_PRODUCT,
                solicitudPendiente = SolicitudPendiente(TipoIntencion.PRODUCT_DETAILS, "¿Tiene NFC?", setOf("nfc")),
                respuestaAnterior = "¿Cuál producto?"
            )
            repositorio.guardarIntercambio("thread", "turn", "¿Tiene NFC?", "¿Cuál producto?", "Celulares", "Celulares", instantaneaContexto = InstantaneaContextoChat.codificar(original))
            baseDatos.openHelper.writableDatabase.execSQL("UPDATE productos SET precio = 2000000 WHERE id = 10")
            baseDatos.openHelper.writableDatabase.execSQL("DELETE FROM productos WHERE id = 11")
            val instantanea = repositorio.cargarConversacion("thread")!!.second.single().instantaneaContexto
            assertEquals(original, InstantaneaContextoChat.decodificar(instantanea))
            assertEquals(listOf(10L, 11L), InstantaneaContextoChat.decodificar(instantanea)!!.productosMostrados.map { it.id })
        }
    }

    @Test
    fun eliminarTurnoTambienEliminaEntradaDelHistorial() = runBlocking {
        conBaseDatos { baseDatos ->
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            repositorio.crearConversacion("thread")
            val id = repositorio.registrarConsulta(EntidadConsulta(preguntaUsuario = "Hola", respuestaBot = "Hola", categoria = "Productos"))
            repositorio.guardarTurnoConversacion("thread", "turn", "Hola", "Hola", "Productos", null, id)
            repositorio.eliminarTurnoConversacion("thread", "turn")
            assertEquals(emptyList<EntidadConsulta>(), repositorio.observarHistorial().first())
            assertEquals(0, repositorio.cargarConversacion("thread")!!.second.size)
        }
    }

    @Test
    fun vaciarHistorialEliminaReferenciasHuerfanas() = runBlocking {
        conBaseDatos { baseDatos ->
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            repositorio.crearConversacion("thread")
            val id = repositorio.registrarConsulta(EntidadConsulta(preguntaUsuario = "Hola", respuestaBot = "Hola", categoria = "Productos"))
            repositorio.guardarTurnoConversacion("thread", "turn", "Hola", "Hola", "Productos", null, id)
            repositorio.vaciarHistorial()
            assertEquals(0, repositorio.observarHistorial().first().size)
            assertNull(repositorio.cargarConversacion("thread")!!.second.single().consultaId)
        }
    }

    @Test
    fun guardadoAntiguoNoRecreaConversacionEliminada() = runBlocking {
        conBaseDatos { baseDatos ->
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            repositorio.crearConversacion("thread")
            repositorio.eliminarConversacion("thread")
            runCatching { repositorio.guardarTurnoConversacion("thread", "turn", "Hola", "Hola", "Productos", null) }
            assertNull(repositorio.cargarConversacion("thread"))
        }
    }

    @Test
    fun turnosConcurrentesTienenOrdenUnicoYEstable() = runBlocking {
        conBaseDatos { baseDatos ->
            val repositorio = RepositorioChat(baseDatos.daoChatBot())
            repositorio.crearConversacion("thread")
            (1..20).map { numero ->
                async(Dispatchers.IO) {
                    repositorio.guardarTurnoConversacion("thread", "turn-$numero", "Pregunta $numero", "Respuesta", "Productos", null)
                }
            }.awaitAll()
            val turnos = repositorio.cargarConversacion("thread")!!.second
            assertEquals(20, turnos.size)
            assertEquals((0L..19L).toList(), turnos.map { it.orden })
        }
    }

    private suspend fun conBaseDatos(bloque: suspend (BaseDatosChatBot) -> Unit) {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val baseDatos = Room.inMemoryDatabaseBuilder(contexto, BaseDatosChatBot::class.java).build()
        try {
            bloque(baseDatos)
        } finally {
            baseDatos.close()
        }
    }
}
