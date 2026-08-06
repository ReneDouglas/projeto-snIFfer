package br.edu.ifpb.sniffer.mapa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.edu.ifpb.sniffer.coleta.Camada
import br.edu.ifpb.sniffer.dados.local.PontoMapa
import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import kotlin.math.floor

/** Onde o aluno esta agora, com o raio de incerteza do GPS. */
data class PosicaoAtual(
    val latitude: Double,
    val longitude: Double,
    val precisaoM: Float,
    val classificacao: Classificacao?,
    val classificacaoAlcancavel: Classificacao?
) {
    fun corrente(camada: Camada): Classificacao? =
        if (camada == Camada.ALCANCAVEL) classificacaoAlcancavel else classificacao
}

/** Estado de zoom e arraste, exposto para os botoes +/- e recentrar. */
class EstadoMapa {
    var zoom by mutableFloatStateOf(1f)
    var deslocamento by mutableStateOf(Offset.Zero)

    fun aproximar() { zoom = (zoom * 1.6f).coerceAtMost(ZOOM_MAX) }
    fun afastar() { zoom = (zoom / 1.6f).coerceAtLeast(ZOOM_MIN) }
    fun recentrar() { zoom = 1f; deslocamento = Offset.Zero }

    companion object {
        const val ZOOM_MIN = 0.6f
        const val ZOOM_MAX = 12f
    }
}

@Composable
fun rememberEstadoMapa(): EstadoMapa = remember { EstadoMapa() }

// Paleta calibrada pelo render do OpenStreetMap do campus.
private val FUNDO = Color(0xFFF2EFE9)
private val FUNDO_LIVRE = Color(0xFFFAFAF7)
private val GRADE = Color(0xFFDCDCD4)
private val TERRENO_CAMPUS = Color(0xFFF8F4D6)
private val PREDIO = Color(0xFFD9CFC7)
private val PREDIO_BORDA = Color(0xFFBCAAA0)
private val VIA = Color(0xFFFFFFFF)
private val VIA_CASCA = Color(0xFFC9C2B9)
private val CALCADA = Color(0xFFE49B9B)
private val PARQUE = Color(0xFFC9E6C4)
private val MATA = Color(0xFFA9CBA2)
private val QUADRA = Color(0xFF74D6B4)
private val PISCINA = Color(0xFFA6DBE8)
private val ESTACIONAMENTO = Color(0xFFE9E5DD)
private val ROTULO = Color(0xFF5D4037)
private val ESCALA = Color(0xFF37474F)
private val POSICAO_PARADA = Color(0xFF1565C0)

/** Raio do pincel, em metros. Ver CONTEXTO.md secao 7. */
const val RAIO_PINCEL_M = 3f

/** Distancia acima da qual dois pontos consecutivos nao sao ligados pelo pincel. */
private const val SALTO_MAXIMO_M = 25f

/**
 * Transparencia da camada de pintura. Unico numero a ajustar se a tinta ficar
 * pesada ou apagada demais: 1.0 esconde o mapa, 0.3 some com a cobertura.
 */
private const val ALPHA_PINTURA = 0.6f

/**
 * Mapa offline do campus desenhado direto num Canvas.
 *
 * Nao usa biblioteca de mapas nem tiles: o GeoJSON do OpenStreetMap ja e vetor,
 * e a 250 m de lado uma projecao plana basta. Isso mantem o app leve e funcional
 * sem nenhuma conexao.
 *
 * A pintura e o coracao da tela: cada ponto vira um disco OPACO de 3 m de raio,
 * desenhado na ordem em que foi coletado. Como os pontos so sao gravados a cada
 * 3 m de deslocamento, os discos se sobrepoem e o caminho sai como pincelada
 * continua -- e quem passa por cima cobre quem passou antes, igual tinta.
 */
@Composable
fun MapaCampus(
    dados: MapaCampusDados?,
    pontos: List<PontoMapa>,
    posicao: PosicaoAtual?,
    coletando: Boolean,
    estado: EstadoMapa,
    camada: Camada,
    modifier: Modifier = Modifier
) {
    val medidor = rememberTextMeasurer()
    val densidade = LocalDensity.current
    val insetInferior = WindowInsets.navigationBars.getBottom(densidade).toFloat()

    // Sem posicao ainda, abre no campus: e o enquadramento util na maioria das vezes.
    val emCampus = dados == null || posicao == null ||
        Projecao.dentroDoCampus(dados.limites, posicao.latitude, posicao.longitude)

    Box(modifier = modifier.background(if (emCampus) FUNDO else FUNDO_LIVRE)) {
        if (dados == null) return@Box

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, arraste, fatorZoom, _ ->
                        estado.zoom = (estado.zoom * fatorZoom)
                            .coerceIn(EstadoMapa.ZOOM_MIN, EstadoMapa.ZOOM_MAX)
                        estado.deslocamento += arraste
                    }
                }
        ) {
            val projecao = if (emCampus) {
                Projecao.campus(dados.limites, size, estado.zoom, estado.deslocamento)
            } else {
                Projecao.livre(
                    posicao!!.latitude, posicao.longitude, size, estado.zoom, estado.deslocamento
                )
            }

            if (emCampus) {
                desenharBase(dados, projecao)
                desenharPredios(dados, projecao)
            } else {
                // Fora do campus nao ha geometria para desenhar. A grade metrica
                // da referencia de distancia para o pincel continuar fazendo sentido.
                desenharGrade(projecao)
            }

            desenharPintura(pontos, projecao, camada)
            if (emCampus) desenharContornosPredios(dados, projecao)
            if (emCampus && estado.zoom >= 0.85f) desenharRotulos(dados, projecao, medidor)
            posicao?.let { desenharPosicao(it, coletando, camada, projecao) }
            desenharEscala(projecao, medidor, insetInferior)
        }

        Surface(
            color = Color.White.copy(alpha = 0.88f),
            shape = RoundedCornerShape(7.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(10.dp)
        ) {
            Text(
                text = (if (emCampus) "Campus IFPB" else "Modo livre") + " · ${camada.rotulo}",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (emCampus) Color(0xFF37474F) else Color(0xFFE65100),
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }
    }
}

/** Grade de 10 m ancorada no aluno, para o modo livre. */
private fun DrawScope.desenharGrade(projecao: Projecao) {
    val passo = projecao.px(10f)
    if (passo < 10f || passo > 4000f) return
    val ancora = projecao.ancora

    var x = ancora.x - floor(ancora.x / passo) * passo
    while (x < size.width) {
        drawLine(GRADE, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += passo
    }
    var y = ancora.y - floor(ancora.y / passo) * passo
    while (y < size.height) {
        drawLine(GRADE, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += passo
    }
}

private fun DrawScope.desenharBase(dados: MapaCampusDados, projecao: Projecao) {
    // 1. Terreno do campus por baixo de tudo.
    dados.feicoes
        .filter { it.fechada && it.amenity == "university" }
        .forEach { drawPath(caminhoDe(it, projecao), TERRENO_CAMPUS, style = Fill) }

    // 2. Areas: verde, quadras, piscina, estacionamento.
    dados.feicoes.filter { it.fechada && it.building == null && it.highway == null }
        .forEach { feicao ->
            val cor = when {
                feicao.leisure == "swimming_pool" -> PISCINA
                feicao.leisure == "pitch" -> QUADRA
                feicao.natural == "wood" -> MATA
                feicao.leisure == "park" || feicao.leisure == "common" -> PARQUE
                feicao.amenity == "parking" || feicao.amenity == "motorcycle_parking" ->
                    ESTACIONAMENTO
                else -> null
            } ?: return@forEach
            drawPath(caminhoDe(feicao, projecao), cor, style = Fill)
        }

    // 3. Vias com casca, calcadas tracejadas -- como no render do OSM.
    dados.feicoes.filter { it.highway != null }.forEach { feicao ->
        val caminho = caminhoDe(feicao, projecao)
        if (feicao.highway == "footway" || feicao.highway == "path") {
            drawPath(
                caminho,
                CALCADA,
                style = Stroke(
                    width = projecao.px(1.1f).coerceIn(1.2f, 7f),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f))
                )
            )
        } else {
            drawPath(caminho, VIA_CASCA, style = Stroke(width = projecao.px(7f).coerceIn(4f, 26f)))
            drawPath(caminho, VIA, style = Stroke(width = projecao.px(5.5f).coerceIn(2.5f, 21f)))
        }
    }
}

private fun DrawScope.desenharPredios(dados: MapaCampusDados, projecao: Projecao) {
    dados.feicoes.filter { it.building != null }.forEach { feicao ->
        val caminho = caminhoDe(feicao, projecao)
        drawPath(caminho, PREDIO, style = Fill)
        drawPath(caminho, PREDIO_BORDA, style = Stroke(width = 1.6f))
    }
}

/**
 * Pincelada opaca na ordem de coleta: o mais recente fica por cima. E a regra
 * "ultima passagem vence" -- nada se perde, o CSV guarda todas as passagens.
 *
 * Discos isolados nao bastam: caminhando a ~1,4 m/s com amostragem de 4 s, os
 * pontos ficam ~5,6 m distantes e discos de 3 m de raio mal se encostam, o que
 * deixaria a trilha pontilhada. Ligamos pontos consecutivos da mesma sessao com
 * um traco da mesma espessura, e o resultado e uma pincelada continua de verdade.
 */
private fun DrawScope.desenharPintura(
    pontos: List<PontoMapa>,
    projecao: Projecao,
    camada: Camada
) {
    if (pontos.isEmpty()) return
    val raio = projecao.px(RAIO_PINCEL_M).coerceAtLeast(2f)

    // A pintura vai numa camada propria, e nao com alpha traco a traco.
    // A diferenca importa: com alpha por traco, sobreposicoes ACUMULAM -- passar
    // tres vezes no mesmo corredor ficaria mais escuro que passar uma, o que
    // mente sobre o dado e quebra a regra "ultima passagem vence". Dentro da
    // camada tudo e opaco (o traco novo cobre o antigo de fato); a transparencia
    // e aplicada uma unica vez, ao compor a camada inteira sobre o mapa.
    drawContext.canvas.saveLayer(
        Rect(Offset.Zero, size),
        Paint().apply { alpha = ALPHA_PINTURA }
    )
    // Acima disso houve um salto (GPS perdido, aluno de carro): nao ligar, senao
    // aparece um risco atravessando o campus inteiro.
    val saltoMaximo = projecao.px(SALTO_MAXIMO_M)

    var anterior: PontoMapa? = null
    var telaAnterior: Offset? = null

    pontos.forEach { ponto ->
        val tela = projecao.paraTela(ponto.latitude, ponto.longitude)
        // Ponto sem dado desta camada simplesmente nao e pintado nela, em vez
        // de entrar com um valor que ninguem mediu.
        val classificacao =
            if (camada == Camada.ALCANCAVEL) ponto.classificacaoAlcancavel else ponto.classificacao
        if (classificacao == null) {
            anterior = null
            telaAnterior = null
            return@forEach
        }
        val cor = corDe(classificacao)

        val ligar = anterior != null &&
            anterior.sessaoId == ponto.sessaoId &&
            telaAnterior != null &&
            (tela - telaAnterior).getDistance() <= saltoMaximo

        if (ligar) {
            drawLine(
                color = cor,
                start = telaAnterior,
                end = tela,
                strokeWidth = raio * 2f,
                cap = StrokeCap.Round
            )
        }
        drawCircle(color = cor, radius = raio, center = tela)

        anterior = ponto
        telaAnterior = tela
    }

    drawContext.canvas.restore()
}

/**
 * Recontorna os predios por cima da pintura. Mesmo translucida, a tinta apaga as
 * bordas; sem elas o aluno perde a referencia de onde esta num trecho muito
 * percorrido -- exatamente onde ele mais precisa se situar.
 */
private fun DrawScope.desenharContornosPredios(dados: MapaCampusDados, projecao: Projecao) {
    dados.feicoes.filter { it.building != null }.forEach { feicao ->
        drawPath(caminhoDe(feicao, projecao), PREDIO_BORDA, style = Stroke(width = 1.6f))
    }
}

private fun DrawScope.desenharPosicao(
    posicao: PosicaoAtual,
    coletando: Boolean,
    camada: Camada,
    projecao: Projecao
) {
    val centro = projecao.paraTela(posicao.latitude, posicao.longitude)
    val classificacao = posicao.corrente(camada)

    // Circulo de incerteza do GPS: mostra ao aluno o quanto confiar na posicao.
    val raioPrecisao = projecao.px(posicao.precisaoM).coerceIn(6f, 900f)
    drawCircle(POSICAO_PARADA.copy(alpha = 0.10f), radius = raioPrecisao, center = centro)
    drawCircle(
        POSICAO_PARADA.copy(alpha = 0.30f),
        radius = raioPrecisao,
        center = centro,
        style = Stroke(width = 1.5f)
    )

    // Parado e coletando: o disco de 3 m com a cor do momento. E o pincel encostado
    // no papel -- o aluno ve a cor mudar sem sair do lugar.
    if (coletando && classificacao != null) {
        val raio = projecao.px(RAIO_PINCEL_M).coerceAtLeast(2f)
        drawCircle(corDe(classificacao), radius = raio, center = centro)
        drawCircle(Color.White, radius = raio, center = centro, style = Stroke(width = 2f))
    }

    drawCircle(Color.White, radius = 12f, center = centro)
    drawCircle(
        classificacao?.let { corDe(it) } ?: POSICAO_PARADA,
        radius = 8.5f,
        center = centro
    )
}

/**
 * Rotulos dos predios, com desvio de colisao: se dois nomes se sobrepoem, o do
 * predio maior fica e o outro some ate o aluno aproximar o zoom. E o mesmo
 * comportamento de qualquer mapa -- nome cortado por cima de outro e ilegivel.
 */
private fun DrawScope.desenharRotulos(
    dados: MapaCampusDados,
    projecao: Projecao,
    medidor: TextMeasurer
) {
    val ocupados = mutableListOf<Rect>()

    dados.feicoes
        .filter { it.building != null && it.nome != null }
        .sortedByDescending { it.areaAproximada }
        .forEach { feicao ->
            val centro = projecao.paraTela(feicao.centro)
            if (centro.x < -120 || centro.y < -60 ||
                centro.x > size.width + 120 || centro.y > size.height + 60
            ) return@forEach

            val layout = medidor.measure(
                AnnotatedString(feicao.nome!!),
                style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = ROTULO)
            )
            val topo = Offset(
                centro.x - layout.size.width / 2f,
                centro.y - layout.size.height / 2f
            )
            val area = Rect(
                topo.x - 3f,
                topo.y - 1f,
                topo.x + layout.size.width + 3f,
                topo.y + layout.size.height + 1f
            )
            if (ocupados.any { it.overlaps(area) }) return@forEach
            ocupados += area

            // Halo claro para o nome sobreviver por cima da tinta.
            drawRoundRect(
                color = Color.White.copy(alpha = 0.78f),
                topLeft = area.topLeft,
                size = Size(area.width, area.height),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawText(textLayoutResult = layout, topLeft = topo)
        }
}

/** Barra de escala, como a do render do OSM. Escolhe um comprimento "redondo". */
private fun DrawScope.desenharEscala(
    projecao: Projecao,
    medidor: TextMeasurer,
    insetInferior: Float
) {
    val candidatos = listOf(5, 10, 20, 50, 100, 200)
    val metros = candidatos.lastOrNull { projecao.px(it.toFloat()) <= 150f } ?: candidatos.first()
    val comprimento = projecao.px(metros.toFloat())
    if (comprimento < 12f) return

    val margem = 18f
    // O targetSdk 35 forca edge-to-edge no Android 15+: sem descontar o inset,
    // a barra de escala fica atras da barra de navegacao do sistema.
    val base = size.height - insetInferior - 26f

    drawLine(ESCALA, Offset(margem, base), Offset(margem + comprimento, base), strokeWidth = 3f)
    drawLine(ESCALA, Offset(margem, base - 5f), Offset(margem, base + 5f), strokeWidth = 3f)
    drawLine(
        ESCALA,
        Offset(margem + comprimento, base - 5f),
        Offset(margem + comprimento, base + 5f),
        strokeWidth = 3f
    )

    val layout = medidor.measure(
        AnnotatedString("$metros m"),
        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = ESCALA)
    )
    drawText(layout, topLeft = Offset(margem, base - layout.size.height - 6f))
}

private fun caminhoDe(feicao: FeicaoMapa, projecao: Projecao): Path {
    val caminho = Path()
    feicao.vertices.forEachIndexed { indice, vertice ->
        val ponto = projecao.paraTela(vertice)
        if (indice == 0) caminho.moveTo(ponto.x, ponto.y) else caminho.lineTo(ponto.x, ponto.y)
    }
    if (feicao.fechada) caminho.close()
    return caminho
}

fun corDe(classificacao: Classificacao): Color = when (classificacao) {
    Classificacao.VERDE -> Color(0xFF2E7D32)
    Classificacao.AMARELO -> Color(0xFFF9A825)
    Classificacao.VERMELHO -> Color(0xFFC62828)
    Classificacao.CINZA -> Color(0xFF546E7A)
}
