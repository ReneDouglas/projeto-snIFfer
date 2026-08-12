/** As quatro classificações da matriz de decisão (seção 4 do CONTEXTO.md). */
export type Classificacao = 'VERDE' | 'AMARELO' | 'VERMELHO' | 'CINZA'

/**
 * Ordem de rebaixamento: VERDE é o melhor, CINZA o pior.
 *
 * O índice importa — é ele que resolve empate no merge, escolhendo o pior entre
 * os empatados ("a classificação cai um nível").
 */
export const ORDEM_QUALIDADE: Classificacao[] = ['VERDE', 'AMARELO', 'VERMELHO', 'CINZA']

export const ROTULO_QUALIDADE: Record<Classificacao, string> = {
  VERDE: 'Excelente',
  AMARELO: 'Regular',
  VERMELHO: 'Ruim',
  CINZA: 'Sem cobertura',
}

/**
 * Na camada alcançável a escala significa outra coisa: não há latência medida, e
 * a cor descreve a melhor rede aberta audível. "Ruim" ali não é "internet lenta",
 * é "havia rede aberta e nenhuma entregava internet".
 */
export const ROTULO_QUALIDADE_ALCANCAVEL: Record<Classificacao, string> = {
  VERDE: 'Rede boa alcançável',
  AMARELO: 'Rede fraca alcançável',
  VERMELHO: 'Nenhuma com internet',
  CINZA: 'Nenhuma rede aberta',
}

export const COR_QUALIDADE: Record<Classificacao, string> = {
  VERDE: '#2E7D32',
  AMARELO: '#F9A825',
  VERMELHO: '#C62828',
  CINZA: '#546E7A',
}

/**
 * Qual leitura o mapa está pintando.
 *
 * `experiencia` = o que a rede conectada entregou ali (matriz 3×3 completa).
 * `alcancavel` = a melhor rede aberta com internet audível ali (matriz reduzida).
 * A divergência entre as duas é o problema de seleção de rede.
 */
export type Camada = 'experiencia' | 'alcancavel'

export const ROTULO_CAMADA: Record<Camada, string> = {
  experiencia: 'Experiência',
  alcancavel: 'Alcançável',
}

export type Veredito = 'OK' | 'SEM_INTERNET' | 'NAO_TESTADA'

export type EstadoValidacao =
  | 'NAO_TESTADA'
  | 'AGUARDANDO'
  | 'TESTADA'
  | 'SEM_INTERNET'
  | 'SEM_ASSOCIACAO'
  | 'PULADA'

export type Andar = 'ANDAR_3' | 'ANDAR_2' | 'ANDAR_1' | 'TERREO' | 'ESCADAS'

export const ROTULO_ANDAR: Record<Andar, string> = {
  ANDAR_3: '3º andar',
  ANDAR_2: '2º andar',
  ANDAR_1: '1º andar',
  TERREO: 'Térreo',
  ESCADAS: 'Escadas',
}

export interface RedeOuvida {
  ssid: string
  bssid: string
  rssi: number
}

/** Uma linha do CSV exportado pelo app, já convertida. */
export interface Ponto {
  idAluno: string
  idDispositivo: string
  sessaoId: string
  /** Epoch millis, derivado do timestamp ISO do CSV. */
  instante: number
  /** Data local preservada do carimbo ISO, sem conversao pelo navegador. */
  dataLocal: string
  /** Hora local do dia (0-23), lida do próprio timestamp com seu offset. */
  hora: number
  latitude: number
  longitude: number
  /** `null` quando a coluna veio vazia. Ausência de dado nunca vira 0. */
  precisaoM: number | null
  andar: Andar
  wifiConectado: boolean
  ssid: string | null
  bssid: string | null
  rssi: number | null
  canal: number | null
  melhorRssiVisivel: number | null
  deltaSticky: number | null
  qtdApsVisiveis: number
  latenciaMs: number | null
  resultadoTeste: string
  classificacao: Classificacao

  // --- Camada "alcançável" (CSVs a partir de 30 colunas) ---

  /** Quantas redes sem senha foram ouvidas neste ponto. */
  redesAbertas: number
  redesAbertasDetalhe: RedeOuvida[]
  melhorAbertaSsid: string | null
  melhorAbertaRssi: number | null
  melhorAbertaVeredito: Veredito | null
  /** `BSSID` = medido naquele AP; `SSID` = presumido pela rede. */
  veredictoOrigem: string | null
  /**
   * `null` em CSVs antigos, que não traziam a coluna. Pontos assim ficam de fora
   * da camada alcançável em vez de fingir um valor que ninguém mediu.
   */
  classificacaoAlcancavel: Classificacao | null

  /** Arquivo de origem, para o usuário saber de onde veio cada coisa. */
  arquivo: string
}

/** Linha REDE do CSV novo. Nunca participa da votacao espacial do mapa. */
export interface RegistroRede {
  idAluno: string
  idDispositivo: string
  sessaoId: string
  dataLocal: string
  hora: number
  andar: Andar
  ssid: string
  bssid: string
  primeiraObservacao: number
  ultimaObservacao: number
  melhorRssi: number
  ultimoRssi: number
  qtdObservacoes: number
  ultimaPrecisaoM: number | null
  qtdOk: number
  qtdTimeout: number
  qtdPortalCativo: number
  qtdErroRede: number
  qtdSemWifi: number
  qtdLatencias: number
  somaLatenciasMs: number
  ultimaLatenciaMs: number | null
  ultimoResultado: string | null
  ultimoTeste: number | null
  estadoValidacao: EstadoValidacao
  ultimaTentativa: number | null
  arquivo: string
}

/** A classificação da camada pedida, ou `null` se o ponto não a tem. */
export function classificacaoDe(ponto: Ponto, camada: Camada): Classificacao | null {
  return camada === 'alcancavel' ? ponto.classificacaoAlcancavel : ponto.classificacao
}

export const rotuloQualidade = (q: Classificacao, camada: Camada): string =>
  camada === 'alcancavel' ? ROTULO_QUALIDADE_ALCANCAVEL[q] : ROTULO_QUALIDADE[q]

/** Uma célula de ~1 m² do grid, já com o conflito entre alunos resolvido. */
export interface Celula {
  /** Chave do grid: latitude e longitude arredondadas na 5ª casa. */
  chave: string
  latitude: number
  longitude: number
  classificacao: Classificacao
  /** Quantos pontos caíram aqui, somando todos os alunos. */
  amostras: number
  alunos: string[]
  /** Contagem por classificação, para o tooltip explicar a apuração. */
  votos: Record<Classificacao, number>
  /** true quando houve empate e a classificação foi rebaixada. */
  empate: boolean
}
