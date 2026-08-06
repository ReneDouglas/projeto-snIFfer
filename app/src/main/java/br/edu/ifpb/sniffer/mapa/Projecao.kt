package br.edu.ifpb.sniffer.mapa

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.cos
import kotlin.math.min

/**
 * Converte graus em pixels de tela.
 *
 * O campus tem ~250 m de lado. Nessa escala a curvatura da Terra e irrelevante,
 * entao uma projecao equirretangular local (plano tangente no ponto de
 * referencia) e exata dentro de centimetros -- nao ha motivo para carregar
 * Mercator nem uma biblioteca de mapas.
 *
 * Duas fabricas, dois modos:
 * - [campus]: referencia no centro do campus, escala calculada para o bbox caber
 *   na tela. E o mapa do IFPB.
 * - [livre]: referencia na posicao do aluno, escala fixa. Usado fora do campus,
 *   quando nao ha geometria para desenhar -- o pincel continua funcionando sobre
 *   uma grade metrica. Tambem sem internet.
 */
class Projecao private constructor(
    private val latRef: Double,
    private val lonRef: Double,
    private val escalaBase: Float,
    private val tamanhoTela: Size,
    zoom: Float,
    private val deslocamento: Offset
) {
    private val metrosPorGrauLon = METROS_POR_GRAU_LAT * cos(Math.toRadians(latRef))
    private val escala = escalaBase * zoom

    /** Quantos pixels equivalem a [metros] no zoom atual. Usado para raios e tracos. */
    fun px(metros: Float): Float = metros * escala

    /** Onde a referencia (centro do campus ou o aluno) caiu na tela. */
    val ancora: Offset get() = paraTela(latRef, lonRef)

    fun paraTela(latitude: Double, longitude: Double): Offset {
        val x = (longitude - lonRef) * metrosPorGrauLon * escala
        // Latitude cresce para o norte, y da tela cresce para baixo.
        val y = -(latitude - latRef) * METROS_POR_GRAU_LAT * escala
        return Offset(
            tamanhoTela.width / 2f + x.toFloat() + deslocamento.x,
            tamanhoTela.height / 2f + y.toFloat() + deslocamento.y
        )
    }

    fun paraTela(coordenada: Coordenada): Offset =
        paraTela(coordenada.latitude, coordenada.longitude)

    companion object {
        private const val METROS_POR_GRAU_LAT = 111_320.0

        /** Quantos metros a tela cobre no modo livre, no zoom 1. */
        const val LARGURA_LIVRE_M = 80f

        /** Folga alem do bbox do campus antes de trocar para o modo livre. */
        const val MARGEM_CAMPUS_M = 100.0

        fun campus(
            limites: Limites,
            tamanhoTela: Size,
            zoom: Float,
            deslocamento: Offset
        ): Projecao {
            val metrosPorGrauLon = METROS_POR_GRAU_LAT * cos(Math.toRadians(limites.latCentro))
            val larguraM = (limites.lonMax - limites.lonMin) * metrosPorGrauLon
            val alturaM = (limites.latMax - limites.latMin) * METROS_POR_GRAU_LAT
            // 0.92 deixa uma margem de 8% para os rotulos das bordas respirarem.
            val base = if (larguraM > 0 && alturaM > 0) {
                min(tamanhoTela.width / larguraM, tamanhoTela.height / alturaM).toFloat() * 0.92f
            } else {
                1f
            }
            return Projecao(
                limites.latCentro, limites.lonCentro, base, tamanhoTela, zoom, deslocamento
            )
        }

        fun livre(
            latitude: Double,
            longitude: Double,
            tamanhoTela: Size,
            zoom: Float,
            deslocamento: Offset
        ): Projecao {
            val menorLado = min(tamanhoTela.width, tamanhoTela.height)
            val base = if (menorLado > 0f) menorLado / LARGURA_LIVRE_M else 1f
            return Projecao(latitude, longitude, base, tamanhoTela, zoom, deslocamento)
        }

        /**
         * O aluno esta na area do campus (com folga)? Fora dela nao ha geometria
         * util para desenhar, entao o mapa troca de modo sozinho.
         */
        fun dentroDoCampus(limites: Limites, latitude: Double, longitude: Double): Boolean {
            val margemLat = MARGEM_CAMPUS_M / METROS_POR_GRAU_LAT
            val margemLon = MARGEM_CAMPUS_M /
                (METROS_POR_GRAU_LAT * cos(Math.toRadians(limites.latCentro)))
            return latitude in (limites.latMin - margemLat)..(limites.latMax + margemLat) &&
                longitude in (limites.lonMin - margemLon)..(limites.lonMax + margemLon)
        }
    }
}
