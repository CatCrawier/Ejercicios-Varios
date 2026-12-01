package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.dominio.EstadoEspecificacion
import com.example.chatbotdowngrade.dominio.EspecificacionTecnica
import com.example.chatbotdowngrade.pln.RestriccionPresupuesto
import com.example.chatbotdowngrade.pln.OperadorComparacion
import com.example.chatbotdowngrade.pln.TipoIntencion
import com.example.chatbotdowngrade.pln.RestriccionTecnica
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

/** Las instantáneas versionadas conservan los productos y la solicitud pendiente de cada turno. */
object InstantaneaContextoChat {
    fun codificar(contexto: ContextoChat): String = JSONObject().apply {
        put("version", 5)
        put("conversationId", contexto.conversacionId)
        put("turnCount", contexto.cantidadTurnos)
        put("intent", contexto.intencion?.name)
        put("category", contexto.categoria)
        put("brand", contexto.marca)
        put("requestedBrands", arreglo(contexto.marcasSolicitadas))
        put("excludedBrands", arreglo(contexto.marcasExcluidas))
        put("priorities", arreglo(contexto.prioridades))
        put("requiredFeatures", arreglo(contexto.caracteristicasRequeridas))
        put("excludedFeatures", arreglo(contexto.caracteristicasExcluidas))
        contexto.presupuesto?.let { presupuesto -> put("budget", JSONObject().apply {
            put("minimum", presupuesto.minimo)
            put("maximum", presupuesto.maximo)
            put("minimumInclusive", presupuesto.minimoInclusivo)
            put("maximumInclusive", presupuesto.maximoInclusivo)
        }) }
        put("technicalConstraints", JSONArray().apply {
            contexto.restriccionesTecnicas.forEach { restriccion -> put(JSONObject().apply {
                put("feature", restriccion.caracteristica)
                put("value", restriccion.valor.toPlainString())
                put("unit", restriccion.unidad)
                put("operator", restriccion.operador.name)
                put("mandatory", restriccion.obligatoria)
            }) }
        })
        put("shownProducts", JSONArray().apply { contexto.productosMostrados.forEach { put(producto(it)) } })
        contexto.productoSeleccionado?.let { put("selectedProduct", producto(it)) }
        put("lastQuestion", contexto.ultimaPregunta)
        put("pendingPrompt", contexto.preguntaPendiente.name)
        contexto.solicitudPendiente?.let { solicitud -> put("pendingRequest", JSONObject().apply {
            put("intent", solicitud.intencion.name)
            put("message", solicitud.mensaje)
            put("features", arreglo(solicitud.caracteristicas))
            put("actions", JSONArray().apply { solicitud.acciones.forEach { put(accion(it)) } })
        }) }
        put("previousResponse", contexto.respuestaAnterior)
        put("lastProductActions", JSONArray().apply { contexto.ultimasAccionesProducto.forEach { put(accion(it)) } })
    }.toString()

    fun decodificar(serializado: String?): ContextoChat? {
        if (serializado == null) return null
        return runCatching {
            val json = JSONObject(serializado)
            require(json.getInt("version") in 1..5)
            val presupuesto = json.optJSONObject("budget")?.let { valor -> RestriccionPresupuesto(
                minimo = valor.enteroLargoONulo("minimum"), maximo = valor.enteroLargoONulo("maximum"),
                minimoInclusivo = valor.optBoolean("minimumInclusive", true),
                maximoInclusivo = valor.optBoolean("maximumInclusive", true)
            ) }
            val restricciones = json.optJSONArray("technicalConstraints") ?: JSONArray()
            val productos = json.optJSONArray("shownProducts") ?: JSONArray()
            val pendiente = json.optJSONObject("pendingRequest")?.let { solicitud ->
                val acciones = solicitud.optJSONArray("actions") ?: JSONArray()
                SolicitudPendiente(
                    TipoIntencion.valueOf(solicitud.getString("intent")), solicitud.getString("message"), solicitud.cadenas("features"),
                    (0 until acciones.length()).map { indice -> leerAccion(acciones.getJSONObject(indice)) }
                )
            }
            ContextoChat(
                conversacionId = json.getString("conversationId"), cantidadTurnos = json.getInt("turnCount"),
                intencion = json.cadenaONulo("intent")?.let(TipoIntencion::valueOf), categoria = json.cadenaONulo("category"),
                presupuesto = presupuesto, marca = json.cadenaONulo("brand"), marcasSolicitadas = json.cadenas("requestedBrands"),
                marcasExcluidas = json.cadenas("excludedBrands"), prioridades = json.cadenas("priorities"),
                caracteristicasRequeridas = json.cadenas("requiredFeatures"), caracteristicasExcluidas = json.cadenas("excludedFeatures"),
                restriccionesTecnicas = (0 until restricciones.length()).map { indice -> restricciones.getJSONObject(indice).let {
                    RestriccionTecnica(it.getString("feature"), BigDecimal(it.getString("value")), it.getString("unit"),
                        OperadorComparacion.valueOf(it.getString("operator")), it.getBoolean("mandatory"))
                } },
                productosMostrados = (0 until productos.length()).map { leerProducto(productos.getJSONObject(it)) },
                productoSeleccionado = json.optJSONObject("selectedProduct")?.let(::leerProducto),
                ultimaPregunta = json.cadenaONulo("lastQuestion"), preguntaPendiente = PreguntaPendiente.valueOf(json.getString("pendingPrompt")),
                solicitudPendiente = pendiente, respuestaAnterior = json.cadenaONulo("previousResponse"),
                ultimasAccionesProducto = (json.optJSONArray("lastProductActions") ?: JSONArray()).let { acciones ->
                    (0 until acciones.length()).map { indice -> leerAccion(acciones.getJSONObject(indice)) }
                }
            )
        }.getOrNull()
    }

    private fun arreglo(valores: Set<String>) = JSONArray().apply { valores.sorted().forEach { put(it) } }

    private fun accion(valor: AccionPendiente) = JSONObject().apply {
        put("intent", valor.intencion.name); put("message", valor.mensaje); put("features", arreglo(valor.caracteristicas))
        put("hasStructuredParameters", valor.tieneParametrosEstructurados); put("quantityQuery", valor.consultaCantidad)
        valor.condicionPrecio?.let { presupuesto -> put("priceCondition", JSONObject().apply {
            put("minimum", presupuesto.minimo); put("maximum", presupuesto.maximo)
            put("minimumInclusive", presupuesto.minimoInclusivo); put("maximumInclusive", presupuesto.maximoInclusivo)
        }) }
        put("constraints", JSONArray().apply { valor.restricciones.forEach { restriccion -> put(JSONObject().apply {
            put("feature", restriccion.caracteristica); put("value", restriccion.valor.toPlainString()); put("unit", restriccion.unidad)
            put("operator", restriccion.operador.name); put("mandatory", restriccion.obligatoria)
        }) } })
    }

    private fun leerAccion(valor: JSONObject): AccionPendiente {
        val restricciones = valor.optJSONArray("constraints") ?: JSONArray()
        val condicion = valor.optJSONObject("priceCondition")?.let {
            RestriccionPresupuesto(it.enteroLargoONulo("minimum"), it.enteroLargoONulo("maximum"),
                it.optBoolean("minimumInclusive", true), it.optBoolean("maximumInclusive", true))
        }
        return AccionPendiente(TipoIntencion.valueOf(valor.getString("intent")), valor.getString("message"), valor.cadenas("features"),
            (0 until restricciones.length()).map { indice -> restricciones.getJSONObject(indice).let {
                RestriccionTecnica(it.getString("feature"), BigDecimal(it.getString("value")), it.getString("unit"),
                    OperadorComparacion.valueOf(it.getString("operator")), it.optBoolean("mandatory", true))
            } }, valor.optBoolean("quantityQuery", false), condicion, valor.optBoolean("hasStructuredParameters", false))
    }

    private fun JSONObject.cadenaONulo(clave: String): String? = if (isNull(clave)) null else getString(clave)
    private fun JSONObject.enteroLargoONulo(clave: String): Long? = if (isNull(clave)) null else getLong(clave)
    private fun JSONObject.cadenas(clave: String): Set<String> = (optJSONArray(clave) ?: JSONArray()).let { arreglo ->
        (0 until arreglo.length()).mapTo(linkedSetOf()) { arreglo.getString(it) }
    }

    private fun producto(valor: ProductoCatalogo) = JSONObject().apply {
        put("id", valor.id); put("name", valor.nombre); put("category", valor.categoria)
        put("description", valor.descripcion); put("price", valor.precio); put("keywords", valor.palabrasClave); put("brand", valor.marca)
        put("specifications", JSONArray().apply { valor.especificaciones.forEach { ficha -> put(JSONObject().apply {
            put("feature", ficha.caracteristica); put("numericValue", ficha.valorNumerico); put("booleanValue", ficha.valorBooleano)
            put("textValue", ficha.valorTexto); put("unit", ficha.unidad); put("state", ficha.estado.name)
            put("source", ficha.fuente); put("condition", ficha.condicion); put("variant", ficha.variante)
        }) } })
    }

    private fun leerProducto(valor: JSONObject): ProductoCatalogo {
        val fichas = valor.optJSONArray("specifications") ?: JSONArray()
        return ProductoCatalogo(
            valor.getLong("id"), valor.getString("name"), valor.getString("category"), valor.getString("description"),
            valor.getLong("price"), valor.getString("keywords"), valor.cadenaONulo("brand"),
            (0 until fichas.length()).map { indice -> fichas.getJSONObject(indice).let { ficha ->
                EspecificacionTecnica(
                    ficha.getString("feature"), ficha.cadenaONulo("numericValue"),
                    if (ficha.isNull("booleanValue")) null else ficha.getBoolean("booleanValue"),
                    ficha.cadenaONulo("textValue"), ficha.cadenaONulo("unit"),
                    EstadoEspecificacion.valueOf(ficha.getString("state")), ficha.optString("source", ""),
                    ficha.cadenaONulo("condition"), ficha.cadenaONulo("variant")
                )
            } }
        )
    }
}
