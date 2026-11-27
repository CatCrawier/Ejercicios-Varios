package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorContexto
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.conversacion.EstadoCaracteristica
import com.example.chatbot.conversacion.VerificadorCaracteristicasProducto
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.RestriccionPresupuesto
import com.example.chatbot.pln.ExtractorEntidades
import com.example.chatbot.pln.TipoIntencion
import com.example.chatbot.pln.OperadorComparacion
import org.junit.Assert.*
import org.junit.Test

class RegresionFaseCuatroTest {
    private val extractor = ExtractorEntidades()
    private val gestor = GestorDialogo()
    private val productos = listOf(
        ProductoCatalogo(1, "Alba", "Celulares", "Sin NFC. 8 GB de RAM. Wi-Fi.", 600_000, "", "Samsung"),
        ProductoCatalogo(2, "Brisa", "Celulares", "Con NFC. 16 GB de RAM. Bluetooth.", 800_000, "", "Motorola")
    )

    @Test fun minimoMonetarioEsInclusivo() {
        assertEquals(RestriccionPresupuesto(minimo = 500_000), extractor.extraer("No menos de 500 mil").presupuesto)
    }

    @Test fun preguntasNoAgreganRestricciones() {
        val contexto = ContextoChat(presupuesto = RestriccionPresupuesto(maximo = 1_000_000))
        val entidades = extractor.extraer("¿Tiene 16 GB de RAM?")
        val resultado = GestorContexto().aplicarMensajeUsuario(contexto, "¿Tiene 16 GB de RAM?", TipoIntencion.PRODUCT_DETAILS, entidades)
        assertTrue(resultado.restriccionesTecnicas.isEmpty())
        val precio = extractor.extraer("¿Cuesta menos de 900 mil?")
        assertEquals(contexto.presupuesto, GestorContexto().aplicarMensajeUsuario(contexto, "¿Cuesta menos de 900 mil?", TipoIntencion.PRODUCT_PRICE, precio).presupuesto)
    }

    @Test fun negacionNoSeExtiendeASolicitudPositiva() {
        val entidades = extractor.extraer("Quiero un celular sin NFC y con buena batería")
        assertTrue(entidades.caracteristicasExcluidas.contains("nfc"))
        assertFalse(entidades.caracteristicasExcluidas.contains("bateria"))
        assertTrue(entidades.prioridades.contains("bateria"))
    }

    @Test fun correccionPosteriorDeMarcaEliminaExclusion() {
        val gestorContexto = GestorContexto()
        val primero = extractor.extraer("No quiero Samsung, prefiero Motorola", productos)
        val inicial = gestorContexto.aplicarMensajeUsuario(ContextoChat(), "", TipoIntencion.PRODUCT_SEARCH, primero)
        val segundo = extractor.extraer("Mejor Samsung", productos)
        val corregido = gestorContexto.aplicarMensajeUsuario(inicial, "", TipoIntencion.PRODUCT_SEARCH, segundo)
        assertTrue(corregido.marcasSolicitadas.any { it.equals("Samsung", true) })
        assertFalse(corregido.marcasExcluidas.any { it.equals("Samsung", true) })
    }

    @Test fun eliminarCaracteristicaEliminaSuRestriccionNumerica() {
        val gestorContexto = GestorContexto()
        val primero = extractor.extraer("Necesito mínimo 16 GB de RAM")
        val inicial = gestorContexto.aplicarMensajeUsuario(ContextoChat(), "", TipoIntencion.PRODUCT_FILTER, primero)
        assertTrue(inicial.restriccionesTecnicas.any { it.caracteristica == "ram" })
        val segundo = extractor.extraer("No necesito RAM")
        val corregido = gestorContexto.aplicarMensajeUsuario(inicial, "", TipoIntencion.PRODUCT_FILTER, segundo)
        assertTrue(corregido.restriccionesTecnicas.none { it.caracteristica == "ram" })
    }

    @Test fun wifiNoDemuestraBluetooth() {
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, VerificadorCaracteristicasProducto().comprobar(productos[0], "bluetooth").estado)
        val resultado = gestor.responder("¿Alba tiene Bluetooth?", ContextoChat(), productos, emptyList())
        assertTrue(resultado.texto, resultado.texto.contains("Bluetooth", true) && !resultado.texto.contains("indica: Sin NFC"))
    }

    @Test fun interrupcionSocialConservaPreguntaPendiente() {
        val lista = gestor.responder("Muestra celulares", ContextoChat(), productos, emptyList())
        val pregunta = gestor.responder("¿Tiene NFC?", lista.contexto, productos, emptyList())
        val agradecimiento = gestor.responder("Gracias", pregunta.contexto, productos, emptyList())
        val respuesta = gestor.responder("El segundo", agradecimiento.contexto, productos, emptyList())
        assertTrue(respuesta.texto, respuesta.texto.contains("NFC", true))
        assertTrue(respuesta.texto, respuesta.texto.contains("Brisa", true))
    }

    @Test fun preguntaNumericaRespondeConValorRegistrado() {
        val respuesta = gestor.responder("¿Alba tiene 16 GB de RAM?", ContextoChat(), productos, emptyList())
        assertTrue(respuesta.texto, respuesta.texto.contains("No", true) && respuesta.texto.contains("8 GB", true))
        assertTrue(respuesta.contexto.restriccionesTecnicas.isEmpty())
    }

    @Test fun rangoTecnicoContieneAmbosLimites() {
        val restricciones = extractor.extraer("Necesito entre 8 y 16 GB de RAM").restriccionesTecnicas
        assertTrue(restricciones.toString(), restricciones.any { it.caracteristica == "ram" && it.valor.toInt() == 8 && it.operador == OperadorComparacion.GREATER_OR_EQUAL })
        assertTrue(restricciones.toString(), restricciones.any { it.caracteristica == "ram" && it.valor.toInt() == 16 && it.operador == OperadorComparacion.LESS_OR_EQUAL })
    }

    @Test fun terabytesDecimalesCoincidenConEspecificaciones() {
        val producto = ProductoCatalogo(4, "Disco", "Computadores", "1 TB de almacenamiento.", 900_000, "")
        val restriccion = extractor.extraer("Necesito 1 TB de almacenamiento").restriccionesTecnicas.single()
        assertEquals(EstadoCaracteristica.CONFIRMED, VerificadorCaracteristicasProducto().comprobar(producto, restriccion).estado)
    }

    @Test fun comparaPrimeroYSegundoSinPerderReferencias() {
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = productos)
        val resultado = gestor.responder("Compara el primero y el segundo", contexto, productos, emptyList())
        assertTrue(resultado.texto, resultado.texto.contains("Alba") && resultado.texto.contains("Brisa"))
    }

    @Test fun ordinalNoDisponibleNoSeleccionaProductoNoMostrado() {
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = productos)
        val resultado = gestor.responder("¿Cuánto cuesta el cuarto?", contexto, productos, emptyList())
        assertTrue(resultado.texto, resultado.texto.contains("dos", true) || resultado.texto.contains("2"))
        assertFalse(resultado.texto, resultado.texto.contains("600.000") || resultado.texto.contains("800.000"))
    }

    @Test fun compararPreciosNoReemplazaPresupuesto() {
        val contexto = ContextoChat(presupuesto = RestriccionPresupuesto(maximo = 1_000_000), productoSeleccionado = productos[0])
        val resultado = gestor.responder("¿Cuesta menos de 900 mil?", contexto, productos, emptyList())
        assertEquals(contexto.presupuesto, resultado.contexto.presupuesto)
        assertTrue(resultado.texto, resultado.texto.contains("sí", true) && resultado.texto.contains("600.000"))
    }

    @Test fun bateriaMaximaUsaCapacidadDocumentada() {
        val opciones = listOf(
            productos[0].copy(descripcion = "Batería de 4000 mAh."),
            productos[1].copy(descripcion = "Batería de 6000 mAh.")
        )
        val contexto = ContextoChat(categoria = "Celulares", productosMostrados = opciones)
        val respuesta = gestor.responder("¿Cuál tiene más batería?", contexto, opciones, emptyList())
        assertTrue(respuesta.texto, respuesta.texto.contains("Brisa") && respuesta.texto.contains("6000"))
        assertFalse(respuesta.texto, respuesta.texto.contains("mejor teléfono", true))
    }

    @Test fun recomendacionMuestraSoloOpcionElegida() {
        val opciones = listOf(
            productos[0].copy(descripcion = "Batería de 4000 mAh."),
            productos[1].copy(descripcion = "Batería de 6000 mAh.")
        )
        val resultado = gestor.responder("Recomiéndame la mejor opción de celular con buena batería", ContextoChat(), opciones, emptyList())
        assertEquals(resultado.texto, 1, resultado.contexto.productosMostrados.size)
        val siguiente = gestor.responder("El segundo", resultado.contexto, opciones, emptyList())
        assertFalse(siguiente.texto, siguiente.texto.contains("800.000") || siguiente.texto.contains("600.000"))
    }

    @Test fun presupuestoCorregidoUsaMontoMasReciente() {
        assertEquals(RestriccionPresupuesto(maximo = 1_000_000), extractor.extraer("Mi presupuesto inicial era de 900 mil, pero ahora es de un millón").presupuesto)
        assertEquals(RestriccionPresupuesto(maximo = 1_000_000), extractor.extraer("900 mil, aunque podría pagar hasta un millón").presupuesto)
    }

    @Test fun aclaracionDeCaracteristicaNoPreguntaPrecio() {
        for (semilla in 0..20) {
            val texto = com.example.chatbot.respuestas.GeneradorRespuestas().productoFaltante(null, semilla)
            assertFalse(texto, texto.contains("precio", true))
        }
    }

    @Test fun cargadorOpcionalNoConfirmaCargaRapida() {
        val producto = productos[0].copy(descripcion = "Compatible con cargadores de carga rápida.")
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, VerificadorCaracteristicasProducto().comprobar(producto, "carga_rapida").estado)
    }

    @Test fun variantesNoEspecificadasNoConfirmanRamInstalada() {
        val producto = productos[0].copy(descripcion = "Disponible en versiones de 8 y 16 GB de RAM.")
        val restriccion = extractor.extraer("¿Tiene 16 GB de RAM?").restriccionesConsultadas.single()
        assertEquals(EstadoCaracteristica.NOT_DOCUMENTED, VerificadorCaracteristicasProducto().comprobar(producto, restriccion).estado)
    }
}
