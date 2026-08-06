package br.edu.ifpb.sniffer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Azul = Color(0xFF0D47A1)
private val AzulClaro = Color(0xFF90CAF9)

private val EsquemaClaro = lightColorScheme(primary = Azul, secondary = Azul)
private val EsquemaEscuro = darkColorScheme(primary = AzulClaro, secondary = AzulClaro)

@Composable
fun SnifferTheme(escuro: Boolean = isSystemInDarkTheme(), conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (escuro) EsquemaEscuro else EsquemaClaro,
        content = conteudo
    )
}
