package com.example.chatbot

import com.example.chatbot.conversacion.*
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.TipoIntencion
import org.junit.Assert.assertEquals
import org.junit.Test

/** Conjunto fijo: se registra cada turno, incluso si el motor no puede resolverlo. */
class EvaluacionReservadaFaseSieteTest {
    private data class Paso(val mensaje: String, val criterio: String, val objetivo: Long = 0, val caracteristica: String = "")
    private val productos = listOf(
        ProductoCatalogo(11, "Aster", "Celulares", "8 GB de RAM, 128 GB de almacenamiento. Sin NFC. Batería de 5000 mAh.", 500_000, ""),
        ProductoCatalogo(12, "Boreal", "Celulares", "16 GB de RAM, 256 GB de almacenamiento. Incluye NFC y Wi-Fi. Batería de 6000 mAh.", 700_000, ""),
        ProductoCatalogo(13, "Cobalto", "Celulares", "32 GB de RAM, 512 GB de almacenamiento. Batería de 6000 mAh.", 1_100_000, "")
    )

    @Test fun evaluacionFija() {
        val busquedas = listOf("Busco un celular", "Muéstrame teléfonos", "Quiero comprar un móvil")
        val agradecimiento = listOf("Muchas gracias", "Ok, gracias", "Te agradezco")
        val externo = listOf("¿Cómo preparo una pizza?", "¿Quién ganó la guerra de Troya?", "¿Cómo se cultivan tomates?")
        val guiones = (0..2).flatMap { v -> listOf(
            listOf(
                Paso(busquedas[v], "busqueda"), Paso(listOf("¿Qué precio tiene Aster?", "¿Cuánto cuesta Aster?", "Dime el precio de Aster")[v], "precio", 11),
                Paso(listOf("¿Aster incluye NFC?", "¿Tiene NFC Aster?", "¿Aster cuenta con NFC?")[v], "ausencia", 11, "nfc"),
                Paso(listOf("¿Aster tiene 8 GB de RAM y NFC?", "¿Aster cuenta con 8 GB de RAM y NFC?", "¿Hay 8 GB de RAM y NFC en Aster?")[v], "compuesta", 11, "nfc"),
                Paso(listOf("¿Aster tiene menos RAM que Boreal?", "¿Boreal tiene más RAM que Aster?", "Compara Aster con Boreal")[v], "comparacion", if (v == 1) 12 else 11),
                Paso(agradecimiento[v], "agradecimiento"), Paso(externo[v], "fuera")
            ),
            listOf(
                Paso(busquedas[v], "busqueda"), Paso(listOf("Mi presupuesto máximo es 800000 pesos", "Tengo hasta 800 mil pesos", "No puedo gastar más de 800000 pesos")[v], "presupuesto"),
                Paso(listOf("¿Cuánto vale Boreal?", "¿Qué precio tiene Boreal?", "¿Cuánto cuesta Boreal?")[v], "precio", 12),
                Paso(listOf("No, me refería al primero", "Perdón, quería el primero", "Me refería al primer producto")[v], "correccion"),
                Paso(listOf("¿Cobalto incluye NFC?", "¿Tiene NFC Cobalto?", "¿Cobalto tiene NFC?")[v], "desconocida", 13, "nfc"),
                Paso(listOf("¿Cuánto vale Boreal y tiene NFC?", "¿Qué precio y NFC tiene Boreal?", "¿Boreal tiene NFC y cuánto cuesta?")[v], "precio_y_caracteristica", 12, "nfc"),
                Paso(agradecimiento[v], "agradecimiento")
            ),
            listOf(
                Paso(busquedas[v], "busqueda"), Paso(listOf("¿Cuánto cuesta y tiene NFC?", "¿Qué precio tiene y trae NFC?", "¿Cuánto vale y dispone de NFC?")[v], "pendiente"),
                Paso(listOf("El segundo", "La segunda opción", "El segundo producto")[v], "reanudar"),
                Paso(listOf("¿El segundo tiene más RAM que el primero?", "Compara el primero y el segundo", "¿El primero cuesta menos que el segundo?")[v], "comparacion_ordinal"),
                Paso(listOf("¿Cuánto cuesta Aster?", "¿Qué precio tiene Aster?", "¿Cuánto vale Aster?")[v], "precio", 11),
                Paso(agradecimiento[v], "agradecimiento"), Paso(externo[v], "fuera")
            ),
            listOf(
                Paso(busquedas[v], "busqueda"), Paso(listOf("Necesito al menos 12 GB de RAM", "Busco mínimo 12 GB de RAM", "Quiero como mínimo 12 GB de RAM")[v], "restriccion"),
                Paso(listOf("Tengo un presupuesto máximo de 900 mil", "No más de 900000 pesos", "Mi tope es 900000 pesos")[v], "presupuesto_900"),
                Paso(listOf("¿Hacen envíos?", "¿Tienen envíos?", "¿Realizan envíos?")[v], "envio_y_contexto"),
                Paso(listOf("¿Boreal tiene 16 GB de RAM?", "¿Tiene Boreal 16 GB de RAM?", "¿Boreal incluye 16 GB de RAM?")[v], "cantidad", 12, "ram"),
                Paso(agradecimiento[v], "agradecimiento"), Paso(externo[v], "fuera")
            ),
            listOf(
                Paso(busquedas[v], "busqueda"), Paso(listOf("¿Boreal tiene 256 GB de almacenamiento?", "¿Tiene Boreal 256 GB de almacenamiento?", "¿Incluye Boreal 256 GB de almacenamiento?")[v], "cantidad", 12, "almacenamiento"),
                Paso(listOf("¿Qué batería tiene Cobalto?", "¿Cuántos mAh tiene Cobalto?", "¿Cuánta batería tiene Cobalto?")[v], "cantidad", 13, "bateria"),
                Paso(listOf("¿Aster tiene Bluetooth?", "¿Incluye Bluetooth Aster?", "¿Aster cuenta con Bluetooth?")[v], "desconocida", 11, "bluetooth"),
                Paso(listOf("¿Aster cuesta menos que Boreal?", "¿Boreal cuesta más que Aster?", "Compara Aster con Boreal")[v], "comparacion", if (v == 1) 12 else 11),
                Paso(agradecimiento[v], "agradecimiento"), Paso(externo[v], "fuera")
            )
        ) }
        assertEquals(15, guiones.size)
        assertEquals(105, guiones.sumOf { it.size })
        val gestor = GestorDialogo()
        val puntuaciones = linkedMapOf<String, Pair<Int, Int>>()
        val duraciones = mutableListOf<Long>()
        guiones.forEachIndexed { conversacion, guion ->
            var contexto = ContextoChat(conversacionId = "holdout-$conversacion")
            guion.forEachIndexed { turno, step ->
                val antes = contexto
                val inicio = System.nanoTime()
                val resultado = gestor.responder(step.mensaje, contexto, productos, emptyList())
                duraciones += System.nanoTime() - inicio
                contexto = resultado.contexto
                val caracteristicas = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>()
                val precios = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>()
                val comparaciones = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Comparacion>()
                val exito = when (step.criterio) {
                    "busqueda" -> contexto.categoria == "Celulares" && contexto.productosMostrados.isNotEmpty()
                    "precio" -> precios.any { it.productoId == step.objetivo && it.monto == productos.first { p -> p.id == step.objetivo }.precio }
                    "ausencia" -> caracteristicas.any { it.productoId == step.objetivo && it.evidencia.caracteristica == step.caracteristica && it.evidencia.estado == EstadoCaracteristica.NOT_PRESENT }
                    "desconocida" -> caracteristicas.any { it.productoId == step.objetivo && it.evidencia.caracteristica == step.caracteristica && it.evidencia.estado == EstadoCaracteristica.NOT_DOCUMENTED }
                    "cantidad" -> caracteristicas.any { it.productoId == step.objetivo && it.evidencia.caracteristica == step.caracteristica && it.evidencia.estado == EstadoCaracteristica.CONFIRMED && it.evidencia.valor != null }
                    "compuesta" -> caracteristicas.any { it.productoId == step.objetivo && it.evidencia.caracteristica == "ram" && it.evidencia.valor?.toInt() == 8 } && caracteristicas.any { it.productoId == step.objetivo && it.evidencia.caracteristica == "nfc" && it.evidencia.estado == EstadoCaracteristica.NOT_PRESENT }
                    "precio_y_caracteristica" -> precios.any { it.productoId == step.objetivo } && caracteristicas.any { it.productoId == step.objetivo && it.evidencia.caracteristica == step.caracteristica && it.evidencia.estado == EstadoCaracteristica.CONFIRMED }
                    "comparacion" -> comparaciones.any { it.comparacion.primero.id == step.objetivo && setOf(it.comparacion.primero.id, it.comparacion.segundo.id) == setOf(11L, 12L) }
                    "comparacion_ordinal" -> comparaciones.any { it.comparacion.primero.id in antes.productosMostrados.map { p -> p.id } && it.comparacion.segundo.id in antes.productosMostrados.map { p -> p.id } }
                    "presupuesto" -> contexto.presupuesto?.maximo == 800_000L && contexto.productosMostrados.none { it.precio > 800_000 }
                    "presupuesto_900" -> contexto.presupuesto?.maximo == 900_000L
                    "restriccion" -> contexto.restriccionesTecnicas.any { it.caracteristica == "ram" && it.valor.toInt() == 12 }
                    "envio_y_contexto" -> resultado.intencion == TipoIntencion.SHIPPING_QUERY && contexto.restriccionesTecnicas.any { it.caracteristica == "ram" && it.valor.toInt() == 12 }
                    "pendiente" -> contexto.solicitudPendiente != null && contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT
                    "reanudar" -> antes.productosMostrados.getOrNull(1)?.let { p -> precios.any { it.productoId == p.id } && caracteristicas.any { it.productoId == p.id && it.evidencia.caracteristica == "nfc" } } == true
                    "correccion" -> antes.productosMostrados.firstOrNull()?.let { p -> precios.any { it.productoId == p.id } } == true
                    "agradecimiento" -> resultado.intencion == TipoIntencion.THANKS
                    "fuera" -> resultado.intencion == TipoIntencion.UNKNOWN && resultado.resultadosAcciones.isEmpty()
                    else -> false
                }
                val (aprobado, total) = puntuaciones[step.criterio] ?: (0 to 0)
                puntuaciones[step.criterio] = (aprobado + if (exito) 1 else 0) to (total + 1)
                println("HOLDOUT|${conversacion + 1}|${turno + 1}|${step.criterio}|${if (exito) "CORRECTO" else "NO_RESUELTO"}|${step.mensaje.replace('|', '/')}|${resultado.texto.replace('\n', ' ').replace('|', '/')}")
            }
        }
        puntuaciones.forEach { (criterio, puntuacion) -> println("METRICA|$criterio|${puntuacion.first}|${puntuacion.second}") }
        val ordenados = duraciones.sorted()
        println("TIEMPO|consultas=${duraciones.size}|catalogo=${productos.size}|media_ms=${duraciones.average() / 1e6}|mediana_ms=${ordenados[ordenados.size / 2] / 1e6}|p95_ms=${ordenados[(ordenados.size * 95 / 100).coerceAtMost(ordenados.lastIndex)] / 1e6}")
    }
}
