package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.GestorDialogo
import com.example.chatbot.conversacion.PreguntaPendiente
import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.dominio.IntercambioConversacion
import com.example.chatbot.dominio.EntradaConocimiento
import com.example.chatbot.pln.TipoIntencion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestorDialogoTest {
    private val gestor = GestorDialogo()
    private val productos = listOf(
        ProductoCatalogo(1, "Nova Esencial 128 GB", "Celulares", "6 GB de RAM y 128 GB de almacenamiento. Opción equilibrada para redes y fotos casuales.", 599900, "equilibrado, balanceado, redes"),
        ProductoCatalogo(2, "Nova Balance 256 GB", "Celulares", "8 GB de RAM y 256 GB de almacenamiento. Pensado para multitarea y uso diario.", 799900, "equilibrado, balanceado, multitarea, rendimiento"),
        ProductoCatalogo(3, "Nova Foto 256 GB", "Celulares", "8 GB de RAM, 256 GB de almacenamiento y cámara principal de 50 MP.", 949900, "camara, fotos, fotografia, almacenamiento"),
        ProductoCatalogo(4, "Nova Power 256 GB", "Celulares", "8 GB de RAM, 256 GB de almacenamiento y batería de 6000 mAh.", 899900, "bateria, autonomia, equilibrado"),
        ProductoCatalogo(5, "Portátil Estudio 14", "Computadores", "Intel Core i3, 8 GB de RAM y SSD de 512 GB para estudio y tareas de oficina.", 1899000, "estudio, trabajo, oficina, equilibrado"),
        ProductoCatalogo(6, "Portátil Trabajo 15", "Computadores", "Intel Core i5, 16 GB de RAM y SSD de 512 GB para multitarea y trabajo.", 2499000, "trabajo, rendimiento, multitarea, equilibrado"),
        ProductoCatalogo(7, "Portátil Gamer 15", "Computadores", "Intel Core i5, 16 GB de RAM, SSD de 512 GB y gráficos dedicados para juegos.", 3499000, "juegos, gaming, videojuegos, rendimiento")
    )
    private val conocimiento = listOf(
        EntradaConocimiento("Garantía", "¿Cómo funciona la garantía?", "Conserva la factura y revisa las condiciones del fabricante.", "garantía, factura, cambio"),
        EntradaConocimiento("Pagos y envíos", "¿Cómo puedo pagar y recibir mi compra?", "Confirma medios de pago, cobertura y tiempo con la tienda.", "pago, transferencia, envío, entrega"),
        EntradaConocimiento("Soporte técnico", "Necesito ayuda con un equipo", "Cuéntame el modelo y la falla; no compartas contraseñas.", "soporte, error, no prende")
    )

    @Test
    fun conservaCategoriaPresupuestoYPreferenciaEntreTurnos() {
        var resultado = gestor.responder("Hola, busco un celular", ContextoChat(), productos, conocimiento, "Celulares")
        assertEquals(TipoIntencion.PRODUCT_SEARCH, resultado.intencion)
        assertEquals("Celulares", resultado.contexto.categoria)
        assertEquals(PreguntaPendiente.ASK_BUDGET, resultado.contexto.preguntaPendiente)

        resultado = gestor.responder("Unos 900 mil", resultado.contexto, productos, conocimiento)
        assertEquals(900_000L, resultado.contexto.presupuesto?.maximo)
        assertTrue(resultado.texto.contains("Nova Power"))

        resultado = gestor.responder("Que tenga buena batería", resultado.contexto, productos, conocimiento)
        assertTrue(resultado.contexto.prioridades.contains("bateria"))
        assertTrue(resultado.texto.contains("Nova Power"))
        assertFalse(resultado.texto.contains("Nova Foto"))
    }

    @Test
    fun resuelvePrecioDelSegundoSinInventarEspecificaciones() {
        var resultado = gestor.responder("Muestra celulares", ContextoChat(), productos, conocimiento)
        resultado = gestor.responder("¿Y el segundo cuánto cuesta?", resultado.contexto, productos, conocimiento)
        assertTrue(resultado.texto.contains("Nova Balance"))
        assertTrue(resultado.texto.contains("$799.900 COP"))

        resultado = gestor.responder("¿Nova Balance tiene resistencia al agua?", resultado.contexto, productos, conocimiento)
        val respuestaCaracteristica = resultado.texto.lowercase()
        assertTrue(respuestaCaracteristica, respuestaCaracteristica.contains("no puedo confirmar") || respuestaCaracteristica.contains("no especifica"))
        assertFalse(resultado.texto.contains("sí, tiene"))
    }

    @Test
    fun respondeAgradecimientosYConsultaGarantia() {
        val agradecimiento = gestor.responder("Ok, gracias", ContextoChat(), productos, conocimiento)
        assertEquals(TipoIntencion.THANKS, agradecimiento.intencion)
        assertTrue(agradecimiento.texto.isNotBlank())
        assertFalse(agradecimiento.texto.contains("No encontré una respuesta segura"))

        val garantia = gestor.responder("¿Cómo funciona la garantía?", ContextoChat(), productos, conocimiento)
        assertEquals("Garantía", garantia.categoria)
        assertTrue(garantia.texto.contains("factura"))

        val envio = gestor.responder("¿Cuándo llega el envío?", ContextoChat(), productos, conocimiento)
        assertEquals("Pagos y envíos", envio.categoria)
        assertTrue(envio.texto.contains("cobertura") || envio.texto.contains("tiempo"))
    }

    @Test
    fun admiteSeleccionEconomicaComparacionYDetalles() {
        var resultado = gestor.responder("Muestra celulares", ContextoChat(), productos, conocimiento)
        val masEconomico = gestor.responder("¿Cuál es el más barato?", resultado.contexto, productos, conocimiento)
        assertTrue(masEconomico.texto.contains("Nova Esencial"))
        assertTrue(masEconomico.texto.contains("$599.900 COP"))

        val comparado = gestor.responder("Compara Nova Balance y Nova Power", ContextoChat(), productos, conocimiento)
        assertEquals(TipoIntencion.PRODUCT_COMPARISON, comparado.intencion)
        assertTrue(comparado.texto.contains("Nova Balance"))
        assertTrue(comparado.texto.contains("Nova Power"))

        resultado = gestor.responder("Busco un celular con buena batería", ContextoChat(), productos, conocimiento)
        assertEquals(PreguntaPendiente.OFFER_DETAILS, resultado.contexto.preguntaPendiente)
        val detalles = gestor.responder("Sí", resultado.contexto, productos, conocimiento)
        assertTrue(detalles.texto.contains("6000 mAh"))
    }

    @Test
    fun recomiendaProductosQueCumplenPresupuestoYPrioridades() {
        val resultado = gestor.responder(
            "tengo 4 millones de pesos y busco lo mejor en eficiencia y productividad",
            ContextoChat(),
            productos,
            conocimiento,
            categoriaSeleccionada = "Computadores"
        )

        assertTrue(resultado.texto, resultado.texto.contains("Portátil Trabajo 15"))
        assertTrue(resultado.texto.contains("$2.499.000 COP"))
        assertFalse(resultado.texto.contains("Portátil Estudio 14"))
        assertFalse(resultado.texto.contains("Portátil Gamer 15"))
        assertEquals("Computadores", resultado.contexto.categoria)
        assertEquals(4_000_000L, resultado.contexto.presupuesto?.maximo)
        assertEquals("Portátil Trabajo 15", resultado.contexto.productoSeleccionado?.nombre)
    }

    @Test
    fun preguntaAnteReferenciasAmbiguas() {
        val lista = gestor.responder("Muestra celulares", ContextoChat(), productos, conocimiento)
        val precio = gestor.responder("¿Cuánto cuesta?", lista.contexto, productos, conocimiento)
        val aclaracionPrecio = precio.texto.lowercase()
        assertTrue(aclaracionPrecio, aclaracionPrecio.contains("hay más de una opción") || aclaracionPrecio.contains("dime el nombre"))
        assertFalse(precio.texto.contains("Nova Esencial cuesta"))
    }

    @Test
    fun recalcularConversacionNoConservaPresupuestoEliminadoNiMezclaOtra() {
        val reconstruido = gestor.reconstruirContexto(
            listOf(IntercambioConversacion("Ahora busco un computador", "¿Cuál es tu presupuesto?", "Computadores")),
            productos,
            conocimiento,
            conversacionId = "edited-chat"
        )
        assertEquals("edited-chat", reconstruido.conversacionId)
        assertEquals("Computadores", reconstruido.categoria)
        assertEquals(null, reconstruido.presupuesto)
        val otro = gestor.responder("Busco un celular", ContextoChat(conversacionId = "separate"), productos, conocimiento, "Celulares")
        assertEquals("separate", otro.contexto.conversacionId)
        assertEquals(null, otro.contexto.presupuesto)
    }

    @Test
    fun ordenaCoincidenciasParcialesYActualizaPresupuesto() {
        var resultado = gestor.responder(
            "Busco celular hasta un millón con buena cámara y batería",
            ContextoChat(),
            productos,
            conocimiento,
            categoriaSeleccionada = "Celulares"
        )
        assertTrue(resultado.texto.contains("Nova Foto"))
        assertTrue(resultado.texto.contains("Nova Power"))
        assertEquals(setOf("camara", "bateria"), resultado.contexto.prioridades)

        resultado = gestor.responder("Mejor hasta 1.200.000", resultado.contexto, productos, conocimiento)
        assertEquals(1_200_000L, resultado.contexto.presupuesto?.maximo)
        assertTrue(resultado.texto.contains("Nova Foto"))
    }

    @Test
    fun informaMarcasNoVerificadasYPreguntaAnteReferenciaAmbigua() {
        val marca = gestor.responder("Busco un Samsung", ContextoChat(), productos, conocimiento, "Celulares")
        val respuestaMarca = marca.texto.lowercase()
        assertTrue(respuestaMarca, respuestaMarca.contains("no puedo verificar") || respuestaMarca.contains("no tiene fabricantes registrados") || respuestaMarca.contains("no hay marcas verificadas"))

        val ambiguos = gestor.responder("¿Cuánto cuesta el segundo?", ContextoChat(), productos, conocimiento)
        val respuestaAmbigua = ambiguos.texto.lowercase()
        assertTrue(respuestaAmbigua, respuestaAmbigua.contains("¿de cuál producto") || respuestaAmbigua.contains("dime el nombre"))
        assertFalse(ambiguos.texto.contains("Nova Balance cuesta"))
    }

    @Test
    fun pideAclaracionConcretaAnteIntencionAmbigua() {
        val resultado = gestor.responder("¿Cuánto cuesta y qué características tiene?", ContextoChat(), productos, conocimiento)
        assertTrue(resultado.texto, resultado.texto.lowercase().contains("¿quieres consultar"))
        assertTrue(resultado.contexto.preguntaPendiente == PreguntaPendiente.ASK_PRODUCT)
    }

    @Test
    fun noRecomiendaCategoriaRechazadaYBuscaAlternativa() {
        val rechazado = gestor.responder("No quiero un celular", ContextoChat(), productos, conocimiento, "Celulares")
        assertEquals(null, rechazado.contexto.categoria)
        assertFalse(rechazado.texto.contains("Nova Esencial"))

        val catalogoAmpliado = productos + ProductoCatalogo(
            8, "Nova Compacto 128 GB", "Celulares", "4 GB de RAM y 128 GB de almacenamiento para uso diario.",
            4_500_000, "compacto, uso diario"
        )
        val inicial = gestor.responder("Muestra celulares", ContextoChat(), catalogoAmpliado, conocimiento, "Celulares")
        val alternativa = gestor.responder("Muéstrame otro", inicial.contexto, catalogoAmpliado, conocimiento)
        assertTrue(alternativa.texto, alternativa.texto.contains("Nova Compacto"))
    }
}
