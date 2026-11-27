package com.example.chatbot

import com.example.chatbot.conversacion.RelacionComparacion
import com.example.chatbot.conversacion.MotorComparacionProductos
import com.example.chatbot.dominio.ProductoCatalogo
import java.math.BigDecimal
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotorComparacionProductosTest {
    private val motor = MotorComparacionProductos()
    private fun producto(id: Long, descripcion: String, precio: Long, palabrasClave: String = "") =
        ProductoCatalogo(id, "Modelo $id", "Celulares", descripcion, precio, palabrasClave)

    @Test
    fun comparaPreciosYCantidadesSinAfirmarCalidadGeneral() {
        val primero = producto(1, "8 GB de RAM y batería de 6000 mAh", 600_000)
        val segundo = producto(2, "16 GB de RAM y batería de 5000 mAh", 800_000)
        val comparacion = motor.comparar(primero, segundo, setOf("ram", "bateria"))
        assertEquals(RelacionComparacion.SECOND_GREATER, comparacion.relacionPrecio)
        assertEquals(BigInteger.valueOf(200_000), comparacion.diferenciaPrecio)
        val ram = comparacion.caracteristicas.single { it.caracteristica == "ram" }
        assertEquals(RelacionComparacion.SECOND_GREATER, ram.relacion)
        assertEquals(BigDecimal(8), ram.primero.valor)
        assertEquals(BigDecimal(16), ram.segundo.valor)
        assertEquals(RelacionComparacion.FIRST_GREATER, comparacion.caracteristicas.single { it.caracteristica == "bateria" }.relacion)
    }

    @Test
    fun distingueAusenciaExplicitaDeDatosDesconocidosOContradictorios() {
        val presente = producto(1, "Con NFC", 600_000)
        val ausente = producto(2, "Sin NFC", 600_000)
        val soloPalabrasClave = producto(3, "Equipo de uso diario", 600_000, "nfc")
        val conflicto = producto(4, "Con NFC. Sin NFC", 600_000)
        assertEquals(RelacionComparacion.FIRST_PRESENT, motor.comparar(presente, ausente, setOf("nfc")).caracteristicas.single().relacion)
        assertEquals(RelacionComparacion.INSUFFICIENT_DATA, motor.comparar(presente, soloPalabrasClave, setOf("nfc")).caracteristicas.single().relacion)
        assertEquals(RelacionComparacion.CONFLICTING, motor.comparar(presente, conflicto, setOf("nfc")).caracteristicas.single().relacion)
    }

    @Test
    fun informaCantidadesFaltantesSinInferirlasDeOtrasEspecificaciones() {
        val primero = producto(1, "RAM y 256 GB de almacenamiento", 600_000)
        val segundo = producto(2, "16 GB de RAM", 800_000)
        val ram = motor.comparar(primero, segundo, setOf("ram")).caracteristicas.single()
        assertEquals(RelacionComparacion.INSUFFICIENT_DATA, ram.relacion)
        assertNull(ram.primero.valor)
        assertEquals(BigDecimal(16), ram.segundo.valor)
    }

    @Test
    fun convierteTerabytesDecimalesAntesDeCompararAlmacenamiento() {
        val primero = producto(1, "SSD de 1 TB", 600_000)
        val segundo = producto(2, "SSD de 512 GB", 800_000)
        val almacenamiento = motor.comparar(primero, segundo, setOf("almacenamiento")).caracteristicas.single()
        assertEquals(RelacionComparacion.FIRST_GREATER, almacenamiento.relacion)
        assertEquals(BigDecimal(1000), almacenamiento.primero.valor)
        assertEquals("GB", almacenamiento.primero.unidad)
    }

    @Test
    fun conservaDiferenciaExactaEnLimitesDeLong() {
        val primero = producto(1, "", Long.MIN_VALUE)
        val segundo = producto(2, "", Long.MAX_VALUE)
        assertEquals(BigInteger("18446744073709551615"), motor.comparar(primero, segundo, emptySet()).diferenciaPrecio)
    }
}
