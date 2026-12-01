package com.example.chatbotdowngrade.interfaz.tema

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val EsquemaColoresClaro = lightColorScheme(
    primary = AzulTecnologia,
    secondary = VerdeAzuladoTecnologia,
    tertiary = AzulOscuroTecnologia,
    background = FondoTecnologia,
    surface = androidx.compose.ui.graphics.Color.White,
    surfaceVariant = SuperficieAlternaTecnologia,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    onSecondary = androidx.compose.ui.graphics.Color.White,
    onBackground = AzulOscuroTecnologia,
    onSurface = AzulOscuroTecnologia
)

@Composable
fun TemaChatBot(
    contenido: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = EsquemaColoresClaro,
        typography = TipografiaChatBot,
        content = contenido
    )
}
