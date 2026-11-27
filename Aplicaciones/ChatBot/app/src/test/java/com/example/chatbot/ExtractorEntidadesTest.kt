package com.example.chatbot

import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.RestriccionPresupuesto
import com.example.chatbot.pln.ExtractorEntidades
import com.example.chatbot.pln.ReferenciaProducto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractorEntidadesTest {
    private val extractor = ExtractorEntidades()
    private val productos = listOf(
        ProductoCatalogo(1, "Nova Power 256 GB", "Celulares", "Batería de 6000 mAh.", 899900, "bateria, autonomia"),
        ProductoCatalogo(2, "Portátil Estudio 14", "Computadores", "SSD y memoria para estudio.", 1899000, "estudio, trabajo")
    )

    @Test
    fun interpretaFormatosColombianosDePresupuesto() {
        assertEquals(1_200_000L, extractor.extraer("Tengo un presupuesto de $1.200.000").presupuesto?.maximo)
        assertEquals(900_000L, extractor.extraer("Menos de 900 mil pesos").presupuesto?.maximo)
        assertEquals(1_000_000L, extractor.extraer("Hasta un millón de pesos").presupuesto?.maximo)
        assertEquals(4_000_000L, extractor.extraer("Tengo 4 millones").presupuesto?.maximo)
        assertEquals(1_200_000L, extractor.extraer("1,2 millones").presupuesto?.maximo)
    }

    @Test
    fun extraeRangosDePresupuestoYCorreccionesDeCategoria() {
        val presupuesto = extractor.extraer("Entre 800 mil y un millón").presupuesto
        assertEquals(800_000L, presupuesto?.minimo)
        assertEquals(1_000_000L, presupuesto?.maximo)
        assertEquals("Computadores", extractor.extraer("No busco celular, necesito un portátil").categoria)
    }

    @Test
    fun extraePreferenciasYRespetaNegaciones() {
        assertTrue(extractor.extraer("Que tenga buena cámara y batería").prioridades.containsAll(setOf("camara", "bateria")))
        val correccion = extractor.extraer("No necesito batería, prefiero rendimiento")
        assertTrue(correccion.prioridadesEliminadas.contains("bateria"))
        assertTrue(correccion.prioridades.contains("rendimiento"))
    }

    @Test
    fun distingueCategoriasRechazadasDeLaSolicitada() {
        val rechazado = extractor.extraer("No quiero un celular")
        assertNull(rechazado.categoria)
        assertTrue(rechazado.categoriasNegadas.contains("Celulares"))

        val correccion = extractor.extraer("No busco celular, necesito un portátil")
        assertEquals("Computadores", correccion.categoria)
        assertTrue(correccion.categoriasNegadas.contains("Celulares"))
    }

    @Test
    fun resuelveSoloProductosYReferenciasDelCatalogo() {
        assertEquals(productos[0], extractor.extraer("¿Cuánto cuesta Nova Power?", productos).productoMencionado)
        assertEquals(ReferenciaProducto.SECOND, extractor.extraer("¿Y el segundo cuánto cuesta?").referenciaProducto)
        assertNull(extractor.extraer("Busco un Samsung Galaxy", productos).productoMencionado)
    }

    @Test
    fun interpretaPresupuestosEscritosYDecimalesSinConfundirEspecificaciones() {
        assertEquals(1_200_000L, extractor.extraer("un millón doscientos mil").presupuesto?.maximo)
        assertEquals(1_500_000L, extractor.extraer("un millón y medio").presupuesto?.maximo)
        assertEquals(2_500_000L, extractor.extraer("2 millones quinientos mil").presupuesto?.maximo)
        assertEquals(1_200_000L, extractor.extraer("Tengo 1,2 millones").presupuesto?.maximo)
        assertNull(extractor.extraer("8 GB de RAM y 256 GB de almacenamiento").presupuesto)
    }

    @Test
    fun conservaLimitesInclusivosYExclusivosDelPresupuesto() {
        val mayor = extractor.extraer("más de 900 mil").presupuesto
        assertEquals(RestriccionPresupuesto(minimo = 900_000L, minimoInclusivo = false), mayor)
        assertFalse(mayor!!.contiene(900_000L))
        assertTrue(mayor.contiene(900_001L))

        val limiteInferior = extractor.extraer("al menos 900 mil").presupuesto
        assertTrue(limiteInferior!!.contiene(900_000L))
        val limiteSuperior = extractor.extraer("menos de 900 mil").presupuesto
        assertFalse(limiteSuperior!!.contiene(900_000L))
        assertTrue(limiteSuperior.contiene(899_999L))
        assertEquals(true, extractor.extraer("hasta 900 mil").presupuesto?.maximoInclusivo)
    }

    @Test
    fun extraeMarcasConocidasYReferenciasRelativas() {
        val verificados = productos.first().copy(marca = "Nova")
        val conocidoNoDisponible = extractor.extraer("Busco un Samsung", productos)
        assertEquals("samsung", conocidoNoDisponible.marca)
        assertTrue(conocidoNoDisponible.marcaSolicitadaNoDisponible)

        val disponible = extractor.extraer("Busco Nova", listOf(verificados))
        assertEquals("Nova", disponible.marca)
        assertFalse(disponible.marcaSolicitadaNoDisponible)

        assertNull(extractor.extraer("Busco Zorblax", productos).marca)
        assertEquals(ReferenciaProducto.NEXT, extractor.extraer("muéstrame el siguiente").referenciaProducto)
    }
}
