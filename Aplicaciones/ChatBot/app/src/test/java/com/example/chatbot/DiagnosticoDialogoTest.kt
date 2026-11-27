package com.example.chatbot

import com.example.chatbot.conversacion.ContextoChat
import com.example.chatbot.conversacion.EvidenciaCaracteristica
import com.example.chatbot.conversacion.EstadoCaracteristica
import com.example.chatbot.conversacion.PreguntaPendiente
import com.example.chatbot.diagnostico.AccionDiagnostico
import com.example.chatbot.diagnostico.CategoriaDiagnostico
import com.example.chatbot.diagnostico.MotivoDiagnostico
import com.example.chatbot.diagnostico.DiagnosticoDialogo
import com.example.chatbot.diagnostico.TrazaDialogo
import com.example.chatbot.pln.EntidadesExtraidas
import com.example.chatbot.pln.CoincidenciaIntencion
import com.example.chatbot.pln.TipoIntencion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticoDialogoTest {
    @Test fun diagnosticosDesactivadosPorDefecto() {
        assertFalse(DiagnosticoDialogo().habilitado)
    }

    @Test fun registraSoloDatosEstructuralesAlActivarse() {
        var traza: TrazaDialogo? = null
        val diagnosticos = DiagnosticoDialogo { traza = it }
        val coincidencia = CoincidenciaIntencion(TipoIntencion.PRODUCT_DETAILS, 0.8, listOf("private input"), listOf(TipoIntencion.PRODUCT_PRICE))
        val entidades = EntidadesExtraidas(categoria = "private input", caracteristicasConsultadas = setOf("nfc"))
        val antes = ContextoChat(conversacionId = "private input", ultimaPregunta = "private input")
        val despues = antes.copy(categoria = "Celulares", preguntaPendiente = PreguntaPendiente.ASK_PRODUCT)
        val evidencia = listOf(EvidenciaCaracteristica("nfc", EstadoCaracteristica.NOT_DOCUMENTED, fragmento = "private input"))
        diagnosticos.registro(coincidencia, entidades, AccionDiagnostico.CLARIFY, evidencia, antes, despues,
            MotivoDiagnostico.MISSING_INFORMATION, 150L)

        val capturado = traza
        assertNotNull(capturado)
        assertEquals(TipoIntencion.PRODUCT_DETAILS, capturado!!.intencionPrincipal)
        assertEquals(listOf(TipoIntencion.PRODUCT_PRICE), capturado.intencionesSecundarias)
        assertEquals(AccionDiagnostico.CLARIFY, capturado.accion)
        assertEquals(listOf(EstadoCaracteristica.NOT_DOCUMENTED), capturado.estadosEvidencia)
        assertEquals(CategoriaDiagnostico.CELULARES, capturado.despues.categoria)
        assertEquals(PreguntaPendiente.ASK_PRODUCT, capturado.despues.preguntaPendiente)
        assertEquals(150L, capturado.duracionNanos)
        assertTrue(capturado.entidades.tieneCategoria)
        assertFalse(capturado.toString().contains("private input"))
    }
}
