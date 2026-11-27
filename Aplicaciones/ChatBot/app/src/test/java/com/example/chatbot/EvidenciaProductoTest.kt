package com.example.chatbot

import com.example.chatbot.conversacion.EstadoCaracteristica
import com.example.chatbot.conversacion.VerificadorCaracteristicasProducto
import com.example.chatbot.conversacion.ClasificadorProductos
import com.example.chatbot.conversacion.CoincidenciaRequisito
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.OperadorComparacion
import com.example.chatbot.pln.RestriccionTecnica
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvidenciaProductoTest {
    private val verificador = VerificadorCaracteristicasProducto()
    private val clasificador = ClasificadorProductos()

    private fun producto(id: Long, descripcion: String, palabrasClave: String = "") =
        ProductoCatalogo(id, "Equipo $id", "Celulares", descripcion, 500_000, palabrasClave)

    @Test
    fun distingueNfcAusenteYPresente() {
        assertEquals(EstadoCaracteristica.NOT_PRESENT, verificador.comprobar(producto(1, "Sin NFC"), "nfc").estado)
        assertEquals(EstadoCaracteristica.CONFIRMED, verificador.comprobar(producto(2, "Con NFC"), "nfc").estado)
    }

    @Test
    fun palabrasClaveNoDemuestranUnaCaracteristica() {
        val elemento = producto(1, "Equipo para uso diario", "nfc")
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(elemento, "nfc").estado)
    }

    @Test
    fun clasificacionNoConsideraAusenciaOPalabrasClaveComoEvidenciaPositiva() {
        val ausente = producto(1, "Sin NFC")
        val presente = producto(2, "Con NFC")
        val desconocido = producto(3, "Equipo para uso diario", "nfc")
        val clasificados = clasificador.clasificar(listOf(ausente, presente, desconocido), "Celulares", null, null, setOf("nfc"))
        assertEquals(presente.id, clasificados.first().producto.id)
        assertTrue("nfc" in clasificados.first().preferenciasCoincidentes)
        assertEquals(1, clasificados.first().puntuacion)
        assertTrue(clasificados.drop(1).all { it.puntuacion == 0 && it.preferenciasCoincidentes.isEmpty() && it.evidencia.isEmpty() })
    }

    @Test
    fun nfcObligatorioSeparaProductosConfirmadosFallidosYDesconocidos() {
        val ausente = producto(1, "Sin NFC")
        val presente = producto(2, "Con NFC")
        val desconocido = producto(3, "Equipo para uso diario", "nfc")
        assertEquals(CoincidenciaRequisito.FAILED, clasificador.evaluar(ausente, caracteristicasRequeridas = setOf("nfc")).coincidencia)
        assertEquals(CoincidenciaRequisito.UNKNOWN, clasificador.evaluar(desconocido, caracteristicasRequeridas = setOf("nfc")).coincidencia)
        val clasificados = clasificador.clasificar(listOf(ausente, presente, desconocido), "Celulares", null, null, emptySet(), caracteristicasRequeridas = setOf("nfc"))
        assertEquals(listOf(presente.id), clasificados.map { it.producto.id })
    }

    @Test
    fun caracteristicaExcluidaRequiereEvidenciaDeAusencia() {
        val ausente = producto(1, "Sin NFC")
        val presente = producto(2, "Con NFC")
        val desconocido = producto(3, "Equipo para uso diario", "nfc")
        assertEquals(CoincidenciaRequisito.CONFIRMED, clasificador.evaluar(ausente, caracteristicasExcluidas = setOf("nfc")).coincidencia)
        assertEquals(CoincidenciaRequisito.FAILED, clasificador.evaluar(presente, caracteristicasExcluidas = setOf("nfc")).coincidencia)
        assertEquals(CoincidenciaRequisito.UNKNOWN, clasificador.evaluar(desconocido, caracteristicasExcluidas = setOf("nfc")).coincidencia)
    }

    @Test
    fun compruebaCantidadDeRamSinDependerSoloDeLaPalabra() {
        val minimo = RestriccionTecnica("ram", BigDecimal(16), "GB", OperadorComparacion.GREATER_OR_EQUAL)
        val bajo = producto(1, "8 GB de RAM y 256 GB de almacenamiento")
        val suficiente = producto(2, "16 GB de RAM y 128 GB de almacenamiento")
        val desconocido = producto(3, "Memoria RAM disponible")
        assertEquals(EstadoCaracteristica.NOT_MATCHING, verificador.comprobar(bajo, minimo).estado)
        assertEquals(EstadoCaracteristica.CONFIRMED, verificador.comprobar(suficiente, minimo).estado)
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(desconocido, minimo).estado)
        assertEquals(CoincidenciaRequisito.UNKNOWN, clasificador.evaluar(desconocido, restriccionesTecnicas = listOf(minimo)).coincidencia)
        val clasificados = clasificador.clasificar(listOf(bajo, suficiente, desconocido), "Celulares", null, null, emptySet(), restriccionesTecnicas = listOf(minimo))
        assertEquals(listOf(suficiente.id), clasificados.map { it.producto.id })
    }

    @Test
    fun datosContradictoriosYCalidadNoCalificadaNoSeConfirman() {
        assertEquals(EstadoCaracteristica.CONFLICTING, verificador.comprobar(producto(1, "Con NFC. Sin NFC"), "nfc").estado)
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.preferencia(producto(2, "Tiene cámara y batería"), "bateria").estado)
    }

    @Test
    fun distingueCaracteristicaFaltanteDeCalidadNoDemostrada() {
        assertEquals(EstadoCaracteristica.NOT_PRESENT, verificador.comprobar(producto(1, "No dispone de NFC"), "nfc").estado)
        val noEspecificado = producto(2, "Equipo sin buena cámara")
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(noEspecificado, "camara").estado)
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.preferencia(noEspecificado, "camara").estado)
    }
}
