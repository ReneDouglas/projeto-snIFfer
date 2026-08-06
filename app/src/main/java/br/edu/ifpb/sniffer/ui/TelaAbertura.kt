package br.edu.ifpb.sniffer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Verde da identidade visual da Rede Federal de Educacao Profissional.
 * Guia "Institutos Federais, a cara do Brasil": R50 G160 B65.
 */
val VerdeIF = Color(0xFF2F9E41)

/**
 * Tela de abertura, exibida enquanto o GeoJSON do campus e lido de assets.
 *
 * Nao e decoracao: o parser leva alguns quadros e, sem ela, o aluno via um fundo
 * vazio antes do mapa surgir do nada. O fundo repete o windowBackground do tema,
 * entao a transicao vinda do splash do sistema nao pisca.
 *
 * A marca escrita fica aqui, e nao no splash do sistema, porque la o simbolo e
 * recortado num circulo -- uma palavra nao sobrevive a esse recorte.
 */
@Composable
fun TelaAbertura(modifier: Modifier = Modifier) {
    val escuro = isSystemInDarkTheme()
    val fundo = if (escuro) Color(0xFF12181B) else Color(0xFFFAFAF7)
    val tinta = if (escuro) Color(0xFFECEFF1) else Color(0xFF263238)
    val suave = if (escuro) Color(0xFF8A9BA5) else Color(0xFF5F7480)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(fundo),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            MarcaSinal(cor = VerdeIF, modifier = Modifier.size(62.dp))

            Spacer(26.dp)

            // A enfase no "IF" vem do PESO, nao do tamanho: assim ele salta sem
            // quebrar a palavra em tres pedacos soltos.
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Light, color = tinta)) {
                        append("sn")
                    }
                    withStyle(SpanStyle(fontWeight = FontWeight.Black, color = VerdeIF)) {
                        append("IF")
                    }
                    withStyle(SpanStyle(fontWeight = FontWeight.Light, color = tinta)) {
                        append("fer")
                    }
                },
                fontSize = 46.sp,
                letterSpacing = (-1).sp,
            )

            Spacer(12.dp)

            Text(
                text = "Mapa de cobertura Wi-Fi",
                fontSize = 15.sp,
                color = suave,
            )

            Spacer(5.dp)

            Text(
                text = "IFPB · CAMPUS CAJAZEIRAS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                color = suave.copy(alpha = 0.72f),
            )
        }

        LinearProgressIndicator(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 64.dp)
                .width(120.dp)
                .height(3.dp),
            color = VerdeIF,
            trackColor = VerdeIF.copy(alpha = 0.16f),
        )
    }
}

/** Leque de ondas: o mesmo motivo do icone do app, para a marca ser uma so. */
@Composable
private fun MarcaSinal(cor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val origem = Offset(size.width / 2f, size.height * 0.88f)
        val traco = size.width * 0.105f

        drawCircle(color = cor, radius = traco * 0.82f, center = origem)

        listOf(0.30f, 0.55f, 0.80f).forEach { fracao ->
            val raio = size.width * fracao
            drawArc(
                color = cor,
                startAngle = 203f,
                sweepAngle = 134f,
                useCenter = false,
                topLeft = Offset(origem.x - raio, origem.y - raio),
                size = Size(raio * 2, raio * 2),
                style = Stroke(width = traco, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun Spacer(altura: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.layout.Spacer(Modifier.height(altura))
}
