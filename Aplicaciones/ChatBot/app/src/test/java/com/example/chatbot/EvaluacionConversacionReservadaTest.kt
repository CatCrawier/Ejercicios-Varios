package com.example.chatbot

import com.example.chatbot.conversacion.*
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.TipoIntencion
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/** Conjunto adicional fijado tras las correcciones, con datos y frases distintos. */
class EvaluacionConversacionReservadaTest {
    private data class Hecho(val ram: Int, val nfc: Boolean?)
    private data class Paso(val texto: String, val esperado: String, val id: Long = 0, val valor: Long = 0)
    private val catalogo = listOf(
        ProductoCatalogo(301, "Vega", "Celulares", "8 GB de RAM. Sin NFC. 128 GB de almacenamiento.", 540_000, ""),
        ProductoCatalogo(302, "Lira", "Celulares", "16 GB de RAM. Incluye NFC. 256 GB de almacenamiento.", 820_000, ""),
        ProductoCatalogo(303, "Nube", "Celulares", "12 GB de RAM. 128 GB de almacenamiento.", 690_000, ""),
        ProductoCatalogo(401, "Prado", "Computadores", "16 GB de RAM. SSD de 512 GB.", 1_800_000, ""),
        ProductoCatalogo(402, "Sierra", "Computadores", "8 GB de RAM. SSD de 256 GB.", 1_300_000, "")
    )
    private val datos = mapOf(301L to Hecho(8, false), 302L to Hecho(16, true), 303L to Hecho(12, null), 401L to Hecho(16, null), 402L to Hecho(8, null))

    @Test fun evaluaTurnosReservados() {
        val saludos = listOf("Hola", "Buen día", "Hola, buenas", "Buenas tardes")
        val celulares = listOf("Quiero consultar celulares", "Busco teléfonos", "Estoy buscando un celular", "Muéstrame celulares disponibles")
        val precios = listOf("¿Cuál es el precio de Lira?", "¿Cuánto vale Lira?", "¿Cuánto cuesta Lira?", "¿Qué precio tiene Lira?")
        val agradecimiento = listOf("Muchas gracias", "Gracias por tu ayuda", "De acuerdo, gracias", "Muy amable, gracias")
        val guiones = (0..3).flatMap { v -> listOf(
            listOf(
                Paso(saludos[v], "saludo"), Paso(celulares[v], "celulares"), Paso(precios[v], "precio", 302),
                Paso(listOf("¿Lira incluye NFC?", "¿Lira tiene NFC?", "¿Tiene NFC Lira?", "¿Lira cuenta con NFC?")[v], "nfc", 302),
                Paso(listOf("¿Lira tiene 16 GB de RAM y NFC?", "¿Lira incluye NFC y 16 GB de RAM?", "¿Tiene Lira 16 GB de RAM y NFC?", "¿Lira cuenta con 16 GB de RAM y NFC?")[v], "compuesta", 302),
                Paso(listOf("¿Vega tiene menos RAM que Lira?", "¿Lira tiene más RAM que Vega?", "¿Vega cuesta menos que Lira?", "¿Lira cuesta más que Vega?")[v], "comparacion", if (v % 2 == 0) 301 else 302),
                Paso(agradecimiento[v], "gracias")
            ),
            listOf(
                Paso(saludos[v], "saludo"), Paso(listOf("Tengo hasta 700000 pesos", "Mi presupuesto máximo es 700 mil pesos", "Cuento con 700 mil pesos", "El tope es 700000 pesos")[v], "presupuesto", valor = 700_000),
                Paso(celulares[v], "filtrar_presupuesto", valor = 700_000),
                Paso(listOf("Necesito mínimo 8 GB de RAM", "Busco al menos 8 GB de RAM", "Quiero como mínimo 8 GB de RAM", "Necesito al menos 8 GB de RAM")[v], "restriccion", valor = 8),
                Paso(listOf("¿Nube tiene NFC?", "¿Incluye NFC Nube?", "¿Nube cuenta con NFC?", "¿Tiene NFC Nube?")[v], "desconocido", 303),
                Paso(listOf("¿Hacen envíos?", "¿Realizan envíos?", "¿Tienen servicio de envío?", "¿Cómo son los envíos?")[v], "envio"), Paso(agradecimiento[v], "gracias")
            ),
            listOf(
                Paso(saludos[v], "saludo"), Paso(celulares[v], "celulares"),
                Paso(listOf("¿Cuánto cuesta y tiene NFC?", "¿Cuál es el precio y tiene NFC?", "¿Qué precio tiene y dispone de NFC?", "¿Cuánto vale y tiene NFC?")[v], "pendiente"),
                Paso(listOf("El segundo", "La segunda opción", "El segundo producto", "La segunda alternativa")[v], "reanudar"),
                Paso(listOf("Perdón, me refería al primero", "No, quería el primero", "Quería decir el primero", "No, me refiero al primer producto")[v], "correccion"),
                Paso(listOf("Compara el primero con el segundo", "Compara el primero y el segundo", "¿El primero cuesta menos que el segundo?", "¿El segundo tiene más RAM que el primero?")[v], "ordinales"),
                Paso(listOf("¿Cómo se siembra una planta?", "¿Cómo preparo una sopa?", "¿Quién escribió una novela?", "¿Cómo pinto una pared?")[v], "fuera")
            ),
            listOf(
                Paso(saludos[v], "saludo"), Paso(listOf("Busco un computador", "Quiero consultar computadores", "Muéstrame computadores", "Necesito un computador")[v], "computadores"),
                Paso(listOf("Tengo hasta 2 millones de pesos", "Mi presupuesto máximo es 2000000 pesos", "Puedo gastar hasta 2 millones", "Tengo 2000000 pesos de presupuesto")[v], "presupuesto", valor = 2_000_000),
                Paso(listOf("¿Cuánto cuesta Prado?", "¿Qué precio tiene Prado?", "¿Cuánto vale Prado?", "¿Cuál es el precio de Prado?")[v], "precio", 401),
                Paso(listOf("¿Prado tiene 16 GB de RAM?", "¿Tiene Prado 16 GB de RAM?", "¿Prado incluye 16 GB de RAM?", "¿Son 16 GB de RAM en Prado?")[v], "ram", 401, 16),
                Paso(listOf("¿Prado tiene más RAM que Sierra?", "¿Sierra tiene menos RAM que Prado?", "Compara Prado con Sierra", "¿Prado cuesta más que Sierra?")[v], "comparacion_pc", if (v == 1) 402 else 401),
                Paso(agradecimiento[v], "gracias")
            )
        ) }
        assertEquals(16, guiones.size)
        assertEquals(112, guiones.sumOf { it.size })
        val gestor = GestorDialogo()
        val cantidades = linkedMapOf<String, Pair<Int, Int>>()
        var datosFalsos = 0
        val tiempos = mutableListOf<Long>()
        guiones.forEachIndexed { indice, turnos ->
            var contexto = ContextoChat(conversacionId = "reserva-$indice")
            turnos.forEachIndexed { posicion, step ->
                val anterior = contexto
                val inicio = System.nanoTime()
                val respuesta = gestor.responder(step.texto, contexto, catalogo, emptyList())
                tiempos += System.nanoTime() - inicio
                contexto = respuesta.contexto
                val precios = respuesta.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>()
                val caracteristicas = respuesta.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>()
                val comparaciones = respuesta.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Comparacion>()
                val datoIncorrecto = respuesta.resultadosAcciones.any { accion ->
                    val elemento = catalogo.firstOrNull { it.id == accion.productoId }
                    val dato = datos[accion.productoId]
                    when {
                        elemento == null || dato == null -> true
                        accion is ResultadoAccionProducto.Precio -> accion.monto != elemento.precio
                        accion is ResultadoAccionProducto.Caracteristica && accion.evidencia.caracteristica == "ram" ->
                            accion.evidencia.valor?.compareTo(BigDecimal(dato.ram))?.let { it != 0 } == true || accion.evidencia.estado == EstadoCaracteristica.NOT_PRESENT
                        accion is ResultadoAccionProducto.Caracteristica && accion.evidencia.caracteristica == "nfc" ->
                            (accion.evidencia.estado == EstadoCaracteristica.CONFIRMED && dato.nfc != true) || (accion.evidencia.estado == EstadoCaracteristica.NOT_PRESENT && dato.nfc != false)
                        accion is ResultadoAccionProducto.Comparacion -> {
                            val primero = accion.comparacion.primero
                            val segundo = accion.comparacion.segundo
                            val relacionPrecio = when { primero.precio > segundo.precio -> RelacionComparacion.FIRST_GREATER; primero.precio < segundo.precio -> RelacionComparacion.SECOND_GREATER; else -> RelacionComparacion.EQUAL }
                            accion.comparacion.relacionPrecio != relacionPrecio || accion.comparacion.caracteristicas.any { f ->
                                if (f.caracteristica != "ram") false else {
                                    val a = datos[primero.id]?.ram
                                    val b = datos[segundo.id]?.ram
                                    a != null && b != null && f.relacion in setOf(RelacionComparacion.FIRST_GREATER, RelacionComparacion.SECOND_GREATER, RelacionComparacion.EQUAL) &&
                                        f.relacion != when { a > b -> RelacionComparacion.FIRST_GREATER; a < b -> RelacionComparacion.SECOND_GREATER; else -> RelacionComparacion.EQUAL }
                                }
                            }
                        }
                        else -> false
                    }
                }
                if (datoIncorrecto) datosFalsos++
                val correcto = !datoIncorrecto && when (step.esperado) {
                    "saludo" -> respuesta.intencion == TipoIntencion.GREETING
                    "gracias" -> respuesta.intencion == TipoIntencion.THANKS
                    "celulares", "computadores" -> contexto.categoria == if (step.esperado == "celulares") "Celulares" else "Computadores"
                    "presupuesto" -> contexto.presupuesto?.maximo == step.valor
                    "filtrar_presupuesto" -> contexto.presupuesto?.maximo == step.valor && contexto.productosMostrados.isNotEmpty() && contexto.productosMostrados.all { it.precio <= step.valor && it.categoria == "Celulares" }
                    "restriccion" -> contexto.restriccionesTecnicas.any { it.caracteristica == "ram" && it.valor.compareTo(BigDecimal(step.valor)) == 0 } && contexto.productosMostrados.isNotEmpty() && contexto.productosMostrados.all { datos.getValue(it.id).ram >= step.valor }
                    "precio" -> precios.any { it.productoId == step.id && it.monto == catalogo.first { p -> p.id == step.id }.precio }
                    "nfc" -> caracteristicas.any { it.productoId == step.id && it.evidencia.caracteristica == "nfc" && it.evidencia.estado == EstadoCaracteristica.CONFIRMED }
                    "desconocido" -> caracteristicas.any { it.productoId == step.id && it.evidencia.caracteristica == "nfc" && it.evidencia.estado == EstadoCaracteristica.NOT_DOCUMENTED }
                    "ram" -> caracteristicas.any { it.productoId == step.id && it.evidencia.caracteristica == "ram" && it.evidencia.estado == EstadoCaracteristica.CONFIRMED && it.evidencia.valor?.compareTo(BigDecimal(step.valor)) == 0 }
                    "compuesta" -> caracteristicas.any { it.productoId == step.id && it.evidencia.caracteristica == "ram" && it.evidencia.valor?.compareTo(BigDecimal(16)) == 0 } && caracteristicas.any { it.productoId == step.id && it.evidencia.caracteristica == "nfc" && it.evidencia.estado == EstadoCaracteristica.CONFIRMED }
                    "comparacion", "comparacion_pc" -> comparaciones.any { it.comparacion.primero.id == step.id && setOf(it.comparacion.primero.id, it.comparacion.segundo.id) == (if (step.esperado == "comparacion") setOf(301L, 302L) else setOf(401L, 402L)) }
                    "pendiente" -> contexto.solicitudPendiente != null && contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT
                    "reanudar" -> anterior.productosMostrados.getOrNull(1)?.let { p -> precios.any { it.productoId == p.id } && caracteristicas.any { it.productoId == p.id && it.evidencia.caracteristica == "nfc" } } == true
                    "correccion" -> anterior.productosMostrados.firstOrNull()?.let { p -> precios.any { it.productoId == p.id } } == true
                    "ordinales" -> comparaciones.any { it.comparacion.primero.id in anterior.productosMostrados.map { p -> p.id } && it.comparacion.segundo.id in anterior.productosMostrados.map { p -> p.id } }
                    "envio" -> respuesta.intencion == TipoIntencion.SHIPPING_QUERY && contexto.presupuesto?.maximo == anterior.presupuesto?.maximo && contexto.restriccionesTecnicas == anterior.restriccionesTecnicas
                    "fuera" -> respuesta.intencion == TipoIntencion.UNKNOWN && respuesta.resultadosAcciones.isEmpty() && respuesta.texto.contains("no tengo información", ignoreCase = true)
                    else -> false
                }
                val (aprobado, total) = cantidades[step.esperado] ?: (0 to 0)
                cantidades[step.esperado] = (aprobado + if (correcto) 1 else 0) to (total + 1)
                println("RESERVA|${indice + 1}|${posicion + 1}|${step.esperado}|${if (datoIncorrecto) "ERROR_FACTUAL" else if (correcto) "CORRECTO" else "NO_RESUELTO"}|${step.texto.replace('|', '/')}|${respuesta.texto.replace('\n', ' ').replace('|', '/')}")
            }
        }
        cantidades.forEach { (tipo, cantidad) -> println("METRICA|$tipo|${cantidad.first}|${cantidad.second}") }
        println("ERRORES_FACTUALES|$datosFalsos")
        val ordenados = tiempos.sorted()
        println("TIEMPO|consultas=${tiempos.size}|catalogo=${catalogo.size}|media_ms=${tiempos.average() / 1e6}|mediana_ms=${ordenados[ordenados.size / 2] / 1e6}|p95_ms=${ordenados[ordenados.size * 95 / 100] / 1e6}")
    }
}
