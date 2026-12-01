package com.example.chatbotdowngrade.conversacion

import com.example.chatbotdowngrade.dominio.ProductoCatalogo
import com.example.chatbotdowngrade.pln.ProcesadorTexto

/** Resuelve referencias únicamente con la lista presentada al usuario. */
internal class ResolutorReferenciasProducto {
    data class Seleccion(val indices: List<Int>, val invalido: Boolean = false)

    /** Resuelve nombres y ordinales en el orden en que fueron mencionados. */
    fun referenciasComparacion(texto: String, mostrados: List<ProductoCatalogo>, productos: List<ProductoCatalogo>): List<List<ProductoCatalogo>> {
        data class Mencion(val inicio: Int, val fin: Int, val candidatos: List<ProductoCatalogo>, val exacto: Boolean)
        val normalizado = ProcesadorTexto.normalizar(texto)
        val menciones = mutableListOf<Mencion>()
        productos.groupBy { ProcesadorTexto.normalizar(it.nombre) }.forEach { (nombre, candidatos) ->
            if (nombre.isNotBlank()) Regex("(?<![a-z0-9])${Regex.escape(nombre)}(?![a-z0-9])").findAll(normalizado).forEach {
                menciones += Mencion(it.range.first, it.range.last, candidatos, true)
            }
        }
        val ignorados = setOf("celular", "producto", "equipo", "computador", "portatil")
        val nombres = productos.flatMap { producto -> ProcesadorTexto.normalizar(producto.nombre).split(' ')
            .filter { it.length >= 4 && it !in ignorados }.distinct().map { it to producto } }.groupBy({ it.first }, { it.second })
        nombres.forEach { (nombre, candidatos) ->
            Regex("(?<![a-z0-9])${Regex.escape(nombre)}(?![a-z0-9])").findAll(normalizado).forEach {
                menciones += Mencion(it.range.first, it.range.last, candidatos.distinctBy(ProductoCatalogo::id), false)
            }
        }
        Regex("\\b(?:primer[oa]?|segund[oa]|tercer[oa]?|cuart[oa]|quint[oa]|ultim[oa])\\b").findAll(normalizado).forEach { coincidencia ->
            val indice = when {
                coincidencia.value.startsWith("primer") -> 0
                coincidencia.value.startsWith("segund") -> 1
                coincidencia.value.startsWith("tercer") -> 2
                coincidencia.value.startsWith("cuart") -> 3
                coincidencia.value.startsWith("quint") -> 4
                else -> mostrados.lastIndex
            }
            mostrados.getOrNull(indice)?.let { old -> productos.firstOrNull { it.id == old.id }?.let {
                menciones += Mencion(coincidencia.range.first, coincidencia.range.last, listOf(it), true)
            } }
        }
        val aceptados = mutableListOf<Mencion>()
        menciones.sortedWith(compareByDescending<Mencion> { it.exacto }.thenByDescending { it.fin - it.inicio }).forEach { candidato ->
            if (aceptados.none { candidato.inicio <= it.fin && it.inicio <= candidato.fin }) aceptados += candidato
        }
        return aceptados.sortedBy { it.inicio }.map { it.candidatos }
    }

    fun resolver(texto: String, mostrados: List<ProductoCatalogo>): Seleccion? {
        val cantidad = mostrados.size
        val numerico = mapOf("un" to 1, "una" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5)
        fun ordinal(valor: String): Int = when {
            valor.startsWith("primer") -> 0
            valor.startsWith("segund") -> 1
            valor.startsWith("tercer") -> 2
            valor.startsWith("cuart") -> 3
            valor.startsWith("quint") -> 4
            else -> cantidad - 1
        }
        val patronOrdinal = "(?:primer[oa]?|segund[oa]|tercer[oa]?|cuart[oa]|quint[oa]|ultim[oa])"
        val excluidos = Regex("\\b(?:todos|todas)\\s+(?:excepto|menos|salvo)\\s+(?:el|la)\\s+($patronOrdinal)\\b").find(texto)
        if (excluidos != null) {
            val eliminado = ordinal(excluidos.groupValues[1])
            return if (eliminado !in mostrados.indices) Seleccion(emptyList(), true)
                else Seleccion(mostrados.indices.filterNot { it == eliminado })
        }
        val rango = Regex("\\bdel\\s+($patronOrdinal)\\s+al\\s+($patronOrdinal)\\b").find(texto)
        if (rango != null) {
            val inicio = ordinal(rango.groupValues[1])
            val fin = ordinal(rango.groupValues[2])
            return if (inicio !in mostrados.indices || fin !in mostrados.indices || inicio > fin) Seleccion(emptyList(), true)
                else Seleccion((inicio..fin).toList())
        }
        val numerados = Regex("\\b(?:opciones|productos)\\s+(\\d+(?:\\s+[ye]\\s+\\d+)+)\\b").find(texto)
        if (numerados != null) {
            val indices = Regex("\\d+").findAll(numerados.groupValues[1]).mapNotNull { it.value.toIntOrNull()?.minus(1) }.distinct().toList()
            return Seleccion(indices, indices.any { it !in mostrados.indices })
        }
        val grupo = Regex("\\b(?:los|las)\\s+(?:(dos|tres|cuatro|cinco)\\s+(primeros|primeras|ultimos|ultimas)|(primeros|primeras|ultimos|ultimas)\\s+(dos|tres|cuatro|cinco))\\b").find(texto)
        if (grupo != null) {
            val monto = numerico[grupo.groupValues[1].ifEmpty { grupo.groupValues[4] }] ?: return null
            val tipo = grupo.groupValues[2].ifEmpty { grupo.groupValues[3] }
            if (monto > cantidad) return Seleccion(emptyList(), true)
            return Seleccion(if (tipo.startsWith("primer")) (0 until monto).toList() else (cantidad - monto until cantidad).toList())
        }
        if (Regex("\\b(?:todos|todas)\\b").containsMatchIn(texto)) return Seleccion(mostrados.indices.toList(), cantidad == 0)
        val ordinales = Regex("\\b(?:$patronOrdinal|mas economico|mas caro|mas costoso)\\b")
            .findAll(texto).map { coincidencia ->
                when (coincidencia.value) {
                    "mas economico" -> mostrados.indices.minByOrNull { mostrados[it].precio } ?: -1
                    "mas caro", "mas costoso" -> mostrados.indices.maxByOrNull { mostrados[it].precio } ?: -1
                    else -> ordinal(coincidencia.value)
                }
            }.toList()
        if (ordinales.isEmpty()) return null
        return Seleccion(ordinales.distinct(), ordinales.any { it !in mostrados.indices })
    }
}
