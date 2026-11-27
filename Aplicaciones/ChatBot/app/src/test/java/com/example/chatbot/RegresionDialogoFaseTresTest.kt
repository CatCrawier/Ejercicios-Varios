package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.conversacion.PreguntaPendiente
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.dominio.EntradaConocimiento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegresionDialogoFaseTresTest {
    private val gestor = GestorDialogo()
    private val productos = listOf(
        ProductoCatalogo(1, "Teléfono Alba", "Celulares", "Sin NFC. 8 GB de RAM.", 600_000, ""),
        ProductoCatalogo(2, "Teléfono Brisa", "Celulares", "Con NFC. 16 GB de RAM.", 800_000, ""),
        ProductoCatalogo(3, "Equipo Oficina", "Computadores", "16 GB de RAM.", 2_000_000, "")
    )
    private val conocimiento = listOf(
        EntradaConocimiento("Garantía", "¿Tienen garantía?", "Consulta la garantía con la factura.", "garantía factura")
    )

    @Test fun preguntaDeCaracteristicaSobreviveAAclaracionDeProducto() {
        val lista = gestor.responder("Muestra celulares", ContextoChat(), productos, conocimiento)
        val pregunta = gestor.responder("¿Tiene NFC?", lista.contexto, productos, conocimiento)
        assertEquals(PreguntaPendiente.ASK_PRODUCT, pregunta.contexto.preguntaPendiente)
        assertTrue(pregunta.texto, pregunta.contexto.solicitudPendiente != null)
        val respuesta = gestor.responder("El segundo", pregunta.contexto, productos, conocimiento)
        assertTrue(respuesta.texto, respuesta.texto.contains("NFC", ignoreCase = true))
        assertTrue(respuesta.texto, respuesta.texto.contains("Brisa"))
    }

    @Test fun interrupcionDeGarantiaNoBorraProductosMostrados() {
        val lista = gestor.responder("Busco un celular de máximo un millón", ContextoChat(), productos, conocimiento)
        val garantia = gestor.responder("¿Tienen garantía?", lista.contexto, productos, conocimiento)
        val precio = gestor.responder("¿Cuánto cuesta el segundo?", garantia.contexto, productos, conocimiento)
        assertTrue(precio.texto, precio.texto.contains("Brisa"))
        assertTrue(precio.texto, precio.texto.contains("800.000"))
    }

    @Test fun preguntaRepetidaConservaElDato() {
        val primero = gestor.responder("¿Teléfono Brisa tiene NFC?", ContextoChat(), productos, conocimiento)
        val segundo = gestor.responder("¿Teléfono Brisa tiene NFC?", primero.contexto, productos, conocimiento)
        assertTrue(primero.texto, primero.texto.contains("NFC", ignoreCase = true))
        assertTrue(segundo.texto, segundo.texto.contains("NFC", ignoreCase = true))
    }

    @Test fun cambioDeCategoriaNoUsaProductoAnteriorParaPrecio() {
        val lista = gestor.responder("Muestra celulares", ContextoChat(), productos, conocimiento)
        val respuesta = gestor.responder("¿Cuánto cuesta un computador?", lista.contexto, productos, conocimiento)
        assertFalse(respuesta.texto, respuesta.texto.contains("Alba") || respuesta.texto.contains("Brisa"))
        assertEquals("Computadores", respuesta.contexto.categoria)
    }

    @Test fun precioYRamPuedenConsultarseJuntos() {
        val lista = gestor.responder("Muestra celulares", ContextoChat(), productos, conocimiento)
        val respuesta = gestor.responder("¿Cuánto cuesta el segundo y cuánta RAM tiene?", lista.contexto, productos, conocimiento)
        assertTrue(respuesta.texto, respuesta.texto.contains("800.000"))
        assertTrue(respuesta.texto, respuesta.texto.contains("RAM", ignoreCase = true))
        assertTrue(respuesta.texto, respuesta.texto.contains("16"))
    }

    @Test fun preguntasConceptualesYDeProductoUsanEvidenciasDistintas() {
        val conceptual = conocimiento + EntradaConocimiento("Productos", "¿Qué es NFC?", "NFC es una tecnología de comunicación de corto alcance.", "nfc proximidad")
        val definicion = gestor.responder("¿Qué es NFC?", ContextoChat(), productos, conceptual)
        assertTrue(definicion.texto, definicion.texto.contains("comunicación de corto alcance"))
        val caracteristica = gestor.responder("¿Teléfono Alba tiene NFC?", ContextoChat(), productos, conceptual)
        assertTrue(caracteristica.texto, caracteristica.texto.contains("no tiene", ignoreCase = true))
        assertFalse(caracteristica.texto, caracteristica.texto.contains("tecnología de comunicación"))
    }

    @Test fun conservaContextoDuranteUnaConversacionCompleta() {
        var resultado = gestor.responder("Busco celulares hasta un millón", ContextoChat(), productos, conocimiento)
        resultado = gestor.responder("¿Tienen garantía?", resultado.contexto, productos, conocimiento)
        resultado = gestor.responder("¿Cuánto cuesta el segundo?", resultado.contexto, productos, conocimiento)
        assertTrue(resultado.texto, resultado.texto.contains("800.000"))
        resultado = gestor.responder("¿Tiene NFC?", resultado.contexto, productos, conocimiento)
        assertTrue(resultado.texto, resultado.texto.contains("NFC", ignoreCase = true))
        resultado = gestor.responder("¿Tiene NFC?", resultado.contexto, productos, conocimiento)
        assertTrue(resultado.texto, resultado.texto.contains("NFC", ignoreCase = true))
        resultado = gestor.responder("Gracias", resultado.contexto, productos, conocimiento)
        assertTrue(resultado.contexto.productosMostrados.isNotEmpty())
    }

    @Test fun saludoCompraYPagoSeRespondenJuntos() {
        val conocimientoCombinado = conocimiento + EntradaConocimiento("Pagos y envíos", "¿Aceptan tarjeta?", "Aceptamos pagos con tarjeta.", "tarjeta pago")
        val resultado = gestor.responder("Hola, quiero un celular y quisiera saber si aceptan tarjeta", ContextoChat(), productos, conocimientoCombinado)
        assertTrue(resultado.texto, resultado.texto.contains("celular", ignoreCase = true) || resultado.texto.contains("Teléfono"))
        assertTrue(resultado.texto, resultado.texto.contains("tarjeta", ignoreCase = true))
        assertEquals("Celulares", resultado.contexto.categoria)
    }
}
