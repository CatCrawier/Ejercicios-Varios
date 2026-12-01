package com.example.chatbotdowngrade.pln

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import java.math.BigDecimal
import java.text.Normalizer
import java.util.Locale

data class RestriccionPresupuesto(
    val minimo: Long? = null,
    val maximo: Long? = null,
    val minimoInclusivo: Boolean = true,
    val maximoInclusivo: Boolean = true
) {
    fun contiene(precio: Long): Boolean =
        (minimo == null || if (minimoInclusivo) precio >= minimo else precio > minimo) &&
            (maximo == null || if (maximoInclusivo) precio <= maximo else precio < maximo)
}

enum class ReferenciaProducto { FIRST, SECOND, THIRD, LAST, NEXT, CHEAPEST, MOST_EXPENSIVE, PREVIOUS, OTHER, BOTH, UNSPECIFIED }

enum class OperadorComparacion { LESS_THAN, LESS_OR_EQUAL, EQUAL, GREATER_OR_EQUAL, GREATER_THAN }

data class RestriccionTecnica(
    val caracteristica: String,
    val valor: BigDecimal,
    val unidad: String,
    val operador: OperadorComparacion,
    val obligatoria: Boolean = true
)

data class EntidadesExtraidas(
    val categoria: String? = null,
    val categoriasNegadas: Set<String> = emptySet(),
    val presupuesto: RestriccionPresupuesto? = null,
    val prioridades: Set<String> = emptySet(),
    val prioridadesEliminadas: Set<String> = emptySet(),
    val caracteristicas: Set<String> = emptySet(),
    val caracteristicasConsultadas: Set<String> = emptySet(),
    val caracteristicasExplicacion: Set<String> = emptySet(),
    val caracteristicasRequeridas: Set<String> = emptySet(),
    val caracteristicasExcluidas: Set<String> = emptySet(),
    val restriccionesTecnicas: List<RestriccionTecnica> = emptyList(),
    val restriccionesConsultadas: List<RestriccionTecnica> = emptyList(),
    val rangoTecnicoInvalido: Boolean = false,
    val marca: String? = null,
    val marcasSolicitadas: Set<String> = emptySet(),
    val marcasExcluidas: Set<String> = emptySet(),
    val limpiarFiltroMarca: Boolean = false,
    val marcaSolicitadaNoDisponible: Boolean = false,
    val reemplazaPrioridades: Boolean = false,
    val productoMencionado: ProductoCatalogo? = null,
    val productosMencionados: List<ProductoCatalogo> = emptyList(),
    val referenciaProducto: ReferenciaProducto? = null,
    val indicesProducto: List<Int> = emptyList(),
    val solicitaMasEconomico: Boolean = false,
    val solicitaMasCostoso: Boolean = false,
    val solicitaAlternativa: Boolean = false
)

/** Extrae solamente información indicada por el usuario o presente en el catálogo local. */
class ExtractorEntidades {
    fun extraer(mensaje: String, productos: List<ProductoCatalogo> = emptyList()): EntidadesExtraidas {
        val terminosProtegidos = productos.flatMap { listOfNotNull(it.marca, it.nombre) }.toSet()
        val procesado = ProcesadorTexto.procesar(mensaje, terminosProtegidos)
        val normalizado = procesado.canonico
        val resultadoMarcas = extraerMarcas(ProcesadorTexto.normalizar(mensaje), productos)
        val caracteristicas = indicadoresCaracteristicas.filterValues { terminos -> terminos.any { ProcesadorTexto.contieneFrase(normalizado, it) } }
            .keys
        val esPregunta = mensaje.contains('?') || Regex("\\b(que es|que significa|tiene|cuanta|cuanto|cual)\\b").containsMatchIn(normalizado)
        // El precio es un criterio de clasificación; pedir el artículo más económico no es una
        // solicitud para verificar una especificación técnica llamada "economico".
        val caracteristicasConsultadas = if (esPregunta) caracteristicas - "economico" else emptySet()
        val solicitados = mutableSetOf<String>()
        val eliminado = mutableSetOf<String>()
        val requeridos = mutableSetOf<String>()
        val excluidos = mutableSetOf<String>()
        caracteristicas.forEach { caracteristica ->
            val clausula = clausulaCaracteristica(normalizado, indicadoresCaracteristicas.getValue(caracteristica))
            val tieneEliminacion = Regex("\\b(no necesito|no me importa|ya no necesito|deja de importar)\\b").containsMatchIn(clausula)
            val tieneExclusion = Regex("\\b(no quiero|sin|que no tenga|no tenga|excluy)\\b").containsMatchIn(clausula)
            val tienePreferencia = Regex("\\b(quiero|necesito|prefiero|busco|priorizo|importa|que tenga|con buena|con buen)\\b").containsMatchIn(clausula)
            when {
                tieneEliminacion -> eliminado += caracteristica
                tieneExclusion && !esPregunta -> excluidos += caracteristica
                !esPregunta || tienePreferencia -> {
                    solicitados += caracteristica
                    if (Regex("\\b(obligatoriamente|obligatorio|indispensable|imprescindible|debe tener)\\b").containsMatchIn(clausula)) requeridos += caracteristica
                }
            }
        }
        val restriccionesTecnicas = extraerRestriccionesTecnicas(
            Normalizer.normalize(mensaje.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        )
        val referenciaProducto = extraerReferenciaProducto(normalizado)
        val productosMencionados = buscarProductosMencionados(ProcesadorTexto.normalizar(mensaje), productos)
        return EntidadesExtraidas(
            categoria = extraerCategoria(normalizado),
            categoriasNegadas = extraerCategoriasNegadas(normalizado),
            presupuesto = if (esPregunta && Regex("\\b(cuesta|cuestan|vale|precio)\\b").containsMatchIn(normalizado)) null else AnalizadorMontos().analizar(mensaje),
            prioridades = solicitados,
            prioridadesEliminadas = eliminado,
            caracteristicas = caracteristicasConsultadas,
            caracteristicasConsultadas = caracteristicasConsultadas,
            caracteristicasExplicacion = if (Regex("\\b(que es|que significa|explica|explicame)\\b").containsMatchIn(normalizado)) caracteristicas else emptySet(),
            caracteristicasRequeridas = requeridos,
            caracteristicasExcluidas = excluidos,
            restriccionesTecnicas = if (esPregunta) emptyList() else restriccionesTecnicas.filterNot { it.caracteristica in eliminado },
            restriccionesConsultadas = if (esPregunta) restriccionesTecnicas else emptyList(),
            rangoTecnicoInvalido = tieneRangoTecnicoInvalido(ProcesadorTexto.normalizar(mensaje)),
            marca = resultadoMarcas.solicitados.firstOrNull(),
            marcasSolicitadas = resultadoMarcas.solicitados,
            marcasExcluidas = resultadoMarcas.excluidos,
            limpiarFiltroMarca = Regex("\\b(ya no me importa la marca|cualquier marca|sin preferencia de marca)\\b").containsMatchIn(normalizado),
            marcaSolicitadaNoDisponible = resultadoMarcas.noDisponible,
            reemplazaPrioridades = listOf("mejor", "en realidad", "prefiero", "cambio de idea", "ya no quiero")
                .any { ProcesadorTexto.contieneFrase(normalizado, it) } && solicitados.isNotEmpty(),
            productoMencionado = productosMencionados.singleOrNull(),
            productosMencionados = productosMencionados,
            referenciaProducto = referenciaProducto,
            indicesProducto = Regex("\\b(?:primer[oa]?|segund[oa]|tercer[oa]?|cuart[oa]|quint[oa])\\b")
                .findAll(normalizado).mapNotNull { coincidencia ->
                    when {
                        coincidencia.value.startsWith("primer") -> 0
                        coincidencia.value.startsWith("segund") -> 1
                        coincidencia.value.startsWith("tercer") -> 2
                        coincidencia.value.startsWith("cuart") -> 3
                        coincidencia.value.startsWith("quint") -> 4
                        else -> null
                    }
                }.distinct().toList(),
            solicitaMasEconomico = listOf("mas economico", "mas barato", "algo economico", "algo mas barato")
                .any { ProcesadorTexto.contieneFrase(normalizado, it) } && referenciaProducto != ReferenciaProducto.CHEAPEST,
            solicitaMasCostoso = listOf("mas costoso", "mas caro", "subir el presupuesto")
                .any { ProcesadorTexto.contieneFrase(normalizado, it) },
            solicitaAlternativa = listOf("otra opcion", "otro producto", "otro", "muestrame otra", "muestrame otro", "dame otra", "dame otro", "otras opciones", "una alternativa", "otra alternativa", "el siguiente", "la siguiente", "siguiente opcion", "modelo diferente")
                .any { ProcesadorTexto.contieneFrase(normalizado, it) }
        )
    }

    private fun extraerCategoria(texto: String): String? {
        val patrones = listOf(
            "Celulares" to Regex("\\b(celular|telefonos?|moviles?|smartphones?|iphones?)\\b"),
            "Computadores" to Regex("\\b(computador|portatil|ordenadores?|laptops?|pcs?)\\b"),
            "Accesorios" to Regex("\\b(accesorio|audifonos?|cargadores?|cables?|teclados?|mouse|fundas?)\\b")
        )
        val coincide = patrones.flatMap { (categoria, regex) ->
            regex.findAll(texto).filterNot { estaCategoriaNegada(texto, it.range.first) }
                .map { Triple(categoria, it.range.first, it.range.last) }
        }
        return coincide.maxByOrNull { it.second }?.first
    }

    private fun extraerCategoriasNegadas(texto: String): Set<String> {
        val patrones = listOf(
            "Celulares" to Regex("\\b(celular|telefonos?|moviles?|smartphones?|iphones?)\\b"),
            "Computadores" to Regex("\\b(computador|portatil|ordenadores?|laptops?|pcs?)\\b"),
            "Accesorios" to Regex("\\b(accesorio|audifonos?|cargadores?|cables?|teclados?|mouse|fundas?)\\b")
        )
        return patrones.filter { (_, regex) ->
            regex.findAll(texto).any { estaCategoriaNegada(texto, it.range.first) }
        }.mapTo(linkedSetOf()) { it.first }
    }

    private fun buscarProductosMencionados(texto: String, productos: List<ProductoCatalogo>): List<ProductoCatalogo> {
        val exacto = productos.mapNotNull { producto ->
            val nombre = ProcesadorTexto.normalizar(producto.nombre)
            if (nombre.isBlank()) null else Regex("(?<![a-z0-9])${Regex.escape(nombre)}(?![a-z0-9])")
                .find(texto)?.let { producto to it.range }
        }.sortedByDescending { it.second.last - it.second.first }
        if (exacto.isNotEmpty()) {
            val mencionesDistintas = mutableListOf<Pair<ProductoCatalogo, IntRange>>()
            exacto.forEach { candidato ->
                if (mencionesDistintas.none { (_, rango) -> candidato.second.first <= rango.last && rango.first <= candidato.second.last }) {
                    mencionesDistintas += candidato
                }
            }
            return mencionesDistintas.sortedBy { it.second.first }.map { it.first }
        }
        val palabras = texto.split(' ').toSet()
        val comun = setOf("celular", "computador", "computadora", "portatil", "producto", "equipo", "gb", "tb", "mah")
        val candidatos = productos.mapNotNull { producto ->
            val marca = producto.marca?.let(ProcesadorTexto::normalizar)
            val tokensNombre = ProcesadorTexto.normalizar(producto.nombre).split(' ')
                .filter { it.length >= 4 && it.any(Char::isLetter) && it !in comun && it != marca }
                .distinct()
            val coincide = tokensNombre.count { it in palabras }
            if (coincide == 0) null else producto to coincide
        }
        val maximo = candidatos.maxOfOrNull { it.second } ?: return emptyList()
        return candidatos.filter { it.second == maximo }.map { it.first }
    }

    private data class ResultadoMarcas(val solicitados: Set<String>, val excluidos: Set<String>, val noDisponible: Boolean)

    private fun extraerMarcas(texto: String, productos: List<ProductoCatalogo>): ResultadoMarcas {
        val marcasCatalogo = productos.mapNotNull { it.marca?.takeIf(String::isNotBlank) }.distinct()
        val marcasReconocidas = (marcasCatalogo + MARCAS_CONOCIDAS).distinct()
        val coincide = marcasReconocidas.mapNotNull { marca ->
            val marcaNormalizada = ProcesadorTexto.normalizar(marca)
            val coincidencia = Regex("(?<![a-z0-9])${Regex.escape(marcaNormalizada)}(?![a-z0-9])").find(texto)
            coincidencia?.let { Triple(marca, marcaNormalizada, it.range.first) }
        }.distinctBy { it.second }.sortedBy { it.third }
        val solicitados = linkedSetOf<String>()
        val excluidos = linkedSetOf<String>()
        coincide.forEach { (marca, _, posicion) ->
            val prefijo = texto.substring(0, posicion).split(Regex("\\b(?:pero|prefiero|aunque|sino)\\b")).last()
            if (Regex("\\b(no quiero|no busco|menos|excepto|salvo|sin)\\b").containsMatchIn(prefijo)) excluidos += marca
            else solicitados += marca
        }
        return ResultadoMarcas(solicitados, excluidos, solicitados.any { marca ->
            marcasCatalogo.none { ProcesadorTexto.normalizar(it) == ProcesadorTexto.normalizar(marca) }
        })
    }

    private fun clausulaCaracteristica(texto: String, indicadores: List<String>): String =
        texto.split(Regex("\\b(?:pero|aunque|sino|prefiero|y\\s+(?=con\\b))\\b"))
            .firstOrNull { clausula -> indicadores.any { ProcesadorTexto.contieneFrase(clausula, it) } } ?: texto

    private fun extraerRestriccionesTecnicas(texto: String): List<RestriccionTecnica> {
        val patron = Regex("\\b(${NormalizadorUnidades.PATRON_NUMERO})\\s*(gib|tib|gb|tb|mah|pulgadas?|kg|gramos|g)\\b(?:\\s+de\\s+(ram|almacenamiento))?")
        val patronRango = Regex("\\bentre\\s+(${NormalizadorUnidades.PATRON_NUMERO})\\s+y\\s+(${NormalizadorUnidades.PATRON_NUMERO})\\s*(gib|tib|gb|tb|mah|pulgadas?|kg|gramos|g)\\b(?:\\s+de\\s+(ram|almacenamiento))?")
        val rangos = patronRango.findAll(texto).toList()
        val restriccionesRango = rangos.flatMap { coincidencia ->
            val unidad = coincidencia.groupValues[3]
            val antes = texto.substring(0, coincidencia.range.first).takeLast(30)
            val caracteristica = when {
                coincidencia.groupValues[4].isNotEmpty() -> coincidencia.groupValues[4]
                unidad == "mah" -> "bateria"
                unidad.startsWith("pulgada") -> "pantalla"
                unidad in setOf("kg", "g", "gramos") -> "peso"
                "ram" in antes -> "ram"
                "almacenamiento" in antes -> "almacenamiento"
                else -> null
            }
            val minimo = NormalizadorUnidades.analizarNumero(coincidencia.groupValues[1])?.let { NormalizadorUnidades.normalizar(it, unidad) }
            val maximo = NormalizadorUnidades.analizarNumero(coincidencia.groupValues[2])?.let { NormalizadorUnidades.normalizar(it, unidad) }
            if (caracteristica == null || minimo == null || maximo == null || minimo.first > maximo.first) emptyList()
            else listOf(
                RestriccionTecnica(caracteristica, minimo.first, minimo.second, OperadorComparacion.GREATER_OR_EQUAL),
                RestriccionTecnica(caracteristica, maximo.first, maximo.second, OperadorComparacion.LESS_OR_EQUAL)
            )
        }
        return restriccionesRango + patron.findAll(texto).mapNotNull { coincidencia ->
            if (rangos.any { coincidencia.range.first in it.range }) return@mapNotNull null
            if (coincidencia.value == "5g") return@mapNotNull null
            val numero = NormalizadorUnidades.analizarNumero(coincidencia.groupValues[1]) ?: return@mapNotNull null
            val unidadOriginal = coincidencia.groupValues[2]
            val antes = texto.substring(0, coincidencia.range.first).split(Regex("\\b(?:pero|aunque|sino|y)\\b")).last()
            val caracteristica = when {
                coincidencia.groupValues[3] == "ram" -> "ram"
                coincidencia.groupValues[3] == "almacenamiento" -> "almacenamiento"
                unidadOriginal == "mah" -> "bateria"
                unidadOriginal.startsWith("pulgada") -> "pantalla"
                unidadOriginal in setOf("kg", "g", "gramos") -> "peso"
                Regex("\\bram\\b").containsMatchIn(antes) -> "ram"
                Regex("\\b(almacenamiento|ssd|disco)\\b").containsMatchIn(antes) -> "almacenamiento"
                else -> return@mapNotNull null
            }
            val despues = texto.substring(coincidencia.range.last + 1).take(25)
            val operador = when {
                Regex("\\bno menos de\\b").containsMatchIn(antes) -> OperadorComparacion.GREATER_OR_EQUAL
                Regex("\\bno mas de\\b").containsMatchIn(antes) -> OperadorComparacion.LESS_OR_EQUAL
                Regex("\\b(menos de|inferior a|menor que)\\b").containsMatchIn(antes) -> OperadorComparacion.LESS_THAN
                Regex("\\b(maximo|como maximo|hasta|a lo sumo)\\b").containsMatchIn(antes) -> OperadorComparacion.LESS_OR_EQUAL
                Regex("\\b(mas de|superior a|mayor que)\\b").containsMatchIn(antes) -> OperadorComparacion.GREATER_THAN
                Regex("\\b(minimo|al menos|como minimo)\\b").containsMatchIn(antes) || Regex("^\\s+como minimo\\b").containsMatchIn(despues) -> OperadorComparacion.GREATER_OR_EQUAL
                else -> OperadorComparacion.EQUAL
            }
            val (valor, unidad) = NormalizadorUnidades.normalizar(numero, unidadOriginal) ?: return@mapNotNull null
            RestriccionTecnica(caracteristica, valor, unidad, operador, !Regex("\\b(prefiero|preferiria|idealmente)\\b").containsMatchIn(antes))
        }.toList()
    }

    private fun tieneRangoTecnicoInvalido(texto: String): Boolean =
        Regex("\\bentre\\s+(${NormalizadorUnidades.PATRON_NUMERO})\\s+y\\s+(${NormalizadorUnidades.PATRON_NUMERO})\\s*(?:gib|tib|gb|tb|mah|pulgadas?|kg|gramos|g)\\b")
            .findAll(texto).any { coincidencia ->
                val minimo = NormalizadorUnidades.analizarNumero(coincidencia.groupValues[1])
                val maximo = NormalizadorUnidades.analizarNumero(coincidencia.groupValues[2])
                minimo != null && maximo != null && minimo > maximo
            }

    private fun estaCategoriaNegada(texto: String, inicio: Int): Boolean {
        val prefijo = texto.substring(0, inicio).trim().split(Regex("\\s+")).takeLast(5)
        val negacion = prefijo.indexOfLast { it in setOf("no", "sin", "tampoco") }
        return negacion >= 0 && prefijo.lastIndex - negacion <= 3 &&
            prefijo.drop(negacion + 1).none { it in setOf("pero", "prefiero", "sino", "aunque") }
    }

    private fun extraerReferenciaProducto(texto: String): ReferenciaProducto? = when {
        listOf("el mas barato", "la mas barata", "el mas economico", "la mas economica", "el menor precio", "cual cuesta menos")
            .any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.CHEAPEST
        listOf("mas caro", "mas costoso", "el mayor precio").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.MOST_EXPENSIVE
        listOf("el segundo", "la segunda", "opcion dos", "producto dos").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.SECOND
        listOf("el tercero", "la tercera", "opcion tres", "tercera opcion", "producto tres").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.THIRD
        listOf("el primero", "la primera", "opcion uno", "producto uno").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.FIRST
        listOf("el ultimo", "la ultima").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.LAST
        listOf("el siguiente", "la siguiente", "siguiente opcion", "siguiente alternativa").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.NEXT
        listOf("el anterior", "la anterior").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.PREVIOUS
        listOf("el otro", "la otra").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.OTHER
        listOf("ambos", "ambas", "los dos", "las dos").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.BOTH
        listOf("ese", "esa", "aquel", "aquella", "este producto", "ese producto").any { ProcesadorTexto.contieneFrase(texto, it) } -> ReferenciaProducto.UNSPECIFIED
        else -> null
    }

    private companion object {
        val MARCAS_CONOCIDAS = listOf("samsung", "apple", "iphone", "motorola", "xiaomi", "redmi", "huawei", "honor", "lenovo", "hp", "dell", "asus", "acer", "lg", "sony", "tecno")
        val indicadoresCaracteristicas = VocabularioCaracteristicas.indicadores
    }
}
