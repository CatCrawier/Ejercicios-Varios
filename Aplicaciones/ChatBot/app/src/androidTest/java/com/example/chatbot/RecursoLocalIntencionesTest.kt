package com.example.chatbot

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.chatbot.pln.TipoIntencion
import com.example.chatbot.pln.ClasificadorEstadisticoIntenciones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecursoLocalIntencionesTest {
    @Test fun datosDeEntrenamientoSeCarganSinRed() {
        assertTrue(ClasificadorEstadisticoIntenciones.ENTRENAMIENTO_PREDETERMINADO.isNotEmpty())
        val clasificador = ClasificadorEstadisticoIntenciones()
        assertEquals(TipoIntencion.GREETING, clasificador.clasificar("hola buenos dias").intencion)
        assertEquals(TipoIntencion.UNKNOWN, clasificador.clasificar("qzxvorn").intencion)
    }
}
