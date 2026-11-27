package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorContexto
import com.example.chatbot.pln.TipoIntencion
import com.example.chatbot.pln.ExtractorEntidades
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestorContextoTest {
    private val gestorContexto = GestorContexto()
    private val extractor = ExtractorEntidades()

    @Test
    fun recuerdaYActualizaCategoriaPresupuestoYPrioridades() {
        var contexto = gestorContexto.aplicarMensajeUsuario(
            ContextoChat(), "Busco un celular por menos de 900 mil", TipoIntencion.PRODUCT_FILTER, extractor.extraer("Busco un celular por menos de 900 mil")
        )
        contexto = gestorContexto.aplicarMensajeUsuario(
            contexto, "Que tenga buena batería", TipoIntencion.PRODUCT_FILTER, extractor.extraer("Que tenga buena batería")
        )
        assertEquals("Celulares", contexto.categoria)
        assertEquals(900_000L, contexto.presupuesto?.maximo)
        assertTrue(contexto.prioridades.contains("bateria"))
    }

    @Test
    fun cambiarCategoriaLimpiaRestriccionesYSeparaConversaciones() {
        var contexto = gestorContexto.aplicarMensajeUsuario(
            ContextoChat(), "Celular hasta 900 mil con buena batería", TipoIntencion.PRODUCT_FILTER,
            extractor.extraer("Celular hasta 900 mil con buena batería")
        )
        contexto = gestorContexto.aplicarMensajeUsuario(
            contexto, "Ahora busco computador", TipoIntencion.PRODUCT_SEARCH, extractor.extraer("Ahora busco computador")
        )
        assertEquals("Computadores", contexto.categoria)
        assertNull(contexto.presupuesto)
        assertTrue(contexto.prioridades.isEmpty())

        val otraConversacion = gestorContexto.iniciarConversacion("otra")
        assertEquals("otra", otraConversacion.conversacionId)
        assertNull(otraConversacion.categoria)
        assertNull(otraConversacion.presupuesto)
    }

    @Test
    fun preguntaSecundariaDeGarantiaConservaFiltros() {
        val compra = gestorContexto.aplicarMensajeUsuario(
            ContextoChat(), "Celular por 900 mil con batería", TipoIntencion.PRODUCT_FILTER,
            extractor.extraer("Celular por 900 mil con batería")
        )
        val soporte = gestorContexto.aplicarMensajeUsuario(
            compra, "¿Cómo funciona la garantía?", TipoIntencion.WARRANTY_QUERY,
            extractor.extraer("¿Cómo funciona la garantía?")
        )
        assertEquals(compra.categoria, soporte.categoria)
        assertEquals(compra.presupuesto, soporte.presupuesto)
        assertEquals(compra.prioridades, soporte.prioridades)
    }

    @Test
    fun rechazarCategoriaActivaEliminaPresupuestoYPreferencias() {
        val compra = gestorContexto.aplicarMensajeUsuario(
            ContextoChat(), "Celular hasta 900 mil con buena batería", TipoIntencion.PRODUCT_FILTER,
            extractor.extraer("Celular hasta 900 mil con buena batería")
        )
        val rechazo = gestorContexto.aplicarMensajeUsuario(
            compra, "No quiero un celular", TipoIntencion.UNKNOWN,
            extractor.extraer("No quiero un celular")
        )
        assertNull(rechazo.categoria)
        assertNull(rechazo.presupuesto)
        assertTrue(rechazo.prioridades.isEmpty())
    }
}
