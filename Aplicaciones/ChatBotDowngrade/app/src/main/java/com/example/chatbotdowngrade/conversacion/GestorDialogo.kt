package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.dominio.IntercambioConversacion
import com.example.chatbotdowngrade.dominio.EntradaConocimiento
import com.example.chatbotdowngrade.diagnostico.AccionDiagnostico
import com.example.chatbotdowngrade.diagnostico.MotivoDiagnostico
import com.example.chatbotdowngrade.diagnostico.DiagnosticoDialogo
import com.example.chatbotdowngrade.conocimiento.BuscadorConocimiento
import com.example.chatbotdowngrade.pln.RestriccionPresupuesto
import com.example.chatbotdowngrade.pln.ExtractorEntidades
import com.example.chatbotdowngrade.pln.CoincidenciaIntencion
import com.example.chatbotdowngrade.pln.ReconocedorIntencionesHibrido
import com.example.chatbotdowngrade.pln.TipoIntencion
import com.example.chatbotdowngrade.pln.SegmentadorMensajes
import com.example.chatbotdowngrade.pln.ReferenciaProducto
import com.example.chatbotdowngrade.pln.ProcesadorTexto
import com.example.chatbotdowngrade.respuestas.GeneradorRespuestas

data class ResultadoDialogo(
    val texto: String,
    val categoria: String,
    val intencion: TipoIntencion,
    val confianza: Double,
    val contexto: ContextoChat,
    val resultadosAcciones: List<ResultadoAccionProducto> = emptyList()
)

/** Coordina el procesamiento local del lenguaje, los datos de Room, el contexto y las respuestas con plantillas. */
class GestorDialogo(
    private val reconocedorIntenciones: ReconocedorIntencionesHibrido = ReconocedorIntencionesHibrido(),
    private val extractorEntidades: ExtractorEntidades = ExtractorEntidades(),
    private val gestorContexto: GestorContexto = GestorContexto(),
    private val generadorRespuestas: GeneradorRespuestas = GeneradorRespuestas(),
    private val clasificadorProductos: ClasificadorProductos = ClasificadorProductos(),
    private val verificadorCaracteristicas: VerificadorCaracteristicasProducto = VerificadorCaracteristicasProducto(),
    private val diagnosticos: DiagnosticoDialogo = DiagnosticoDialogo()
) {
    private val planificador = PlanificadorDialogo()
    private val buscadorConocimiento = BuscadorConocimiento()
    private val segmentadorMensajes = SegmentadorMensajes()
    private val motorComparacion = MotorComparacionProductos(verificadorCaracteristicas)
    private val ejecutorAccionesProducto = EjecutorAccionesProducto(verificadorCaracteristicas, extractorEntidades)
    private val resolutorReferencias = ResolutorReferenciasProducto()
    fun responder(
        mensaje: String,
        contexto: ContextoChat,
        productos: List<ProductoCatalogo>,
        conocimiento: List<EntradaConocimiento>,
        categoriaSeleccionada: String? = null
    ): ResultadoDialogo {
        if (!diagnosticos.habilitado) return responderInternamente(mensaje, contexto, productos, conocimiento, categoriaSeleccionada)
        val inicio = System.nanoTime()
        val entidades = extractorEntidades.extraer(mensaje, productos)
        val coincidencia = reconocedorIntenciones.reconocer(mensaje, contexto.categoria ?: categoriaSeleccionada)
        val resultado = responderInternamente(mensaje, contexto, productos, conocimiento, categoriaSeleccionada)
        val estabaPendiente = contexto.solicitudPendiente != null || contexto.preguntaPendiente != PreguntaPendiente.NONE
        val pendienteResuelto = estabaPendiente && resultado.contexto.solicitudPendiente == null &&
            resultado.contexto.preguntaPendiente == PreguntaPendiente.NONE
        val accion = when {
            resultado.contexto.preguntaPendiente != PreguntaPendiente.NONE -> AccionDiagnostico.CLARIFY
            pendienteResuelto -> AccionDiagnostico.CONTINUE_PENDING
            resultado.contexto.productoSeleccionado != null && resultado.intencion in setOf(TipoIntencion.PRODUCT_SEARCH, TipoIntencion.PRODUCT_FILTER) ->
                AccionDiagnostico.RECOMMEND
            resultado.intencion == TipoIntencion.FAQ_QUERY -> AccionDiagnostico.EXPLAIN
            else -> when (resultado.intencion) {
                TipoIntencion.PRODUCT_SEARCH -> AccionDiagnostico.SEARCH
                TipoIntencion.PRODUCT_FILTER -> AccionDiagnostico.FILTER
                TipoIntencion.PRODUCT_PRICE -> AccionDiagnostico.PRICE
                TipoIntencion.PRODUCT_DETAILS -> AccionDiagnostico.FEATURE
                TipoIntencion.PRODUCT_COMPARISON -> AccionDiagnostico.COMPARE
                TipoIntencion.PRODUCT_ALTERNATIVES -> AccionDiagnostico.RESOLVE_REFERENCE
                TipoIntencion.WARRANTY_QUERY, TipoIntencion.PAYMENT_QUERY, TipoIntencion.SHIPPING_QUERY,
                TipoIntencion.TECHNICAL_SUPPORT -> AccionDiagnostico.KNOWLEDGE
                TipoIntencion.CLARIFICATION -> AccionDiagnostico.CLARIFY
                TipoIntencion.GREETING, TipoIntencion.THANKS, TipoIntencion.FAREWELL -> AccionDiagnostico.SOCIAL
                else -> AccionDiagnostico.UNKNOWN
            }
        }
        val evidencia = resultado.contexto.productoSeleccionado?.let { seleccionado ->
            (entidades.caracteristicasConsultadas.map { verificadorCaracteristicas.comprobar(seleccionado, it) } +
                entidades.caracteristicasRequeridas.map { verificadorCaracteristicas.comprobar(seleccionado, it) } +
                entidades.restriccionesTecnicas.map { verificadorCaracteristicas.comprobar(seleccionado, it) })
                .distinctBy { it.caracteristica to it.estado }
        }.orEmpty()
        val restriccionNoCumplida = evidencia.any {
            it.caracteristica in entidades.caracteristicasRequeridas && it.estado == EstadoCaracteristica.NOT_PRESENT
        } || entidades.restriccionesTecnicas.any { restriccion ->
            evidencia.any { it.caracteristica == restriccion.caracteristica && it.estado == EstadoCaracteristica.NOT_MATCHING }
        }
        val motivo = when {
            coincidencia.necesitaAclaracion -> MotivoDiagnostico.AMBIGUOUS_INTENT
            resultado.contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT -> MotivoDiagnostico.AMBIGUOUS_PRODUCT
            resultado.contexto.preguntaPendiente == PreguntaPendiente.ASK_CATEGORY -> MotivoDiagnostico.MISSING_CATEGORY
            restriccionNoCumplida -> MotivoDiagnostico.CONSTRAINT_NOT_MET
            evidencia.any { it.estado == EstadoCaracteristica.NOT_DOCUMENTED || it.estado == EstadoCaracteristica.CONFLICTING } -> MotivoDiagnostico.MISSING_EVIDENCE
            evidencia.any { it.estado == EstadoCaracteristica.CONFIRMED } -> MotivoDiagnostico.VERIFIED_MATCH
            else -> MotivoDiagnostico.NONE
        }
        diagnosticos.registro(coincidencia, entidades, accion, evidencia, contexto, resultado.contexto, motivo, System.nanoTime() - inicio)
        return resultado
    }

    private fun responderInternamente(
        mensaje: String,
        contexto: ContextoChat,
        productos: List<ProductoCatalogo>,
        conocimiento: List<EntradaConocimiento>,
        categoriaSeleccionada: String? = null
    ): ResultadoDialogo {
        val segmentos = segmentadorMensajes.segmentar(mensaje)
        if (segmentos.size > 1) {
            val resultados = mutableListOf(responderInternamente(segmentos.first(), contexto, productos, conocimiento, categoriaSeleccionada))
            for (segmento in segmentos.drop(1)) {
                val resultadoAnterior = resultados.last()
                val siguiente = responderInternamente(segmento, resultadoAnterior.contexto, productos, conocimiento, categoriaSeleccionada)
                val previo = resultadoAnterior.contexto.solicitudPendiente
                val pendiente = siguiente.contexto.solicitudPendiente
                if (previo != null && pendiente != null && resultadoAnterior.contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT &&
                    siguiente.contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT) {
                    val acciones = (previo.accionesEfectivas() + pendiente.accionesEfectivas()).take(8)
                    val combinado = previo.copy(acciones = acciones)
                    resultados[resultados.lastIndex] = siguiente.copy(texto = resultadoAnterior.texto,
                        contexto = siguiente.contexto.copy(solicitudPendiente = combinado))
                } else {
                    resultados += siguiente
                }
            }
            return resultados.last().copy(texto = resultados.joinToString("\n\n") { it.texto }, resultadosAcciones = resultados.flatMap { it.resultadosAcciones })
        }
        val entidades = extractorEntidades.extraer(mensaje, productos)
        val coincidencia = reconocedorIntenciones.reconocer(mensaje, contexto.categoria ?: categoriaSeleccionada)
        val normalizado = ProcesadorTexto.procesar(mensaje).canonico
        if (entidades.rangoTecnicoInvalido) {
            return finalizar(contexto, "El mínimo del rango supera al máximo. ¿Puedes indicar un rango válido?",
                contexto.categoria ?: "Productos", TipoIntencion.CLARIFICATION, coincidencia.confianza)
        }
        val plan = planificador.plan(mensaje, coincidencia, entidades, contexto)
        val intencionReconocida = plan.intencion
        val intencion = if (entidades.categoria == null && entidades.categoriasNegadas.isNotEmpty() &&
            intencionReconocida == TipoIntencion.PRODUCT_SEARCH) TipoIntencion.UNKNOWN else intencionReconocida
        val actualizado = gestorContexto.aplicarMensajeUsuario(contexto, mensaje, intencion, entidades)
        val anterior = contexto.respuestaAnterior
        val semilla = (mensaje.hashCode() xor contexto.conversacionId.hashCode()) + actualizado.cantidadTurnos
        val categoria = entidades.categoria ?: contexto.categoria ?: categoriaSeleccionada
        val cambioCategoria = intencion !in setOf(TipoIntencion.FAQ_QUERY, TipoIntencion.WARRANTY_QUERY, TipoIntencion.PAYMENT_QUERY,
            TipoIntencion.SHIPPING_QUERY, TipoIntencion.TECHNICAL_SUPPORT) && contexto.categoria != null && entidades.categoria != null && entidades.categoria != contexto.categoria
        val contextoReferencia = if (cambioCategoria) actualizado else contexto
        val seleccion = resolutorReferencias.resolver(normalizado, contextoReferencia.productosMostrados)
        if (seleccion?.invalido == true) {
            val cantidad = contextoReferencia.productosMostrados.size
            val aclaracion = if (cantidad == 0) "Todavía no te mostré productos. Dime el nombre del que quieres consultar."
                else "Solo te mostré $cantidad opciones. ¿Cuál de ellas quieres consultar?"
            val pendiente = if (intencion in setOf(TipoIntencion.PRODUCT_PRICE, TipoIntencion.PRODUCT_DETAILS, TipoIntencion.PRODUCT_COMPARISON))
                actualizado.copy(solicitudPendiente = plan.pendiente(mensaje)) else actualizado
            return finalizar(pendiente, aclaracion,
                categoria ?: "Productos", intencion, coincidencia.confianza, PreguntaPendiente.ASK_PRODUCT)
        }
        val productoReferenciado = seleccion?.indices?.singleOrNull()?.let { contextoReferencia.productosMostrados[it] }
            ?: resolverReferencia(entidades.referenciaProducto, contextoReferencia)
        val producto = entidades.productoMencionado ?: productoReferenciado?.let { historical -> productos.firstOrNull { it.id == historical.id } }
        val etiquetaCategoria = categoriaParaResultado(intencion, categoria, producto)

        val comparacionPendiente = contexto.solicitudPendiente?.takeIf { it.intencion == TipoIntencion.PRODUCT_COMPARISON }
        if (comparacionPendiente != null && producto != null) {
            val original = resolutorReferencias.referenciasComparacion(comparacionPendiente.mensaje, contexto.productosMostrados, productos)
            if (original.size == 2 && original.count { it.size > 1 } == 1 && original.any { grupo -> grupo.size > 1 && grupo.any { it.id == producto.id } }) {
                val resuelto = original.map { grupo -> if (grupo.size == 1) grupo.single() else producto }
                return responderComparacionResuelta(actualizado.copy(solicitudPendiente = null, ultimaPregunta = comparacionPendiente.mensaje),
                    resuelto, comparacionPendiente.mensaje, coincidencia)
            }
        }

        if (contexto.solicitudPendiente?.intencion == TipoIntencion.PRODUCT_COMPARISON && (seleccion?.indices?.size ?: 0) >= 2) {
            val actual = seleccion!!.indices.mapNotNull { indice ->
                productos.firstOrNull { it.id == contextoReferencia.productosMostrados[indice].id }
            }
            if (actual.size == seleccion.indices.size) {
                return compararProductos(actualizado.copy(solicitudPendiente = null, ultimaPregunta = contexto.solicitudPendiente.mensaje), actual, coincidencia)
            }
            return finalizar(actualizado, "Una de esas opciones ya no está en el catálogo. ¿Cuáles quieres comparar?",
                etiquetaCategoria, TipoIntencion.PRODUCT_COMPARISON, coincidencia.confianza, PreguntaPendiente.ASK_PRODUCT)
        }

        val correccionExplicita = Regex("\\b(?:me referia|me refiero|queria decir|me equivoque|perdon|no el|no la)\\b").containsMatchIn(normalizado)
        val corregidoTrasNo = Regex("^\\s*no\\s*[,;:]\\s*(?:yo\\s+)?(?:quer[ií]a|buscaba|prefer[ií]a|pensaba)\\b", RegexOption.IGNORE_CASE).containsMatchIn(mensaje)
        val corrigeReferencia = correccionExplicita || corregidoTrasNo
        if (corrigeReferencia && producto != null && contexto.ultimasAccionesProducto.isNotEmpty()) {
            return ejecutarAccionesProducto(actualizado, producto, contexto.ultimasAccionesProducto, contexto.ultimasAccionesProducto.first().intencion, coincidencia)
        }

        if (intencion == TipoIntencion.PRODUCT_COMPARISON) {
            val referencias = resolutorReferencias.referenciasComparacion(mensaje, contextoReferencia.productosMostrados, productos)
            if (referencias.size == 2) {
                val ambiguos = referencias.firstOrNull { it.size > 1 }
                if (ambiguos != null) {
                    val opciones = ambiguos.joinToString(", ") { it.nombre }
                    val conocido = referencias.firstOrNull { it.size == 1 }?.singleOrNull()
                    return finalizar(actualizado.copy(solicitudPendiente = plan.pendiente(mensaje)),
                        "¿Cuál de estos productos quieres comparar: $opciones?", etiquetaCategoria, intencion, coincidencia.confianza,
                        PreguntaPendiente.ASK_PRODUCT, productoSeleccionado = conocido)
                }
                return responderComparacionResuelta(actualizado, referencias.map { it.single() }, mensaje, coincidencia)
            }
        }

        if (intencion == TipoIntencion.PRODUCT_COMPARISON && (seleccion?.indices?.size ?: 0) >= 2) {
            val seleccionado = seleccion!!.indices.map { contextoReferencia.productosMostrados[it] }
            val actual = seleccionado.mapNotNull { old -> productos.firstOrNull { it.id == old.id } }
            if (actual.size != seleccionado.size) {
                return finalizar(actualizado, "Una de esas opciones ya no está en el catálogo. ¿Quieres revisar las disponibles?",
                    etiquetaCategoria, intencion, coincidencia.confianza)
            }
            val relacional = Regex("\\b(?:mas|menos|mayor|menor|misma|igual)\\b.*\\bque\\b").containsMatchIn(normalizado)
            if (relacional && actual.size == 2) {
                val operador = when {
                    Regex("\\b(?:mas|mayor)\\b").containsMatchIn(normalizado) -> "mayor"
                    Regex("\\b(?:menos|menor)\\b").containsMatchIn(normalizado) -> "menor"
                    else -> "igual"
                }
                val resultado = ejecutorAccionesProducto.comparar(actual[0], actual[1], entidades.caracteristicas, operador)
                val respuesta = generadorRespuestas.componerAccionesProducto(actual[0], listOf(resultado))
                return finalizar(actualizado, respuesta, etiquetaCategoria, intencion, coincidencia.confianza).copy(resultadosAcciones = listOf(resultado))
            }
            return compararProductos(actualizado, actual, coincidencia)
        }

        val caracteristicaExtrema = entidades.caracteristicasConsultadas.firstOrNull { it in setOf("ram", "almacenamiento", "bateria", "pantalla", "peso") }
        val preguntaMaximo = Regex("\\b(cual|quien)\\b.*\\b(mas|mayor)\\b").containsMatchIn(normalizado)
        val preguntaMinimo = Regex("\\b(cual|quien)\\b.*\\b(menos|menor)\\b").containsMatchIn(normalizado)
        val productosComparados = seleccion?.indices?.takeIf { it.size >= 2 }?.map { contextoReferencia.productosMostrados[it] }
            ?: contextoReferencia.productosMostrados
        if (caracteristicaExtrema != null && (preguntaMaximo || preguntaMinimo) && productosComparados.size >= 2) {
            val actual = productosComparados.mapNotNull { old -> productos.firstOrNull { it.id == old.id } }
            val resultado = motorComparacion.extremo(actual, caracteristicaExtrema, preguntaMaximo)
            val respuesta = if (resultado.ganadores.isEmpty()) {
                "No puedo comparar ${verificadorCaracteristicas.etiqueta(caracteristicaExtrema)} porque no hay cantidades verificables en las fichas."
            } else {
                val nombres = resultado.ganadores.joinToString(" y ") { it.first.nombre }
                val dato = resultado.ganadores.first().second
                val faltante = resultado.cantidadFaltante + productosComparados.size - actual.size
                val limitacion = if (faltante > 0) " La comparación se limita a las opciones con datos disponibles." else ""
                "$nombres registra ${dato.valor?.stripTrailingZeros()?.toPlainString()} ${dato.unidad} de ${verificadorCaracteristicas.etiqueta(caracteristicaExtrema)}.${limitacion}"
            }
            return finalizar(actualizado, respuesta, etiquetaCategoria, TipoIntencion.PRODUCT_COMPARISON, coincidencia.confianza)
        }

        if (entidades.productoMencionado == null && productoReferenciado != null && producto == null) {
            return finalizar(actualizado, "${productoReferenciado.nombre} ya no está en el catálogo. Puedo ayudarte a revisar otra opción.",
                productoReferenciado.categoria, intencion, coincidencia.confianza)
        }

        if (entidades.productosMencionados.size > 1 && intencion != TipoIntencion.PRODUCT_COMPARISON) {
            val candidatos = entidades.productosMencionados
            val nombres = candidatos.mapIndexed { indice, candidato -> "${indice + 1}. ${candidato.nombre}" }.joinToString("\n")
            val pendiente = actualizado.copy(solicitudPendiente = plan.pendiente(mensaje))
            return finalizar(pendiente, "Encontré varias opciones con ese nombre. ¿Cuál quieres consultar?\n$nombres",
                etiquetaCategoria, intencion, coincidencia.confianza, PreguntaPendiente.ASK_PRODUCT, candidatos, null)
        }

        if (contexto.productoSeleccionado != null && normalizado.contains("por que") &&
            listOf("recomienda", "recomiendas", "elegiste", "escogiste").any { normalizado.contains(it) }) {
            val seleccionado = contexto.productoSeleccionado
            val clasificados = clasificadorProductos.clasificar(
                contexto.productosMostrados, seleccionado.categoria, contexto.presupuesto,
                if (contexto.marcasSolicitadas.size > 1) null else contexto.marca, contexto.prioridades,
                contexto.caracteristicasRequeridas, contexto.caracteristicasExcluidas, contexto.restriccionesTecnicas
            ).firstOrNull { it.producto.id == seleccionado.id }
            val motivos = clasificados?.evidencia?.values?.distinct().orEmpty()
            val respuesta = if (motivos.isEmpty())
                "No tengo registrada una razón verificable para recomendar ${seleccionado.nombre}. Podemos revisar sus características."
            else "Recomendé ${seleccionado.nombre} por estos datos de su ficha: ${motivos.joinToString("; ")}."
            return finalizar(actualizado, respuesta, seleccionado.categoria, intencion, coincidencia.confianza, productoSeleccionado = seleccionado)
        }

        val solicitudPendiente = contexto.solicitudPendiente
        if (!cambioCategoria && solicitudPendiente != null && producto != null &&
            (entidades.referenciaProducto != null || entidades.productoMencionado != null)) {
            val reanudado = actualizado.copy(solicitudPendiente = null)
            return ejecutarAccionesProducto(reanudado, producto, solicitudPendiente.accionesEfectivas(), solicitudPendiente.intencion, coincidencia)
        }

        if (coincidencia.necesitaAclaracion && intencion != TipoIntencion.PRODUCT_COMPARISON &&
            contexto.productosMostrados.isEmpty() && contexto.productoSeleccionado == null &&
            entidades.categoria == null && entidades.presupuesto == null && entidades.referenciaProducto == null &&
            entidades.prioridades.isEmpty() && entidades.marca == null && producto == null) {
            val alternativas = (listOf(coincidencia.intencion) + coincidencia.intencionesSecundarias).take(2)
                .joinToString(" o ") { etiquetaIntencion(it) }
            return finalizar(
                actualizado,
                "Para responderte bien, ¿quieres consultar $alternativas?",
                etiquetaCategoria,
                intencion,
                coincidencia.confianza,
                PreguntaPendiente.ASK_PRODUCT
            )
        }

        if (entidades.referenciaProducto != null && entidades.referenciaProducto != ReferenciaProducto.BOTH && producto == null &&
            (contexto.productosMostrados.isNotEmpty() || contexto.productoSeleccionado != null)) {
            return finalizar(actualizado, generadorRespuestas.productoFaltante(anterior, semilla), etiquetaCategoria, intencion, coincidencia.confianza, PreguntaPendiente.ASK_PRODUCT)
        }

        val respuestaBasica = when (intencion) {
            TipoIntencion.GREETING -> generadorRespuestas.saludo(anterior, semilla)
            TipoIntencion.THANKS -> generadorRespuestas.agradecimiento(anterior, semilla)
            TipoIntencion.FAREWELL -> generadorRespuestas.despedida(anterior, semilla)
            TipoIntencion.HELP -> generadorRespuestas.preguntarCategoria(anterior, semilla)
            else -> null
        }
        if (respuestaBasica != null) return finalizar(actualizado, respuestaBasica, etiquetaCategoria, intencion, coincidencia.confianza)

        if (esAfirmativo(normalizado)) {
            when (contexto.preguntaPendiente) {
                PreguntaPendiente.OFFER_DETAILS -> {
                    val elegido = contexto.productoSeleccionado ?: contexto.productosMostrados.singleOrNull()
                    if (elegido != null) return detallesProducto(actualizado, elegido, mensaje, coincidencia)
                }
                PreguntaPendiente.OFFER_COMPARISON -> {
                    if (contexto.productosMostrados.size >= 2) return compararProductos(actualizado, contexto.productosMostrados.take(2), coincidencia)
                }
                PreguntaPendiente.ASK_BUDGET -> {
                    val pregunta = generadorRespuestas.preguntarPresupuesto(categoria ?: "el producto", anterior, semilla)
                    return finalizar(actualizado, pregunta, etiquetaCategoria, intencion, coincidencia.confianza, PreguntaPendiente.ASK_BUDGET)
                }
                PreguntaPendiente.ASK_CATEGORY -> return finalizar(actualizado, generadorRespuestas.preguntarCategoria(anterior, semilla), etiquetaCategoria, intencion, coincidencia.confianza, PreguntaPendiente.ASK_CATEGORY)
                else -> Unit
            }
        }
        if (esNegativo(normalizado) && contexto.preguntaPendiente != PreguntaPendiente.NONE) {
            val respuesta = "Entendido. Si quieres, puedo revisar otra categoría o responder otra duda de la tienda."
            return finalizar(actualizado, respuesta, etiquetaCategoria, intencion, coincidencia.confianza)
        }

        if (intencion == TipoIntencion.PRODUCT_COMPARISON && entidades.productosMencionados.size >= 2) {
            return compararProductos(actualizado, entidades.productosMencionados.take(3), coincidencia)
        }

        if (producto != null && intencion in setOf(TipoIntencion.PRODUCT_PRICE, TipoIntencion.PRODUCT_DETAILS)) {
            return ejecutarAccionesProducto(actualizado, producto, plan.pendiente(mensaje).accionesEfectivas(), intencion, coincidencia)
        }
        if (producto != null && (entidades.productoMencionado != null || intencion == TipoIntencion.PRODUCT_SEARCH)) {
            return detallesProducto(actualizado, producto, mensaje, coincidencia)
        }

        if (intencion in setOf(TipoIntencion.WARRANTY_QUERY, TipoIntencion.PAYMENT_QUERY, TipoIntencion.SHIPPING_QUERY, TipoIntencion.TECHNICAL_SUPPORT, TipoIntencion.FAQ_QUERY)) {
            val respuesta = buscadorConocimiento.recuperar(mensaje, intencion, conocimiento)
            if (respuesta != null) {
                val texto = generadorRespuestas.respuestaPreguntaFrecuente(respuesta.respuesta, anterior, semilla)
                return finalizar(actualizado, texto, respuesta.categoria, intencion, coincidencia.confianza)
            }
            val alternativa = if (intencion == TipoIntencion.FAQ_QUERY && entidades.caracteristicasExplicacion.isNotEmpty())
                "No tengo una explicación verificada sobre ese concepto en la base de conocimiento."
            else generadorRespuestas.desconocido(anterior, semilla)
            return finalizar(actualizado, alternativa, categoriaPreguntaFrecuente(intencion), intencion, coincidencia.confianza, PreguntaPendiente.ASK_CATEGORY)
        }

        if (entidades.marcaSolicitadaNoDisponible || (actualizado.marca != null && productos.none { it.marca?.equals(actualizado.marca, ignoreCase = true) == true })) {
            val marca = actualizado.marca ?: "esa marca"
            val respuesta = if (productos.none { !it.marca.isNullOrBlank() }) {
                generadorRespuestas.marcaNoDisponible(marca, anterior, semilla)
            } else {
                "No encuentro productos de $marca en el catálogo de demostración. Puedo revisar otras marcas disponibles."
            }
            return finalizar(actualizado, respuesta, etiquetaCategoria, intencion, coincidencia.confianza, PreguntaPendiente.ASK_CATEGORY)
        }

        val tieneEntidadFiltro = entidades.presupuesto != null || entidades.prioridades.isNotEmpty() || entidades.prioridadesEliminadas.isNotEmpty() ||
            entidades.solicitaMasEconomico || entidades.solicitaMasCostoso || entidades.solicitaAlternativa
        val intencionProducto = intencion in setOf(
            TipoIntencion.PRODUCT_SEARCH, TipoIntencion.PRODUCT_FILTER, TipoIntencion.PRODUCT_ALTERNATIVES,
            TipoIntencion.PRODUCT_COMPARISON, TipoIntencion.PRODUCT_PRICE, TipoIntencion.PRODUCT_DETAILS
        )
        val categoriaProductoActiva = when {
            entidades.categoria in CATEGORIAS_PRODUCTOS -> entidades.categoria
            contexto.categoria in CATEGORIAS_PRODUCTOS && contexto.categoria !in entidades.categoriasNegadas -> contexto.categoria
            (intencionProducto || tieneEntidadFiltro) && categoriaSeleccionada in CATEGORIAS_PRODUCTOS && categoriaSeleccionada !in entidades.categoriasNegadas -> categoriaSeleccionada
            else -> null
        }

        if (intencion == TipoIntencion.PRODUCT_PRICE || intencion == TipoIntencion.PRODUCT_DETAILS) {
            if (contextoReferencia.productoSeleccionado != null) {
                val historicoSeleccionado = contextoReferencia.productoSeleccionado
                val seleccionado = productos.firstOrNull { it.id == historicoSeleccionado.id }
                    ?: return finalizar(actualizado, "${historicoSeleccionado.nombre} ya no está en el catálogo. Puedo ayudarte a revisar otra opción.",
                        historicoSeleccionado.categoria, intencion, coincidencia.confianza)
                return ejecutarAccionesProducto(actualizado, seleccionado, plan.pendiente(mensaje).accionesEfectivas(), intencion, coincidencia)
            }
            val historicoUnico = contextoReferencia.productosMostrados.singleOrNull()
            val unoMostrado = historicoUnico?.let { old -> productos.firstOrNull { it.id == old.id } }
            if (historicoUnico != null && unoMostrado == null) {
                return finalizar(actualizado, "${historicoUnico.nombre} ya no está en el catálogo. Puedo ayudarte a revisar otra opción.",
                    historicoUnico.categoria, intencion, coincidencia.confianza)
            }
            if (unoMostrado != null) {
                return ejecutarAccionesProducto(actualizado, unoMostrado, plan.pendiente(mensaje).accionesEfectivas(), intencion, coincidencia)
            }
            val contextoPendiente = actualizado.copy(solicitudPendiente = plan.pendiente(mensaje))
            if (contextoReferencia.productosMostrados.size > 1) {
                return finalizar(contextoPendiente, generadorRespuestas.productoFaltante(anterior, semilla), etiquetaCategoria, intencion, coincidencia.confianza, PreguntaPendiente.ASK_PRODUCT)
            }
            if (contextoReferencia.productosMostrados.isEmpty()) {
                return finalizar(contextoPendiente, generadorRespuestas.preguntarNombreProducto(anterior, semilla), etiquetaCategoria, intencion, coincidencia.confianza, PreguntaPendiente.ASK_PRODUCT)
            }
        }

        if (entidades.referenciaProducto != null && producto != null && !entidades.solicitaMasEconomico &&
            intencion !in setOf(TipoIntencion.PRODUCT_PRICE, TipoIntencion.PRODUCT_DETAILS)) {
            val respuesta = "${producto.nombre} es ${if (entidades.referenciaProducto == ReferenciaProducto.CHEAPEST) "la opción de menor precio" else "una de las opciones que mencionamos"} del catálogo de demostración. Cuesta ${formatearPesos(producto.precio)}. ${producto.descripcion}"
            return finalizar(actualizado, respuesta, producto.categoria, intencion, coincidencia.confianza, productoSeleccionado = producto)
        }

        if (intencion == TipoIntencion.PRODUCT_COMPARISON) {
            val comparar = if (entidades.referenciaProducto != null && producto != null) listOf(producto) else contexto.productosMostrados
            if (comparar.size >= 2) return compararProductos(actualizado, comparar.take(3), coincidencia)
        }

        val debeBuscarCatalogo = categoriaProductoActiva != null && (intencionProducto || tieneEntidadFiltro ||
            (contexto.categoria in CATEGORIAS_PRODUCTOS && intencion == TipoIntencion.UNKNOWN && esSeguimientoContextual(normalizado)))
        if (debeBuscarCatalogo) {
            val presupuestoEfectivo = entidades.presupuesto ?: actualizado.presupuesto
            val prioridadesEfectivas = actualizado.prioridades
            val elegirMejor = normalizado.contains("mejor opcion") || normalizado.contains("lo mejor") || normalizado.contains("recomiendame uno") || normalizado.contains("cual recomiendas") ||
                (contexto.preguntaPendiente == PreguntaPendiente.ASK_PRIORITY && entidades.prioridades.isNotEmpty())
            val opciones = buscarProductos(
                categoria = categoriaProductoActiva,
                productos = productos,
                presupuesto = presupuestoEfectivo,
                prioridades = prioridadesEfectivas,
                cheaper = entidades.solicitaMasEconomico,
                moreExpensive = entidades.solicitaMasCostoso,
                anterior = contexto.productosMostrados,
                elegirMejor = elegirMejor,
                marca = if (actualizado.marcasSolicitadas.size > 1) null else actualizado.marca,
                restricciones = actualizado,
                excludePrevious = entidades.solicitaAlternativa && !entidades.solicitaMasEconomico,
                currentProductPrice = contexto.productoSeleccionado?.precio
            )
            val contextoBusqueda = actualizado.copy(categoria = categoriaProductoActiva)
            if (opciones.isEmpty()) {
                val pendientesVerificacion = productos.filter { candidato ->
                    candidato.categoria == categoriaProductoActiva &&
                        (presupuestoEfectivo == null || presupuestoEfectivo.contiene(candidato.precio)) &&
                        (actualizado.marcasSolicitadas.isEmpty() || actualizado.marcasSolicitadas.any { it.equals(candidato.marca, ignoreCase = true) }) &&
                        actualizado.marcasExcluidas.none { it.equals(candidato.marca, ignoreCase = true) } &&
                        clasificadorProductos.evaluar(candidato, actualizado.caracteristicasRequeridas, actualizado.caracteristicasExcluidas, actualizado.restriccionesTecnicas).coincidencia == CoincidenciaRequisito.UNKNOWN
                }.take(4)
                if (pendientesVerificacion.isNotEmpty()) {
                    val alternativas = pendientesVerificacion.joinToString("\n") { "• ${it.nombre} — ${formatearPesos(it.precio)}" }
                    val respuesta = "No puedo verificar todos los requisitos en estas fichas. Son alternativas pendientes de confirmación:\n$alternativas"
                    return finalizar(contextoBusqueda, respuesta, categoriaProductoActiva, intencion, coincidencia.confianza, mostrados = pendientesVerificacion, productoSeleccionado = null)
                }
                val respuesta = when {
                    entidades.solicitaMasEconomico && contexto.productosMostrados.isNotEmpty() ->
                        "No encuentro otra opción de ${categoriaProductoActiva.lowercase()} con menor precio que ${formatearPesos(contexto.productoSeleccionado?.precio ?: contexto.productosMostrados.minOf { it.precio })} dentro del catálogo de demostración."
                    entidades.solicitaAlternativa && contexto.productosMostrados.isNotEmpty() ->
                        "Ya te mostré las opciones que coinciden con ese presupuesto y esas preferencias. Puedo ampliar el rango o revisar otra característica."
                    prioridadesEfectivas.isNotEmpty() && productos.any { it.categoria == categoriaProductoActiva && (presupuestoEfectivo == null || presupuestoEfectivo.contiene(it.precio)) } ->
                    "Ninguna ficha del catálogo confirma ${prioridadesEfectivas.joinToString(" o ")} para ${categoriaProductoActiva.lowercase()} dentro de las condiciones indicadas. Puedo quitar una preferencia o ampliar el rango."
                    else -> {
                        val etiquetaPresupuesto = presupuestoEfectivo?.let(::formatearPresupuesto) ?: "ese presupuesto"
                        generadorRespuestas.sinResultados(categoriaProductoActiva, etiquetaPresupuesto, anterior, semilla)
                    }
                }
                return finalizar(contextoBusqueda, respuesta, categoriaProductoActiva, intencion, coincidencia.confianza, PreguntaPendiente.ASK_BUDGET)
            }
            val detalles = opciones.joinToString("\n") {
                val etiquetaMarca = it.marca?.let { marca -> "$marca · " }.orEmpty()
                "• $etiquetaMarca${it.nombre} — ${formatearPesos(it.precio)}. ${it.descripcion}"
            }
            val limitacion = if (prioridadesEfectivas.any { it in setOf("bateria", "camara") })
                "\nLa capacidad de batería o los megapíxeles no confirman por sí solos la autonomía ni la calidad de las fotos." else ""
            val respuesta = generadorRespuestas.listaCatalogo(
                categoria = categoriaProductoActiva,
                textoProductos = "$detalles$limitacion\nLos precios son de muestra; confirma el valor y la disponibilidad con la tienda.",
                cantidad = opciones.size,
                textoPresupuesto = presupuestoEfectivo?.let(::formatearPresupuesto),
                anterior = anterior,
                semilla = semilla
            )
            if (elegirMejor && prioridadesEfectivas.isEmpty()) {
                val pregunta = "¿Qué te importa más para elegir: precio, batería, cámara, rendimiento o portabilidad? Con una prioridad puedo recomendarte una opción con datos del catálogo."
                return finalizar(contextoBusqueda, pregunta, categoriaProductoActiva, intencion, coincidencia.confianza, PreguntaPendiente.ASK_PRIORITY)
            }
            val pendiente = when {
                opciones.size == 1 -> PreguntaPendiente.OFFER_DETAILS
                presupuestoEfectivo == null -> PreguntaPendiente.ASK_BUDGET
                opciones.size > 1 -> PreguntaPendiente.OFFER_COMPARISON
                else -> PreguntaPendiente.NONE
            }
            if (elegirMejor) {
                val seleccionado = opciones.first()
                val evaluacion = clasificadorProductos.clasificar(
                    productos, categoriaProductoActiva, presupuestoEfectivo,
                    if (actualizado.marcasSolicitadas.size > 1) null else actualizado.marca, prioridadesEfectivas,
                    actualizado.caracteristicasRequeridas, actualizado.caracteristicasExcluidas, actualizado.restriccionesTecnicas
                ).firstOrNull { it.producto.id == seleccionado.id }
                val prioridadesConfirmadas = evaluacion?.preferenciasCoincidentes.orEmpty().map(::etiquetaPrioridad)
                val recomendacion = generadorRespuestas.recomendacion(
                    seleccionado, prioridadesConfirmadas, presupuestoEfectivo?.let(::formatearPresupuesto), anterior, semilla
                )
                val motivos = evaluacion?.evidencia?.values?.distinct()?.joinToString("; ")
                val explicado = if (motivos.isNullOrEmpty()) recomendacion else "$recomendacion La ficha indica: $motivos."
                return finalizar(contextoBusqueda, explicado, categoriaProductoActiva, intencion, coincidencia.confianza, PreguntaPendiente.OFFER_DETAILS, listOf(seleccionado), seleccionado)
            }
            return finalizar(contextoBusqueda, respuesta, categoriaProductoActiva, intencion, coincidencia.confianza, pendiente, opciones, opciones.singleOrNull())
        }

        // Atiende continuaciones breves cuya redacción no alcanzó el umbral de confianza.
        if (contexto.categoria in CATEGORIAS_PRODUCTOS && (tieneEntidadFiltro || intencion == TipoIntencion.UNKNOWN && esSeguimientoContextual(normalizado))) {
            val opciones = buscarProductos(
                contexto.categoria!!, productos, actualizado.presupuesto, actualizado.prioridades, entidades.solicitaMasEconomico,
                false, contexto.productosMostrados, false, marca = actualizado.marca, restricciones = actualizado
            )
            if (opciones.isNotEmpty()) {
                val detalles = opciones.joinToString("\n") { "• ${it.nombre} — ${formatearPesos(it.precio)}. ${it.descripcion}" }
                val respuesta = generadorRespuestas.listaCatalogo(contexto.categoria, detalles, opciones.size, actualizado.presupuesto?.let(::formatearPresupuesto), anterior, semilla)
                return finalizar(actualizado, respuesta, contexto.categoria, intencion, coincidencia.confianza, PreguntaPendiente.OFFER_COMPARISON, opciones, opciones.singleOrNull())
            }
        }

        if (intencion == TipoIntencion.CLARIFICATION || normalizado in setOf("si", "no", "ok", "claro")) {
            val pregunta = when (contexto.preguntaPendiente) {
                PreguntaPendiente.ASK_CATEGORY -> generadorRespuestas.preguntarCategoria(anterior, semilla)
                PreguntaPendiente.ASK_BUDGET -> generadorRespuestas.preguntarPresupuesto(categoria ?: "el producto", anterior, semilla)
                else -> generadorRespuestas.desconocido(anterior, semilla)
            }
            return finalizar(actualizado, pregunta, etiquetaCategoria, intencion, coincidencia.confianza, contexto.preguntaPendiente)
        }

        // La búsqueda aproximada de preguntas frecuentes permite recuperar una respuesta antes de pedir aclaraciones.
        buscadorConocimiento.recuperar(mensaje, TipoIntencion.FAQ_QUERY, conocimiento)?.let { entrada ->
            val respuesta = generadorRespuestas.respuestaPreguntaFrecuente(entrada.respuesta, anterior, semilla)
            return finalizar(actualizado, respuesta, entrada.categoria, TipoIntencion.FAQ_QUERY, coincidencia.confianza)
        }

        val recuperacion = if (contexto.categoria in CATEGORIAS_PRODUCTOS) {
            "No tengo información para responder esa pregunta. Puedo seguir revisando ${contexto.categoria?.lowercase()}; dime si quieres ajustar el presupuesto, agregar una característica o consultar un producto."
        } else generadorRespuestas.desconocido(anterior, semilla)
        return finalizar(actualizado, recuperacion, etiquetaCategoria, TipoIntencion.UNKNOWN, coincidencia.confianza, PreguntaPendiente.NONE)
    }

    /** Reconstruye la conversación activa después de una edición con los intercambios recibidos. */
    @Suppress("unused") // API para reconstruir el contexto a partir de turnos existentes.
    fun reconstruirContexto(
        exchanges: List<IntercambioConversacion>,
        productos: List<ProductoCatalogo>,
        conocimiento: List<EntradaConocimiento>,
        conversacionId: String = "active"
    ): ContextoChat {
        var contexto = ContextoChat(conversacionId = conversacionId)
        exchanges.forEach { exchange ->
            val resultado = responder(exchange.textoUsuario, contexto, productos, conocimiento, exchange.categoriaSeleccionada)
            contexto = resultado.contexto.copy(respuestaAnterior = exchange.textoBot)
        }
        return contexto
    }

    private fun resolverReferencia(referencia: ReferenciaProducto?, contexto: ContextoChat): ProductoCatalogo? {
        val productos = contexto.productosMostrados
        return when (referencia) {
            ReferenciaProducto.FIRST -> productos.firstOrNull()
            ReferenciaProducto.SECOND -> productos.getOrNull(1)
            ReferenciaProducto.THIRD -> productos.getOrNull(2)
            ReferenciaProducto.LAST -> productos.lastOrNull()
            ReferenciaProducto.NEXT -> contexto.productoSeleccionado?.let { seleccionado ->
                val indiceSeleccionado = productos.indexOfFirst { it.id == seleccionado.id }
                if (indiceSeleccionado >= 0) productos.getOrNull(indiceSeleccionado + 1) else null
            }
            ReferenciaProducto.CHEAPEST -> productos.minByOrNull { it.precio }
            ReferenciaProducto.MOST_EXPENSIVE -> productos.maxByOrNull { it.precio }
            ReferenciaProducto.PREVIOUS -> contexto.productoSeleccionado?.let { seleccionado ->
                val indiceSeleccionado = productos.indexOfFirst { it.id == seleccionado.id }
                productos.getOrNull(indiceSeleccionado - 1)
            }
            ReferenciaProducto.OTHER -> if (productos.size == 2 && contexto.productoSeleccionado != null)
                productos.singleOrNull { it.id != contexto.productoSeleccionado.id } else null
            ReferenciaProducto.BOTH -> null
            ReferenciaProducto.UNSPECIFIED -> contexto.productoSeleccionado ?: productos.singleOrNull()
            null -> null
        }
    }

    private fun buscarProductos(
        categoria: String,
        productos: List<ProductoCatalogo>,
        presupuesto: RestriccionPresupuesto?,
        prioridades: Set<String>,
        cheaper: Boolean,
        moreExpensive: Boolean,
        anterior: List<ProductoCatalogo>,
        elegirMejor: Boolean,
        marca: String? = null,
        restricciones: ContextoChat,
        excludePrevious: Boolean = false,
        currentProductPrice: Long? = null
    ): List<ProductoCatalogo> {
        val elegibles = productos.filter { candidato ->
            (restricciones.marcasSolicitadas.isEmpty() || restricciones.marcasSolicitadas.any { it.equals(candidato.marca, ignoreCase = true) }) &&
                restricciones.marcasExcluidas.none { it.equals(candidato.marca, ignoreCase = true) }
        }
        val clasificados = clasificadorProductos.clasificar(
            elegibles, categoria, presupuesto, marca, prioridades,
            restricciones.caracteristicasRequeridas, restricciones.caracteristicasExcluidas, restricciones.restriccionesTecnicas
        )
        // Una opción sin evidencia para las preferencias no se presenta como si coincidiera.
        var filtrado = clasificados.filter { prioridades.isEmpty() || it.puntuacion > 0 }.map { it.producto }
        if (excludePrevious && anterior.isNotEmpty()) {
            val idsMostrados = anterior.mapTo(mutableSetOf()) { it.id }
            filtrado = filtrado.filterNot { it.id in idsMostrados }
        }
        if (cheaper && anterior.isNotEmpty()) {
            val precioActual = currentProductPrice ?: anterior.minOf { it.precio }
            val alternativas = filtrado.filter { it.precio < precioActual }
            filtrado = alternativas
        }
        if (moreExpensive && anterior.isNotEmpty()) {
            val precioActual = currentProductPrice ?: anterior.maxOf { it.precio }
            val alternativas = filtrado.filter { it.precio > precioActual }
            filtrado = alternativas
        }
        if (filtrado.isEmpty()) return emptyList()
        if (elegirMejor) return filtrado.take(4)
        if (cheaper || prioridades.contains("economico")) return filtrado.sortedBy { it.precio }.take(4)
        return filtrado.take(4)
    }

    private fun detallesProducto(contexto: ContextoChat, producto: ProductoCatalogo, mensaje: String, coincidencia: CoincidenciaIntencion): ResultadoDialogo =
        ejecutarAccionesProducto(contexto, producto, listOf(AccionPendiente(TipoIntencion.PRODUCT_DETAILS, mensaje)), TipoIntencion.PRODUCT_DETAILS, coincidencia)

    private fun ejecutarAccionesProducto(
        contexto: ContextoChat,
        producto: ProductoCatalogo,
        acciones: List<AccionPendiente>,
        intencion: TipoIntencion,
        coincidencia: CoincidenciaIntencion
    ): ResultadoDialogo {
        val resultados = ejecutorAccionesProducto.ejecutar(producto, acciones)
        val respuesta = generadorRespuestas.componerAccionesProducto(producto, resultados)
        return finalizar(contexto.copy(ultimasAccionesProducto = acciones), respuesta, producto.categoria, intencion, coincidencia.confianza, productoSeleccionado = producto)
            .copy(resultadosAcciones = resultados)
    }

    private fun compararProductos(contexto: ContextoChat, productos: List<ProductoCatalogo>, coincidencia: CoincidenciaIntencion): ResultadoDialogo {
        val lineas = productos.joinToString("\n") { "• ${it.nombre}: ${formatearPesos(it.precio)}. ${it.descripcion}" }
        val consultado = extractorEntidades.extraer(contexto.ultimaPregunta.orEmpty()).caracteristicas
        val caracteristicas = consultado.ifEmpty { setOf("ram", "almacenamiento", "bateria") }
        val resultadosAcciones = productos.indices.flatMap { primero ->
            (primero + 1 until productos.size).map { segundo -> ejecutorAccionesProducto.comparar(productos[primero], productos[segundo], caracteristicas, "report") }
        }
        val pares = resultadosAcciones.map { it.comparacion }
        val comparaciones = pares.flatMap { comparacion ->
            val primerNombre = comparacion.primero.nombre
            val segundoNombre = comparacion.segundo.nombre
            val diferencia = comparacion.diferenciaPrecio.toString().reversed().chunked(3).joinToString(".").reversed()
            val precio = when (comparacion.relacionPrecio) {
                RelacionComparacion.FIRST_GREATER -> "$segundoNombre cuesta $${diferencia} COP menos que $primerNombre."
                RelacionComparacion.SECOND_GREATER -> "$primerNombre cuesta $${diferencia} COP menos que $segundoNombre."
                else -> "$primerNombre y $segundoNombre tienen el mismo precio."
            }
            val datos = comparacion.caracteristicas.mapNotNull { caracteristica ->
                val primero = caracteristica.primero.valor
                val segundo = caracteristica.segundo.valor
                val etiqueta = verificadorCaracteristicas.etiqueta(caracteristica.caracteristica)
                when {
                    primero != null && segundo != null -> "$etiqueta: $primerNombre tiene $primero ${caracteristica.primero.unidad} y $segundoNombre tiene $segundo ${caracteristica.segundo.unidad}."
                    caracteristica.relacion == RelacionComparacion.FIRST_PRESENT -> "$primerNombre tiene $etiqueta y la ficha de $segundoNombre indica que no lo incluye."
                    caracteristica.relacion == RelacionComparacion.SECOND_PRESENT -> "$segundoNombre tiene $etiqueta y la ficha de $primerNombre indica que no lo incluye."
                    caracteristica.relacion == RelacionComparacion.BOTH_PRESENT -> "Las fichas de $primerNombre y $segundoNombre confirman $etiqueta."
                    caracteristica.relacion == RelacionComparacion.BOTH_ABSENT -> "Las fichas de $primerNombre y $segundoNombre indican que no tienen $etiqueta."
                    caracteristica.caracteristica in consultado && caracteristica.relacion == RelacionComparacion.CONFLICTING -> "Hay datos contradictorios sobre $etiqueta para comparar $primerNombre y $segundoNombre."
                    caracteristica.caracteristica in consultado -> "No hay datos suficientes para comparar $etiqueta entre $primerNombre y $segundoNombre."
                    else -> null
                }
            }
            listOf(precio) + datos
        }
        val respuesta = (listOf("Comparación del catálogo de demostración:\n$lineas") + comparaciones).joinToString("\n")
        return finalizar(contexto, respuesta, productos.firstOrNull()?.categoria ?: "Productos", TipoIntencion.PRODUCT_COMPARISON, coincidencia.confianza, PreguntaPendiente.NONE, productos, null)
            .copy(resultadosAcciones = resultadosAcciones)
    }

    private fun responderComparacionResuelta(contexto: ContextoChat, productos: List<ProductoCatalogo>, mensaje: String, coincidencia: CoincidenciaIntencion): ResultadoDialogo {
        val normalizado = ProcesadorTexto.normalizar(mensaje)
        val relacional = Regex("\\b(?:mas|menos|mayor|menor|misma|igual)\\b.*\\bque\\b").containsMatchIn(normalizado)
        val extremo = Regex("\\bcual\\b.*\\b(?:mas|menos|mayor|menor)\\b").containsMatchIn(normalizado)
        if (!relacional && !extremo) return compararProductos(contexto, productos, coincidencia)
        val operador = when {
            extremo && Regex("\\b(?:mas|mayor)\\b").containsMatchIn(normalizado) -> "maximo"
            extremo -> "minimo"
            Regex("\\b(?:mas|mayor)\\b").containsMatchIn(normalizado) -> "mayor"
            Regex("\\b(?:menos|menor)\\b").containsMatchIn(normalizado) -> "menor"
            else -> "igual"
        }
        val caracteristicas = extractorEntidades.extraer(mensaje, productos).caracteristicas
        val resultado = ejecutorAccionesProducto.comparar(productos[0], productos[1], caracteristicas, operador)
        val respuesta = generadorRespuestas.componerAccionesProducto(productos[0], listOf(resultado))
        return finalizar(contexto, respuesta, productos[0].categoria, TipoIntencion.PRODUCT_COMPARISON, coincidencia.confianza)
            .copy(resultadosAcciones = listOf(resultado))
    }

    private fun finalizar(
        base: ContextoChat,
        texto: String,
        categoria: String,
        intencion: TipoIntencion,
        confianza: Double,
        pendiente: PreguntaPendiente = PreguntaPendiente.NONE,
        mostrados: List<ProductoCatalogo> = base.productosMostrados,
        productoSeleccionado: ProductoCatalogo? = base.productoSeleccionado
    ): ResultadoDialogo {
        val contextoFinal = gestorContexto.aplicarResultadoAsistente(base, texto, mostrados, productoSeleccionado, pendiente)
        return ResultadoDialogo(texto, categoria, intencion, confianza, contextoFinal)
    }

    private fun categoriaParaResultado(intencion: TipoIntencion, categoria: String?, producto: ProductoCatalogo?): String = when (intencion) {
        TipoIntencion.WARRANTY_QUERY -> "Garantía"
        TipoIntencion.PAYMENT_QUERY, TipoIntencion.SHIPPING_QUERY -> "Pagos y envíos"
        TipoIntencion.TECHNICAL_SUPPORT -> "Soporte técnico"
        else -> producto?.categoria ?: categoria ?: "Orientación"
    }

    private fun categoriaPreguntaFrecuente(intencion: TipoIntencion): String = when (intencion) {
        TipoIntencion.WARRANTY_QUERY -> "Garantía"
        TipoIntencion.PAYMENT_QUERY, TipoIntencion.SHIPPING_QUERY -> "Pagos y envíos"
        TipoIntencion.TECHNICAL_SUPPORT -> "Soporte técnico"
        else -> "Orientación"
    }

    private fun esAfirmativo(texto: String) = texto in setOf("si", "claro", "ok", "vale", "perfecto", "dale", "si por favor", "por favor")
    private fun esNegativo(texto: String) = texto in setOf("no", "mejor no", "no quiero", "no gracias")

    private fun esSeguimientoContextual(texto: String) = listOf("bateria", "camara", "juegos", "rendimiento", "precio", "mas economico", "segundo", "anterior", "ese", "ram", "almacenamiento", "nfc", "5g")
        .any { ProcesadorTexto.contieneFrase(texto, it) }

    private fun etiquetaPrioridad(prioridad: String): String = when (prioridad) {
        "camara" -> "cámara"
        "bateria" -> "batería"
        "juegos" -> "uso para juegos"
        "equilibrado" -> "uso equilibrado"
        "economico" -> "precio"
        "ram" -> "memoria RAM"
        "procesador" -> "procesador"
        "resistencia_agua" -> "resistencia al agua"
        "carga_rapida" -> "carga rápida"
        "carga_inalambrica" -> "carga inalámbrica"
        else -> prioridad
    }

    private fun etiquetaIntencion(intencion: TipoIntencion): String = when (intencion) {
        TipoIntencion.PRODUCT_PRICE -> "el precio de un producto"
        TipoIntencion.PRODUCT_DETAILS -> "sus características"
        TipoIntencion.PRODUCT_COMPARISON -> "comparar productos"
        TipoIntencion.PRODUCT_SEARCH, TipoIntencion.PRODUCT_FILTER, TipoIntencion.PRODUCT_ALTERNATIVES -> "buscar opciones"
        TipoIntencion.PAYMENT_QUERY -> "los medios de pago"
        TipoIntencion.SHIPPING_QUERY -> "los envíos"
        TipoIntencion.WARRANTY_QUERY -> "la garantía"
        TipoIntencion.TECHNICAL_SUPPORT -> "soporte técnico"
        else -> "otra consulta de la tienda"
    }

    private fun formatearPresupuesto(presupuesto: RestriccionPresupuesto): String = when {
        presupuesto.minimo != null && presupuesto.maximo != null -> "entre ${formatearPesos(presupuesto.minimo)} y ${formatearPesos(presupuesto.maximo)}"
        presupuesto.minimo != null -> "más de ${formatearPesos(presupuesto.minimo)}"
        presupuesto.maximo != null -> "hasta ${formatearPesos(presupuesto.maximo)}"
        else -> "el presupuesto indicado"
    }

    private fun formatearPesos(monto: Long): String = "$${monto.toString().reversed().chunked(3).joinToString(".").reversed()} COP"

    private companion object {
        val CATEGORIAS_PRODUCTOS = setOf("Celulares", "Computadores", "Accesorios")
    }
}
