import type { Filtros } from './filtros'
import type { Ponto, RegistroRede } from './tipos'

interface ApConsolidado {
  chave: string
  dataLocal: string
  hora: number
  ssid: string
  bssid: string
  melhorRssi: number
  qtdOk: number
  qtdFalhas: number
  qtdLatencias: number
  somaLatenciasMs: number
  estados: Set<RegistroRede['estadoValidacao']>
}

export interface RelatorioRedesDados {
  detectadas: number
  testadasDiretamente: number
  presumidasPorSsid: number
  semAssociacao: number
  semInternet: number
  intermitentes: number
  naoTestadas: number
  percentualValidacaoDireta: number
  melhorConfirmada: {
    ssid: string
    bssid: string
    rssi: number
    latenciaMediaMs: number | null
  } | null
}

/** Aplica ao relatorio os filtros de origem; qualidade/camada pertencem ao mapa. */
export function filtrarRedes(redes: RegistroRede[], filtros: Filtros): RegistroRede[] {
  return redes.filter((rede) => {
    if (filtros.alunos && !filtros.alunos.includes(rede.idAluno)) return false
    if (filtros.horas && !filtros.horas.includes(rede.hora)) return false
    if (filtros.andares && !filtros.andares.includes(rede.andar)) return false
    if (filtros.precisaoMaximaM !== null) {
      if (rede.ultimaPrecisaoM === null) return false
      if (rede.ultimaPrecisaoM > filtros.precisaoMaximaM) return false
    }
    return true
  })
}

export function consolidarRelatorio(redes: RegistroRede[]): RelatorioRedesDados {
  const aps = consolidar(redes)
  const ssidsComSucesso = new Set(
    aps.filter((ap) => ap.qtdOk > 0).map((ap) => chaveSsid(ap.dataLocal, ap.hora, ap.ssid)),
  )

  const testadas = aps.filter((ap) => ap.qtdOk + ap.qtdFalhas > 0)
  const presumidas = aps.filter(
    (ap) =>
      ap.qtdOk + ap.qtdFalhas === 0 && ssidsComSucesso.has(chaveSsid(ap.dataLocal, ap.hora, ap.ssid)),
  )
  const semAssociacao = aps.filter(
    (ap) =>
      ap.qtdOk + ap.qtdFalhas === 0 &&
      ap.estados.has('SEM_ASSOCIACAO'),
  )
  const naoTestadas = aps.filter(
    (ap) =>
      ap.qtdOk + ap.qtdFalhas === 0 &&
      !ssidsComSucesso.has(chaveSsid(ap.dataLocal, ap.hora, ap.ssid)) &&
      !ap.estados.has('SEM_ASSOCIACAO'),
  )
  const melhor = aps.filter((ap) => ap.qtdOk > 0).sort((a, b) => b.melhorRssi - a.melhorRssi)[0]

  return {
    detectadas: aps.length,
    testadasDiretamente: testadas.length,
    presumidasPorSsid: presumidas.length,
    semAssociacao: semAssociacao.length,
    semInternet: testadas.filter((ap) => ap.qtdOk === 0 && ap.qtdFalhas > 0).length,
    intermitentes: testadas.filter((ap) => ap.qtdOk > 0 && ap.qtdFalhas > 0).length,
    naoTestadas: naoTestadas.length,
    percentualValidacaoDireta: aps.length === 0 ? 0 : (testadas.length / aps.length) * 100,
    melhorConfirmada: melhor
      ? {
          ssid: melhor.ssid,
          bssid: melhor.bssid,
          rssi: melhor.melhorRssi,
          latenciaMediaMs:
            melhor.qtdLatencias > 0
              ? Math.round(melhor.somaLatenciasMs / melhor.qtdLatencias)
              : null,
        }
      : null,
  }
}

/**
 * Recalcula a camada alcancavel depois que todos os CSVs foram combinados.
 * Um teste posterior do mesmo AP corrige retroativamente os pontos da mesma
 * data/hora que ja traziam esse BSSID em `redes_abertas_detalhe`.
 */
export function recalcularAlcancavel(pontos: Ponto[], redes: RegistroRede[]): Ponto[] {
  const aps = consolidar(redes)
  const porBssid = new Map(aps.map((ap) => [ap.chave, ap]))
  const periodosComHistorico = new Set(aps.map((ap) => chavePeriodo(ap.dataLocal, ap.hora)))
  const ssidsComSucesso = new Set(
    aps.filter((ap) => ap.qtdOk > 0).map((ap) => chaveSsid(ap.dataLocal, ap.hora, ap.ssid)),
  )

  return pontos.map((ponto) => {
    if (!periodosComHistorico.has(chavePeriodo(ponto.dataLocal, ponto.hora))) return ponto
    if (ponto.redesAbertasDetalhe.length === 0) return ponto

    const confirmadas = ponto.redesAbertasDetalhe
      .map((ouvida) => {
        const direta = porBssid.get(chaveAp(ponto.dataLocal, ponto.hora, ouvida.bssid))
        if ((direta?.qtdOk ?? 0) > 0) return { ouvida, origem: 'BSSID' as const }
        if (ssidsComSucesso.has(chaveSsid(ponto.dataLocal, ponto.hora, ouvida.ssid))) {
          return { ouvida, origem: 'SSID' as const }
        }
        return null
      })
      .filter((item): item is NonNullable<typeof item> => item !== null)

    const melhor = confirmadas.sort((a, b) => b.ouvida.rssi - a.ouvida.rssi)[0]
    if (!melhor) {
      const representativa = ponto.redesAbertasDetalhe[0]
      const direta = representativa
        ? porBssid.get(chaveAp(ponto.dataLocal, ponto.hora, representativa.bssid))
        : undefined
      const foiTestada = (direta?.qtdOk ?? 0) + (direta?.qtdFalhas ?? 0) > 0
      return {
        ...ponto,
        melhorAbertaSsid: representativa?.ssid ?? ponto.melhorAbertaSsid,
        melhorAbertaRssi: representativa?.rssi ?? ponto.melhorAbertaRssi,
        melhorAbertaVeredito: foiTestada ? 'SEM_INTERNET' : 'NAO_TESTADA',
        veredictoOrigem: foiTestada ? 'BSSID' : null,
        classificacaoAlcancavel: 'VERMELHO',
      }
    }

    return {
      ...ponto,
      melhorAbertaSsid: melhor.ouvida.ssid,
      melhorAbertaRssi: melhor.ouvida.rssi,
      melhorAbertaVeredito: 'OK',
      veredictoOrigem: melhor.origem,
      classificacaoAlcancavel: melhor.ouvida.rssi >= -65 ? 'VERDE' : 'AMARELO',
    }
  })
}

function consolidar(redes: RegistroRede[]): ApConsolidado[] {
  const mapa = new Map<string, ApConsolidado>()
  for (const rede of redes) {
    const chave = chaveAp(rede.dataLocal, rede.hora, rede.bssid)
    const atual = mapa.get(chave)
    const falhas = rede.qtdTimeout + rede.qtdPortalCativo + rede.qtdErroRede
    if (!atual) {
      mapa.set(chave, {
        chave,
        dataLocal: rede.dataLocal,
        hora: rede.hora,
        ssid: rede.ssid,
        bssid: rede.bssid,
        melhorRssi: rede.melhorRssi,
        qtdOk: rede.qtdOk,
        qtdFalhas: falhas,
        qtdLatencias: rede.qtdLatencias,
        somaLatenciasMs: rede.somaLatenciasMs,
        estados: new Set([rede.estadoValidacao]),
      })
      continue
    }
    atual.melhorRssi = Math.max(atual.melhorRssi, rede.melhorRssi)
    atual.qtdOk += rede.qtdOk
    atual.qtdFalhas += falhas
    atual.qtdLatencias += rede.qtdLatencias
    atual.somaLatenciasMs += rede.somaLatenciasMs
    atual.estados.add(rede.estadoValidacao)
  }
  return [...mapa.values()]
}

const chavePeriodo = (dataLocal: string, hora: number) => `${dataLocal}|${hora}`
const chaveAp = (dataLocal: string, hora: number, bssid: string) =>
  `${chavePeriodo(dataLocal, hora)}|${bssid.toUpperCase()}`
const chaveSsid = (dataLocal: string, hora: number, ssid: string) =>
  `${chavePeriodo(dataLocal, hora)}|${ssid}`
