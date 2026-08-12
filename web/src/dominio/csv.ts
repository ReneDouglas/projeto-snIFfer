import Papa from 'papaparse'
import type {
  Andar,
  Classificacao,
  EstadoValidacao,
  Ponto,
  RedeOuvida,
  RegistroRede,
  Veredito,
} from './tipos'
import { ORDEM_QUALIDADE, ROTULO_ANDAR } from './tipos'

export interface ResultadoLeitura {
  pontos: Ponto[]
  redes: RegistroRede[]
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
      redes: [],
      avisos: [`${arquivo}: não parece um CSV do SnIFfer (faltam: ${faltando.join(', ')}).`],
    }
  }

  const pontos: Ponto[] = []
  const redes: RegistroRede[] = []
  let descartadas = 0

  analise.data.forEach((linha, indice) => {
    const tipo = (linha['tipo_registro'] ?? '').trim().toUpperCase()
    const registro = tipo === 'REDE' ? converterRede(linha, arquivo) : converter(linha, arquivo)
    if (registro === null || (tipo !== '' && tipo !== 'PONTO' && tipo !== 'REDE')) {
      descartadas++
      if (descartadas <= 3) {
        avisos.push(`${arquivo}: linha ${indice + 2} descartada (dado inválido).`)
      }
      return
    }
    if (tipo === 'REDE') redes.push(registro as RegistroRede)
    else pontos.push(registro as Ponto)
  })

  if (descartadas > 3) {
    avisos.push(`${arquivo}: mais ${descartadas - 3} linhas descartadas.`)
  }
  if (pontos.length === 0 && redes.length === 0 && avisos.length === 0) {
    avisos.push(`${arquivo}: nenhuma linha aproveitável.`)
  }

  return { pontos, redes, avisos }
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
    idAluno: texto(linha['id_aluno']) ?? '(sem nome)',
    idDispositivo: texto(linha['id_dispositivo']) ?? '',
    sessaoId: (linha['sessao_id'] ?? '').trim(),
    instante,
    dataLocal: carimbo.slice(0, 10),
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
    redesAbertasDetalhe: redesOuvidas(linha['redes_abertas_detalhe']),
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

function converterRede(linha: Record<string, string>, arquivo: string): RegistroRede | null {
  const dataLocal = (linha['data_local'] ?? '').trim()
  const hora = inteiro(linha['hora_local'])
  const andar = (linha['andar'] ?? '').trim() as Andar
  const ssid = texto(linha['ssid'])
  const bssid = texto(linha['bssid'])
  const primeiraObservacao = instanteIso(linha['primeira_observacao'])
  const ultimaObservacao = instanteIso(linha['ultima_observacao'])
  const melhorRssi = numero(linha['melhor_rssi_rede'])
  const ultimoRssi = numero(linha['ultimo_rssi_rede'])
  const estado = (linha['estado_validacao'] ?? '').trim() as EstadoValidacao
  const estados: EstadoValidacao[] = [
    'NAO_TESTADA',
    'AGUARDANDO',
    'TESTADA',
    'SEM_INTERNET',
    'SEM_ASSOCIACAO',
    'PULADA',
  ]

  if (!/^\d{4}-\d{2}-\d{2}$/.test(dataLocal)) return null
  if (hora === null || hora < 0 || hora > 23) return null
  if (!(andar in ROTULO_ANDAR)) return null
  if (!ssid || !bssid || ssid.length > 128 || bssid.length > 64) return null
  if (primeiraObservacao === null || ultimaObservacao === null) return null
  if (melhorRssi === null || ultimoRssi === null) return null
  if (!estados.includes(estado)) return null

  const contagens = [
    inteiro(linha['qtd_observacoes_rede']),
    inteiro(linha['qtd_ok']),
    inteiro(linha['qtd_timeout']),
    inteiro(linha['qtd_portal_cativo']),
    inteiro(linha['qtd_erro_rede']),
    inteiro(linha['qtd_sem_wifi']),
    inteiro(linha['qtd_latencias']),
    inteiro(linha['soma_latencias_ms']),
  ]
  if (contagens.some((valor) => valor === null || valor < 0)) return null

  return {
    idAluno: texto(linha['id_aluno']) ?? '(sem nome)',
    idDispositivo: texto(linha['id_dispositivo']) ?? '',
    sessaoId: (linha['sessao_id'] ?? '').trim(),
    dataLocal,
    hora,
    andar,
    ssid,
    bssid,
    primeiraObservacao,
    ultimaObservacao,
    melhorRssi,
    ultimoRssi,
    qtdObservacoes: contagens[0]!,
    ultimaPrecisaoM: numero(linha['ultima_precisao_m']),
    qtdOk: contagens[1]!,
    qtdTimeout: contagens[2]!,
    qtdPortalCativo: contagens[3]!,
    qtdErroRede: contagens[4]!,
    qtdSemWifi: contagens[5]!,
    qtdLatencias: contagens[6]!,
    somaLatenciasMs: contagens[7]!,
    ultimaLatenciaMs: numero(linha['ultima_latencia_rede_ms']),
    ultimoResultado: texto(linha['ultimo_resultado_rede']),
    ultimoTeste: instanteIsoOpcional(linha['ultimo_teste']),
    estadoValidacao: estado,
    ultimaTentativa: instanteIsoOpcional(linha['ultima_tentativa']),
    arquivo,
  }
}

function redesOuvidas(valor: string | undefined): RedeOuvida[] {
  const recebido = (valor ?? '').trim()
  const bruto = /^'[=+\-@]/.test(recebido) ? recebido.slice(1) : recebido
  if (!bruto) return []

  return bruto
    .split(';')
    .slice(0, 256)
    .map((item) => {
      const partes = item.split('~')
      if (partes.length !== 3) return null
      const ssid = partes[0].trim()
      const bssid = partes[1].trim()
      const rssi = numero(partes[2])
      if (!ssid || !bssid || rssi === null) return null
      return { ssid: ssid.slice(0, 128), bssid: bssid.slice(0, 64), rssi }
    })
    .filter((rede): rede is RedeOuvida => rede !== null)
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

/** Remove a mesma linha REDE repetida em exportacoes cumulativas do aparelho. */
export function deduplicarRedes(
  redes: RegistroRede[],
): { redes: RegistroRede[]; removidas: number } {
  const porChave = new Map<string, RegistroRede>()
  for (const rede of redes) {
    const dono = rede.idDispositivo || rede.idAluno
    const chave = [dono, rede.dataLocal, rede.hora, rede.andar, rede.bssid.toUpperCase()].join('|')
    const anterior = porChave.get(chave)
    if (!anterior || rede.ultimaObservacao >= anterior.ultimaObservacao) {
      porChave.set(chave, rede)
    }
  }
  return { redes: [...porChave.values()], removidas: redes.length - porChave.size }
}

function instanteIso(valor: string | undefined): number | null {
  const limpo = (valor ?? '').trim()
  if (!CARIMBO_ISO.test(limpo)) return null
  const convertido = Date.parse(limpo)
  return Number.isNaN(convertido) ? null : convertido
}

function instanteIsoOpcional(valor: string | undefined): number | null {
  const limpo = (valor ?? '').trim()
  return limpo === '' ? null : instanteIso(limpo)
}

function inteiro(valor: string | undefined): number | null {
  const convertido = numero(valor)
  return convertido !== null && Number.isInteger(convertido) ? convertido : null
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
  if (limpo === '') return null
  // O app antepoe apostrofo para impedir execucao como formula em planilhas.
  // Dentro do dashboard isso volta a ser apenas texto renderizado pelo React.
  return /^'[=+\-@]/.test(limpo) ? limpo.slice(1) : limpo
}
