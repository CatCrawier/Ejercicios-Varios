package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorContexto
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.conversacion.EstadoCaracteristica
import com.example.chatbot.conversacion.VerificadorCaracteristicasProducto
import com.example.chatbot.conversacion.ResolutorReferenciasProducto
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.dominio.EntradaConocimiento
import com.example.chatbot.pln.OperadorComparacion
import com.example.chatbot.pln.ExtractorEntidades
import com.example.chatbot.pln.TipoIntencion
import com.example.chatbot.pln.RestriccionTecnica
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class RegresionFaseCincoTest {
    private val extractor = ExtractorEntidades()
    private val verificador = VerificadorCaracteristicasProducto()
    private val gestor = GestorDialogo()
    private val productos = listOf(
        ProductoCatalogo(1, "Modelo Alfa", "Celulares", "Sin NFC. 8 GB de RAM. Batería de 3.000 mAh.", 500_000, "", "Samsung"),
        ProductoCatalogo(2, "Modelo Beta Pro", "Celulares", "Con NFC. 16 GB de RAM. Batería de 4.000 mAh.", 700_000, "", "Motorola"),
        ProductoCatalogo(3, "Modelo Gamma", "Celulares", "Con NFC. 32 GB de RAM. Batería de 5.000 mAh.", 900_000, "", "Samsung")
    )
    private val contexto = ContextoChat(categoria = "Celulares", productosMostrados = productos)
    private val conocimiento = listOf(EntradaConocimiento("Pagos y envíos", "¿Hacen envíos?", "Hacemos envíos nacionales.", "envíos entrega"))

    @Test fun afirmacionesRespetanNegacionEIncertidumbre() {
        val casos = mapOf(
            "Sin NFC" to EstadoCaracteristica.NOT_PRESENT,
            "NFC no incluido" to EstadoCaracteristica.NOT_PRESENT,
            "NFC no disponible" to EstadoCaracteristica.NOT_PRESENT,
            "No se especifica NFC" to EstadoCaracteristica.NOT_DOCUMENTED,
            "NFC pendiente de confirmar" to EstadoCaracteristica.NOT_DOCUMENTED,
            "Compatible con NFC mediante accesorio opcional" to EstadoCaracteristica.NOT_DOCUMENTED
        )
        casos.forEach { (descripcion, esperado) ->
            assertEquals(descripcion, esperado, verificador.comprobar(productos[0].copy(descripcion = descripcion), "nfc").estado)
        }
    }

    @Test fun interpretaNumerosAgrupadosDeBateria() {
        val restriccion = RestriccionTecnica("bateria", BigDecimal(3000), "mAh", OperadorComparacion.EQUAL)
        val resultado = verificador.comprobar(productos[0], restriccion)
        assertEquals(EstadoCaracteristica.CONFIRMED, resultado.estado)
        assertEquals(0, BigDecimal(3000).compareTo(resultado.valor))
    }

    @Test fun cantidadesMinimasTienenOperadoresEquivalentes() {
        listOf("Necesito mínimo 16 GB de RAM", "No menos de 16 GB de RAM", "16 GB de RAM como mínimo").forEach { mensaje ->
            val resultado = extractor.extraer(mensaje).restriccionesTecnicas.single()
            assertEquals(mensaje, OperadorComparacion.GREATER_OR_EQUAL, resultado.operador)
            assertEquals(0, BigDecimal(16).compareTo(resultado.valor))
        }
    }

    @Test fun rangoInvalidoSolicitaAclaracion() {
        val resultado = gestor.responder("Necesito entre 16 y 8 GB de RAM", contexto, productos, conocimiento)
        assertTrue(resultado.texto, resultado.texto.contains("rango", true) || resultado.texto.contains("mínimo", true))
        assertTrue(resultado.contexto.restriccionesTecnicas.isEmpty())
    }

    @Test fun comparaUnidadesBinarias() {
        val restriccion = extractor.extraer("Necesito 16 GiB de RAM").restriccionesTecnicas.single()
        val evidencia = verificador.comprobar(productos[1].copy(descripcion = "16 GiB de RAM."), restriccion)
        assertEquals(EstadoCaracteristica.CONFIRMED, evidencia.estado)
    }

    @Test fun preguntaDePesoIdentificaCaracteristica() {
        assertTrue(extractor.extraer("¿Cuánto pesa?").caracteristicasConsultadas.contains("peso"))
    }

    @Test fun preguntaDePesoDevuelveCantidadRegistrada() {
        val elemento = productos[0].copy(descripcion = "Pesa 1,8 kg.")
        val respuesta = gestor.responder("¿Cuánto pesa?", ContextoChat(productoSeleccionado = elemento), listOf(elemento), conocimiento)
        assertTrue(respuesta.texto, respuesta.texto.contains("1.8") || respuesta.texto.contains("1,8"))
        assertTrue(respuesta.texto, respuesta.texto.contains("kg"))
    }

    @Test fun busquedaYEnvioConservanRequisito() {
        val resultado = gestor.responder("Quiero un celular con mínimo 16 GB de RAM, ¿tienen envíos?", ContextoChat(), productos, conocimiento)
        assertTrue(resultado.contexto.restriccionesTecnicas.toString(), resultado.contexto.restriccionesTecnicas.any { it.caracteristica == "ram" && it.operador == OperadorComparacion.GREATER_OR_EQUAL })
        assertTrue(resultado.texto, resultado.texto.contains("envíos", true))
    }

    @Test fun precioYCaracteristicaPendientesSeReanudanAlSeleccionar() {
        val pregunta = gestor.responder("¿Cuánto cuesta y tiene NFC?", contexto, productos, conocimiento)
        val respuesta = gestor.responder("El segundo", pregunta.contexto, productos, conocimiento)
        assertTrue(respuesta.texto, respuesta.texto.contains("700.000"))
        assertTrue(respuesta.texto, respuesta.texto.contains("NFC", true))
    }

    @Test fun preguntaConceptualNoReiniciaContextoDeCompra() {
        val entidades = extractor.extraer("¿Qué es la RAM de un computador?")
        val actualizado = GestorContexto().aplicarMensajeUsuario(contexto, "¿Qué es la RAM de un computador?", TipoIntencion.FAQ_QUERY, entidades)
        assertEquals("Celulares", actualizado.categoria)
        assertEquals(productos, actualizado.productosMostrados)
    }

    @Test fun comparaPrimeroYUltimo() {
        val respuesta = gestor.responder("Compara el primero y el último", contexto, productos, conocimiento)
        assertTrue(respuesta.texto, respuesta.texto.contains("Alfa") && respuesta.texto.contains("Gamma"))
        assertFalse(respuesta.texto, respuesta.texto.contains("Beta"))
    }

    @Test fun extremoRespetaLasDosPrimerasOpciones() {
        val respuesta = gestor.responder("¿Cuál de los dos primeros tiene más RAM?", contexto, productos, conocimiento)
        assertTrue(respuesta.texto, respuesta.texto.contains("Beta"))
        assertFalse(respuesta.texto, respuesta.texto.contains("Gamma"))
    }

    @Test fun referenciaInvalidaConservaConsultaDePrecio() {
        val invalido = gestor.responder("¿Cuánto cuesta el cuarto?", contexto, productos, conocimiento)
        val respuesta = gestor.responder("El segundo", invalido.contexto, productos, conocimiento)
        assertTrue(respuesta.texto, respuesta.texto.contains("700.000"))
        assertEquals(TipoIntencion.PRODUCT_PRICE, respuesta.intencion)
    }

    @Test fun resuelveNombresDeProductosIndividualmente() {
        val catalogo = listOf(productos[0], productos[1].copy(nombre = "Modelo Beta Premium"))
        val resultado = extractor.extraer("Compara Modelo Alfa con Modelo Beta Premium", catalogo)
        assertEquals(listOf(1L, 2L), resultado.productosMencionados.map { it.id })
    }

    @Test fun referenciasNoSeAmplianMasAllaDeLoSolicitado() {
        val resolver = ResolutorReferenciasProducto()
        val ejemplos = mapOf(
            "el primero y el último" to listOf(0, 2),
            "los dos primeros" to listOf(0, 1),
            "los últimos dos" to listOf(1, 2),
            "todos excepto el primero" to listOf(1, 2),
            "los productos del segundo al tercero" to listOf(1, 2),
            "compara las opciones 1 y 3" to listOf(0, 2),
            "el segundo y el más barato" to listOf(1, 0)
        )
        ejemplos.forEach { (texto, esperado) ->
            val seleccion = resolver.resolver(com.example.chatbot.pln.ProcesadorTexto.procesar(texto).canonico, productos)
            assertEquals(texto, esperado, seleccion?.indices)
            assertFalse(texto, seleccion?.invalido ?: true)
        }
    }

    @Test fun preguntasSeparadasCompartenProductoPendiente() {
        val pregunta = gestor.responder("¿Cuánto cuesta y cuánta RAM tiene?", contexto, productos, conocimiento)
        val respuesta = gestor.responder("El segundo", pregunta.contexto, productos, conocimiento)
        assertTrue(respuesta.texto, respuesta.texto.contains("700.000"))
        assertTrue(respuesta.texto, respuesta.texto.contains("16 GB", true))
    }

    @Test fun capacidadNoDemuestraAutonomiaNiCalidadFotografica() {
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.preferencia(productos[0].copy(descripcion = "Batería de 6000 mAh."), "bateria").estado)
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, verificador.preferencia(productos[0].copy(descripcion = "Cámara de 108 MP."), "camara").estado)
    }

    @Test fun marcaNoDisponibleNoDescartaOtrasMarcas() {
        val resultado = gestor.responder("Busco un Huawei", ContextoChat(), productos, conocimiento)
        assertTrue(resultado.texto, resultado.texto.contains("Huawei", true))
        assertFalse(resultado.texto, resultado.texto.contains("no tiene fabricantes registrados", true) || resultado.texto.contains("no hay marcas verificadas", true))
    }
}
