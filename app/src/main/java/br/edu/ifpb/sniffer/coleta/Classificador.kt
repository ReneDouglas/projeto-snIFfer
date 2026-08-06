package br.edu.ifpb.sniffer.coleta

import br.edu.ifpb.sniffer.dados.modelo.Classificacao
import br.edu.ifpb.sniffer.dados.modelo.ResultadoTeste

/**
 * Matriz de decisao da secao 4 do CONTEXTO.md -- o coracao pedagogico do projeto.
 *
 * A ideia central: a camada fisica (radio, dBm) e a camada de rede (latencia)
 * falham de forma independente. Sinal cheio no icone do celular nao significa
 * internet funcionando, e e exatamente isso que a matriz expoe.
 *
 *                  | Ping <100ms | 100-400ms | >400ms / TO
 *   Forte  (>= -65)|    VERDE    |  AMARELO  |  VERMELHO
 *   Fraco  (-66..-80)|  AMARELO   |  AMARELO  |  VERMELHO
 *   M.fraco(< -80) |   AMARELO   | VERMELHO  |  VERMELHO
 */
object Classificador {

    const val RSSI_FORTE_DBM = -65
    const val RSSI_MUITO_FRACO_DBM = -80
    const val LATENCIA_BOA_MS = 100L
    const val LATENCIA_LENTA_MS = 400L

    /** Acima deste delta em dB, o celular esta grudado num AP pior que o disponivel. */
    const val LIMIAR_STICKY_DB = 10

    private enum class FaixaSinal { FORTE, FRACO, MUITO_FRACO }
    private enum class FaixaLatencia { BOA, LENTA, RUIM }

    /**
     * Matriz REDUZIDA, da camada "alcancavel".
     *
     * Para uma rede a que o celular nao esta conectado existe RSSI mas NAO existe
     * latencia medida naquele ponto. Aplicar a matriz 3x3 exigiria inventar um
     * numero -- ou reaproveitar uma latencia medida dezenas de metros dali, onde o
     * sinal era outro. Nenhum dos dois e honesto, entao a latencia simplesmente
     * nao entra aqui: vale sinal + internet confirmada (sim/nao).
     *
     * @param melhorRssiComInternet RSSI da melhor rede aberta com internet
     *        confirmada, ou null se nenhuma foi confirmada.
     * @param haRedesAbertas se ao menos uma rede aberta foi ouvida aqui.
     */
    fun classificarAlcancavel(
        melhorRssiComInternet: Int?,
        haRedesAbertas: Boolean
    ): Classificacao = when {
        melhorRssiComInternet == null && !haRedesAbertas -> Classificacao.CINZA
        melhorRssiComInternet == null -> Classificacao.VERMELHO
        melhorRssiComInternet >= RSSI_FORTE_DBM -> Classificacao.VERDE
        else -> Classificacao.AMARELO
    }

    fun classificar(
        wifiConectado: Boolean,
        rssi: Int?,
        latenciaMs: Long?,
        resultado: ResultadoTeste
    ): Classificacao {
        // Sem associacao a nenhum AP: zona morta. Categoria propria, nao VERMELHO.
        if (!wifiConectado || rssi == null) return Classificacao.CINZA

        val sinal = when {
            rssi >= RSSI_FORTE_DBM -> FaixaSinal.FORTE
            rssi >= RSSI_MUITO_FRACO_DBM -> FaixaSinal.FRACO
            else -> FaixaSinal.MUITO_FRACO
        }

        // TIMEOUT, PORTAL_CATIVO e ERRO_REDE caem todos em RUIM: do ponto de vista
        // do aluno, nenhum deles entrega internet.
        val latencia = when {
            resultado != ResultadoTeste.OK || latenciaMs == null -> FaixaLatencia.RUIM
            latenciaMs < LATENCIA_BOA_MS -> FaixaLatencia.BOA
            latenciaMs <= LATENCIA_LENTA_MS -> FaixaLatencia.LENTA
            else -> FaixaLatencia.RUIM
        }

        return when (sinal) {
            FaixaSinal.FORTE -> when (latencia) {
                FaixaLatencia.BOA -> Classificacao.VERDE
                FaixaLatencia.LENTA -> Classificacao.AMARELO
                FaixaLatencia.RUIM -> Classificacao.VERMELHO
            }
            FaixaSinal.FRACO -> when (latencia) {
                FaixaLatencia.BOA, FaixaLatencia.LENTA -> Classificacao.AMARELO
                FaixaLatencia.RUIM -> Classificacao.VERMELHO
            }
            FaixaSinal.MUITO_FRACO -> when (latencia) {
                FaixaLatencia.BOA -> Classificacao.AMARELO
                FaixaLatencia.LENTA, FaixaLatencia.RUIM -> Classificacao.VERMELHO
            }
        }
    }
}
