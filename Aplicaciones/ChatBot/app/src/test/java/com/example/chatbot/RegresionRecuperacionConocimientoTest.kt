package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.dominio.EntradaConocimiento
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegresionRecuperacionConocimientoTest {
    private val gestor = GestorDialogo()
    private val conocimiento = listOf(
        EntradaConocimiento("Pagos y envíos", "¿Cómo puedo pagar mi compra?", "Aceptamos pagos con tarjeta.", "pago tarjeta compra"),
        EntradaConocimiento("Pagos y envíos", "¿Cuándo llega el envío de mi compra?", "El envío tarda tres días.", "envío entrega compra")
    )

    @Test fun preguntaDeEnvioNoRecuperaRespuestaDePago() {
        val resultado = gestor.responder("¿Cuándo llega el envío de mi compra?", ContextoChat(), emptyList(), conocimiento)
        assertTrue(resultado.texto, resultado.texto.contains("tres días"))
        assertFalse(resultado.texto, resultado.texto.contains("tarjeta"))
    }

    @Test fun preguntaDePagoNoRecuperaRespuestaDeEnvio() {
        val resultado = gestor.responder("¿Puedo pagar con tarjeta?", ContextoChat(), emptyList(), conocimiento)
        assertTrue(resultado.texto, resultado.texto.contains("tarjeta"))
        assertFalse(resultado.texto, resultado.texto.contains("tres días"))
    }
}
