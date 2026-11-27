package com.example.chatbot

import com.example.chatbot.dominio.ProductoCatalogo
import com.example.chatbot.pln.RestriccionPresupuesto
import com.example.chatbot.pln.ExtractorEntidades
import com.example.chatbot.pln.OperadorComparacion
import com.example.chatbot.pln.ProcesadorTexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegresionLenguajeFaseTresTest {
    private val extractor = ExtractorEntidades()

    @Test fun noMasDeEsUnMaximoInclusivo() {
        assertEquals(RestriccionPresupuesto(maximo = 900_000), extractor.extraer("No más de 900 mil").presupuesto)
    }

    @Test fun rangosConservanAmbosMontos() {
        val esperado = RestriccionPresupuesto(minimo = 800_000, maximo = 1_200_000)
        assertEquals(esperado, extractor.extraer("Entre 800 mil y 1,2 millones").presupuesto)
        assertEquals(RestriccionPresupuesto(minimo = 800_000, maximo = 1_500_000),
            extractor.extraer("Entre 800 mil y un millón y medio").presupuesto)
        assertEquals(RestriccionPresupuesto(minimo = 800_000, maximo = 1_500_000),
            extractor.extraer("Desde 800 mil hasta 1.500.000").presupuesto)
    }

    @Test fun comparacionesDePresupuestoConservanLimitesInclusivos() {
        val ejemplos = mapOf(
            "Hasta 900 mil" to RestriccionPresupuesto(maximo = 900_000),
            "Menos de 900 mil" to RestriccionPresupuesto(maximo = 900_000, maximoInclusivo = false),
            "Más de 900 mil" to RestriccionPresupuesto(minimo = 900_000, minimoInclusivo = false),
            "900 mil o menos" to RestriccionPresupuesto(maximo = 900_000),
            "900 mil o más" to RestriccionPresupuesto(minimo = 900_000)
        )
        ejemplos.forEach { (mensaje, esperado) -> assertEquals(mensaje, esperado, extractor.extraer(mensaje).presupuesto) }
    }

    @Test fun interpretaDineroSinConfundirValoresTecnicos() {
        val ejemplos = mapOf("Un millón doscientos mil" to 1_200_000L,
            "Medio millón" to 500_000L, "900k" to 900_000L,
            "$1.200.000" to 1_200_000L, "1,25 millones" to 1_250_000L)
        ejemplos.forEach { (mensaje, esperado) -> assertEquals(mensaje, esperado, extractor.extraer(mensaje).presupuesto?.maximo) }
        assertNull(extractor.extraer("Necesito 16 GB de RAM y batería de 5000 mAh").presupuesto)
    }

    @Test fun respetaMarcaRechazadaAlSolicitarOtra() {
        val productos = listOf(
            ProductoCatalogo(1, "Galaxy", "Celulares", "", 500_000, "", "Samsung"),
            ProductoCatalogo(2, "Moto", "Celulares", "", 500_000, "", "Motorola")
        )
        val resultado = extractor.extraer("No quiero Samsung, prefiero Motorola", productos)
        assertEquals("Motorola", resultado.marca)
        assertEquals(setOf("Samsung"), resultado.marcasExcluidas)
        assertEquals(setOf("Motorola"), resultado.marcasSolicitadas)
        assertEquals(setOf("Samsung"), extractor.extraer("Cualquier marca menos Samsung", productos).marcasExcluidas)
        assertTrue(extractor.extraer("Ya no me importa la marca", productos).limpiarFiltroMarca)
    }

    @Test fun preguntasDeCaracteristicasNoSeConviertenEnPreferencias() {
        val entidades = extractor.extraer("¿Tiene NFC?")
        assertTrue(entidades.caracteristicas.contains("nfc"))
        assertFalse(entidades.prioridades.contains("nfc"))
    }

    @Test fun conservaPluralComunYConfirmacionAmbigua() {
        assertEquals("computador", ProcesadorTexto.procesar("computadores").canonico)
        assertEquals("vale", ProcesadorTexto.procesar("Vale").canonico)
    }

    @Test fun distingueRequisitosYAlcanceDeNegaciones() {
        assertTrue(extractor.extraer("Quiero NFC").prioridades.contains("nfc"))
        assertTrue(extractor.extraer("Necesito que tenga NFC obligatoriamente").caracteristicasRequeridas.contains("nfc"))
        assertTrue(extractor.extraer("No necesito NFC").prioridadesEliminadas.contains("nfc"))
        assertTrue(extractor.extraer("No quiero un equipo con NFC").caracteristicasExcluidas.contains("nfc"))
        val mixto = extractor.extraer("Quiero NFC, pero no me importa la cámara")
        assertTrue(mixto.prioridades.contains("nfc"))
        assertTrue(mixto.prioridadesEliminadas.contains("camara"))
        assertTrue(extractor.extraer("¿Qué es NFC?").caracteristicasExplicacion.contains("nfc"))
        assertTrue(extractor.extraer("Quiero NFC").caracteristicas.isEmpty())
    }

    @Test fun extraeRequisitosTecnicosConUnidadesYOperadores() {
        val ram = extractor.extraer("Necesito al menos 16 GB de RAM").restriccionesTecnicas.single()
        assertEquals("ram", ram.caracteristica)
        assertEquals("16", ram.valor.toPlainString())
        assertEquals("GB", ram.unidad)
        assertEquals(OperadorComparacion.GREATER_OR_EQUAL, ram.operador)
        val bateria = extractor.extraer("Con batería superior a 5000 mAh").restriccionesTecnicas.single()
        assertEquals("bateria", bateria.caracteristica)
        assertEquals(OperadorComparacion.GREATER_THAN, bateria.operador)
        assertTrue(extractor.extraer("Debe tener 5G").restriccionesTecnicas.isEmpty())
    }

    @Test fun nombresParcialesDevuelvenCandidatosSinElegirUnoAmbiguo() {
        val productos = listOf(
            ProductoCatalogo(1, "Nova Power 128 GB", "Celulares", "", 600_000, ""),
            ProductoCatalogo(2, "Nova Foto 256 GB", "Celulares", "", 900_000, "")
        )
        val ambiguos = extractor.extraer("¿Cuánto cuesta el Nova?", productos)
        assertNull(ambiguos.productoMencionado)
        assertEquals(productos, ambiguos.productosMencionados)
        assertEquals(productos[0], extractor.extraer("¿Cuánto cuesta el Power?", productos).productoMencionado)
    }

    @Test fun preguntaPorElMasBaratoNoBuscaEspecificacionEconomica() {
        val pregunta = extractor.extraer("¿Cuál es el más barato?")
        assertTrue(pregunta.caracteristicas.isEmpty())
        assertTrue(pregunta.caracteristicasConsultadas.isEmpty())
        assertTrue(extractor.extraer("Quiero algo económico").prioridades.contains("economico"))
    }
}
