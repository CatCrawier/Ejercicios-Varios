package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.ProcesadorTexto
import org.junit.Assert.assertTrue
import org.junit.Test

/** Repeatable JVM-side latency probe; timings are reported, not used as flaky pass/fail limits. */
class EvaluacionRendimientoTest {
    @Test
    fun informaLatenciaDeCacheYDialogo() {
        val unicos = System.nanoTime()
        val muestras = (0 until 128).map { indice ->
            "busco un celular equilibrado con bateria y camara referencia $unicos $indice"
        }
        val nanosEnFrio = muestras.map { muestra ->
            val inicio = System.nanoTime()
            val procesado = ProcesadorTexto.procesar(muestra)
            assertTrue(procesado.tokens.isNotEmpty())
            System.nanoTime() - inicio
        }
        val nanosEnCaliente = buildList {
            repeat(5) {
                muestras.forEach { muestra ->
                    val inicio = System.nanoTime()
                    val procesado = ProcesadorTexto.procesar(muestra)
                    assertTrue(procesado.tokens.isNotEmpty())
                    add(System.nanoTime() - inicio)
                }
            }
        }

        val productos = listOf(
            ProductoCatalogo(1, "Nova Uno", "Celulares", "8 GB de RAM, 128 GB de almacenamiento, batería 5000 mAh.", 650_000, ""),
            ProductoCatalogo(2, "Nova Dos", "Celulares", "12 GB de RAM, 256 GB de almacenamiento y NFC.", 900_000, ""),
            ProductoCatalogo(3, "Nova Tres", "Celulares", "6 GB de RAM, 128 GB de almacenamiento y cámara de 50 MP.", 540_000, "")
        )
        val gestor = GestorDialogo()
        val consulta = "Busco un celular equilibrado hasta 900 mil"
        repeat(20) { gestor.responder(consulta, ContextoChat(), productos, emptyList()) }
        val nanosDialogo = List(100) {
            val inicio = System.nanoTime()
            val resultado = gestor.responder(consulta, ContextoChat(), productos, emptyList())
            assertTrue(resultado.texto.isNotBlank())
            System.nanoTime() - inicio
        }

        println("PERF text-cache cold median=${mediana(nanosEnFrio)}ns; warm median=${mediana(nanosEnCaliente)}ns; dialogue median=${mediana(nanosDialogo)}ns; p95=${percentil(nanosDialogo, 0.95)}ns (JVM test host)")
    }

    private fun mediana(valores: List<Long>): Long = percentil(valores, 0.5)

    private fun percentil(valores: List<Long>, fraccion: Double): Long {
        val ordenados = valores.sorted()
        return ordenados[((ordenados.size - 1) * fraccion).toInt()]
    }
}
