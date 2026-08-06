import type { Camada, Celula, Classificacao, Ponto } from './tipos'
import { classificacaoDe, ORDEM_QUALIDADE } from './tipos'

/**
 * Lado da célula do grid, em metros. É também o raio do pincel no mapa.
 *
 * 3 m não é escolha estética: é o mesmo passo do filtro de deslocamento do app
 * (DESLOCAMENTO_MINIMO_M em ColetaService.kt). Grade mais fina que a cadência de
 * coleta não tem informação para representar — a 1 m quase toda célula receberia
 * uma amostra só e a regra da maioria não decidiria nada. Mais grossa joga
 * detalhe fora.
 *
 * Se o filtro de deslocamento do app mudar depois do teste de campo, este número
 * muda junto. O painel mostra "Amostras por célula" e "Células com disputa"
 * justamente para essa necessidade aparecer nos dados, e não por palpite.
 */
export const RESOLUCAO_M = 3

const METROS_POR_GRAU_LAT = 111_320

/**
 * Latitude de referência do campus. Fixá-la mantém a grade uniforme: se cada
 * ponto usasse a própria latitude no cálculo, células vizinhas teriam larguras
 * levemente diferentes e a borda entre elas ficaria instável.
 */
const LATITUDE_REFERENCIA = -6.89
const METROS_POR_GRAU_LON =
  METROS_POR_GRAU_LAT * Math.cos((LATITUDE_REFERENCIA * Math.PI) / 180)

/** Índices inteiros da célula na grade métrica. */
export function indicesDaCelula(latitude: number, longitude: number, resolucaoM: number) {
  return {
    i: Math.round((latitude * METROS_POR_GRAU_LAT) / resolucaoM),
    j: Math.round((longitude * METROS_POR_GRAU_LON) / resolucaoM),
  }
}

export function chaveDaCelula(latitude: number, longitude: number, resolucaoM: number): string {
  const { i, j } = indicesDaCelula(latitude, longitude, resolucaoM)
  return `${i}:${j}`
}

/** Meio lado da célula em graus — diferente em cada eixo, para o quadrado ser quadrado. */
export function meiaCelulaGraus(resolucaoM: number) {
  return {
    latitude: resolucaoM / 2 / METROS_POR_GRAU_LAT,
    longitude: resolucaoM / 2 / METROS_POR_GRAU_LON,
  }
}

/**
 * Junta os pontos de todos os alunos numa grade métrica e resolve o conflito
 * dentro de cada célula pela regra da maioria.
 *
 * Empate rebaixa: entre os mais votados, fica o pior. Empate VERDE/AMARELO dá
 * AMARELO, como manda o CONTEXTO.md. A lógica é conservadora de propósito — num
 * survey, errar para o lado otimista esconde problema.
 */
export function mesclar(
  pontos: Ponto[],
  resolucaoM: number,
  camada: Camada = 'experiencia',
): Celula[] {
  const acumulado = new Map<string, Celula>()

  for (const ponto of pontos) {
    // CSV antigo não traz a classificação alcançável. O ponto simplesmente não
    // vota nessa camada, em vez de entrar com um valor inventado.
    const classificacao = classificacaoDe(ponto, camada)
    if (classificacao === null) continue

    const { i, j } = indicesDaCelula(ponto.latitude, ponto.longitude, resolucaoM)
    const chave = `${i}:${j}`
    let celula = acumulado.get(chave)

    if (celula === undefined) {
      celula = {
        chave,
        latitude: (i * resolucaoM) / METROS_POR_GRAU_LAT,
        longitude: (j * resolucaoM) / METROS_POR_GRAU_LON,
        classificacao,
        amostras: 0,
        alunos: [],
        votos: { VERDE: 0, AMARELO: 0, VERMELHO: 0, CINZA: 0 },
        empate: false,
      }
      acumulado.set(chave, celula)
    }

    celula.amostras++
    celula.votos[classificacao]++
    if (!celula.alunos.includes(ponto.idAluno)) celula.alunos.push(ponto.idAluno)
  }

  for (const celula of acumulado.values()) {
    const apurado = apurarVotos(celula.votos)
    celula.classificacao = apurado.classificacao
    celula.empate = apurado.empate
  }

  return [...acumulado.values()]
}

/**
 * Maioria simples; empate escolhe o pior entre os empatados.
 *
 * [ORDEM_QUALIDADE] vai do melhor para o pior, então o último dos empatados é o
 * mais severo — é o que faz a classificação "cair um nível".
 */
export function apurarVotos(votos: Record<Classificacao, number>): {
  classificacao: Classificacao
  empate: boolean
} {
  const maximo = Math.max(...ORDEM_QUALIDADE.map((q) => votos[q]))
  const empatados = ORDEM_QUALIDADE.filter((q) => votos[q] === maximo)
  return {
    classificacao: empatados[empatados.length - 1],
    empate: empatados.length > 1,
  }
}
