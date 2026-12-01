package com.example.chatbotdowngrade.pln

/** Separa peticiones explícitas, conservando juntas enumeraciones, rangos y preferencias. */
class SegmentadorMensajes {
    fun segmentar(mensaje: String): List<String> = mensaje.split(
        Regex(",\\s*(?=¿)|\\s+y\\s+(?=(?:quisiera saber|quiero saber|tambien|dime|cu[aá]nt[oa]s?|aceptan|tienen)\\b)", RegexOption.IGNORE_CASE)
    ).map(String::trim).filter(String::isNotEmpty)
}
