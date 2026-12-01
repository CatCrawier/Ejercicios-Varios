package com.example.chatbotdowngrade.pln

/** Definiciones compartidas para reconocer y comprobar una característica. */
data class DefinicionCaracteristica(
    val id: String,
    val etiqueta: String,
    val terminosConsulta: List<String>,
    val terminosEvidencia: List<String>,
    val unidad: String? = null
)

object VocabularioCaracteristicas {
    private val indicadoresCaracteristicas = linkedMapOf(
            "camara" to listOf("camara", "buenas fotos", "tomar fotos", "fotografias"),
            "bateria" to listOf("bateria", "mah", "dure mucho", "larga duracion"),
            "rendimiento" to listOf("rendimiento", "rapido", "fluido", "eficiencia"),
            "productividad" to listOf("productividad", "productivo", "productiva", "trabajo", "estudio", "oficina", "multitarea"),
            "juegos" to listOf("juegos", "gaming", "videojuegos", "jugar"),
            "portabilidad" to listOf("liviano", "ligero", "facil de transportar", "portabilidad"),
            "almacenamiento" to listOf("almacenamiento", "espacio", "memoria interna"),
            "economico" to listOf("economico", "barato", "menor precio"),
            "ram" to listOf("ram", "memoria ram"),
            "peso" to listOf("peso", "pesa", "pesar"),
            "procesador" to listOf("procesador", "core i3", "core i5", "core i7"),
            "pantalla" to listOf("pantalla", "oled", "amoled", "resolucion"),
            "resistencia_agua" to listOf("resistencia al agua", "resistente al agua", "sumergible"),
            "nfc" to listOf("nfc"),
            "5g" to listOf("5g"),
            "carga_rapida" to listOf("carga rapida", "cargar rapido"),
            "carga_inalambrica" to listOf("carga inalambrica", "carga wireless"),
            "bluetooth" to listOf("bluetooth"),
            "wifi" to listOf("wifi", "wi fi"),
            "usb_c" to listOf("usb c"),
            "conectividad" to listOf("conectividad"),
            "compatibilidad" to listOf("compatible", "compatibilidad", "funciona con")
        )

    private val terminosCaracteristicas = mapOf(
            "camara" to listOf("camara", "fotos", "fotografia"),
            "bateria" to listOf("bateria", "mah", "autonomia"),
            "ram" to listOf("ram"),
            "almacenamiento" to listOf("almacenamiento", "gb internos", "ssd", "disco"),
            "procesador" to listOf("procesador", "core i3", "core i5", "core i7", "intel", "snapdragon"),
            "pantalla" to listOf("pantalla", "oled", "amoled", "resolucion", "pulgadas"),
            "resistencia_agua" to listOf("resistencia al agua", "resistente al agua", "sumergible", "ip67", "ip68"),
            "nfc" to listOf("nfc"),
            "5g" to listOf("5g"),
            "carga_rapida" to listOf("carga rapida", "cargar rapido"),
            "carga_inalambrica" to listOf("carga inalambrica", "carga wireless"),
            "bluetooth" to listOf("bluetooth"),
            "wifi" to listOf("wifi", "wi fi"),
            "usb_c" to listOf("usb c"),
            "conectividad" to listOf("conectividad"),
            "compatibilidad" to listOf("compatible", "compatibilidad"),
            "rendimiento" to listOf("rendimiento", "eficiencia", "multitarea", "graficos dedicados"),
            "productividad" to listOf("trabajo", "oficina", "estudio", "multitarea", "rendimiento"),
            "juegos" to listOf("juegos", "gaming", "videojuegos", "graficos dedicados"),
            "portabilidad" to listOf("compacto", "compacta", "liviano", "liviana", "ligero", "ligera")
        )

    private val etiquetasCaracteristicas = mapOf(
            "camara" to "cámara", "bateria" to "batería", "ram" to "memoria RAM",
            "almacenamiento" to "almacenamiento", "procesador" to "procesador", "pantalla" to "pantalla",
            "resistencia_agua" to "resistencia al agua", "nfc" to "NFC", "5g" to "5G",
            "carga_rapida" to "carga rápida", "carga_inalambrica" to "carga inalámbrica",
            "bluetooth" to "Bluetooth", "wifi" to "Wi-Fi", "usb_c" to "USB-C",
            "conectividad" to "conectividad", "compatibilidad" to "compatibilidad"
        )

    private val unidadesCuantitativas = mapOf("ram" to "GB", "almacenamiento" to "GB", "bateria" to "mAh", "pantalla" to "in", "peso" to "kg")

    val definiciones: Map<String, DefinicionCaracteristica> =
        (indicadoresCaracteristicas.keys + terminosCaracteristicas.keys + etiquetasCaracteristicas.keys + unidadesCuantitativas.keys).associateWith { id ->
            DefinicionCaracteristica(id, etiquetasCaracteristicas[id] ?: id.replace('_', ' '),
                indicadoresCaracteristicas[id].orEmpty(), terminosCaracteristicas[id].orEmpty(), unidadesCuantitativas[id])
        }

    val indicadores: Map<String, List<String>> = definiciones.mapValues { it.value.terminosConsulta }
    fun terminosEvidencia(id: String): List<String> = definiciones[id]?.terminosEvidencia.orEmpty()
    fun etiqueta(id: String): String = definiciones[id]?.etiqueta ?: id.replace('_', ' ')
    fun unidad(id: String): String? = definiciones[id]?.unidad
}
