package com.example.chatbot

import com.example.chatbot.respuestas.GeneradorRespuestas
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GeneradorRespuestasTest {
    @Test
    fun evitaRepetirPlantillaAnteriorSiExisteAlternativa() {
        val generador = GeneradorRespuestas()
        val opciones = listOf("Encontré estas opciones.", "Revisé el catálogo y vi esto.")
        val siguiente = generador.elegir(opciones, anterior = opciones.first(), semilla = 0)
        assertNotEquals(opciones.first(), siguiente)
    }
}
