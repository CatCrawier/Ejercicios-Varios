package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.conversacion.EstadoCaracteristica
import com.example.chatbot.conversacion.ResultadoAccionProducto
import com.example.chatbot.dominio.ProductoCatalogo
import org.junit.Assert.*
import org.junit.Test

/** Evaluación con catálogo y expresiones distintos de los casos de regresión. */
class EvaluacionFaseSeisTest {
    private val catalogo = listOf(
        ProductoCatalogo(41, "Lumen", "Celulares", "Sin NFC. 4 GB de RAM", 420_000, ""),
        ProductoCatalogo(42, "Nadir", "Celulares", "NFC incluido. 12 GB de RAM", 680_000, ""),
        ProductoCatalogo(43, "Orion", "Celulares", "16 GB de RAM", 950_000, "")
    )
    private val gestor = GestorDialogo()
    private val contexto = ContextoChat(categoria = "Celulares", productosMostrados = catalogo)

    @Test fun consultasEquivalentesConservanPrecioYCaracteristica() {
        val directo = gestor.responder("¿Qué precio tiene Nadir y trae NFC?", contexto, catalogo, emptyList())
        val seleccionado = gestor.responder("¿Qué precio tiene y trae NFC?", contexto.copy(productoSeleccionado = catalogo[1]), catalogo, emptyList())
        for (resultado in listOf(directo, seleccionado)) {
            assertEquals(680_000L, resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>().single().monto)
            val dato = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>().single()
            assertEquals(42L, dato.productoId)
            assertEquals(EstadoCaracteristica.CONFIRMED, dato.evidencia.estado)
        }
    }

    @Test fun seguimientoConservaPresupuestoYExcluyeProductosCostosos() {
        val primero = gestor.responder("Mi presupuesto es de hasta 750 mil pesos", ContextoChat(), catalogo, emptyList())
        val segundo = gestor.responder("Busco un celular", primero.contexto, catalogo, emptyList())
        assertEquals(750_000L, segundo.contexto.presupuesto?.maximo)
        assertFalse(segundo.contexto.productosMostrados.any { it.precio > 750_000 })
    }

    @Test fun caracteristicaDesconocidaNoSePresentaComoConfirmada() {
        val resultado = gestor.responder("¿El último tiene NFC?", contexto, catalogo, emptyList())
        val dato = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>().single()
        assertEquals(43L, dato.productoId)
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, dato.evidencia.estado)
    }

    @Test fun informaTiempoObservadoSinUmbralDeRendimiento() {
        repeat(10) { gestor.responder("¿Qué precio tiene Nadir y trae NFC?", contexto, catalogo, emptyList()) }
        val inicio = System.nanoTime()
        repeat(100) { gestor.responder("¿Qué precio tiene Nadir y trae NFC?", contexto, catalogo, emptyList()) }
        val milisegundosTranscurridos = (System.nanoTime() - inicio) / 1_000_000.0
        println("Fase 6: 100 consultas locales, tiempo total ${milisegundosTranscurridos} ms; media ${milisegundosTranscurridos / 100} ms")
    }
}
