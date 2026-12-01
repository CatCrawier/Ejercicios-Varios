package com.example.chatbotdowngrade.datos

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.chatbotdowngrade.pln.ProcesadorTexto
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "preguntas")
data class EntidadPregunta(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoria: String,
    val texto: String,
    val palabrasClave: String
)

@Entity(
    tableName = "respuestas",
    foreignKeys = [
        ForeignKey(
            entity = EntidadPregunta::class,
            parentColumns = ["id"],
            childColumns = ["preguntaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("preguntaId")]
)
data class EntidadRespuesta(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val preguntaId: Long,
    val texto: String
)

data class PreguntaConRespuestas(
    @Embedded val pregunta: EntidadPregunta,
    @Relation(parentColumn = "id", entityColumn = "preguntaId")
    val respuestas: List<EntidadRespuesta>
)

@Entity(tableName = "consultas")
data class EntidadConsulta(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val preguntaUsuario: String,
    val respuestaBot: String,
    val categoria: String,
    val fecha: Long = System.currentTimeMillis()
)

@Entity(tableName = "productos", indices = [Index("categoria")])
data class EntidadProducto(
    val nombre: String,
    val categoria: String,
    val descripcion: String,
    val precio: Long,
    val palabrasClave: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val marca: String? = null
)

@Entity(
    tableName = "especificaciones_producto",
    foreignKeys = [ForeignKey(entity = EntidadProducto::class, parentColumns = ["id"], childColumns = ["productoId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productoId")]
)
data class EntidadEspecificacionProducto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productoId: Long,
    val caracteristica: String,
    val valorNumerico: String? = null,
    val valorBooleano: Boolean? = null,
    val valorTexto: String? = null,
    val unidad: String? = null,
    val estado: String = "UNKNOWN",
    val fuente: String = "",
    val condicion: String? = null,
    val variante: String? = null
)

data class ProductoConEspecificaciones(
    @Embedded val producto: EntidadProducto,
    @Relation(parentColumn = "id", entityColumn = "productoId") val especificaciones: List<EntidadEspecificacionProducto>
)

@Entity(tableName = "conversaciones")
data class EntidadConversacion(
    @PrimaryKey val id: String,
    val titulo: String,
    val creada: Long = System.currentTimeMillis(),
    val actualizada: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "turnos_conversacion",
    foreignKeys = [ForeignKey(entity = EntidadConversacion::class, parentColumns = ["id"], childColumns = ["conversacionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("conversacionId"), Index(value = ["conversacionId", "turnoId"], unique = true)]
)
data class EntidadTurnoConversacion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversacionId: String,
    val turnoId: String,
    val preguntaUsuario: String,
    val respuestaBot: String,
    val categoria: String,
    val categoriaSeleccionada: String?,
    val orden: Long,
    val consultaId: Long? = null,
    val fecha: Long = System.currentTimeMillis(),
    val contextoJson: String? = null
)

@Dao
interface DaoChatBot {
    @Query("SELECT COUNT(*) FROM preguntas")
    suspend fun contarPreguntas(): Int

    @Query("SELECT COUNT(*) FROM productos")
    suspend fun contarProductos(): Int

    @Transaction
    @Query("SELECT * FROM productos ORDER BY categoria, precio")
    fun observarProductosConEspecificaciones(): Flow<List<ProductoConEspecificaciones>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarEspecificacion(especificacion: EntidadEspecificacionProducto): Long

    @Query("DELETE FROM especificaciones_producto WHERE id = :id")
    suspend fun eliminarEspecificacion(id: Long)

    @Query("SELECT * FROM conversaciones ORDER BY actualizada DESC")
    suspend fun listarConversaciones(): List<EntidadConversacion>

    @Query("SELECT * FROM conversaciones ORDER BY actualizada DESC")
    fun observarConversaciones(): Flow<List<EntidadConversacion>>

    @Query("SELECT * FROM conversaciones WHERE id = :conversacionId LIMIT 1")
    suspend fun buscarConversacion(conversacionId: String): EntidadConversacion?

    @Query("SELECT * FROM turnos_conversacion WHERE conversacionId = :conversacionId ORDER BY orden")
    suspend fun cargarTurnos(conversacionId: String): List<EntidadTurnoConversacion>

    @Query("SELECT * FROM turnos_conversacion WHERE conversacionId = :conversacionId AND turnoId = :turnoId LIMIT 1")
    suspend fun buscarTurno(conversacionId: String, turnoId: String): EntidadTurnoConversacion?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarConversacion(conversacion: EntidadConversacion)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarTurnoConversacion(turno: EntidadTurnoConversacion)

    @Query("UPDATE conversaciones SET actualizada = :marcaTiempo, titulo = CASE WHEN titulo = 'Nueva conversación' AND :titulo != '' THEN :titulo ELSE titulo END WHERE id = :conversacionId")
    suspend fun actualizarActividadConversacion(conversacionId: String, marcaTiempo: Long, titulo: String)

    @Query("SELECT COALESCE(MAX(orden), -1) + 1 FROM turnos_conversacion WHERE conversacionId = :conversacionId")
    suspend fun siguienteOrdenTurno(conversacionId: String): Long

    @Query("DELETE FROM turnos_conversacion WHERE conversacionId = :conversacionId AND turnoId = :turnoId")
    suspend fun eliminarTurnoConversacion(conversacionId: String, turnoId: String)

    @Query("DELETE FROM conversaciones WHERE id = :conversacionId")
    suspend fun eliminarConversacion(conversacionId: String)

    @Query("UPDATE turnos_conversacion SET consultaId = NULL")
    suspend fun desvincularHistorial()

    @Query("DELETE FROM consultas WHERE id = :id AND NOT EXISTS (SELECT 1 FROM turnos_conversacion WHERE consultaId = :id)")
    suspend fun eliminarConsultaNoReferenciada(id: Long)

    @Transaction
    suspend fun guardarTurnoSeguro(turno: EntidadTurnoConversacion): Boolean {
        if (buscarConversacion(turno.conversacionId) == null) return false
        val existente = buscarTurno(turno.conversacionId, turno.turnoId)
        val orden = existente?.orden ?: siguienteOrdenTurno(turno.conversacionId)
        guardarTurnoConversacion(turno.copy(id = existente?.id ?: 0, orden = orden, fecha = existente?.fecha ?: turno.fecha))
        actualizarActividadConversacion(turno.conversacionId, System.currentTimeMillis(), turno.preguntaUsuario.take(48))
        return true
    }

    @Transaction
    suspend fun guardarIntercambio(turno: EntidadTurnoConversacion): Long? {
        if (buscarConversacion(turno.conversacionId) == null) return null
        val existente = buscarTurno(turno.conversacionId, turno.turnoId)
        val idAnterior = existente?.consultaId ?: turno.consultaId
        val actualizado = idAnterior?.let { actualizarConsulta(it, turno.preguntaUsuario, turno.respuestaBot, turno.categoria) } ?: 0
        val id = if (idAnterior != null && actualizado > 0) idAnterior else registrarConsulta(
            EntidadConsulta(preguntaUsuario = turno.preguntaUsuario, respuestaBot = turno.respuestaBot, categoria = turno.categoria)
        )
        guardarTurnoSeguro(turno.copy(consultaId = id))
        return id
    }

    @Transaction
    suspend fun actualizarConversacionAtomica(
        conversacionId: String,
        turnos: List<EntidadTurnoConversacion>,
        turnoPorEliminar: String?
    ): Map<String, Long> {
        check(buscarConversacion(conversacionId) != null) { "La conversación ya no existe" }
        require(turnos.all { it.conversacionId == conversacionId })
        if (turnoPorEliminar != null) eliminarTurnoSeguro(conversacionId, turnoPorEliminar)
        return turnos.associate { turno ->
            turno.turnoId to checkNotNull(guardarIntercambio(turno))
        }
    }

    @Transaction
    suspend fun eliminarTurnoSeguro(conversacionId: String, turnoId: String) {
        val consultaId = buscarTurno(conversacionId, turnoId)?.consultaId
        eliminarTurnoConversacion(conversacionId, turnoId)
        if (consultaId != null) eliminarConsultaNoReferenciada(consultaId)
    }

    @Transaction
    suspend fun eliminarConversacionSegura(conversacionId: String) {
        val ids = cargarTurnos(conversacionId).mapNotNull { it.consultaId }.distinct()
        eliminarConversacion(conversacionId)
        ids.forEach { eliminarConsultaNoReferenciada(it) }
    }

    @Transaction
    suspend fun vaciarHistorialSeguro() {
        desvincularHistorial()
        vaciarHistorial()
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarProducto(producto: EntidadProducto)

    @Transaction
    @Query("SELECT * FROM preguntas ORDER BY categoria, texto")
    fun observarBaseConocimiento(): Flow<List<PreguntaConRespuestas>>

    @Insert
    suspend fun insertarPregunta(pregunta: EntidadPregunta): Long

    @Update
    suspend fun actualizarPregunta(pregunta: EntidadPregunta)

    @Query("DELETE FROM respuestas WHERE preguntaId = :preguntaId")
    suspend fun eliminarRespuestasDe(preguntaId: Long)

    @Insert
    suspend fun insertarRespuesta(respuesta: EntidadRespuesta)

    @Query("DELETE FROM preguntas WHERE id = :preguntaId")
    suspend fun eliminarPregunta(preguntaId: Long)

    @Transaction
    suspend fun guardarFaq(id: Long?, categoria: String, pregunta: String, respuesta: String, palabrasClave: String) {
        val entidadPregunta = EntidadPregunta(
            id = id ?: 0,
            categoria = categoria,
            texto = pregunta,
            palabrasClave = palabrasClave
        )
        val idPregunta = if (id == null) {
            insertarPregunta(entidadPregunta)
        } else {
            actualizarPregunta(entidadPregunta)
            id
        }
        eliminarRespuestasDe(idPregunta)
        insertarRespuesta(EntidadRespuesta(preguntaId = idPregunta, texto = respuesta))
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun registrarConsulta(consulta: EntidadConsulta): Long

    @Query("UPDATE consultas SET preguntaUsuario = :pregunta, respuestaBot = :respuesta, categoria = :categoria WHERE id = :id")
    suspend fun actualizarConsulta(id: Long, pregunta: String, respuesta: String, categoria: String): Int

    @Query("SELECT * FROM consultas ORDER BY fecha DESC")
    fun observarHistorial(): Flow<List<EntidadConsulta>>

    @Query("DELETE FROM consultas")
    suspend fun vaciarHistorial()

    @Transaction
    suspend fun cargarPreguntasIniciales() {
        if (contarPreguntas() == 0) {
        val iniciales = listOf(
            FaqInicial("Celulares", "Busco un celular nuevo", "Dime qué presupuesto tienes y qué te importa más: buenas fotos, batería, rendimiento o un equipo compacto. Con esos datos puedo ayudarte a comparar opciones del catálogo.", "celular, teléfono, móvil, smartphone, presupuesto, fotos, cámara, batería"),
            FaqInicial("Computadores", "¿Qué portátil me recomiendan?", "Para estudiar y trabajar suele convenir un portátil liviano con SSD y memoria suficiente para tus programas. Cuéntame tu presupuesto, los programas que usas y si necesitas transportarlo a diario.", "portátil, laptop, computador, computadora, pc, estudio, trabajo, memoria"),
            FaqInicial("Accesorios", "¿Qué accesorios tienen?", "En accesorios puedes consultar audífonos, cargadores, cables, teclados, mouse y fundas. Indícame el modelo de tu equipo para revisar compatibilidad antes de elegir.", "accesorio, audífonos, auriculares, cargador, cable, teclado, mouse, funda"),
            FaqInicial("Pagos y envíos", "¿Cómo puedo pagar y recibir mi compra?", "En esta demostración puedes consultar las opciones de pago y entrega disponibles con la tienda. Antes de confirmar una compra, verifica el costo de envío, la cobertura y el tiempo estimado para tu ciudad.", "pago, pagar, tarjeta, transferencia, envío, domicilio, entrega, ciudad, compra"),
            FaqInicial("Garantía", "¿Cómo funciona la garantía?", "Conserva la factura y revisa las condiciones de garantía del fabricante que acompañan el producto. Si ya tienes una compra, comparte la referencia y la fecha para orientarte sobre el siguiente paso.", "garantía, factura, cambio, devolución, reparar, defecto, fabricante"),
            FaqInicial("Soporte técnico", "Necesito ayuda con un equipo", "Cuéntame la marca y el modelo, qué estabas intentando hacer y qué mensaje aparece. No compartas contraseñas ni códigos de verificación. Así puedo sugerirte una revisión inicial o indicarte cuándo acudir al servicio técnico.", "soporte, ayuda, técnico, falla, error, no prende, problema, reparación, configurar"),
            FaqInicial("Productos", "¿Cómo elijo el producto adecuado?", "Puedo ayudarte a comparar por presupuesto, uso y compatibilidad. Dime qué producto buscas, cuánto quieres invertir y cuáles son tus dos prioridades principales.", "recomendar, elegir, comparar, producto, comprar, presupuesto, necesito")
        )
        (iniciales + faqsConceptuales).forEach { faq ->
            val preguntaId = insertarPregunta(
                EntidadPregunta(categoria = faq.categoria, texto = faq.pregunta, palabrasClave = faq.palabrasClave)
            )
            insertarRespuesta(EntidadRespuesta(preguntaId = preguntaId, texto = faq.respuesta))
        }
        }
        if (contarProductos() == 0) {
            for (producto in productosDemostracion) {
                insertarProducto(producto)
            }
        }
    }
}

private data class FaqInicial(
    val categoria: String,
    val pregunta: String,
    val respuesta: String,
    val palabrasClave: String
)

/** Se carga una vez durante la instalación o migración. Las entradas siguen editables desde la administración de preguntas frecuentes. */
private val faqsConceptuales = listOf(
    FaqInicial("Productos", "¿Qué es la RAM?", "La RAM es la memoria de trabajo que usan temporalmente el sistema y las aplicaciones. Al apagar el equipo, su contenido normalmente se pierde.", "ram, memoria, memoria de trabajo, aplicaciones"),
    FaqInicial("Productos", "¿Qué es NFC?", "NFC es una tecnología de comunicación inalámbrica de corto alcance que permite intercambiar datos entre dispositivos compatibles, por ejemplo para algunos pagos sin contacto.", "nfc, comunicación, corto alcance, contacto"),
    FaqInicial("Productos", "¿Qué significa 5G?", "5G es una generación de redes móviles. Para usarla se necesita un dispositivo compatible y cobertura y servicio disponibles del operador.", "5g, red móvil, cobertura, operador"),
    FaqInicial("Productos", "¿Cuál es la diferencia entre SSD y HDD?", "Un SSD almacena datos en memoria electrónica; un HDD usa discos magnéticos. Un SSD suele acceder a los datos más rápido, pero las prestaciones y capacidades dependen del modelo.", "ssd, hdd, disco, almacenamiento, diferencia"),
    FaqInicial("Productos", "¿Qué significa mAh en una batería?", "mAh significa miliamperios hora y expresa capacidad eléctrica. No determina por sí solo la duración de la batería: también influyen el consumo y el uso del equipo.", "mah, miliamperios hora, batería, capacidad, duración"),
    FaqInicial("Productos", "¿Qué influye en el rendimiento de un equipo?", "El rendimiento depende de varios factores, como el procesador, la memoria RAM, el almacenamiento, el software, la temperatura y las tareas que se ejecutan.", "rendimiento, procesador, ram, almacenamiento, software"),
    FaqInicial("Productos", "¿Cuál es la diferencia entre RAM y almacenamiento?", "La RAM conserva temporalmente los datos de trabajo de las aplicaciones; el almacenamiento guarda archivos y aplicaciones de forma persistente, incluso al apagar el equipo.", "ram, almacenamiento, memoria, diferencia, archivos")
)

private fun conceptoDePregunta(pregunta: String): String? {
    val texto = ProcesadorTexto.normalizar(pregunta)
    val palabras = texto.split(' ').toSet()
    val explicar = listOf("que es", "que significa", "explica", "explicame", "diferencia", "diferencias", "influye")
        .any { it in texto }
    if (!explicar) return null
    return when {
        "ram" in palabras && "almacenamiento" in palabras && "diferencia" in texto -> "ram_almacenamiento"
        "ssd" in palabras && "hdd" in palabras -> "ssd_hdd"
        "nfc" in palabras -> "nfc"
        "5g" in palabras -> "5g"
        "mah" in palabras -> "mah"
        "ram" in palabras -> "ram"
        "rendimiento" in palabras -> "rendimiento"
        else -> null
    }
}

private fun migrarFaqsConceptuales(db: SupportSQLiteDatabase) {
    val existentes = mutableSetOf<String>()
    db.query("SELECT texto FROM preguntas").use { cursor ->
        while (cursor.moveToNext()) conceptoDePregunta(cursor.getString(0))?.let(existentes::add)
    }
    faqsConceptuales.forEach { faq ->
        val concepto = conceptoDePregunta(faq.pregunta) ?: return@forEach
        if (concepto !in existentes) {
            db.execSQL("INSERT INTO preguntas (categoria, texto, palabrasClave) VALUES (?, ?, ?)", arrayOf(faq.categoria, faq.pregunta, faq.palabrasClave))
            val id = db.query("SELECT last_insert_rowid()").use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }
            db.execSQL("INSERT INTO respuestas (preguntaId, texto) VALUES (?, ?)", arrayOf<Any>(id, faq.respuesta))
            existentes += concepto
        }
    }
}

private val productosDemostracion = listOf(
    EntidadProducto("Nova Esencial 128 GB", "Celulares", "6 GB de RAM y 128 GB de almacenamiento. Opción equilibrada para redes, navegación y fotos casuales.", 599900, "equilibrado, balanceado, uso diario, redes, bateria"),
    EntidadProducto("Nova Balance 256 GB", "Celulares", "8 GB de RAM y 256 GB de almacenamiento. Pensado para multitarea y uso diario.", 799900, "equilibrado, balanceado, multitarea, rendimiento"),
    EntidadProducto("Nova Foto 256 GB", "Celulares", "8 GB de RAM, 256 GB de almacenamiento y cámara principal de 50 MP.", 949900, "camara, fotos, fotografia, almacenamiento"),
    EntidadProducto("Nova Power 256 GB", "Celulares", "8 GB de RAM, 256 GB de almacenamiento y batería de 6000 mAh.", 899900, "bateria, autonomia, equilibrado"),
    EntidadProducto("Portátil Estudio 14", "Computadores", "Intel Core i3, 8 GB de RAM y SSD de 512 GB para estudio y tareas de oficina.", 1899000, "estudio, trabajo, oficina, equilibrado"),
    EntidadProducto("Portátil Trabajo 15", "Computadores", "Intel Core i5, 16 GB de RAM y SSD de 512 GB para multitarea y trabajo.", 2499000, "trabajo, rendimiento, multitarea, equilibrado"),
    EntidadProducto("Portátil Gamer 15", "Computadores", "Intel Core i5, 16 GB de RAM, SSD de 512 GB y gráficos dedicados para juegos.", 3499000, "juegos, gaming, videojuegos, rendimiento"),
    EntidadProducto("Audífonos Urban Bluetooth", "Accesorios", "Audífonos inalámbricos para música y llamadas. Conexión Bluetooth.", 129900, "audifonos, auriculares, musica, llamadas"),
    EntidadProducto("Cargador USB-C 25 W", "Accesorios", "Cargador USB-C de 25 W. Verifica que sea compatible con tu dispositivo.", 69900, "cargador, usb c, carga, celular"),
    EntidadProducto("Mouse inalámbrico compacto", "Accesorios", "Mouse inalámbrico compacto para portátil y computador.", 49900, "mouse, computador, portatil, oficina"),
    EntidadProducto("Teclado mecánico compacto", "Accesorios", "Teclado compacto con conexión USB para computador.", 189900, "teclado, computador, juegos, gaming")
)

@Database(
    entities = [EntidadPregunta::class, EntidadRespuesta::class, EntidadConsulta::class, EntidadProducto::class, EntidadEspecificacionProducto::class, EntidadConversacion::class, EntidadTurnoConversacion::class],
    version = 5,
    exportSchema = false
)
abstract class BaseDatosChatBot : RoomDatabase() {
    abstract fun daoChatBot(): DaoChatBot

    companion object {
        val MIGRACION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `especificaciones_producto` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productoId` INTEGER NOT NULL, `caracteristica` TEXT NOT NULL, `valorNumerico` TEXT, `valorBooleano` INTEGER, `valorTexto` TEXT, `unidad` TEXT, `estado` TEXT NOT NULL, `fuente` TEXT NOT NULL, `condicion` TEXT, `variante` TEXT, FOREIGN KEY(`productoId`) REFERENCES `productos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_especificaciones_producto_productoId` ON `especificaciones_producto` (`productoId`)")
            }
        }

        val MIGRACION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `turnos_conversacion` ADD COLUMN `contextoJson` TEXT")
                migrarFaqsConceptuales(db)
            }
        }

        val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `productos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nombre` TEXT NOT NULL, `categoria` TEXT NOT NULL, `descripcion` TEXT NOT NULL, `precio` INTEGER NOT NULL, `palabrasClave` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_productos_categoria` ON `productos` (`categoria`)")
            }
        }

        val MIGRACION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `productos` ADD COLUMN `marca` TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS `conversaciones` (`id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `creada` INTEGER NOT NULL, `actualizada` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `turnos_conversacion` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `conversacionId` TEXT NOT NULL, `turnoId` TEXT NOT NULL, `preguntaUsuario` TEXT NOT NULL, `respuestaBot` TEXT NOT NULL, `categoria` TEXT NOT NULL, `categoriaSeleccionada` TEXT, `orden` INTEGER NOT NULL, `consultaId` INTEGER, `fecha` INTEGER NOT NULL, FOREIGN KEY(`conversacionId`) REFERENCES `conversaciones`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_turnos_conversacion_conversacionId` ON `turnos_conversacion` (`conversacionId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_turnos_conversacion_conversacionId_turnoId` ON `turnos_conversacion` (`conversacionId`, `turnoId`)")
                db.execSQL("INSERT INTO conversaciones (id, titulo, creada, actualizada) SELECT 'historial-' || id, substr(preguntaUsuario, 1, 48), fecha, fecha FROM consultas")
                db.execSQL("INSERT INTO turnos_conversacion (conversacionId, turnoId, preguntaUsuario, respuestaBot, categoria, categoriaSeleccionada, orden, consultaId, fecha) SELECT 'historial-' || id, 'turno-' || id, preguntaUsuario, respuestaBot, categoria, NULL, 0, id, fecha FROM consultas")
            }
        }
    }
}
