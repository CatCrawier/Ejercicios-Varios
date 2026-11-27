package com.example.chatbot

import com.example.chatbot.conversacion.*
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.dominio.EstadoEspecificacion
import com.example.chatbot.dominio.EspecificacionTecnica
import com.example.chatbot.pln.OperadorComparacion
import com.example.chatbot.pln.RestriccionTecnica
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class RegresionFaseSieteTest {
    private val alfa = ProductoCatalogo(1, "Alfa", "Celulares", "8 GB de RAM. 128 GB de almacenamiento. Batería de 6000 mAh. Sin NFC.", 500_000, "")
    private val beta = ProductoCatalogo(2, "Beta", "Celulares", "16 GB de RAM. 256 GB de almacenamiento. Batería de 6000 mAh. Incluye NFC, Bluetooth, Wi-Fi y carga rápida.", 700_000, "")
    private val elementos = listOf(alfa, beta)
    private val gestor = GestorDialogo()

    @Test fun consultasTecnicasCompuestasConservanDatosEnTodasLasRutas() {
        val casos = listOf(
            Triple("¿Tiene 16 GB de RAM y NFC?", setOf("ram", "nfc"), false),
            Triple("¿Tiene 256 GB de almacenamiento y Bluetooth?", setOf("almacenamiento", "bluetooth"), false),
            Triple("¿Tiene más de 5000 mAh y carga rápida?", setOf("bateria", "carga_rapida"), false),
            Triple("¿Tiene 16 GB de RAM, NFC y Wi-Fi?", setOf("ram", "nfc", "wifi"), false),
            Triple("¿Cuánto cuesta, tiene 16 GB de RAM y NFC?", setOf("ram", "nfc"), true)
        )
        val fallos = mutableListOf<String>()
        for ((pregunta, esperado, precio) in casos) {
            val visible = ContextoChat(categoria = "Celulares", productosMostrados = elementos)
            val rutas = listOf(
                gestor.responder(pregunta, visible.copy(productoSeleccionado = beta), elementos, emptyList()),
                gestor.responder(pregunta, visible.copy(productosMostrados = listOf(beta)), elementos, emptyList()),
                gestor.responder(pregunta.replace("¿", "¿Beta "), visible, elementos, emptyList()),
                gestor.responder(pregunta.replace("¿", "¿El segundo "), visible, elementos, emptyList()),
                gestor.responder("El segundo", gestor.responder(pregunta, visible, elementos, emptyList()).contexto, elementos, emptyList())
            )
            rutas.forEachIndexed { indice, resultado ->
                val caracteristicas = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>()
                if (caracteristicas.map { it.evidencia.caracteristica }.toSet() != esperado || caracteristicas.any { it.productoId != beta.id } ||
                    caracteristicas.size != esperado.size || caracteristicas.any { it.evidencia.estado != EstadoCaracteristica.CONFIRMED } ||
                    (precio && resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>().none { it.productoId == beta.id })) {
                    fallos += "$pregunta, ruta $indice: ${resultado.resultadosAcciones}; ${resultado.texto}"
                }
            }
        }
        assertTrue(fallos.joinToString("\n"), fallos.isEmpty())
    }

    @Test fun consultaCompuestaConservaDatosDesconocidosYNegativos() {
        for ((producto, nfcStatus, ramStatus) in listOf(
            Triple(beta.copy(descripcion = "16 GB de RAM"), EstadoCaracteristica.NOT_DOCUMENTED, EstadoCaracteristica.CONFIRMED),
            Triple(beta.copy(descripcion = "8 GB de RAM. Incluye NFC."), EstadoCaracteristica.CONFIRMED, EstadoCaracteristica.NOT_MATCHING)
        )) {
            val resultado = gestor.responder("¿Tiene 16 GB de RAM y NFC?", ContextoChat(categoria = "Celulares", productoSeleccionado = producto), listOf(producto), emptyList())
            val datos = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>().associateBy { it.evidencia.caracteristica }
            assertEquals(resultado.texto, ramStatus, datos["ram"]?.evidencia?.estado)
            assertEquals(resultado.texto, nfcStatus, datos["nfc"]?.evidencia?.estado)
        }
    }

    @Test fun comparacionesNombradasYMixtasConservanOrdenYEvidencia() {
        val casos = listOf(
            Triple("¿Alfa tiene menos RAM que Beta?", 1L, "ram"),
            Triple("¿Beta tiene más RAM que Alfa?", 2L, "ram"),
            Triple("¿Alfa cuesta menos que Beta?", 1L, "precio"),
            Triple("¿Beta tiene la misma batería que Alfa?", 2L, "bateria"),
            Triple("¿El primero tiene menos RAM que Beta?", 1L, "ram"),
            Triple("¿Alfa tiene más almacenamiento que el segundo?", 1L, "almacenamiento"),
            Triple("Compara Alfa con Beta", 1L, "general"),
            Triple("¿Cuál tiene más RAM, Alfa o Beta?", 1L, "ram")
        )
        val visible = ContextoChat(categoria = "Celulares", productosMostrados = elementos)
        val fallos = casos.mapNotNull { (pregunta, primero, caracteristica) ->
            val resultado = gestor.responder(pregunta, visible, elementos, emptyList())
            val comparacion = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Comparacion>().firstOrNull()
            if (comparacion == null || comparacion.comparacion.primero.id != primero ||
                setOf(comparacion.comparacion.primero.id, comparacion.comparacion.segundo.id) != setOf(1L, 2L) ||
                (caracteristica !in setOf("general", "precio") && comparacion.comparacion.caracteristicas.none { it.caracteristica == caracteristica }))
                "$pregunta: ${resultado.texto} / ${resultado.resultadosAcciones}" else null
        }
        assertTrue(fallos.joinToString("\n"), fallos.isEmpty())
    }

    @Test fun cantidadesInciertasONegadasNoSeConfirman() {
        val verificador = VerificadorCaracteristicasProducto()
        val casos = listOf(
            "No tiene 16 GB RAM" to "ram", "No dispone de 16 GB de RAM" to "ram",
            "No cuenta con 16 GB de RAM" to "ram", "No se confirma que tenga 16 GB RAM" to "ram",
            "Hasta 6000 mAh de batería" to "bateria", "Puede incluir 5000 mAh" to "bateria",
            "Posibilidad de incluir 16 GB de RAM" to "ram", "Podría incorporar 16 GB de RAM" to "ram",
            "Almacenamiento de hasta 512 GB" to "almacenamiento", "Batería de hasta 6000 mAh" to "bateria",
            "8 GB RAM virtual" to "ram"
        )
        val fallos = casos.mapNotNull { (descripcion, caracteristica) ->
            val unidad = if (caracteristica == "bateria") "mAh" else "GB"
            val resultado = verificador.comprobar(beta.copy(descripcion = descripcion), RestriccionTecnica(caracteristica, BigDecimal.ZERO, unidad, OperadorComparacion.GREATER_OR_EQUAL))
            if (resultado.estado == EstadoCaracteristica.CONFIRMED || resultado.valor != null) "$descripcion: $resultado" else null
        }
        assertTrue(fallos.joinToString("\n"), fallos.isEmpty())
    }

    @Test fun evidenciaGenericaRespetaMemoriaDesconocidaYVirtual() {
        val verificador = VerificadorCaracteristicasProducto()
        listOf("RAM: no se especifica", "No se conoce la cantidad de RAM", "RAM sin especificar", "RAM pendiente de confirmar", "8 GB RAM virtual", "RAM: 8 GB virtual")
            .forEach { descripcion -> assertEquals(descripcion, EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(beta.copy(descripcion = descripcion), "ram").estado) }
    }

    @Test fun incertidumbreAjenaNoOcultaDatosConfirmados() {
        val verificador = VerificadorCaracteristicasProducto()
        val producto = beta.copy(descripcion = "No se confirma que tenga 16 GB de RAM, pero incluye 256 GB de almacenamiento")
        val ram = verificador.comprobar(producto, RestriccionTecnica("ram", BigDecimal(16), "GB", OperadorComparacion.EQUAL))
        val almacenamiento = verificador.comprobar(producto, RestriccionTecnica("almacenamiento", BigDecimal(256), "GB", OperadorComparacion.EQUAL))
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, ram.estado)
        assertEquals(EstadoCaracteristica.CONFIRMED, almacenamiento.estado)
        assertEquals("GB", almacenamiento.unidad)
    }

    @Test fun ramInstaladaEsDistintaDeMemoriaVirtualOAmpliable() {
        val verificador = VerificadorCaracteristicasProducto()
        listOf("8 GB de RAM física y 8 GB virtuales" to 8, "16 GB de RAM ampliables a 32 GB" to 16).forEach { (texto, esperado) ->
            val evidencia = verificador.comprobar(beta.copy(descripcion = texto), RestriccionTecnica("ram", BigDecimal.ZERO, "GB", OperadorComparacion.GREATER_OR_EQUAL))
            assertEquals(texto, EstadoCaracteristica.CONFIRMED, evidencia.estado)
            assertEquals(texto, esperado, evidencia.valor?.toInt())
            assertEquals("descripción", evidencia.fuente)
        }
        assertEquals(EstadoCaracteristica.NOT_PRESENT, verificador.comprobar(beta.copy(descripcion = "Sin NFC y con 16 GB de RAM"), "nfc").estado)
    }

    @Test fun nombreAmbiguoSolicitaAclaracionYReanudaComparacion() {
        val alternativas = listOf(
            ProductoCatalogo(21, "Nova Base", "Celulares", "8 GB de RAM", 400_000, ""),
            ProductoCatalogo(22, "Nova Plus", "Celulares", "16 GB de RAM", 600_000, ""), beta
        )
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = alternativas)
        val pregunta = gestor.responder("¿Nova tiene menos RAM que Beta?", contexto, alternativas, emptyList())
        assertEquals(PreguntaPendiente.ASK_PRODUCT, pregunta.contexto.preguntaPendiente)
        assertTrue(pregunta.texto, pregunta.texto.contains("Nova Base") && pregunta.texto.contains("Nova Plus"))
        val respuesta = gestor.responder("Nova Base", pregunta.contexto, alternativas, emptyList())
        val resultado = respuesta.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Comparacion>().single()
        assertEquals(21L, resultado.comparacion.primero.id)
        assertEquals(2L, resultado.comparacion.segundo.id)
        assertEquals(RelacionComparacion.SECOND_GREATER, resultado.comparacion.caracteristicas.single().relacion)
    }

    @Test fun especificacionesCondicionalesNoConfirmanMemoriaInstalada() {
        val verificador = VerificadorCaracteristicasProducto()
        val restriccion = RestriccionTecnica("ram", BigDecimal(16), "GB", OperadorComparacion.EQUAL)
        listOf(
            EspecificacionTecnica("ram", valorNumerico = "16", unidad = "GB", estado = EstadoEspecificacion.CONDITIONAL, fuente = "Ficha"),
            EspecificacionTecnica("ram", valorNumerico = "16", unidad = "GB", estado = EstadoEspecificacion.VERIFIED, fuente = "Ficha", variante = "otra versión")
        ).forEach { ficha ->
            val elemento = beta.copy(descripcion = "", especificaciones = listOf(ficha))
            assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(elemento, "ram").estado)
            assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(elemento, restriccion).estado)
        }
    }

    @Test fun productoHistoricoEliminadoNoSeReemplazaPorUnoActual() {
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = listOf(beta), productoSeleccionado = beta)
        val resultado = gestor.responder("¿Cuánto cuesta?", contexto, listOf(alfa), emptyList())
        assertTrue(resultado.texto, resultado.texto.contains("ya no está"))
        assertTrue(resultado.resultadosAcciones.isEmpty())
    }

    @Test fun limitesDeGastoNegadosSiguenSiendoLimitesSuperiores() {
        val analizador = com.example.chatbot.pln.AnalizadorMontos()
        listOf("No quiero gastar más de 750000 pesos", "No puedo pagar más de 750000 pesos").forEach { texto ->
            val presupuesto = analizador.analizar(texto)
            assertEquals(texto, 750_000L, presupuesto?.maximo)
            assertEquals(texto, null, presupuesto?.minimo)
        }
    }

    @Test fun preguntaCompuestaSeparadaConservaProductoExplicito() {
        listOf(elementos, listOf(alfa)).forEach { mostrados ->
            val contexto = ContextoChat(categoria = "Celulares", productosMostrados = mostrados, productoSeleccionado = alfa)
            val resultado = gestor.responder("¿Beta tiene Bluetooth y cuánto vale?", contexto, elementos, emptyList())
            val caracteristica = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>().single()
            val precio = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>().single()
            assertEquals(2L, caracteristica.productoId)
            assertEquals(2L, precio.productoId)
            assertEquals(700_000L, precio.monto)
        }
    }

    @Test fun consultaDeBateriaDevuelveCapacidadRegistrada() {
        val contexto = ContextoChat(categoria = "Celulares", productoSeleccionado = beta)
        listOf("¿Qué batería tiene Beta?", "¿Cuántos mAh tiene Beta?").forEach { pregunta ->
            val resultado = gestor.responder(pregunta, contexto, elementos, emptyList())
            val evidencia = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>().single().evidencia
            assertEquals(pregunta, "bateria", evidencia.caracteristica)
            assertEquals(pregunta, EstadoCaracteristica.CONFIRMED, evidencia.estado)
            assertEquals(pregunta, 6000, evidencia.valor?.toInt())
            assertEquals("mAh", evidencia.unidad)
        }
    }

    @Test fun negacionAjenaNoBorraDatoNumericoAnterior() {
        val verificador = VerificadorCaracteristicasProducto()
        val restriccion = RestriccionTecnica("almacenamiento", BigDecimal(256), "GB", OperadorComparacion.EQUAL)
        listOf("256 GB de almacenamiento. Sin NFC.", "256 GB de almacenamiento; no incluye NFC.",
            "256 GB de almacenamiento, no incluye NFC.", "256 GB de almacenamiento pero no incluye NFC.").forEach { texto ->
            val evidencia = verificador.comprobar(beta.copy(descripcion = texto), restriccion)
            assertEquals(texto, EstadoCaracteristica.CONFIRMED, evidencia.estado)
            assertEquals(texto, 256, evidencia.valor?.toInt())
        }
    }

    @Test fun calificadorTrasComaNoSeConvierteEnDatoConfirmado() {
        val verificador = VerificadorCaracteristicasProducto()
        val restriccion = RestriccionTecnica("ram", BigDecimal(16), "GB", OperadorComparacion.EQUAL)
        listOf("16 GB de RAM, no confirmada", "16 GB de RAM; pendiente de confirmar", "16 GB de RAM, opcional").forEach { texto ->
            val producto = beta.copy(descripcion = texto)
            assertEquals(texto, EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(producto, "ram").estado)
            assertEquals(texto, EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(producto, restriccion).estado)
        }
    }

    @Test fun preguntasDesconocidasExplicanLaLimitacion() {
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = elementos)
        val resultado = gestor.responder("¿Qué instrumento tocaba Mozart?", contexto, elementos, emptyList())
        assertEquals(com.example.chatbot.pln.TipoIntencion.UNKNOWN, resultado.intencion)
        assertTrue(resultado.texto, resultado.texto.contains("no tengo información", ignoreCase = true))
        assertTrue(resultado.resultadosAcciones.isEmpty())
    }

    @Test fun correccionDeReferenciaRepiteAccionesAnteriores() {
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = elementos)
        listOf("No, buscaba el primero", "Me refiero a la primera opción").forEach { correccion ->
            val primero = gestor.responder("¿Cuánto cuesta el segundo y tiene NFC?", contexto, elementos, emptyList())
            val resultado = gestor.responder(correccion, primero.contexto, elementos, emptyList())
            assertEquals(correccion, 1L, resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>().singleOrNull()?.productoId)
            val caracteristica = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>().singleOrNull()
            assertEquals(correccion, 1L, caracteristica?.productoId)
            assertEquals(correccion, EstadoCaracteristica.NOT_PRESENT, caracteristica?.evidencia?.estado)
        }
    }

    @Test fun reconoceSaludosConExpresionesDeDiaEnSingularYPlural() {
        listOf("Muy buen día", "Buenos días para ti").forEach { saludo ->
            val resultado = gestor.responder(saludo, ContextoChat(), elementos, emptyList())
            assertEquals(saludo, com.example.chatbot.pln.TipoIntencion.GREETING, resultado.intencion)
        }
    }
}
