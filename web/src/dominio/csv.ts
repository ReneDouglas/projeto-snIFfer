import Papa from 'papaparse'
import type { Andar, Classificacao, Ponto, Veredito } from './tipos'
import { ORDEM_QUALIDADE, ROTULO_ANDAR } from './tipos'

export interface ResultadoLeitura {
  pontos: Ponto[]
  /** Problemas encontrados, para o usuário saber que um arquivo veio torto. */
  avisos: string[]
}

/** ISO-8601 com offset explícito, que é o que o app escreve. */
const CARIMBO_ISO = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}([+-]\d{2}:\d{2}|Z)$/

const COLUNAS_OBRIGATORIAS = [
  'id_aluno',
  'timestamp',
  'latitude',
  'longitude',
  'andar',
  'classificacao',
]

/**
 * Lê um CSV exportado pelo app.
 *
 * O delimitador é detectado automaticamente: o app escreve com vírgula, mas um
 * CSV que passou por um Excel em português volta com ponto e vírgula, e culpar
 * o aluno por isso não ajudaria ninguém.
 */
export function lerCsv(texto: string, arquivo: string): ResultadoLeitura {
  const avisos: string[] = []
  const analise = Papa.parse<Record<string, string>>(texto.trim(), {
    header: true,
    skipEmptyLines: true,
    delimiter: '',
    transformHeader: (h) => h.trim(),
  })

  const cabecalho = analise.meta.fields ?? []
  const faltando = COLUNAS_OBRIGATORIAS.filter((c) => !cabecalho.includes(c))
  if (faltando.length > 0) {
    return {
      pontos: [],
      avisos: [`${arquivo}: não parece um CSV do SnIFfer (faltam: ${faltando.join(', ')}).`],
    }
  }

  const pontos: Ponto[] = []
  let descartadas = 0

  analise.data.forEach((linha, indice) => {
    const ponto = converter(linha, arquivo)
    if (ponto === null) {
      descartadas++
      if (descartadas <= 3) {
        avisos.push(`${arquivo}: linha ${indice + 2} descartada (dado inválido).`)
      }
      return
    }
    pontos.push(ponto)
  })

  if (descartadas > 3) {
    avisos.push(`${arquivo}: mais ${descartadas - 3} linhas descartadas.`)
  }
  if (pontos.length === 0 && avisos.length === 0) {
    avisos.push(`${arquivo}: nenhuma linha aproveitável.`)
  }

  return { pontos, avisos }
}

function converter(linha: Record<string, string>, arquivo: string): Ponto | null {
  const carimbo = (linha['timestamp'] ?? '').trim()
  const latitude = numero(linha['latitude'])
  const longitude = numero(linha['longitude'])
  const classificacao = (linha['classificacao'] ?? '').trim() as Classificacao
  const andar = (linha['andar'] ?? '').trim() as Andar

  if (latitude === null || longitude === null) return null
  if (!ORDEM_QUALIDADE.includes(classificacao)) return null
  if (!(andar in ROTULO_ANDAR)) return null

  // Exigir ISO-8601 com offset explícito, e não só "Date.parse aceitou".
  // Um CSV reaberto e salvo no Excel vira "05/08/2026 08:51": o Date.parse aceita
  // (interpretando como 8 de MAIO, ordem americana), o regex da hora não casa, e
  // a faixa horária passaria a vir do relógio de quem abre o dashboard. Melhor
  // descartar com aviso do que agrupar por hora errada em silêncio.
  if (!CARIMBO_ISO.test(carimbo)) return null

  const instante = Date.parse(carimbo)
  if (Number.isNaN(instante)) return null

  return {
    idAluno: (linha['id_aluno'] ?? '').trim() || '(sem nome)',
    idDispositivo: (linha['id_dispositivo'] ?? '').trim(),
    sessaoId: (linha['sessao_id'] ?? '').trim(),
    instante,
    hora: horaLocalDoCarimbo(carimbo),
    latitude,
    longitude,
    precisaoM: numero(linha['precisao_m']),
    andar,
    wifiConectado: (linha['wifi_conectado'] ?? '').trim().toLowerCase() === 'true',
    ssid: texto(linha['ssid']),
    bssid: texto(linha['bssid']),
    rssi: numero(linha['rssi']),
    canal: numero(linha['canal']),
    melhorRssiVisivel: numero(linha['melhor_rssi_visivel']),
    deltaSticky: numero(linha['delta_sticky']),
    qtdApsVisiveis: numero(linha['qtd_aps_visiveis']) ?? 0,
    latenciaMs: numero(linha['latencia_ms']),
    resultadoTeste: (linha['resultado_teste'] ?? '').trim(),
    classificacao,

    redesAbertas: numero(linha['redes_abertas']) ?? 0,
    melhorAbertaSsid: texto(linha['melhor_aberta_ssid']),
    melhorAbertaRssi: numero(linha['melhor_aberta_rssi']),
    melhorAbertaVeredito: veredito(linha['melhor_aberta_veredito']),
    veredictoOrigem: texto(linha['veredito_origem']),
    // CSV antigo (22 colunas) não tem esta coluna. Fica null de propósito: o
    // ponto some da camada alcançável em vez de fingir um valor não medido.
    classificacaoAlcancavel: qualidade(linha['classificacao_alcancavel']),

    arquivo,
  }
}

function qualidade(valor: string | undefined): Classificacao | null {
  const limpo = (valor ?? '').trim() as Classificacao
  return ORDEM_QUALIDADE.includes(limpo) ? limpo : null
}

function veredito(valor: string | undefined): Veredito | null {
  const limpo = (valor ?? '').trim()
  return limpo === 'OK' || limpo === 'SEM_INTERNET' || limpo === 'NAO_TESTADA' ? limpo : null
}

/**
 * Hora lida direto do texto ISO, não do relógio de quem abre o dashboard.
 *
 * O carimbo traz o offset do aparelho ("...T18:51:33-03:00"). Converter para o
 * fuso do navegador faria a faixa "08h-09h" virar outra coisa se o professor
 * abrisse o arquivo em outro fuso — e a faixa horária é justamente o eixo do
 * histórico.
 */
export function horaLocalDoCarimbo(carimbo: string): number {
  const achado = carimbo.match(/T(\d{2}):/)
  // Sem o `T` o carimbo não passou por CARIMBO_ISO e a linha já foi descartada,
  // então este ramo não é alcançado pelo fluxo normal. Fica como rede de
  // segurança para uso direto da função.
  return achado ? Number(achado[1]) : new Date(carimbo).getHours()
}

/**
 * Remove pontos repetidos entre arquivos.
 *
 * O app exporta o histórico INTEIRO a cada exportação, e o nome do arquivo carrega
 * o horário — então dois exports do mesmo aluno chegam como arquivos distintos com
 * os mesmos pontos dentro. Sem isto, cada ponto repetido vota duas vezes: numa
 * célula com Ana=VERDE e Bruno=VERMELHO o empate deveria rebaixar para VERMELHO, e
 * a duplicata faria 2×VERDE contra 1. O erro é sempre para o lado otimista, que é
 * exatamente o que a regra de empate existe para evitar.
 */
export function deduplicar(pontos: Ponto[]): { pontos: Ponto[]; removidos: number } {
  // Map preserva a ordem da PRIMEIRA inserção mas guarda o ÚLTIMO valor gravado.
  // É o que queremos: quando o professor reenvia o CSV corrigido de um aluno, a
  // versão nova precisa vencer a antiga — manter a primeira descartaria a
  // correção inteira em silêncio.
  const porChave = new Map<string, Ponto>()
  const semChave: Ponto[] = []

  for (const ponto of pontos) {
    // Sem identificação de aparelho E de sessão a chave degenera para
    // `||instante`, e o carimbo tem resolução de segundos: dois alunos medindo
    // no mesmo segundo colidiriam e um seria descartado. Melhor não deduplicar
    // do que apagar ponto legítimo de outra pessoa.
    if (ponto.idDispositivo === '' && ponto.sessaoId === '') {
      semChave.push(ponto)
      continue
    }
    porChave.set(`${ponto.idDispositivo}|${ponto.sessaoId}|${ponto.instante}`, ponto)
  }

  const unicos = [...porChave.values(), ...semChave]
  return { pontos: unicos, removidos: pontos.length - unicos.length }
}

function numero(valor: string | undefined): number | null {
  if (valor === undefined) return null
  const limpo = valor.trim()
  if (limpo === '') return null
  // Com ponto E vírgula presentes, o ÚLTIMO é o separador decimal e o outro é
  // milhar — é assim que se desfaz "1.234,5" (pt-BR) e "1,234.5" (en-US) sem
  // chutar. Com só um deles, ele é o decimal: o app escreve em formato US e
  // nunca usa separador de milhar.
  const temPonto = limpo.includes('.')
  const temVirgula = limpo.includes(',')

  let normalizado = limpo
  if (temPonto && temVirgula) {
    normalizado =
      limpo.lastIndexOf(',') > limpo.lastIndexOf('.')
        ? limpo.replace(/\./g, '').replace(',', '.')
        : limpo.replace(/,/g, '')
  } else if (temVirgula) {
    normalizado = limpo.replace(',', '.')
  }

  const convertido = Number(normalizado)
  return Number.isFinite(convertido) ? convertido : null
}

function texto(valor: string | undefined): string | null {
  const limpo = (valor ?? '').trim()
  return limpo === '' ? null : limpo
}
