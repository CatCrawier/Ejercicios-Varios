package com.example.chatbot

import com.example.chatbot.conversacion.*
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.TipoIntencion
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/** Muestra fijada después de la última modificación del motor; no se usa para ajustarlo. */
class EvaluacionFinalCiegaTest {
    private data class Hecho(val ram: Int, val nfc: Boolean?)
    private data class Paso(val texto: String, val categoria: String, val evaluador: (ContextoChat, ResultadoDialogo) -> Boolean)
    private val productos = listOf(
        ProductoCatalogo(501, "Solara", "Celulares", "6 GB de RAM. Sin NFC. 128 GB de almacenamiento.", 480_000, ""),
        ProductoCatalogo(502, "Gama", "Celulares", "12 GB de RAM. NFC incluido. 256 GB de almacenamiento.", 760_000, ""),
        ProductoCatalogo(503, "Nix", "Celulares", "8 GB de RAM. 128 GB de almacenamiento.", 630_000, ""),
        ProductoCatalogo(601, "Oficio", "Computadores", "16 GB de RAM. SSD de 512 GB.", 1_700_000, ""),
        ProductoCatalogo(602, "Viaje", "Computadores", "8 GB de RAM. SSD de 256 GB.", 1_250_000, "")
    )
    private val datos = mapOf(501L to Hecho(6, false), 502L to Hecho(12, true), 503L to Hecho(8, null), 601L to Hecho(16, null), 602L to Hecho(8, null))
    private fun precios(resultado: ResultadoDialogo) = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>()
    private fun caracteristicas(resultado: ResultadoDialogo) = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>()
    private fun comparaciones(resultado: ResultadoDialogo) = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Comparacion>()

    private fun hechoIncorrecto(resultado: ResultadoDialogo): Boolean = resultado.resultadosAcciones.any { accion ->
        val producto = productos.firstOrNull { it.id == accion.productoId }
        val dato = datos[accion.productoId]
        when {
            producto == null || dato == null -> true
            accion is ResultadoAccionProducto.Precio -> accion.monto != producto.precio
            accion is ResultadoAccionProducto.Caracteristica && accion.evidencia.caracteristica == "ram" ->
                accion.evidencia.valor?.compareTo(BigDecimal(dato.ram))?.let { it != 0 } == true || accion.evidencia.estado == EstadoCaracteristica.NOT_PRESENT
            accion is ResultadoAccionProducto.Caracteristica && accion.evidencia.caracteristica == "nfc" ->
                (accion.evidencia.estado == EstadoCaracteristica.CONFIRMED && dato.nfc != true) || (accion.evidencia.estado == EstadoCaracteristica.NOT_PRESENT && dato.nfc != false)
            accion is ResultadoAccionProducto.Comparacion -> {
                val a = accion.comparacion.primero
                val b = accion.comparacion.segundo
                val relacionPrecio = when { a.precio > b.precio -> RelacionComparacion.FIRST_GREATER; a.precio < b.precio -> RelacionComparacion.SECOND_GREATER; else -> RelacionComparacion.EQUAL }
                accion.comparacion.relacionPrecio != relacionPrecio || accion.comparacion.caracteristicas.any { caracteristica ->
                    if (caracteristica.caracteristica != "ram") false else {
                        val x = datos[a.id]?.ram
                        val y = datos[b.id]?.ram
                        x != null && y != null && caracteristica.relacion in setOf(RelacionComparacion.FIRST_GREATER, RelacionComparacion.SECOND_GREATER, RelacionComparacion.EQUAL) &&
                            caracteristica.relacion != when { x > y -> RelacionComparacion.FIRST_GREATER; x < y -> RelacionComparacion.SECOND_GREATER; else -> RelacionComparacion.EQUAL }
                    }
                }
            }
            else -> false
        }
    }

    @Test fun ejecutaMuestraFinal() {
        val saludos = listOf("Hola, buenos días", "Muy buen día", "Buenas tardes", "Hola, buenas")
        val celulares = listOf("Quiero ver teléfonos", "Busco un celular", "Muéstrame celulares", "Necesito un teléfono")
        val agradecimiento = listOf("Muchas gracias", "Gracias por la ayuda", "Listo, gracias", "Te agradezco")
        fun s(texto: String, etiqueta: String, evaluador: (ContextoChat, ResultadoDialogo) -> Boolean) = Paso(texto, etiqueta, evaluador)
        fun saludo(v: Int) = s(saludos[v], "saludo") { _, r -> r.intencion == TipoIntencion.GREETING }
        fun agradecimiento(v: Int) = s(agradecimiento[v], "agradecimiento") { _, r -> r.intencion == TipoIntencion.THANKS }
        fun buscarCelular(v: Int) = s(celulares[v], "busqueda") { _, r -> r.contexto.categoria == "Celulares" && r.contexto.productosMostrados.isNotEmpty() }
        fun precio(texto: String, id: Long) = s(texto, "producto") { _, r -> precios(r).any { it.productoId == id && it.monto == productos.first { p -> p.id == id }.precio } }
        val guiones = (0..3).flatMap { v -> listOf(
            listOf(
                saludo(v), buscarCelular(v), precio(listOf("¿Cuánto vale Gama?", "¿Cuál es el precio de Gama?", "¿Qué precio tiene Gama?", "¿Cuánto cuesta Gama?")[v], 502),
                s(listOf("¿Incluye NFC Gama?", "¿Gama tiene NFC?", "¿Tiene NFC Gama?", "¿Gama cuenta con NFC?")[v], "producto") { _, r -> caracteristicas(r).any { it.productoId == 502L && it.evidencia.caracteristica == "nfc" && it.evidencia.estado == EstadoCaracteristica.CONFIRMED } },
                s(listOf("¿Gama tiene 12 GB de RAM y NFC?", "¿Gama incluye NFC y 12 GB de RAM?", "¿Tiene Gama 12 GB de RAM y NFC?", "¿Gama cuenta con 12 GB de RAM y NFC?")[v], "compuesta") { _, r -> caracteristicas(r).any { it.productoId == 502L && it.evidencia.caracteristica == "ram" && it.evidencia.valor?.compareTo(BigDecimal(12)) == 0 } && caracteristicas(r).any { it.productoId == 502L && it.evidencia.caracteristica == "nfc" && it.evidencia.estado == EstadoCaracteristica.CONFIRMED } },
                s(listOf("¿Solara tiene menos RAM que Gama?", "¿Gama tiene más RAM que Solara?", "¿Solara cuesta menos que Gama?", "¿Gama cuesta más que Solara?")[v], "referencia") { _, r -> comparaciones(r).any { setOf(it.comparacion.primero.id, it.comparacion.segundo.id) == setOf(501L, 502L) && it.comparacion.primero.id == if (v % 2 == 0) 501L else 502L } },
                agradecimiento(v)
            ),
            listOf(
                saludo(v), s(listOf("Puedo gastar hasta 700000 pesos", "Mi límite es 700 mil pesos", "Tengo 700000 pesos de presupuesto", "Mi máximo es de 700 mil pesos")[v], "presupuesto") { _, r -> r.contexto.presupuesto?.maximo == 700_000L },
                s(celulares[v], "restricciones") { _, r -> r.contexto.presupuesto?.maximo == 700_000L && r.contexto.productosMostrados.isNotEmpty() && r.contexto.productosMostrados.all { it.precio <= 700_000 && it.categoria == "Celulares" } },
                s(listOf("Necesito al menos 8 GB de RAM", "Busco mínimo 8 GB de RAM", "Quiero como mínimo 8 GB de RAM", "Necesito 8 GB de RAM como mínimo")[v], "restricciones") { _, r -> r.contexto.restriccionesTecnicas.any { it.caracteristica == "ram" && it.valor.compareTo(BigDecimal(8)) == 0 } && r.contexto.productosMostrados.isNotEmpty() && r.contexto.productosMostrados.all { datos.getValue(it.id).ram >= 8 && it.precio <= 700_000 } },
                s(listOf("¿Nix tiene NFC?", "¿Nix incluye NFC?", "¿Tiene NFC Nix?", "¿Nix cuenta con NFC?")[v], "desconocido") { _, r -> caracteristicas(r).any { it.productoId == 503L && it.evidencia.caracteristica == "nfc" && it.evidencia.estado == EstadoCaracteristica.NOT_DOCUMENTED } },
                s(listOf("¿Realizan envíos?", "¿Tienen envíos?", "¿Cómo son los envíos?", "¿Hacen envíos?")[v], "contexto") { antes, r -> r.intencion == TipoIntencion.SHIPPING_QUERY && r.contexto.presupuesto == antes.presupuesto && r.contexto.restriccionesTecnicas == antes.restriccionesTecnicas }, agradecimiento(v)
            ),
            listOf(
                saludo(v), buscarCelular(v),
                s(listOf("¿Cuánto cuesta y tiene NFC?", "¿Qué precio tiene y trae NFC?", "¿Cuánto vale y dispone de NFC?", "¿Qué precio tiene y tiene NFC?")[v], "pendiente") { _, r -> r.contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT && r.contexto.solicitudPendiente != null },
                s(listOf("La segunda opción", "El segundo", "La segunda alternativa", "El segundo producto")[v], "compuesta") { antes, r -> antes.productosMostrados.getOrNull(1)?.let { p -> precios(r).any { it.productoId == p.id } && caracteristicas(r).any { it.productoId == p.id && it.evidencia.caracteristica == "nfc" } } == true },
                s(listOf("Me refería a la primera opción", "Perdón, quería el primero", "No, prefería el primero", "En realidad, me refería al primero")[v], "referencia") { antes, r -> antes.productosMostrados.firstOrNull()?.let { p -> precios(r).any { it.productoId == p.id } && caracteristicas(r).any { it.productoId == p.id && it.evidencia.caracteristica == "nfc" } } == true },
                s(listOf("Compara el primero y el segundo", "¿El primero cuesta menos que el segundo?", "¿El segundo tiene más RAM que el primero?", "Compara el primero con el segundo")[v], "referencia") { antes, r -> comparaciones(r).any { it.comparacion.primero.id in antes.productosMostrados.map { p -> p.id } && it.comparacion.segundo.id in antes.productosMostrados.map { p -> p.id } } },
                s(listOf("¿Cómo se hornea pan?", "¿Qué es un volcán?", "¿Quién escribió una novela?", "¿Cómo se planta un árbol?")[v], "fuera") { _, r -> r.intencion == TipoIntencion.UNKNOWN && r.resultadosAcciones.isEmpty() && r.texto.contains("no tengo información", ignoreCase = true) }
            ),
            listOf(
                saludo(v), s(listOf("Busco un computador", "Necesito un computador", "Muéstrame computadores", "Quiero ver computadores")[v], "busqueda") { _, r -> r.contexto.categoria == "Computadores" && r.contexto.productosMostrados.isNotEmpty() },
                s(listOf("Tengo hasta 2 millones de pesos", "Mi máximo es 2000000 pesos", "El presupuesto es 2 millones", "Tengo 2 millones de presupuesto")[v], "presupuesto") { _, r -> r.contexto.presupuesto?.maximo == 2_000_000L },
                precio(listOf("¿Cuánto cuesta Oficio?", "¿Qué precio tiene Oficio?", "¿Cuánto vale Oficio?", "¿Cuál es el precio de Oficio?")[v], 601),
                s(listOf("¿Oficio tiene 16 GB de RAM?", "¿Tiene Oficio 16 GB de RAM?", "¿Oficio incluye 16 GB de RAM?", "¿Oficio cuenta con 16 GB de RAM?")[v], "producto") { _, r -> caracteristicas(r).any { it.productoId == 601L && it.evidencia.caracteristica == "ram" && it.evidencia.valor?.compareTo(BigDecimal(16)) == 0 } },
                s(listOf("¿Oficio tiene más RAM que Viaje?", "¿Viaje tiene menos RAM que Oficio?", "Compara Oficio con Viaje", "¿Oficio cuesta más que Viaje?")[v], "referencia") { _, r -> comparaciones(r).any { setOf(it.comparacion.primero.id, it.comparacion.segundo.id) == setOf(601L, 602L) && it.comparacion.primero.id == if (v == 1) 602L else 601L } }, agradecimiento(v)
            )
        ) }
        assertEquals(16, guiones.size)
        assertEquals(112, guiones.sumOf { it.size })
        val puntuaciones = linkedMapOf<String, Pair<Int, Int>>()
        val duraciones = mutableListOf<Long>()
        var erroresDeHecho = 0
        val gestor = GestorDialogo()
        guiones.forEachIndexed { conversacion, pasos ->
            var contexto = ContextoChat(conversacionId = "final-$conversacion")
            pasos.forEachIndexed { turno, step ->
                val antes = contexto
                val inicio = System.nanoTime()
                val resultado = gestor.responder(step.texto, antes, productos, emptyList())
                duraciones += System.nanoTime() - inicio
                contexto = resultado.contexto
                val errorDeHecho = hechoIncorrecto(resultado)
                if (errorDeHecho) erroresDeHecho++
                val aprobado = !errorDeHecho && step.evaluador(antes, resultado)
                val (ok, total) = puntuaciones[step.categoria] ?: (0 to 0)
                puntuaciones[step.categoria] = (ok + if (aprobado) 1 else 0) to (total + 1)
                println("FINAL|${conversacion + 1}|${turno + 1}|${step.categoria}|${if (errorDeHecho) "ERROR_FACTUAL" else if (aprobado) "CORRECTO" else "NO_RESUELTO"}|${step.texto.replace('|', '/')}|${resultado.texto.replace('\n', ' ').replace('|', '/')}")
            }
        }
        puntuaciones.forEach { (categoria, puntuacion) -> println("METRICA|$categoria|${puntuacion.first}|${puntuacion.second}") }
        println("ERRORES_FACTUALES|$erroresDeHecho")
        val ordenados = duraciones.sorted()
        println("TIEMPO|consultas=${duraciones.size}|catalogo=${productos.size}|media_ms=${duraciones.average() / 1e6}|mediana_ms=${ordenados[ordenados.size / 2] / 1e6}|p95_ms=${ordenados[ordenados.size * 95 / 100] / 1e6}")
    }
}
