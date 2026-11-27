package com.example.chatbot

import com.example.chatbot.pln.ProcesadorTexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcesadorTextoTest {
    @Test
    fun normalizaAcentosMayusculasYPuntuacion() {
        assertEquals("hola como estas", ProcesadorTexto.procesar("¡HOLA, cómo estás?").canonico)
    }

    @Test
    fun relacionaPalabrasEquivalentesYErroresSimples() {
        assertEquals("necesito un celular", ProcesadorTexto.procesar("Necesito un móvil").canonico)
        assertEquals("buena camara", ProcesadorTexto.procesar("buena camra").canonico)
        assertEquals("rendimiento y productividad", ProcesadorTexto.procesar("eficiencia y productividad").canonico)
        assertTrue(ProcesadorTexto.similitud("smartphone con cámara", "celular para fotos") > 0.8)
    }

    @Test
    fun conservaNegacionesYMontosDuranteNormalizacion() {
        val mensaje = ProcesadorTexto.procesar("No quiero pagar $1.200.000")
        assertTrue(mensaje.tokens.contains("no"))
        assertTrue(mensaje.tokens.contains("1"))
        assertTrue(mensaje.tokens.contains("200"))
        assertTrue(mensaje.tokens.contains("000"))
    }

    @Test
    fun normalizaSingularPluralYCategoriasEquivalentes() {
        assertEquals("busco celular", ProcesadorTexto.procesar("Busco teléfonos").canonico)
        assertEquals("necesito computador", ProcesadorTexto.procesar("Necesito computadoras").canonico)
        assertEquals("quiero computador", ProcesadorTexto.procesar("Quiero portátiles").canonico)
        assertEquals("reviso accesorio y audifono", ProcesadorTexto.procesar("Reviso accesorios y audífonos").canonico)
    }

    @Test
    fun respetaNombresDesconocidosYProtegidosYSimilitudSimetrica() {
        assertEquals("samsnug", ProcesadorTexto.procesar("Samsnug", setOf("Samsnug")).canonico)
        assertEquals("qzxvorn", ProcesadorTexto.procesar("qzxvorn").canonico)
        val izquierda = ProcesadorTexto.similitud("no quiero celular con cámara", "quiero celular sin cámara")
        val derecha = ProcesadorTexto.similitud("quiero celular sin cámara", "no quiero celular con cámara")
        assertEquals(izquierda, derecha, 0.000001)
        assertTrue(izquierda > ProcesadorTexto.similitud("quiero celular con cámara", "quiero celular sin batería"))
    }
}
