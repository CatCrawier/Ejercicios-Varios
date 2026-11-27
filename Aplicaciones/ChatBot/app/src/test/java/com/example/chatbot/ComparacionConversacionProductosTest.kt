package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.dominio.ProductoCatalogo
import org.junit.Assert.assertTrue
import org.junit.Test

class ComparacionConversacionProductosTest {
    @Test
    fun comparaPresenciaYAusenciaDeNfcEnConversacion() {
        val productos = listOf(
            ProductoCatalogo(1, "Nova Alfa", "Celulares", "Con NFC", 600_000, ""),
            ProductoCatalogo(2, "Nova Beta", "Celulares", "Sin NFC", 700_000, "")
        )
        val resultado = GestorDialogo().responder(
            "¿Puedes comparar Nova Alfa y Nova Beta en NFC?", ContextoChat(), productos, emptyList()
        )
        assertTrue(resultado.texto, resultado.texto.contains("Nova Alfa tiene NFC"))
        assertTrue(resultado.texto, resultado.texto.contains("Nova Beta") && resultado.texto.contains("no lo incluye"))
    }
}
