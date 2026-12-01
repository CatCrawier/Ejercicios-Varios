package com.example.chatbotdowngrade.pln

enum class TipoIntencion {
    GREETING,
    FAREWELL,
    THANKS,
    HELP,
    PRODUCT_SEARCH,
    PRODUCT_FILTER,
    PRODUCT_PRICE,
    PRODUCT_DETAILS,
    PRODUCT_COMPARISON,
    PRODUCT_ALTERNATIVES,
    FAQ_QUERY,
    WARRANTY_QUERY,
    PAYMENT_QUERY,
    SHIPPING_QUERY,
    TECHNICAL_SUPPORT,
    CLARIFICATION,
    UNKNOWN
}

data class CoincidenciaIntencion(
    val intencion: TipoIntencion,
    val confianza: Double,
    val terminosCoincidentes: List<String> = emptyList(),
    val intencionesSecundarias: List<TipoIntencion> = emptyList(),
    val necesitaAclaracion: Boolean = false
)

/** Clasificación local de intenciones mediante reglas ponderadas y semejanza aproximada con ejemplos. */
class ReconocedorIntenciones {
    private val ejemplos = mapOf(
        TipoIntencion.GREETING to listOf("hola", "buenas", "buenos dias", "como estas"),
        TipoIntencion.FAREWELL to listOf("hasta luego", "chao", "nos vemos", "me despido"),
        TipoIntencion.THANKS to listOf("gracias", "muchas gracias", "te agradezco"),
        TipoIntencion.HELP to listOf("que puedes hacer", "necesito ayuda", "como me puedes ayudar"),
        TipoIntencion.PRODUCT_SEARCH to listOf("busco un celular", "necesito un computador", "quiero comprar un smartphone", "recomiendame un portatil"),
        TipoIntencion.PRODUCT_FILTER to listOf("celular con buena bateria", "menos de novecientos mil", "algo mas economico"),
        TipoIntencion.PRODUCT_PRICE to listOf("cuanto cuesta", "cual es el precio", "cuanto vale ese producto"),
        TipoIntencion.PRODUCT_DETAILS to listOf("dame mas detalles", "que caracteristicas tiene", "que especificaciones tiene"),
        TipoIntencion.PRODUCT_COMPARISON to listOf("compara estos productos", "cual es la diferencia", "cual me conviene mas"),
        TipoIntencion.PRODUCT_ALTERNATIVES to listOf("muestrame otra opcion", "tienes algo mas barato", "que otra alternativa hay"),
        TipoIntencion.WARRANTY_QUERY to listOf("como funciona la garantia", "que cubre la garantia"),
        TipoIntencion.PAYMENT_QUERY to listOf("como puedo pagar", "que medios de pago aceptan"),
        TipoIntencion.SHIPPING_QUERY to listOf("cuanto cuesta el envio", "cuando llega mi pedido"),
        TipoIntencion.TECHNICAL_SUPPORT to listOf("mi equipo no prende", "necesito soporte tecnico", "tengo un error en mi equipo")
    )

    private val indicadoresFrase = mapOf(
        TipoIntencion.GREETING to listOf("hola", "buenas", "buen dia", "buenos dias", "buenas tardes", "buenas noches", "hey"),
        TipoIntencion.FAREWELL to listOf("hasta luego", "chao", "nos vemos", "adios", "me despido"),
        TipoIntencion.THANKS to listOf("gracias", "te agradezco", "muy amable"),
        TipoIntencion.HELP to listOf("que puedes hacer", "como me ayudas", "necesito ayuda", "ayudame"),
        TipoIntencion.PRODUCT_SEARCH to listOf("busco", "estoy buscando", "quiero comprar", "necesito un", "recomiendame", "muestrame", "quiero un"),
        TipoIntencion.PRODUCT_FILTER to listOf("menos de", "hasta", "maximo", "mas de", "presupuesto", "con buena", "que tenga", "que sirva para"),
        TipoIntencion.PRODUCT_PRICE to listOf("precio", "cuanto cuesta", "cuanto vale", "que valor tiene", "a como"),
        TipoIntencion.PRODUCT_DETAILS to listOf("mas detalles", "mas informacion", "caracteristicas", "especificaciones", "resistente al agua", "resistencia al agua", "tiene camara", "tiene bateria", "tiene resistencia", "soporta", "nfc", "5g", "pantalla oled", "carga inalambrica", "dual sim"),
        TipoIntencion.PRODUCT_COMPARISON to listOf("compara", "comparar", "diferencia entre", "cual me conviene", "cual es mejor"),
        TipoIntencion.PRODUCT_ALTERNATIVES to listOf("otra opcion", "otras opciones", "alternativa", "mas economico", "mas barato", "el mas barato", "el segundo", "lo mejor", "elige la mejor", "recomienda uno"),
        TipoIntencion.WARRANTY_QUERY to listOf("garantia", "devolucion", "cambio por defecto"),
        TipoIntencion.PAYMENT_QUERY to listOf("pago", "pagar", "tarjeta", "transferencia", "cuotas"),
        TipoIntencion.SHIPPING_QUERY to listOf("envio", "entrega", "domicilio", "despacho", "cuando llega"),
        TipoIntencion.TECHNICAL_SUPPORT to listOf("soporte tecnico", "no prende", "no enciende", "tengo una falla", "error en mi equipo", "reparacion"),
        TipoIntencion.FAQ_QUERY to listOf("como funciona", "como puedo", "que necesito", "informacion sobre")
    )

    fun reconocer(mensaje: String, categoriaActiva: String? = null): CoincidenciaIntencion {
        val texto = ProcesadorTexto.procesar(mensaje)
        val normalizado = texto.canonico
        if (normalizado.isBlank()) return CoincidenciaIntencion(TipoIntencion.UNKNOWN, 0.0)

        val puntuaciones = TipoIntencion.entries.associateWith { 0.0 }.toMutableMap()
        val coincide = TipoIntencion.entries.associateWith { mutableListOf<String>() }

        indicadoresFrase.forEach { (intencion, phrases) ->
            phrases.forEach { frase ->
                if (ProcesadorTexto.contieneFrase(normalizado, frase)) {
                    puntuaciones[intencion] = maxOf(puntuaciones.getValue(intencion), if (frase.length <= 8) 0.54 else 0.72)
                    coincide.getValue(intencion).add(frase)
                }
            }
        }
        ejemplos.forEach { (intencion, utterances) ->
            val similitud = utterances.maxOfOrNull { ProcesadorTexto.similitud(normalizado, it) } ?: 0.0
            if (similitud >= 0.34) puntuaciones[intencion] = maxOf(puntuaciones.getValue(intencion), similitud * 0.72)
        }

        val categoriaMencionada = Regex("\\b(celular|computador|portatil|accesorio|audifono|cargador|cable|teclado|mouse|funda)\\b").containsMatchIn(normalizado)
        val accionMencionada = listOf("busco", "buscar", "quiero", "necesito", "comprar", "recomiendame", "muestrame", "mostrar")
            .any { ProcesadorTexto.contieneFrase(normalizado, it) }
        if (categoriaMencionada && accionMencionada) puntuaciones[TipoIntencion.PRODUCT_SEARCH] = maxOf(puntuaciones.getValue(TipoIntencion.PRODUCT_SEARCH), 0.84)
        if (categoriaMencionada && puntuaciones.getValue(TipoIntencion.PRODUCT_SEARCH) == 0.0) {
            puntuaciones[TipoIntencion.PRODUCT_SEARCH] = 0.58
            coincide.getValue(TipoIntencion.PRODUCT_SEARCH).add("categoría de producto")
        }

        val temasExplicitos = listOf(
            TipoIntencion.WARRANTY_QUERY to listOf("garantia", "devolucion", "cambio por defecto"),
            TipoIntencion.PAYMENT_QUERY to listOf("pago", "pagar", "tarjeta", "transferencia", "cuotas"),
            TipoIntencion.SHIPPING_QUERY to listOf("envio", "entrega", "domicilio", "despacho"),
            TipoIntencion.TECHNICAL_SUPPORT to listOf("soporte tecnico", "no prende", "no enciende", "falla", "reparacion")
        )
        temasExplicitos.forEach { (intencion, terminos) ->
            if (terminos.any { ProcesadorTexto.contieneFrase(normalizado, it) }) {
                puntuaciones[intencion] = maxOf(puntuaciones.getValue(intencion), 0.88)
            }
        }

        val tienePresupuesto = Regex("\\b(presupuesto|maximo|maxima|hasta|menos de|mas de|millon|mil pesos)\\b").containsMatchIn(normalizado) ||
            Regex("\\d{5,}").containsMatchIn(mensaje)
        val tienePreferencia = listOf("camara", "bateria", "rendimiento", "productividad", "juegos", "economico", "portatil", "ligero")
            .any { ProcesadorTexto.contieneFrase(normalizado, it) }
        if (categoriaActiva != null && (tienePresupuesto || tienePreferencia)) {
            puntuaciones[TipoIntencion.PRODUCT_FILTER] = maxOf(puntuaciones.getValue(TipoIntencion.PRODUCT_FILTER), 0.82)
            coincide.getValue(TipoIntencion.PRODUCT_FILTER).add("filtro con el contexto activo")
        }

        if (normalizado in setOf("si", "claro", "ok", "vale", "perfecto", "dale", "no", "no gracias", "eso", "ese", "esa", "el anterior")) {
            puntuaciones[TipoIntencion.CLARIFICATION] = 0.86
            coincide.getValue(TipoIntencion.CLARIFICATION).add("respuesta breve")
        }

        // Un saludo antes de una solicitud no debe ocultar la solicitud.
        if (categoriaMencionada || tienePresupuesto || tienePreferencia || puntuaciones.getValue(TipoIntencion.PRODUCT_SEARCH) > 0.65) {
            puntuaciones[TipoIntencion.GREETING] = minOf(puntuaciones.getValue(TipoIntencion.GREETING), 0.35)
        }

        val prioridad = listOf(
            TipoIntencion.PRODUCT_PRICE, TipoIntencion.PRODUCT_DETAILS, TipoIntencion.PRODUCT_COMPARISON,
            TipoIntencion.PRODUCT_ALTERNATIVES, TipoIntencion.PRODUCT_FILTER, TipoIntencion.PRODUCT_SEARCH,
            TipoIntencion.WARRANTY_QUERY, TipoIntencion.PAYMENT_QUERY, TipoIntencion.SHIPPING_QUERY,
            TipoIntencion.TECHNICAL_SUPPORT, TipoIntencion.THANKS, TipoIntencion.FAREWELL, TipoIntencion.GREETING,
            TipoIntencion.HELP, TipoIntencion.FAQ_QUERY, TipoIntencion.CLARIFICATION
        )
        val mejor = prioridad.map { it to puntuaciones.getValue(it) }.maxWithOrNull(compareBy<Pair<TipoIntencion, Double>> { it.second }
            .thenBy { -prioridad.indexOf(it.first) }) ?: return CoincidenciaIntencion(TipoIntencion.UNKNOWN, 0.0)
        if (mejor.second < 0.36) return CoincidenciaIntencion(TipoIntencion.UNKNOWN, mejor.second.coerceAtLeast(0.0))

        val clasificados = prioridad.map { it to puntuaciones.getValue(it) }
            .sortedWith(compareByDescending<Pair<TipoIntencion, Double>> { it.second }.thenBy { prioridad.indexOf(it.first) })
        val margen = mejor.second - (clasificados.getOrNull(1)?.second ?: 0.0)
        // Puntaje heurístico, no una probabilidad calibrada: un empate reduce la confianza.
        val confianza = (mejor.second * 0.8 + margen.coerceAtLeast(0.0) * 0.2).coerceIn(0.0, 1.0)
        val intencionesSociales = setOf(TipoIntencion.GREETING, TipoIntencion.THANKS, TipoIntencion.FAREWELL)
        val solicitudSocialMixta = mejor.first in intencionesSociales && clasificados.getOrNull(1)?.first?.let {
            it in intencionesSociales || it == TipoIntencion.PRODUCT_SEARCH
        } == true
        val necesitaAclaracion = margen <= 0.08 && mejor.second >= 0.48 &&
            clasificados.getOrNull(1)?.second?.let { it >= 0.48 } == true &&
            !categoriaMencionada && !tienePresupuesto && !tienePreferencia && !solicitudSocialMixta
        val secundario = clasificados.drop(1)
            .filter { it.second >= 0.30 }
            .map { it.first }
        return CoincidenciaIntencion(mejor.first, confianza, coincide.getValue(mejor.first).distinct(), secundario, necesitaAclaracion)
    }
}
