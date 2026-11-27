package com.example.chatbot

import com.example.chatbot.pln.ReconocedorIntenciones
import com.example.chatbot.pln.TipoIntencion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconocedorIntencionesTest {
    private val reconocedor = ReconocedorIntenciones()

    @Test
    fun identificaBusquedasDeProductosConDistintasFrases() {
        assertEquals(TipoIntencion.PRODUCT_SEARCH, reconocedor.reconocer("Necesito un smartphone").intencion)
        assertEquals(TipoIntencion.PRODUCT_SEARCH, reconocedor.reconocer("Estoy mirando móviles").intencion)
        assertTrue(reconocedor.reconocer("Busco un celular", "Celulares").confianza > 0.5)
    }

    @Test
    fun distinguePreguntasDePrecioSoporteYTienda() {
        assertEquals(TipoIntencion.PRODUCT_PRICE, reconocedor.reconocer("¿Cuánto cuesta ese equipo?").intencion)
        assertEquals(TipoIntencion.WARRANTY_QUERY, reconocedor.reconocer("¿Cómo funciona la garantía?").intencion)
        assertEquals(TipoIntencion.PAYMENT_QUERY, reconocedor.reconocer("¿Qué medios de pago aceptan?").intencion)
        assertEquals(TipoIntencion.SHIPPING_QUERY, reconocedor.reconocer("¿Cuánto demora el envío?").intencion)
        assertEquals(TipoIntencion.TECHNICAL_SUPPORT, reconocedor.reconocer("Mi equipo no prende").intencion)
        assertEquals(TipoIntencion.PRODUCT_DETAILS, reconocedor.reconocer("¿Qué características tiene?").intencion)
        assertEquals(TipoIntencion.PRODUCT_COMPARISON, reconocedor.reconocer("Compara estas opciones").intencion)
        assertEquals(TipoIntencion.PRODUCT_ALTERNATIVES, reconocedor.reconocer("Muéstrame otra opción").intencion)
        assertEquals(TipoIntencion.HELP, reconocedor.reconocer("¿Qué puedes hacer?").intencion)
    }

    @Test
    fun reconoceMensajesSocialesYSolicitudesAmbiguas() {
        assertEquals(TipoIntencion.GREETING, reconocedor.reconocer("Buenas, ¿cómo estás?").intencion)
        assertEquals(TipoIntencion.THANKS, reconocedor.reconocer("Ok, muchas gracias").intencion)
        assertEquals(TipoIntencion.FAREWELL, reconocedor.reconocer("Hasta luego").intencion)
        assertEquals(TipoIntencion.CLARIFICATION, reconocedor.reconocer("sí").intencion)
        assertEquals(TipoIntencion.UNKNOWN, reconocedor.reconocer("Quiero algo bueno").intencion)
    }

    @Test
    fun priorizaSolicitudDeProductoYConservaSaludo() {
        val coincidencia = reconocedor.reconocer("Hola, necesito un computador")
        assertEquals(TipoIntencion.PRODUCT_SEARCH, coincidencia.intencion)
        assertTrue(coincidencia.intencionesSecundarias.contains(TipoIntencion.GREETING))
        assertEquals(TipoIntencion.PRODUCT_SEARCH, reconocedor.reconocer("Necesito audífonos").intencion)
    }

    @Test
    fun pideAclaracionCuandoPrecioYCaracteristicaTienenIgualPeso() {
        val coincidencia = reconocedor.reconocer("¿Cuánto cuesta y qué características tiene?")
        assertTrue(coincidencia.necesitaAclaracion)
        assertTrue(coincidencia.intencionesSecundarias.isNotEmpty())
    }
}
