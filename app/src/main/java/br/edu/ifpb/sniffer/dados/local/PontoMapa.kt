package br.edu.ifpb.sniffer.dados.local

import br.edu.ifpb.sniffer.dados.modelo.Classificacao

/**
 * Projecao enxuta de [PontoColeta] para desenho. Carregar as 30 colunas de
 * milhares de pontos so para pintar seria desperdicio.
 *
 * Traz as DUAS classificacoes porque o mapa alterna entre as camadas sem voltar
 * ao banco: a diferenca entre elas e justamente o achado (havia rede boa aqui, o
 * celular escolheu outra).
 */
data class PontoMapa(
    val sessaoId: Long,
    val latitude: Double,
    val longitude: Double,
    val classificacao: Classificacao,
    /** Nulo em pontos migrados de antes da camada existir. */
    val classificacaoAlcancavel: Classificacao?
)
