package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.conversacion.EstadoCaracteristica
import com.example.chatbot.conversacion.VerificadorCaracteristicasProducto
import com.example.chatbot.conversacion.ResultadoAccionProducto
import com.example.chatbot.conversacion.RelacionComparacion
import com.example.chatbot.conversacion.AccionPendiente
import com.example.chatbot.conversacion.EjecutorAccionesProducto
import com.example.chatbot.pln.TipoIntencion
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.dominio.EstadoEspecificacion
import com.example.chatbot.dominio.EspecificacionTecnica
import com.example.chatbot.pln.OperadorComparacion
import com.example.chatbot.pln.RestriccionTecnica
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class RegresionFaseSeisTest {
    private val gestor = GestorDialogo()
    private val verificador = VerificadorCaracteristicasProducto()
    private val productos = listOf(
        ProductoCatalogo(1, "Alba", "Celulares", "Sin NFC. 8 GB de RAM.", 500_000, ""),
        ProductoCatalogo(2, "Brisa", "Celulares", "Con NFC. 16 GB de RAM.", 700_000, ""),
        ProductoCatalogo(3, "Cielo", "Celulares", "Con NFC. 32 GB de RAM.", 900_000, "")
    )
    private val visible = ContextoChat(categoria = "Celulares", productosMostrados = productos)

    @Test fun consultaCompuestaUsaAmbasAccionesConUnProductoVisible() {
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = listOf(productos[1]))
        val resultado = gestor.responder("¿Cuánto cuesta y tiene NFC?", contexto, productos, emptyList())
        assertTrue(resultado.texto, resultado.texto.contains("700.000"))
        assertTrue(resultado.texto, resultado.texto.contains("NFC", true))
    }

    @Test fun consultaCompuestaUsaAmbasAccionesConProductoSeleccionado() {
        val resultado = gestor.responder("¿Cuánto cuesta y tiene NFC?", visible.copy(productoSeleccionado = productos[1]), productos, emptyList())
        assertTrue(resultado.texto, resultado.texto.contains("700.000"))
        assertTrue(resultado.texto, resultado.texto.contains("NFC", true))
    }

    @Test fun consultaDeProductoDevuelveLosMismosDatosEnCadaRuta() {
        val mensaje = "¿Cuánto cuesta y tiene NFC?"
        val uno = gestor.responder(mensaje, ContextoChat(categoria = "Celulares", productosMostrados = listOf(productos[1])), productos, emptyList())
        val seleccionado = gestor.responder(mensaje, visible.copy(productoSeleccionado = productos[1]), productos, emptyList())
        val nombrado = gestor.responder("¿Cuánto cuesta Brisa y tiene NFC?", visible, productos, emptyList())
        val ordinal = gestor.responder("¿Cuánto cuesta el segundo y tiene NFC?", visible, productos, emptyList())
        val pregunta = gestor.responder(mensaje, visible, productos, emptyList())
        val reanudado = gestor.responder("El segundo", pregunta.contexto, productos, emptyList())
        listOf(seleccionado, nombrado, ordinal, reanudado).forEach { resultado -> assertEquals(uno.resultadosAcciones, resultado.resultadosAcciones) }
        val precio = uno.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Precio>().single()
        val caracteristica = uno.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>().single()
        assertEquals(productos[1].id, precio.productoId)
        assertEquals(700_000L, precio.monto)
        assertEquals("nfc", caracteristica.evidencia.caracteristica)
        assertEquals(EstadoCaracteristica.CONFIRMED, caracteristica.evidencia.estado)
    }

    @Test fun completarCategoriaConservaRestriccionesAnteriores() {
        val primero = gestor.responder("Necesito mínimo 16 GB de RAM", ContextoChat(), productos, emptyList())
        val segundo = gestor.responder("Muéstrame celulares", primero.contexto, productos, emptyList())
        assertTrue(segundo.contexto.restriccionesTecnicas.toString(), segundo.contexto.restriccionesTecnicas.any { it.caracteristica == "ram" && it.valor == BigDecimal(16) })
        assertFalse(segundo.texto, segundo.texto.contains("Alba"))
    }

    @Test fun completarCategoriaConservaPresupuestoAnterior() {
        val primero = gestor.responder("Tengo un presupuesto máximo de 700 mil", ContextoChat(), productos, emptyList())
        val segundo = gestor.responder("Celulares", primero.contexto, productos, emptyList())
        assertEquals(700_000L, segundo.contexto.presupuesto?.maximo)
        assertFalse(segundo.texto, segundo.texto.contains("Cielo"))
    }

    @Test fun aclaracionConservaAccionDeComparacion() {
        val primero = gestor.responder("Compara el primero y el cuarto", visible, productos, emptyList())
        val segundo = gestor.responder("El segundo y el tercero", primero.contexto, productos, emptyList())
        assertTrue(segundo.texto, segundo.texto.contains("Brisa") && segundo.texto.contains("Cielo"))
        assertFalse(segundo.texto, segundo.texto.contains("Alba"))
    }

    @Test fun correccionRepitePrecioParaNuevaReferencia() {
        val primero = gestor.responder("¿Cuánto cuesta el segundo?", visible, productos, emptyList())
        val segundo = gestor.responder("No, me refería al primero", primero.contexto, productos, emptyList())
        assertTrue(segundo.texto, segundo.texto.contains("Alba") && segundo.texto.contains("500.000"))
    }

    @Test fun correccionCambiaCaracteristicaDelProductoSeleccionado() {
        val primero = gestor.responder("¿Tiene NFC?", visible.copy(productoSeleccionado = productos[1]), productos, emptyList())
        val segundo = gestor.responder("Perdón, quería saber si tiene Bluetooth", primero.contexto, productos, emptyList())
        val caracteristica = segundo.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Caracteristica>().single()
        assertEquals(productos[1].id, caracteristica.productoId)
        assertEquals("bluetooth", caracteristica.evidencia.caracteristica)
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, caracteristica.evidencia.estado)
    }

    @Test fun preguntaSecundariaDeEnvioConservaRestriccionDeRam() {
        val primero = gestor.responder("Necesito mínimo 16 GB de RAM, ¿tienen envíos?", ContextoChat(), productos, emptyList())
        val segundo = gestor.responder("Muéstrame celulares", primero.contexto, productos, emptyList())
        assertTrue(segundo.contexto.restriccionesTecnicas.any { it.caracteristica == "ram" && it.valor == BigDecimal(16) })
        assertFalse(segundo.texto, segundo.texto.contains("Alba"))
    }

    @Test fun preguntaRelacionalComparaProductosYCantidadSolicitados() {
        val resultado = gestor.responder("¿El segundo tiene más RAM que el primero?", visible, productos, emptyList())
        assertTrue(resultado.texto, resultado.texto.contains("Brisa") && resultado.texto.contains("Alba"))
        assertTrue(resultado.texto, resultado.texto.contains("8") && resultado.texto.contains("16"))
        assertFalse(resultado.texto, resultado.texto.contains("Cielo"))
        val comparacion = resultado.resultadosAcciones.filterIsInstance<ResultadoAccionProducto.Comparacion>().single().comparacion
        assertEquals(2L, comparacion.primero.id)
        assertEquals(1L, comparacion.segundo.id)
        assertEquals(RelacionComparacion.FIRST_GREATER, comparacion.caracteristicas.single().relacion)
        assertEquals(0, BigDecimal(16).compareTo(comparacion.caracteristicas.single().primero.valor))
        assertEquals(0, BigDecimal(8).compareTo(comparacion.caracteristicas.single().segundo.valor))
    }

    @Test fun afirmacionesRespetanSuPropioAlcance() {
        val casos = mapOf(
            "NFC: no" to EstadoCaracteristica.NOT_PRESENT,
            "No se sabe si tiene NFC" to EstadoCaracteristica.NOT_DOCUMENTED,
            "NFC en algunos modelos" to EstadoCaracteristica.NOT_DOCUMENTED
        )
        casos.forEach { (texto, esperado) ->
            assertEquals(texto, esperado, verificador.comprobar(productos[0].copy(descripcion = texto), "nfc").estado)
        }
        val producto = productos[0].copy(descripcion = "No se especifica NFC, con Bluetooth")
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(producto, "nfc").estado)
        assertEquals(EstadoCaracteristica.CONFIRMED, verificador.comprobar(producto, "bluetooth").estado)
    }

    @Test fun ramMaximaVirtualOCondicionalNoEsRamInstalada() {
        val restriccion = RestriccionTecnica("ram", BigDecimal(32), "GB", OperadorComparacion.EQUAL)
        listOf("Hasta 32 GB RAM", "32 GB RAM virtual", "Puede incluir 32 GB RAM").forEach { descripcion ->
            assertEquals(descripcion, EstadoCaracteristica.NOT_DOCUMENTED, verificador.comprobar(productos[0].copy(descripcion = descripcion), restriccion).estado)
        }
    }

    @Test fun memoriaFisicaYVirtualPermanecenSeparadas() {
        val elemento = productos[0].copy(descripcion = "", especificaciones = listOf(
            EspecificacionTecnica("ram", valorNumerico = "8", unidad = "GB", estado = EstadoEspecificacion.VERIFIED, fuente = "Ficha"),
            EspecificacionTecnica("ram_virtual", valorNumerico = "8", unidad = "GB", estado = EstadoEspecificacion.VERIFIED, fuente = "Ficha")
        ))
        val resultado = verificador.comprobar(elemento, RestriccionTecnica("ram", BigDecimal(16), "GB", OperadorComparacion.EQUAL))
        assertEquals(EstadoCaracteristica.NOT_MATCHING, resultado.estado)
        assertEquals(0, BigDecimal(8).compareTo(resultado.valor))
    }

    @Test fun valoresEstructuradosYTextualesContradictoriosNoSeAfirman() {
        val elemento = productos[0].copy(descripcion = "16 GB de RAM", especificaciones = listOf(
            EspecificacionTecnica("ram", valorNumerico = "8", unidad = "GB", estado = EstadoEspecificacion.VERIFIED, fuente = "Ficha")
        ))
        assertEquals(EstadoCaracteristica.CONFLICTING, verificador.comprobar(elemento, RestriccionTecnica("ram", BigDecimal(8), "GB", OperadorComparacion.EQUAL)).estado)
    }

    @Test fun ejecutorUsaRestriccionEstructuradaSinReinterpretarTexto() {
        val restriccion = RestriccionTecnica("ram", BigDecimal(16), "GB", OperadorComparacion.EQUAL)
        val accion = AccionPendiente(TipoIntencion.PRODUCT_DETAILS, "mensaje sin datos técnicos", setOf("ram"),
            listOf(restriccion), tieneParametrosEstructurados = true)
        val resultado = EjecutorAccionesProducto().ejecutar(productos[1], listOf(accion))
            .filterIsInstance<ResultadoAccionProducto.Caracteristica>().single()
        assertTrue(resultado.restriccionComprobada)
        assertEquals(EstadoCaracteristica.CONFIRMED, resultado.evidencia.estado)
        assertEquals(0, BigDecimal(16).compareTo(resultado.evidencia.valor))
    }
}
