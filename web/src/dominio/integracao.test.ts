import { readFileSync, readdirSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { lerCsv } from './csv'
import { apurar, filtrarPontos, opcoesDisponiveis, FILTROS_VAZIOS } from './filtros'
import { mesclar, RESOLUCAO_M } from './merge'
import type { Ponto } from './tipos'

const PASTA = join(import.meta.dirname, '..', '..', '..', 'dados', 'exemplos')

function carregarExemplos(): Ponto[] {
  const pontos: Ponto[] = []
  for (const arquivo of readdirSync(PASTA).filter((n) => n.endsWith('.csv'))) {
    const { pontos: lidos, avisos } = lerCsv(readFileSync(join(PASTA, arquivo), 'utf8'), arquivo)
    expect(avisos, `${arquivo} deveria ser lido sem avisos`).toEqual([])
    pontos.push(...lidos)
  }
  return pontos
}

describe('pipeline sobre os CSVs de exemplo', () => {
  const pontos = carregarExemplos()

  it('lê todos os arquivos dos três alunos', () => {
    expect(pontos).toHaveLength(255)
    expect(opcoesDisponiveis(pontos).alunos).toEqual(['Ana Ribeiro', 'Bruno Alves', 'Caio Nunes'])
  })

  it('reconhece as faixas horárias e os pavimentos', () => {
    const { horas, andares } = opcoesDisponiveis(pontos)
    expect(horas).toEqual([8, 9])
    expect([...andares].sort()).toEqual(['ANDAR_1', 'TERREO'])
  })

  it('o merge reduz pontos a células e alguma célula recebe mais de um aluno', () => {
    const celulas = apurar(pontos, FILTROS_VAZIOS)
    expect(celulas.length).toBeGreaterThan(0)
    expect(celulas.length).toBeLessThan(pontos.length)

    const compartilhadas = celulas.filter((c) => c.alunos.length > 1)
    expect(compartilhadas.length, 'as rotas foram desenhadas para se cruzarem').toBeGreaterThan(0)
  })

  it('cada célula tem tantos votos quanto amostras', () => {
    for (const celula of apurar(pontos, FILTROS_VAZIOS)) {
      const somaVotos = Object.values(celula.votos).reduce((a, b) => a + b, 0)
      expect(somaVotos).toBe(celula.amostras)
    }
  })

  it('filtrar por aluno produz subconjunto do total', () => {
    const total = apurar(pontos, FILTROS_VAZIOS)
    const soAna = apurar(pontos, { ...FILTROS_VAZIOS, alunos: ['Ana Ribeiro'] })
    expect(soAna.length).toBeGreaterThan(0)
    expect(soAna.length).toBeLessThan(total.length)
  })

  it('filtrar por hora separa as duas turmas de coleta', () => {
    const oito = filtrarPontos(pontos, { ...FILTROS_VAZIOS, horas: [8] })
    const nove = filtrarPontos(pontos, { ...FILTROS_VAZIOS, horas: [9] })
    expect(oito.length + nove.length).toBe(pontos.length)
    expect(nove.every((p) => p.andar === 'ANDAR_1')).toBe(true)
  })

  it('filtrar por qualidade nunca cria célula que não existia', () => {
    const total = apurar(pontos, FILTROS_VAZIOS)
    const chavesTotais = new Set(total.map((c) => c.chave))

    for (const qualidade of ['VERDE', 'AMARELO', 'VERMELHO', 'CINZA'] as const) {
      const recorte = apurar(pontos, { ...FILTROS_VAZIOS, qualidades: [qualidade] })
      for (const celula of recorte) {
        expect(chavesTotais.has(celula.chave)).toBe(true)
        expect(celula.classificacao).toBe(qualidade)
      }
    }
  })

  it('a soma dos recortes por qualidade reconstitui o total', () => {
    const total = apurar(pontos, FILTROS_VAZIOS)
    const soma = (['VERDE', 'AMARELO', 'VERMELHO', 'CINZA'] as const)
      .map((q) => apurar(pontos, { ...FILTROS_VAZIOS, qualidades: [q] }).length)
      .reduce((a, b) => a + b, 0)
    expect(soma).toBe(total.length)
  })

  it('a resolução de 3 m dá à regra da maioria o que decidir', () => {
    const medir = (resolucaoM: number) => {
      const celulas = mesclar(pontos, resolucaoM)
      return {
        celulas: celulas.length,
        // Proporção, não contagem: agregar reduz tanto o total de células que o
        // número absoluto de células disputadas CAI mesmo com a disputa ficando
        // mais frequente. É a fração que mede o efeito.
        fracaoComDisputa: celulas.filter((c) => c.amostras > 1).length / celulas.length,
      }
    }

    // Justifica o valor de RESOLUCAO_M: a 1 m (a regra original da 5ª casa
    // decimal) a apuração seria decorativa -- quase nenhuma célula teria com
    // quem disputar.
    const umMetro = medir(1)
    const escolhida = medir(RESOLUCAO_M)

    expect(umMetro.fracaoComDisputa).toBeLessThan(0.3)
    expect(escolhida.fracaoComDisputa).toBeGreaterThan(0.5)
    expect(escolhida.celulas).toBeLessThan(umMetro.celulas)
  })

  it('os exemplos trazem as colunas da camada alcançável', () => {
    expect(pontos.every((p) => p.classificacaoAlcancavel !== null)).toBe(true)
    expect(pontos.every((p) => p.redesAbertas > 0)).toBe(true)
    expect(new Set(pontos.map((p) => p.melhorAbertaSsid))).toContain('IFPB-Alunos')
  })

  /** O achado pedagógico: onde as camadas divergem, o celular escolheu errado. */
  it('as duas camadas divergem em parte do percurso', () => {
    const experiencia = apurar(pontos, { ...FILTROS_VAZIOS, camada: 'experiencia' })
    const alcancavel = apurar(pontos, { ...FILTROS_VAZIOS, camada: 'alcancavel' })

    const porChave = new Map(alcancavel.map((c) => [c.chave, c.classificacao]))
    const divergentes = experiencia.filter(
      (c) => porChave.has(c.chave) && porChave.get(c.chave) !== c.classificacao,
    )

    expect(experiencia.length).toBeGreaterThan(0)
    expect(alcancavel.length).toBeGreaterThan(0)
    expect(divergentes.length).toBeGreaterThan(0)
  })

  it('o filtro de precisão descarta os fixes ruins', () => {
    const todos = filtrarPontos(pontos, FILTROS_VAZIOS)
    const apertado = filtrarPontos(pontos, { ...FILTROS_VAZIOS, precisaoMaximaM: 10 })
    expect(apertado.length).toBeLessThan(todos.length)
    expect(apertado.every((p) => p.precisaoM !== null && p.precisaoM <= 10)).toBe(true)
  })
})
