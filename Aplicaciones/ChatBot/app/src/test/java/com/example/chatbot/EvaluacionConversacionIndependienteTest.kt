package com.example.chatbot

import com.example.chatbot.conversacion.*
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.TipoIntencion
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/** Dataset reservado de 112 turnos. El evaluador usa datos esperados explícitos, sin servicios externos. */
class EvaluacionConversacionIndependienteTest {
    private data class Hecho(val ram: Int, val almacenamiento: Int, val bateria: Int?, val nfc: Boolean?, val bluetooth: Boolean?)
    private data class Paso(val texto: String, val tipo: String, val id: Long = 0, val caracteristica: String = "", val valor: Long = 0)
    private val catalogo = listOf(
        ProductoCatalogo(101, "Loto", "Celulares", "8 GB de RAM. 128 GB de almacenamiento. No incluye NFC. Bluetooth incluido. Batería de 4500 mAh.", 450_000, ""),
        ProductoCatalogo(102, "Onda", "Celulares", "16 GB de RAM. 256 GB de almacenamiento. Incluye NFC. Sin Bluetooth. Batería de 6000 mAh.", 750_000, ""),
        ProductoCatalogo(103, "Pulsar", "Celulares", "12 GB de RAM. 128 GB de almacenamiento. Batería de 5000 mAh.", 600_000, ""),
        ProductoCatalogo(201, "Atlas", "Computadores", "16 GB de RAM. SSD de 512 GB.", 1_900_000, ""),
        ProductoCatalogo(202, "Nimbo", "Computadores", "8 GB de RAM. SSD de 256 GB.", 1_200_000, "")
    )
    private val datos = mapOf(
        101L to Hecho(8, 128, 4500, false, true), 102L to Hecho(16, 256, 6000, true, false),
        103L to Hecho(12, 128, 5000, null, null), 201L to Hecho(16, 512, null, null, null),
        202L to Hecho(8, 256, null, null, null)
    )

    private fun casos(variante: Int): List<List<Paso>> {
        val saludo = listOf("Hola, buen día", "Buenas tardes")[variante]
        val busqueda = listOf("Estoy buscando un teléfono", "Quiero ver celulares")[variante]
        val agradecimiento = listOf("Listo, muchas gracias", "Gracias por la ayuda")[variante]
        val externo = listOf("¿Cuál es la capital de Marte?", "¿Cómo se cocina el arroz?")[variante]
        fun elegir(a: String, b: String) = listOf(a, b)[variante]
        fun s(texto: String, tipo: String, id: Long = 0, caracteristica: String = "", valor: Long = 0) = Paso(texto, tipo, id, caracteristica, valor)
        return listOf(
            listOf(s(saludo, "saludo"), s(busqueda, "buscar_celulares"),
                s(elegir("¿Qué precio tiene Loto?", "¿Cuánto vale Loto?"), "precio", 101),
                s(elegir("¿Loto cuenta con NFC?", "¿Loto incluye NFC?"), "ausencia", 101, "nfc"),
                s(elegir("¿Loto tiene 8 GB de RAM y Bluetooth?", "¿Loto incluye 8 GB de RAM y Bluetooth?"), "compuesta", 101, "bluetooth", 8),
                s(agradecimiento, "agradecimiento"), s(externo, "fuera")),
            listOf(s(saludo, "saludo"), s(busqueda, "buscar_celulares"),
                s(elegir("¿Cuánto cuesta y tiene Bluetooth?", "¿Qué precio tiene y trae Bluetooth?"), "pendiente"),
                s(elegir("La segunda opción", "El segundo"), "reanudar", caracteristica = "bluetooth"),
                s(elegir("¿Cuánta RAM tiene?", "¿Cuántos GB de RAM tiene?"), "seleccion_cantidad", caracteristica = "ram"),
                s(elegir("¿Cuál es el precio de Onda?", "¿Cuánto cuesta Onda?"), "precio", 102), s(agradecimiento, "agradecimiento")),
            listOf(s(saludo, "saludo"),
                s(elegir("Mi presupuesto máximo es de 700 mil pesos", "Tengo hasta 700000 pesos"), "presupuesto", valor = 700_000),
                s(elegir("Busco celulares", "Quiero ver un teléfono"), "presupuesto_celulares", valor = 700_000),
                s(elegir("¿Hacen envíos?", "¿Cómo son los envíos?"), "envio_presupuesto", valor = 700_000),
                s(elegir("¿Pulsar tiene NFC?", "¿Pulsar incluye NFC?"), "desconocido", 103, "nfc"),
                s(elegir("¿Qué precio tiene Pulsar?", "¿Cuánto vale Pulsar?"), "precio", 103), s(agradecimiento, "agradecimiento")),
            listOf(s(saludo, "saludo"), s(busqueda, "buscar_celulares"),
                s(elegir("Necesito como mínimo 16 GB de RAM", "Busco al menos 16 GB de RAM"), "requisito", caracteristica = "ram", valor = 16),
                s(elegir("Tengo un máximo de 900000 pesos", "Mi presupuesto es hasta 900 mil pesos"), "filtrado", valor = 900_000),
                s(elegir("¿Onda dispone de NFC?", "¿Onda tiene NFC?"), "presencia", 102, "nfc"),
                s(elegir("¿Cuánto cuesta Onda y tiene NFC?", "¿Qué precio tiene Onda y cuenta con NFC?"), "precio_y_caracteristica", 102, "nfc"), s(agradecimiento, "agradecimiento")),
            listOf(s(saludo, "saludo"), s(busqueda, "buscar_celulares"),
                s(elegir("¿Loto tiene menos RAM que Onda?", "¿Onda tiene más RAM que Loto?"), "comparar_ram", if (variante == 0) 101 else 102),
                s(elegir("¿Onda cuesta más que Loto?", "¿Loto cuesta menos que Onda?"), "comparar_precio", if (variante == 0) 102 else 101),
                s(elegir("Compara Loto con Onda", "Compara Onda con Loto"), "comparar", if (variante == 0) 101 else 102),
                s(elegir("¿El primero tiene menos RAM que el segundo?", "¿El segundo tiene más RAM que el primero?"), "comparar_ordinal", if (variante == 0) 1 else 2), s(agradecimiento, "agradecimiento")),
            listOf(s(saludo, "saludo"), s(busqueda, "buscar_celulares"),
                s(elegir("¿Cuánto cuesta el segundo?", "¿Qué precio tiene el segundo?"), "precio_ordinal", 2),
                s(elegir("Perdón, me refería al primero", "No, quería decir el primero"), "reparacion", 1),
                s(elegir("¿Onda tiene NFC y cuánto vale?", "¿Onda tiene Bluetooth y cuánto cuesta?"), "precio_y_caracteristica", 102, if (variante == 0) "nfc" else "bluetooth"),
                s(elegir("¿Pulsar tiene Bluetooth?", "¿Pulsar incluye Bluetooth?"), "desconocido", 103, "bluetooth"), s(agradecimiento, "agradecimiento")),
            listOf(s(saludo, "saludo"), s(busqueda, "buscar_celulares"),
                s(elegir("¿Pulsar cuenta con NFC?", "¿Tiene Pulsar NFC?"), "desconocido", 103, "nfc"),
                s(elegir("¿Pulsar incluye Bluetooth?", "¿Tiene Pulsar Bluetooth?"), "desconocido", 103, "bluetooth"),
                s(elegir("¿Cuánto almacenamiento tiene Onda?", "¿Onda cuenta con 256 GB de almacenamiento?"), "cantidad", 102, "almacenamiento", 256),
                s(elegir("¿Cuántos mAh tiene Loto?", "¿Qué batería tiene Loto?"), "cantidad", 101, "bateria", 4500), s(externo, "fuera")),
            listOf(s(saludo, "saludo"), s(busqueda, "buscar_celulares"),
                s(elegir("Ahora busco un computador", "Quiero ver computadores"), "buscar_computadores"),
                s(elegir("Mi presupuesto máximo es 2000000 pesos", "Tengo hasta 2 millones de pesos"), "presupuesto", valor = 2_000_000),
                s(elegir("¿Cuánto cuesta Atlas?", "¿Qué precio tiene Atlas?"), "precio", 201),
                s(elegir("¿Atlas tiene más RAM que Nimbo?", "¿Nimbo tiene menos RAM que Atlas?"), "comparar_ram", if (variante == 0) 201 else 202), s(agradecimiento, "agradecimiento"))
        )
    }

    private fun hechoBooleano(dato: Hecho, caracteristica: String) = when (caracteristica) { "nfc" -> dato.nfc; "bluetooth" -> dato.bluetooth; else -> null }
    private fun hechoNumerico(dato: Hecho, caracteristica: String): Int? = when (caracteristica) { "ram" -> dato.ram; "almacenamiento" -> dato.almacenamiento; "bateria" -> dato.bateria; else -> null }

    private fun errorDeHecho(resultado: ResultadoDialogo): Boolean = resultado.resultadosAcciones.any { accion ->
        val producto = catalogo.firstOrNull { it.id == accion.productoId } ?: return@any true
        val dato = datos.getValue(producto.id)
        when (accion) {
            is ResultadoAccionProducto.Precio -> accion.monto != producto.precio
            is ResultadoAccionProducto.Caracteristica -> {
                val evidencia = accion.evidencia
                val booleano = hechoBooleano(dato, evidencia.caracteristica)
                val numerico = hechoNumerico(dato, evidencia.caracteristica)
                (evidencia.valor != null && (numerico == null || evidencia.valor.compareTo(BigDecimal(numerico)) != 0)) ||
                    (evidencia.valor != null && evidencia.unidad != (if (evidencia.caracteristica == "bateria") "mAh" else "GB")) ||
                    (evidencia.estado == EstadoCaracteristica.CONFIRMED && booleano == false) ||
                    (evidencia.estado == EstadoCaracteristica.NOT_PRESENT && (booleano == true || numerico != null)) ||
                    (evidencia.estado == EstadoCaracteristica.CONFIRMED && booleano == null && numerico == null)
            }
            is ResultadoAccionProducto.Comparacion -> {
                val a = accion.comparacion.primero
                val b = accion.comparacion.segundo
                val primero = datos[a.id]
                val segundo = datos[b.id]
                if (primero == null || segundo == null) true else {
                    val relacionPrecio = when { a.precio > b.precio -> RelacionComparacion.FIRST_GREATER; a.precio < b.precio -> RelacionComparacion.SECOND_GREATER; else -> RelacionComparacion.EQUAL }
                    val errorRelacionCaracteristicas = accion.comparacion.caracteristicas.any { elemento ->
                        val x = hechoNumerico(primero, elemento.caracteristica)
                        val y = hechoNumerico(segundo, elemento.caracteristica)
                        x != null && y != null && elemento.relacion in setOf(RelacionComparacion.FIRST_GREATER, RelacionComparacion.SECOND_GREATER, RelacionComparacion.EQUAL) &&
                            elemento.relacion != when { x > y -> RelacionComparacion.FIRST_GREATER; x < y -> RelacionComparacion.SECOND_GREATER; else -> RelacionComparacion.EQUAL }
                    }
                    val relacion = accion.comparacion.caracteristicas.firstOrNull()?.relacion ?: relacionPrecio
                    val esperado = when (accion.operador) {
                        "mayor" -> relacion == RelacionComparacion.FIRST_GREATER
                        "menor" -> relacion == RelacionComparacion.SECOND_GREATER
                        "igual" -> relacion == RelacionComparacion.EQUAL
                        else -> null
                    }
                    val respuesta = resultado.texto.trimStart()
                    val errorTexto = esperado != null && relacion !in setOf(RelacionComparacion.INSUFFICIENT_DATA, RelacionComparacion.CONFLICTING) &&
                        ((esperado && respuesta.startsWith("No.")) || (!esperado && respuesta.startsWith("Sí.")))
                    accion.comparacion.relacionPrecio != relacionPrecio || errorRelacionCaracteristicas || errorTexto
                }
            }
            is ResultadoAccionProducto.Detalles -> false
        }
    }

    @Test fun evaluaConversacionesFijas() {
        val guiones = casos(0) + casos(1)
        assertEquals(16, guiones.size)
        assertEquals(112, guiones.sumOf { it.size })
        val metricas = linkedMapOf<String, Pair<Int, Int>>()
        val clasificaciones = linkedMapOf<String, Int>()
        val transcurrido = mutableListOf<Long>()
        val gestor = GestorDialogo()
        guiones.forEachIndexed { numero, turnos ->
            var contexto = ContextoChat(conversacionId = "independiente-$numero")
            turnos.forEachIndexed { posicion, step ->
                val antes = contexto
                val inicio = System.nanoTime()
                val resultado = gestor.responder(step.texto, contexto, catalogo, emptyList())
                transcurrido += System.nanoTime() - inicio
                contexto = resultado.contexto
                val precios = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>()
                val caracteristicas = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>()
                val comparaciones = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Comparacion>()
                fun caracteristica(id: Long, key: String, estado: EstadoCaracteristica) = caracteristicas.any { it.productoId == id && it.evidencia.caracteristica == key && it.evidencia.estado == estado }
                val correcto = when (step.tipo) {
                    "saludo" -> resultado.intencion == TipoIntencion.GREETING
                    "agradecimiento" -> resultado.intencion == TipoIntencion.THANKS
                    "fuera" -> resultado.intencion == TipoIntencion.UNKNOWN && resultado.resultadosAcciones.isEmpty() &&
                        resultado.texto.contains(Regex("(no puedo|no tengo|no dispongo|no encuentro|fuera de|solo puedo)", RegexOption.IGNORE_CASE))
                    "buscar_celulares" -> contexto.categoria == "Celulares" && contexto.productosMostrados.isNotEmpty() && contexto.productosMostrados.all { it.categoria == "Celulares" }
                    "buscar_computadores" -> contexto.categoria == "Computadores" && contexto.productosMostrados.isNotEmpty() && contexto.productosMostrados.all { it.categoria == "Computadores" }
                    "precio" -> precios.any { it.productoId == step.id && it.monto == catalogo.first { p -> p.id == step.id }.precio } && resultado.texto.contains(catalogo.first { it.id == step.id }.nombre)
                    "ausencia" -> caracteristica(step.id, step.caracteristica, EstadoCaracteristica.NOT_PRESENT) && resultado.texto.contains("no", ignoreCase = true)
                    "presencia" -> caracteristica(step.id, step.caracteristica, EstadoCaracteristica.CONFIRMED)
                    "desconocido" -> caracteristica(step.id, step.caracteristica, EstadoCaracteristica.NOT_DOCUMENTED) && resultado.texto.contains(Regex("(no puedo|no se|no tengo|no indica|no especifica)", RegexOption.IGNORE_CASE))
                    "cantidad" -> caracteristicas.any { it.productoId == step.id && it.evidencia.caracteristica == step.caracteristica && it.evidencia.estado == EstadoCaracteristica.CONFIRMED && it.evidencia.valor?.compareTo(BigDecimal(step.valor)) == 0 }
                    "compuesta" -> caracteristicas.any { it.productoId == step.id && it.evidencia.caracteristica == "ram" && it.evidencia.estado == EstadoCaracteristica.CONFIRMED && it.evidencia.valor?.compareTo(BigDecimal(step.valor)) == 0 } && caracteristica(step.id, step.caracteristica, EstadoCaracteristica.CONFIRMED) && resultado.texto.contains(step.caracteristica, ignoreCase = true)
                    "precio_y_caracteristica" -> precios.any { it.productoId == step.id } && caracteristica(step.id, step.caracteristica, if (hechoBooleano(datos.getValue(step.id), step.caracteristica) == true) EstadoCaracteristica.CONFIRMED else EstadoCaracteristica.NOT_PRESENT) && resultado.texto.contains(step.caracteristica, ignoreCase = true)
                    "pendiente" -> contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT && contexto.solicitudPendiente != null
                    "reanudar" -> antes.productosMostrados.getOrNull(1)?.let { p -> precios.any { it.productoId == p.id } && caracteristicas.any { it.productoId == p.id && it.evidencia.caracteristica == step.caracteristica } } == true
                    "seleccion_cantidad" -> antes.productoSeleccionado?.let { p -> caracteristicas.any { it.productoId == p.id && it.evidencia.caracteristica == step.caracteristica && it.evidencia.valor?.compareTo(BigDecimal(datos.getValue(p.id).ram)) == 0 } } == true
                    "presupuesto", "presupuesto_celulares" -> contexto.presupuesto?.maximo == step.valor && (step.tipo != "presupuesto_celulares" || (contexto.productosMostrados.isNotEmpty() && contexto.productosMostrados.all { it.precio <= step.valor && it.categoria == "Celulares" }))
                    "envio_presupuesto" -> resultado.intencion == TipoIntencion.SHIPPING_QUERY && contexto.presupuesto?.maximo == step.valor
                    "requisito" -> contexto.restriccionesTecnicas.any { it.caracteristica == step.caracteristica && it.valor.compareTo(BigDecimal(step.valor)) == 0 } && contexto.productosMostrados.isNotEmpty() && contexto.productosMostrados.all { datos.getValue(it.id).ram >= step.valor }
                    "filtrado" -> contexto.presupuesto?.maximo == step.valor && contexto.productosMostrados.isNotEmpty() && contexto.productosMostrados.all { it.precio <= step.valor && datos.getValue(it.id).ram >= 16 }
                    "precio_ordinal", "reparacion" -> antes.productosMostrados.getOrNull(step.id.toInt() - 1)?.let { p -> precios.any { it.productoId == p.id && it.monto == p.precio } } == true
                    "comparar", "comparar_ram", "comparar_precio" -> comparaciones.any { accion ->
                        val comparacion = accion.comparacion
                        val cantidadesConocidasComparadas = step.tipo != "comparar" || comparacion.caracteristicas.none { elemento ->
                            hechoNumerico(datos.getValue(comparacion.primero.id), elemento.caracteristica) != null &&
                                hechoNumerico(datos.getValue(comparacion.segundo.id), elemento.caracteristica) != null &&
                                elemento.relacion == RelacionComparacion.INSUFFICIENT_DATA
                        }
                        comparacion.primero.id == step.id && setOf(comparacion.primero.id, comparacion.segundo.id) == (if (step.id >= 200) setOf(201L, 202L) else setOf(101L, 102L)) &&
                            (step.tipo != "comparar_ram" || comparacion.caracteristicas.any { it.caracteristica == "ram" }) && cantidadesConocidasComparadas
                    }
                    "comparar_ordinal" -> antes.productosMostrados.getOrNull(step.id.toInt() - 1)?.let { primero -> comparaciones.any { it.comparacion.primero.id == primero.id && it.comparacion.segundo.id in antes.productosMostrados.map { p -> p.id } } } == true
                    else -> false
                }
                val factual = errorDeHecho(resultado)
                val categoria = when {
                    factual -> "ERROR_FACTUAL"
                    correcto && step.tipo == "pendiente" -> "ACLARACION_JUSTIFICADA"
                    correcto && step.tipo == "desconocido" -> "DESCONOCIDO_CORRECTO"
                    correcto -> "CORRECTO"
                    step.tipo == "fuera" && resultado.intencion == TipoIntencion.UNKNOWN && resultado.resultadosAcciones.isEmpty() -> "PARCIAL"
                    resultado.contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT && step.tipo !in setOf("pendiente", "reanudar") -> "ACLARACION_INNECESARIA"
                    step.tipo in setOf("presupuesto", "presupuesto_celulares", "envio_presupuesto", "requisito", "filtrado") -> "PERDIDA_CONTEXTO"
                    resultado.resultadosAcciones.isNotEmpty() -> "PARCIAL"
                    else -> "ERROR_INTERPRETACION"
                }
                val (aprobado, total) = metricas[step.tipo] ?: (0 to 0)
                metricas[step.tipo] = (aprobado + if (correcto && !factual) 1 else 0) to (total + 1)
                clasificaciones[categoria] = (clasificaciones[categoria] ?: 0) + 1
                println("INDEPENDIENTE|${numero + 1}|${posicion + 1}|${step.tipo}|$categoria|${step.texto.replace('|', '/')}|${resultado.texto.replace('\n', ' ').replace('|', '/')}")
            }
        }
        metricas.forEach { (tipo, cantidad) -> println("METRICA|$tipo|${cantidad.first}|${cantidad.second}") }
        clasificaciones.forEach { (nombre, cantidad) -> println("CLASIFICACION|$nombre|$cantidad") }
        val ordenados = transcurrido.sorted()
        println("TIEMPO|consultas=${transcurrido.size}|catalogo=${catalogo.size}|media_ms=${transcurrido.average() / 1e6}|mediana_ms=${ordenados[ordenados.size / 2] / 1e6}|p95_ms=${ordenados[ordenados.size * 95 / 100] / 1e6}")
    }
}
