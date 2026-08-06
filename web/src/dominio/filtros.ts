import { mesclar, RESOLUCAO_M } from './merge'
import type { Andar, Camada, Celula, Classificacao, Ponto } from './tipos'
import { classificacaoDe } from './tipos'

/** `null` significa "sem restrição" — mais claro que uma lista com tudo dentro. */
export interface Filtros {
  alunos: string[] | null
  horas: number[] | null
  andares: Andar[] | null
  precisaoMaximaM: number | null
  qualidades: Classificacao[] | null
  /** Qual leitura alimenta a apuração. Não é filtro: troca a pergunta do mapa. */
  camada: Camada
}

export const FILTROS_VAZIOS: Filtros = {
  alunos: null,
  horas: null,
  andares: null,
  precisaoMaximaM: null,
  qualidades: null,
  camada: 'experiencia',
}

/**
 * Filtros que escolhem QUAIS PONTOS participam da apuração. Rodam antes do merge.
 */
export function filtrarPontos(pontos: Ponto[], filtros: Filtros): Ponto[] {
  return pontos.filter((ponto) => {
    if (filtros.alunos && !filtros.alunos.includes(ponto.idAluno)) return false
    if (filtros.horas && !filtros.horas.includes(ponto.hora)) return false
    if (filtros.andares && !filtros.andares.includes(ponto.andar)) return false
    if (filtros.precisaoMaximaM !== null) {
      // Precisão desconhecida NÃO passa num filtro de precisão. Tratá-la como 0
      // faria o ponto sem informação sobreviver justamente ao filtro mais
      // apertado — o professor apertaria o limite achando que limpa ruído e
      // manteria só o que não se sabe.
      if (ponto.precisaoM === null) return false
      if (ponto.precisaoM > filtros.precisaoMaximaM) return false
    }
    return true
  })
}

/** Pontos que efetivamente votam na camada — os demais não têm o dado dela. */
export function pontosDaCamada(pontos: Ponto[], camada: Camada): Ponto[] {
  return pontos.filter((ponto) => classificacaoDe(ponto, camada) !== null)
}

/**
 * Filtro que escolhe QUAIS CÉLULAS aparecem. Roda depois do merge.
 */
export function filtrarCelulas(celulas: Celula[], filtros: Filtros): Celula[] {
  if (!filtros.qualidades) return celulas
  return celulas.filter((celula) => filtros.qualidades!.includes(celula.classificacao))
}

/**
 * Pipeline completo: seleciona os pontos, apura o grid, depois esconde células.
 *
 * A ORDEM É PARTE DA REGRA, não detalhe de implementação. Se a qualidade fosse
 * aplicada antes do merge, uma célula com 5 verdes e 2 vermelhos ficaria só com
 * os 2 vermelhos ao filtrar "somente vermelho" — e o mapa inventaria uma zona
 * morta que não existe. Aplicada depois, ela apenas esconde células já apuradas.
 */
export function apurar(pontos: Ponto[], filtros: Filtros): Celula[] {
  const selecionados = filtrarPontos(pontos, filtros)
  return filtrarCelulas(mesclar(selecionados, RESOLUCAO_M, filtros.camada), filtros)
}

/** Valores presentes nos dados, para montar os controles sem inventar opções. */
export function opcoesDisponiveis(pontos: Ponto[]) {
  const alunos = new Set<string>()
  const horas = new Set<number>()
  const andares = new Set<Andar>()

  for (const ponto of pontos) {
    alunos.add(ponto.idAluno)
    horas.add(ponto.hora)
    andares.add(ponto.andar)
  }

  return {
    alunos: [...alunos].sort((a, b) => a.localeCompare(b, 'pt-BR')),
    horas: [...horas].sort((a, b) => a - b),
    andares: [...andares],
  }
}

export const faixaHoraria = (hora: number) =>
  `${String(hora).padStart(2, '0')}h-${String((hora + 1) % 24).padStart(2, '0')}h`
