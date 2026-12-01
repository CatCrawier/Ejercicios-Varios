package com.example.chatbotdowngrade.respuestas

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.pln.ProcesadorTexto
import com.example.chatbotdowngrade.conversacion.ResultadoAccionProducto
import com.example.chatbotdowngrade.conversacion.EstadoCaracteristica
import com.example.chatbotdowngrade.conversacion.RelacionComparacion
import com.example.chatbotdowngrade.pln.VocabularioCaracteristicas

/** Composición local mediante plantillas, sin modelos, servicios de generación de texto ni acceso a la red. */
class GeneradorRespuestas {
    fun componerAccionesProducto(producto: ProductoCatalogo, resultados: List<ResultadoAccionProducto>): String = resultados.joinToString(" ") { resultado ->
        when (resultado) {
            is ResultadoAccionProducto.Precio -> {
                val prefijo = resultado.condicion?.let { if (it.contiene(resultado.monto)) "Sí. " else "No. " }.orEmpty()
                "$prefijo${producto.nombre} cuesta ${formatearPesos(resultado.monto)} en el catálogo de demostración."
            }
            is ResultadoAccionProducto.Caracteristica -> {
                val evidencia = resultado.evidencia
                val etiqueta = VocabularioCaracteristicas.etiqueta(evidencia.caracteristica)
                when (evidencia.estado) {
                    EstadoCaracteristica.CONFIRMED -> when {
                        resultado.restriccionComprobada && evidencia.valor != null -> "Sí. La ficha de ${producto.nombre} registra ${evidencia.valor.stripTrailingZeros().toPlainString()} ${evidencia.unidad} de $etiqueta."
                        resultado.cuantitativa && evidencia.valor != null -> "La ficha de ${producto.nombre} registra ${evidencia.valor.stripTrailingZeros().toPlainString()} ${evidencia.unidad} de $etiqueta."
                        else -> "La ficha de ${producto.nombre} confirma $etiqueta."
                    }
                    EstadoCaracteristica.NOT_MATCHING -> "No. La ficha de ${producto.nombre} registra ${evidencia.valor?.stripTrailingZeros()?.toPlainString()} ${evidencia.unidad} de $etiqueta."
                    EstadoCaracteristica.NOT_PRESENT -> "La ficha indica que ${producto.nombre} no tiene $etiqueta."
                    EstadoCaracteristica.NOT_DOCUMENTED -> "No puedo confirmar $etiqueta para ${producto.nombre} con los datos de la ficha."
                    EstadoCaracteristica.CONFLICTING -> "La información sobre $etiqueta de ${producto.nombre} es contradictoria y no puedo confirmarla."
                }
            }
            is ResultadoAccionProducto.Detalles -> "${producto.nombre}: ${producto.descripcion} Precio de muestra: ${formatearPesos(producto.precio)}. Confirma la disponibilidad con la tienda."
            is ResultadoAccionProducto.Comparacion -> {
                val comparacion = resultado.comparacion
                val caracteristica = comparacion.caracteristicas.firstOrNull()
                val relacion = caracteristica?.relacion ?: comparacion.relacionPrecio
                val esperado = when (resultado.operador) {
                    "mayor" -> relacion == RelacionComparacion.FIRST_GREATER
                    "menor" -> relacion == RelacionComparacion.SECOND_GREATER
                    else -> relacion == RelacionComparacion.EQUAL
                }
                if (relacion in setOf(RelacionComparacion.INSUFFICIENT_DATA, RelacionComparacion.CONFLICTING)) {
                    "No puedo comparar esas características porque faltan datos verificables o son contradictorios."
                } else if (resultado.operador in setOf("maximo", "minimo") && caracteristica?.primero?.valor != null && caracteristica.segundo.valor != null) {
                    val ganador = when {
                        relacion == RelacionComparacion.EQUAL -> null
                        (relacion == RelacionComparacion.FIRST_GREATER) == (resultado.operador == "maximo") -> comparacion.primero.nombre
                        else -> comparacion.segundo.nombre
                    }
                    val etiqueta = VocabularioCaracteristicas.etiqueta(caracteristica.caracteristica)
                    if (ganador == null) "${comparacion.primero.nombre} y ${comparacion.segundo.nombre} tienen la misma cantidad de $etiqueta: ${caracteristica.primero.valor.stripTrailingZeros().toPlainString()} ${caracteristica.primero.unidad}."
                    else "$ganador tiene ${if (resultado.operador == "maximo") "más" else "menos"} $etiqueta: ${comparacion.primero.nombre} registra ${caracteristica.primero.valor.stripTrailingZeros().toPlainString()} ${caracteristica.primero.unidad} y ${comparacion.segundo.nombre} ${caracteristica.segundo.valor.stripTrailingZeros().toPlainString()} ${caracteristica.segundo.unidad}."
                } else if (caracteristica?.primero?.valor != null && caracteristica.segundo.valor != null) {
                    val diferencia = caracteristica.primero.valor.subtract(caracteristica.segundo.valor).abs().stripTrailingZeros().toPlainString()
                    "${if (esperado) "Sí" else "No"}. ${comparacion.primero.nombre} tiene ${caracteristica.primero.valor.stripTrailingZeros().toPlainString()} ${caracteristica.primero.unidad} de ${VocabularioCaracteristicas.etiqueta(caracteristica.caracteristica)} y ${comparacion.segundo.nombre} tiene ${caracteristica.segundo.valor.stripTrailingZeros().toPlainString()} ${caracteristica.segundo.unidad}. La diferencia es $diferencia ${caracteristica.primero.unidad}."
                } else {
                    "${if (esperado) "Sí" else "No"}. ${comparacion.primero.nombre} cuesta ${formatearPesos(comparacion.primero.precio)} y ${comparacion.segundo.nombre} cuesta ${formatearPesos(comparacion.segundo.precio)}. Son precios de demostración; confirma la disponibilidad con la tienda."
                }
            }
        }
    }

    fun elegir(variantes: List<String>, anterior: String? = null, semilla: Int = 0): String {
        if (variantes.isEmpty()) return ""
        val inicio = Math.floorMod(semilla, variantes.size)
        val anteriorNormalizada = anterior?.let(ProcesadorTexto::normalizar)
        return (variantes.indices)
            .map { variantes[(inicio + it) % variantes.size] }
            .firstOrNull { ProcesadorTexto.normalizar(it) != anteriorNormalizada }
            ?: variantes[inicio]
    }

    fun listaCatalogo(
        categoria: String,
        textoProductos: String,
        cantidad: Int,
        textoPresupuesto: String?,
        anterior: String?,
        semilla: Int
    ): String {
        val introduccion = listOf(
            "Revisé el catálogo de demostración de $categoria y encontré estas opciones:",
            "Estas alternativas del catálogo de demostración pueden servirte para $categoria:",
            "Teniendo en cuenta lo que buscas, encontré estas opciones de $categoria en el catálogo de demostración:"
        )
        val cierre = when {
            cantidad == 1 -> listOf("Es la opción que mejor coincide con los datos disponibles. ¿Quieres revisar sus detalles?", "Encontré una opción que coincide. ¿Quieres que te cuente sus características?")
            textoPresupuesto != null -> listOf("Las opciones cumplen el rango de $textoPresupuesto. ¿Quieres comparar dos?")
            else -> listOf("Si me dices tu presupuesto, puedo filtrar la lista. ¿Cuál es tu presupuesto máximo?")
        }
        val medio = introduccion[semilla.mod(introduccion.size)]
        val fin = elegir(cierre, anterior, semilla + 1)
        val candidato = "$medio\n$textoProductos\n$fin"
        if (ProcesadorTexto.normalizar(candidato) != anterior?.let(ProcesadorTexto::normalizar)) return candidato
        val introduccionAlternativa = introduccion[(semilla + 1).mod(introduccion.size)]
        return "$introduccionAlternativa\n$textoProductos\n$fin"
    }

    fun recomendacion(producto: ProductoCatalogo, prioridadesConfirmadas: List<String>, textoPresupuesto: String?, anterior: String?, semilla: Int): String {
        val motivos = when {
            prioridadesConfirmadas.isNotEmpty() -> "La ficha respalda estas prioridades: ${prioridadesConfirmadas.joinToString(", ")}."
            else -> "Las fichas no permiten confirmar todas tus preferencias."
        }
        val presupuesto = textoPresupuesto?.let { " Está dentro de $it." }.orEmpty()
        return elegir(
            listOf(
                "La opción que mejor coincide con los datos disponibles es ${producto.nombre}, por ${formatearPesos(producto.precio)}.${presupuesto} ${producto.descripcion} $motivos ¿Quieres revisar algún detalle?",
                "Te recomiendo revisar ${producto.nombre}: cuesta ${formatearPesos(producto.precio)}.${presupuesto} ${producto.descripcion} $motivos ¿Quieres que la compare con otra?",
                "Según el catálogo, ${producto.nombre} es la opción más adecuada entre las revisadas. Cuesta ${formatearPesos(producto.precio)}.${presupuesto} ${producto.descripcion} $motivos"
            ), anterior, semilla
        )
    }

    fun marcaNoDisponible(marca: String, anterior: String?, semilla: Int): String = elegir(
        listOf(
            "No puedo verificar productos de la marca $marca: el catálogo actual no tiene fabricantes registrados. Si quieres, reviso opciones por categoría y presupuesto.",
            "El catálogo no incluye datos de fabricante, así que no voy a atribuirle la marca $marca a ningún producto. Puedo buscar por tipo de equipo o rango de precio.",
            "Por ahora no hay marcas verificadas en las fichas del catálogo. Dime si quieres que compare los equipos disponibles por características y precio."
        ), anterior, semilla
    )

    fun saludo(anterior: String?, semilla: Int): String = elegir(
        listOf(
            "¡Hola! Puedo ayudarte a buscar equipos, comparar opciones o resolver dudas de la tienda. ¿Qué necesitas?",
            "¡Buenas! Cuéntame qué producto estás buscando y te ayudo a revisar el catálogo.",
            "¡Hola! ¿Buscas un celular, un computador, un accesorio o ayuda con tu compra?"
        ), anterior, semilla
    )

    fun agradecimiento(anterior: String?, semilla: Int): String = elegir(
        listOf("¡Con gusto! Aquí estaré si quieres revisar otra opción.", "¡Claro! Cuando quieras, seguimos mirando el catálogo.", "Para eso estoy. ¿Te ayudo con algo más de la tienda?"),
        anterior, semilla
    )

    fun despedida(anterior: String?, semilla: Int): String = elegir(
        listOf("¡Hasta luego! Gracias por consultar a TecnoBot.", "¡Que estés muy bien! Aquí estaré cuando necesites otra asesoría.", "¡Chao! Vuelve cuando quieras revisar otro producto."),
        anterior, semilla
    )

    fun preguntarCategoria(anterior: String?, semilla: Int): String = elegir(
        listOf(
            "¿Qué tipo de producto buscas: celular, computador o accesorio?",
            "Para orientarte mejor, dime si buscas un celular, un computador o un accesorio.",
            "¿Qué quieres revisar primero: celulares, computadores o accesorios?"
        ), anterior, semilla
    )

    fun preguntarPresupuesto(categoria: String, anterior: String?, semilla: Int): String = elegir(
        listOf(
            "¿Cuál es tu presupuesto máximo para $categoria?",
            "Dime más o menos cuánto quieres invertir en $categoria y filtro las opciones.",
            "¿Hasta cuánto te gustaría pagar por $categoria?"
        ), anterior, semilla
    )

    fun desconocido(anterior: String?, semilla: Int): String = elegir(
        listOf(
            "¿Me cuentas un poco más? Puedo ayudarte con celulares, computadores, accesorios, pagos, garantía o soporte.",
            "Para ubicar lo que necesitas, dime el producto o el tema que quieres revisar. También puedo comparar opciones del catálogo.",
            "¿Qué quieres resolver exactamente? Si me das el producto o el tema, reviso la información disponible."
        ), anterior, semilla
    )

    fun productoFaltante(anterior: String?, semilla: Int): String = elegir(
        listOf(
            "¿De cuál producto quieres saber? En la conversación aparecen varias opciones.",
            "¿Te refieres al primero, al segundo o a otro producto de la lista?",
            "Hay más de una opción mencionada. Dime el nombre o cuál de ellas quieres consultar."
        ), anterior, semilla
    )

    fun preguntarNombreProducto(anterior: String?, semilla: Int): String = elegir(
        listOf(
            "¿De cuál producto quieres saber? Escribe el nombre o cuéntame qué categoría estás revisando.",
            "Para consultar el precio o las características, dime el nombre del producto.",
            "¿Qué equipo quieres consultar? Con el nombre puedo buscar sus datos en el catálogo."
        ), anterior, semilla
    )

    fun respuestaPreguntaFrecuente(respuesta: String, anterior: String?, semilla: Int): String = elegir(
        listOf(respuesta, "Claro. $respuesta", "$respuesta ¿Quieres que te ayude con algún detalle más?"), anterior, semilla
    )

    fun sinResultados(categoria: String, presupuesto: String, anterior: String?, semilla: Int): String = elegir(
        listOf(
            "No encontré productos de $categoria que cumplan $presupuesto en el catálogo de demostración. ¿Quieres ampliar el presupuesto?",
            "Con $presupuesto no aparecen opciones de $categoria en el catálogo de muestra. Podemos revisar otra categoría o ajustar el rango.",
            "Por ahora el catálogo de demostración no tiene $categoria dentro de $presupuesto. ¿Qué prefieres cambiar: el rango o el tipo de producto?"
        ), anterior, semilla
    )

    private fun formatearPesos(monto: Long): String = "$${monto.toString().reversed().chunked(3).joinToString(".").reversed()} COP"
}
