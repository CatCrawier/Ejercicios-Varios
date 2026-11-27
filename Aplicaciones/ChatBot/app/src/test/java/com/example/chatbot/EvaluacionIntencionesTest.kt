package com.example.chatbot

import com.example.chatbot.pln.EjemploIntencion
import com.example.chatbot.pln.CoincidenciaIntencion
import com.example.chatbot.pln.ReconocedorIntenciones
import com.example.chatbot.pln.TipoIntencion
import com.example.chatbot.pln.ReconocedorIntencionesHibrido
import com.example.chatbot.pln.ClasificadorEstadisticoIntenciones
import com.example.chatbot.pln.ProcesadorTexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Holdout phrases are distinct from the statistical training examples. */
class EvaluacionIntencionesTest {
    private val muestraReservada = listOf(
        EjemploIntencion(TipoIntencion.GREETING, "hola, buenas noches"),
        EjemploIntencion(TipoIntencion.GREETING, "hey buenos dias"),
        EjemploIntencion(TipoIntencion.FAREWELL, "bueno chao"),
        EjemploIntencion(TipoIntencion.FAREWELL, "adios nos vemos pronto"),
        EjemploIntencion(TipoIntencion.THANKS, "ok te agradezco"),
        EjemploIntencion(TipoIntencion.THANKS, "muchisimas gracias por todo"),
        EjemploIntencion(TipoIntencion.HELP, "necesito tu ayuda por favor"),
        EjemploIntencion(TipoIntencion.HELP, "explicame como me puedes ayudar"),
        EjemploIntencion(TipoIntencion.PRODUCT_SEARCH, "quiero un telefono nuevo"),
        EjemploIntencion(TipoIntencion.PRODUCT_SEARCH, "busco un computador para casa"),
        EjemploIntencion(TipoIntencion.PRODUCT_FILTER, "mi presupuesto es de 900 mil"),
        EjemploIntencion(TipoIntencion.PRODUCT_FILTER, "prefiero una buena bateria"),
        EjemploIntencion(TipoIntencion.PRODUCT_PRICE, "cuanto vale el equipo"),
        EjemploIntencion(TipoIntencion.PRODUCT_PRICE, "cual seria su precio"),
        EjemploIntencion(TipoIntencion.PRODUCT_DETAILS, "quiero conocer las especificaciones"),
        EjemploIntencion(TipoIntencion.PRODUCT_DETAILS, "ese equipo tiene NFC"),
        EjemploIntencion(TipoIntencion.PRODUCT_COMPARISON, "comparar los dos productos"),
        EjemploIntencion(TipoIntencion.PRODUCT_COMPARISON, "que diferencia existe entre ambos"),
        EjemploIntencion(TipoIntencion.PRODUCT_ALTERNATIVES, "tienen otra opcion mas barata"),
        EjemploIntencion(TipoIntencion.PRODUCT_ALTERNATIVES, "quisiera una alternativa diferente"),
        EjemploIntencion(TipoIntencion.WARRANTY_QUERY, "cual es la garantia"),
        EjemploIntencion(TipoIntencion.WARRANTY_QUERY, "como hago una devolucion"),
        EjemploIntencion(TipoIntencion.PAYMENT_QUERY, "aceptan pago con tarjeta"),
        EjemploIntencion(TipoIntencion.PAYMENT_QUERY, "puedo pagar a cuotas"),
        EjemploIntencion(TipoIntencion.SHIPPING_QUERY, "cuando llega el envio"),
        EjemploIntencion(TipoIntencion.SHIPPING_QUERY, "hacen entregas a domicilio"),
        EjemploIntencion(TipoIntencion.TECHNICAL_SUPPORT, "necesito soporte para una falla"),
        EjemploIntencion(TipoIntencion.TECHNICAL_SUPPORT, "mi computadora no prende"),
        EjemploIntencion(TipoIntencion.UNKNOWN, "que tiempo hara manana"),
        EjemploIntencion(TipoIntencion.UNKNOWN, "cuentame una receta de cocina"),
        EjemploIntencion(TipoIntencion.UNKNOWN, "cuantos habitantes tiene bogota"),
        EjemploIntencion(TipoIntencion.UNKNOWN, "escribe un poema de amor")
    )

    @Test fun comparaMetricasReservadasConReglasExistentes() {
        val reconocedor = ReconocedorIntenciones()
        val referenciaInicial = evaluar("reglas", { reconocedor.reconocer(it) })
        val estadistico = ClasificadorEstadisticoIntenciones()
        val candidato = evaluar("bayes", estadistico::clasificar)
        println(referenciaInicial)
        println(candidato)
        val hibrido = ReconocedorIntencionesHibrido()
        val evaluacionHibrida = evaluar("hibrido", hibrido::reconocer)
        println(evaluacionHibrida)
        assertEquals(muestraReservada.size, referenciaInicial.total)
        assertEquals(muestraReservada.size, candidato.total)
        assertTrue(evaluacionHibrida.exactitud > referenciaInicial.exactitud)
        assertEquals(0.0, evaluacionHibrida.tasaAceptacionFalsa, 0.0)
        assertTrue(candidato.exactitud in 0.0..1.0)
        assertEquals(TipoIntencion.UNKNOWN, estadistico.clasificar("qzxvorn").intencion)
    }

    @Test fun separaDatosDeValidacionEntrenamientoYEvaluacion() {
        val flujo = requireNotNull(javaClass.classLoader?.getResourceAsStream("validacion_intenciones.tsv"))
        val validacion = flujo.bufferedReader(Charsets.UTF_8).useLines { lineas ->
            lineas.filter { it.isNotBlank() && !it.startsWith("#") }.map { linea ->
                val campos = linea.split('\t', limit = 2)
                EjemploIntencion(TipoIntencion.valueOf(campos[0]), campos[1])
            }.toList()
        }
        fun normalizado(ejemplos: List<EjemploIntencion>) = ejemplos.map { ProcesadorTexto.normalizar(it.texto) }.toSet()
        val entrenamiento = normalizado(ClasificadorEstadisticoIntenciones.ENTRENAMIENTO_PREDETERMINADO)
        val textosValidacion = normalizado(validacion)
        val textosEvaluacion = normalizado(muestraReservada)
        assertTrue(entrenamiento.intersect(textosValidacion).isEmpty())
        assertTrue(entrenamiento.intersect(textosEvaluacion).isEmpty())
        assertTrue(textosValidacion.intersect(textosEvaluacion).isEmpty())
        val evaluacionReglas = evaluar("reglas-validacion", { ReconocedorIntenciones().reconocer(it) }, validacion)
        val evaluacionEstadistica = evaluar("bayes-validacion", ClasificadorEstadisticoIntenciones()::clasificar, validacion)
        val evaluacionHibrida = evaluar("hibrido-validacion", ReconocedorIntencionesHibrido()::reconocer, validacion)
        println(evaluacionReglas)
        println(evaluacionEstadistica)
        println(evaluacionHibrida)
        assertTrue(evaluacionHibrida.exactitud >= evaluacionReglas.exactitud)
        assertEquals(0.0, evaluacionHibrida.tasaAceptacionFalsa, 0.0)
    }

    private data class Evaluacion(
        val nombre: String, val total: Int, val exactitud: Double, val precisionMacro: Double,
        val coberturaMacro: Double, val macroF1: Double, val tasaAceptacionFalsa: Double,
        val tasaAclaracionInnecesaria: Double, val confusion: Map<Pair<TipoIntencion, TipoIntencion>, Int>
    )

    private fun evaluar(nombre: String, clasificar: (String) -> CoincidenciaIntencion, ejemplos: List<EjemploIntencion> = muestraReservada): Evaluacion {
        val predicciones = ejemplos.map { it.intencion to clasificar(it.texto) }
        val etiquetas = ejemplos.map { it.intencion }.distinct()
        fun fraccion(n: Int, d: Int) = if (d == 0) 0.0 else n.toDouble() / d
        val precisiones = etiquetas.map { etiqueta ->
            fraccion(predicciones.count { it.first == etiqueta && it.second.intencion == etiqueta }, predicciones.count { it.second.intencion == etiqueta })
        }
        val coberturas = etiquetas.map { etiqueta ->
            fraccion(predicciones.count { it.first == etiqueta && it.second.intencion == etiqueta }, predicciones.count { it.first == etiqueta })
        }
        val f1 = precisiones.zip(coberturas).map { (p, r) -> if (p + r == 0.0) 0.0 else 2 * p * r / (p + r) }
        val conocido = predicciones.filter { it.first != TipoIntencion.UNKNOWN }
        val desconocido = predicciones.filter { it.first == TipoIntencion.UNKNOWN }
        return Evaluacion(nombre, predicciones.size,
            fraccion(predicciones.count { it.first == it.second.intencion }, predicciones.size),
            precisiones.average(), coberturas.average(), f1.average(),
            fraccion(desconocido.count { it.second.intencion != TipoIntencion.UNKNOWN }, desconocido.size),
            fraccion(conocido.count { it.second.necesitaAclaracion }, conocido.size),
            predicciones.groupingBy { it.first to it.second.intencion }.eachCount())
    }
}
