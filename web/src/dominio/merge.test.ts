import { describe, expect, it } from 'vitest'
import { apurarVotos, chaveDaCelula, meiaCelulaGraus, mesclar } from './merge'
import { apurar, filtrarPontos } from './filtros'
import { FILTROS_VAZIOS } from './filtros'
import { deduplicar, lerCsv } from './csv'
import type { Classificacao, Ponto } from './tipos'

function ponto(parcial: Partial<Ponto> = {}): Ponto {
  return {
    idAluno: 'Ana',
    idDispositivo: 'disp-1',
    sessaoId: '1',
    instante: Date.parse('2026-08-05T08:10:00-03:00'),
    dataLocal: '2026-08-05',
    hora: 8,
    latitude: -6.89006,
    longitude: -38.54452,
    precisaoM: 5,
    andar: 'TERREO',
    wifiConectado: true,
    ssid: 'IFPB',
    bssid: 'aa:bb',
    rssi: -60,
    canal: 6,
    melhorRssiVisivel: null,
    deltaSticky: null,
    qtdApsVisiveis: 3,
    latenciaMs: 50,
    resultadoTeste: 'OK',
    classificacao: 'VERDE',
    redesAbertas: 2,
    redesAbertasDetalhe: [],
    melhorAbertaSsid: 'IFPB',
    melhorAbertaRssi: -55,
    melhorAbertaVeredito: 'OK',
    veredictoOrigem: 'BSSID',
    classificacaoAlcancavel: 'VERDE',
    arquivo: 'teste.csv',
    ...parcial,
  }
}

const votos = (v: Partial<Record<Classificacao, number>>) => ({
  VERDE: 0,
  AMARELO: 0,
  VERMELHO: 0,
  CINZA: 0,
  ...v,
})

describe('apuração dentro da célula', () => {
  it('maioria simples vence', () => {
    expect(apurarVotos(votos({ VERDE: 3, VERMELHO: 1 })).classificacao).toBe('VERDE')
  })

  it('empate entre VERDE e AMARELO resulta em AMARELO', () => {
    const apurado = apurarVotos(votos({ VERDE: 2, AMARELO: 2 }))
    expect(apurado.classificacao).toBe('AMARELO')
    expect(apurado.empate).toBe(true)
  })

  it('empate entre AMARELO e VERMELHO resulta em VERMELHO', () => {
    expect(apurarVotos(votos({ AMARELO: 5, VERMELHO: 5 })).classificacao).toBe('VERMELHO')
  })

  it('empate triplo escolhe o pior dos empatados', () => {
    expect(apurarVotos(votos({ VERDE: 2, AMARELO: 2, VERMELHO: 2 })).classificacao).toBe('VERMELHO')
  })

  it('CINZA é o pior nível: empate com VERMELHO cai para CINZA', () => {
    expect(apurarVotos(votos({ VERMELHO: 1, CINZA: 1 })).classificacao).toBe('CINZA')
  })

  it('sem empate não marca empate', () => {
    expect(apurarVotos(votos({ AMARELO: 4, CINZA: 1 })).empate).toBe(false)
  })
})

describe('grid espacial', () => {
  it('agrupa coordenadas dentro do mesmo metro quadrado', () => {
    expect(chaveDaCelula(-6.890061, -38.544521, 1)).toBe(chaveDaCelula(-6.890064, -38.544519, 1))
  })

  it('separa coordenadas de metros diferentes', () => {
    expect(chaveDaCelula(-6.89006, -38.54452, 1)).not.toBe(chaveDaCelula(-6.89009, -38.54452, 1))
  })

  it('mescla alunos diferentes na mesma célula', () => {
    const celulas = mesclar(
      [
        ponto({ idAluno: 'Ana', classificacao: 'VERDE' }),
        ponto({ idAluno: 'Bruno', classificacao: 'VERDE' }),
        ponto({ idAluno: 'Caio', classificacao: 'VERMELHO' }),
      ],
      1,
    )
    expect(celulas).toHaveLength(1)
    expect(celulas[0].classificacao).toBe('VERDE')
    expect(celulas[0].amostras).toBe(3)
    expect(celulas[0].alunos).toEqual(['Ana', 'Bruno', 'Caio'])
  })

  it('mantém células distintas separadas', () => {
    expect(mesclar([ponto(), ponto({ latitude: -6.89123 })], 1)).toHaveLength(2)
  })
})

describe('resolução do grid', () => {
  /** Cinco pontos espaçados ~2,2 m em latitude: separados a 1 m, juntos a 10 m. */
  const trilha = [0, 1, 2, 3, 4].map((i) => ponto({ latitude: -6.89006 - i * 0.00002 }))

  it('a 1 m cada ponto fica na própria célula', () => {
    expect(mesclar(trilha, 1)).toHaveLength(5)
  })

  it('resoluções maiores agregam mais pontos por célula', () => {
    // A média é a afirmação robusta. Contar células exatas seria frágil: onde a
    // borda da grade cai em relação à trilha muda o total em uma unidade.
    const amostrasPorCelula = (resolucaoM: number) =>
      trilha.length / mesclar(trilha, resolucaoM).length

    expect(amostrasPorCelula(3)).toBeGreaterThan(amostrasPorCelula(1))
    expect(amostrasPorCelula(10)).toBeGreaterThanOrEqual(amostrasPorCelula(3))
    expect(mesclar(trilha, 10).length).toBeLessThan(mesclar(trilha, 1).length)
  })

  it('agregar preserva o total de amostras', () => {
    for (const resolucao of [1, 3, 5, 10]) {
      const total = mesclar(trilha, resolucao).reduce((s, c) => s + c.amostras, 0)
      expect(total).toBe(trilha.length)
    }
  })

  it('a célula é quadrada em metros, não em graus', () => {
    // Um grau de longitude é ~0,7% mais curto que um de latitude nesta latitude,
    // então meios-lados iguais em graus dariam um retângulo, não um quadrado.
    const meia = meiaCelulaGraus(10)
    expect(meia.longitude).toBeGreaterThan(meia.latitude)
    const ladoLatM = meia.latitude * 2 * 111320
    const ladoLonM = meia.longitude * 2 * 111320 * Math.cos((-6.89 * Math.PI) / 180)
    expect(ladoLatM).toBeCloseTo(10, 6)
    expect(ladoLonM).toBeCloseTo(10, 6)
  })
})

describe('ordem dos filtros', () => {
  const dados = [
    ponto({ idAluno: 'Ana', classificacao: 'VERDE' }),
    ponto({ idAluno: 'Bruno', classificacao: 'VERDE' }),
    ponto({ idAluno: 'Caio', classificacao: 'VERDE' }),
    ponto({ idAluno: 'Duda', classificacao: 'VERMELHO' }),
    ponto({ idAluno: 'Eva', classificacao: 'VERMELHO' }),
  ]

  it('filtrar por qualidade NÃO reabre a apuração', () => {
    // A célula é VERDE por 3 a 2. Pedir "somente vermelho" deve esconder a
    // célula -- e nunca transformá-la em vermelha por sobrar só os 2 votos.
    const somenteVermelho = apurar(dados, { ...FILTROS_VAZIOS, qualidades: ['VERMELHO'] })
    expect(somenteVermelho).toHaveLength(0)

    const somenteVerde = apurar(dados, { ...FILTROS_VAZIOS, qualidades: ['VERDE'] })
    expect(somenteVerde).toHaveLength(1)
    expect(somenteVerde[0].classificacao).toBe('VERDE')
  })

  it('filtrar por aluno reabre a apuração, porque muda quem votou', () => {
    const soDuda = apurar(dados, { ...FILTROS_VAZIOS, alunos: ['Duda'] })
    expect(soDuda).toHaveLength(1)
    expect(soDuda[0].classificacao).toBe('VERMELHO')
  })

  it('filtra por faixa horária', () => {
    const mistos = [ponto({ hora: 8 }), ponto({ hora: 9, latitude: -6.89123 })]
    expect(filtrarPontos(mistos, { ...FILTROS_VAZIOS, horas: [9] })).toHaveLength(1)
  })

  it('filtra por precisão do GPS', () => {
    const mistos = [ponto({ precisaoM: 8 }), ponto({ precisaoM: 45 })]
    expect(filtrarPontos(mistos, { ...FILTROS_VAZIOS, precisaoMaximaM: 20 })).toHaveLength(1)
  })

  it('filtros se combinam com E lógico', () => {
    const mistos = [
      ponto({ idAluno: 'Ana', hora: 8, andar: 'TERREO' }),
      ponto({ idAluno: 'Ana', hora: 9, andar: 'TERREO', latitude: -6.8912 }),
      ponto({ idAluno: 'Bruno', hora: 8, andar: 'TERREO', latitude: -6.8913 }),
    ]
    const alvo = filtrarPontos(mistos, { ...FILTROS_VAZIOS, alunos: ['Ana'], horas: [8] })
    expect(alvo).toHaveLength(1)
    expect(alvo[0].idAluno).toBe('Ana')
  })
})

describe('camadas', () => {
  /** Mesmo lugar: a rede conectada era ruim, mas havia uma aberta boa audível. */
  const divergentes = [
    ponto({ classificacao: 'VERMELHO', classificacaoAlcancavel: 'VERDE' }),
    ponto({ classificacao: 'VERMELHO', classificacaoAlcancavel: 'VERDE' }),
  ]

  it('a mesma célula tem cores diferentes nas duas camadas', () => {
    const experiencia = apurar(divergentes, { ...FILTROS_VAZIOS, camada: 'experiencia' })
    const alcancavel = apurar(divergentes, { ...FILTROS_VAZIOS, camada: 'alcancavel' })

    expect(experiencia[0].classificacao).toBe('VERMELHO')
    expect(alcancavel[0].classificacao).toBe('VERDE')
    expect(experiencia[0].chave).toBe(alcancavel[0].chave)
  })

  it('a apuração por maioria vale dentro de cada camada', () => {
    const mistos = [
      ponto({ classificacaoAlcancavel: 'VERDE' }),
      ponto({ classificacaoAlcancavel: 'VERDE' }),
      ponto({ classificacaoAlcancavel: 'VERMELHO' }),
    ]
    const alcancavel = apurar(mistos, { ...FILTROS_VAZIOS, camada: 'alcancavel' })
    expect(alcancavel[0].classificacao).toBe('VERDE')
    expect(alcancavel[0].votos.VERDE).toBe(2)
  })

  /**
   * Ponto vindo de CSV antigo (22 colunas) não tem classificação alcançável.
   * Ele some dessa camada em vez de entrar com um valor que ninguém mediu.
   */
  it('ponto sem dado de alcançável não vota nessa camada', () => {
    const antigos = [ponto({ classificacaoAlcancavel: null })]

    expect(apurar(antigos, { ...FILTROS_VAZIOS, camada: 'experiencia' })).toHaveLength(1)
    expect(apurar(antigos, { ...FILTROS_VAZIOS, camada: 'alcancavel' })).toHaveLength(0)
  })

  it('mistura de CSV antigo e novo: só os novos aparecem em alcançável', () => {
    const mistos = [
      ponto({ classificacaoAlcancavel: null }),
      ponto({ latitude: -6.8912, classificacaoAlcancavel: 'AMARELO' }),
    ]
    const alcancavel = apurar(mistos, { ...FILTROS_VAZIOS, camada: 'alcancavel' })
    expect(alcancavel).toHaveLength(1)
    expect(alcancavel[0].classificacao).toBe('AMARELO')
  })

  it('filtro de qualidade se aplica à camada escolhida', () => {
    const soVerdeAlcancavel = apurar(divergentes, {
      ...FILTROS_VAZIOS,
      camada: 'alcancavel',
      qualidades: ['VERDE'],
    })
    const soVerdeExperiencia = apurar(divergentes, {
      ...FILTROS_VAZIOS,
      camada: 'experiencia',
      qualidades: ['VERDE'],
    })

    expect(soVerdeAlcancavel).toHaveLength(1)
    expect(soVerdeExperiencia).toHaveLength(0)
  })
})

describe('leitura do CSV', () => {
  const cabecalho =
    'id_aluno,id_dispositivo,sessao_id,timestamp,latitude,longitude,precisao_m,' +
    'andar,wifi_conectado,ssid,bssid,rssi,frequencia_mhz,canal,link_speed_mbps,' +
    'melhor_bssid_visivel,melhor_rssi_visivel,delta_sticky,qtd_aps_visiveis,' +
    'latencia_ms,resultado_teste,classificacao'

  const linha =
    'Ana,disp-1,1785,2026-08-05T08:51:33-03:00,-6.8900600,-38.5448983,5.0,' +
    'TERREO,true,IFPB,00:11:22:33:44:55,-60,2437,6,72,' +
    ',,,3,45,OK,VERDE'

  it('lê uma linha válida', () => {
    const { pontos, avisos } = lerCsv(`${cabecalho}\n${linha}`, 'ana.csv')
    expect(avisos).toEqual([])
    expect(pontos).toHaveLength(1)
    expect(pontos[0].idAluno).toBe('Ana')
    expect(pontos[0].classificacao).toBe('VERDE')
    expect(pontos[0].latenciaMs).toBe(45)
  })

  it('campos vazios viram null, não zero', () => {
    const { pontos } = lerCsv(`${cabecalho}\n${linha}`, 'ana.csv')
    expect(pontos[0].deltaSticky).toBeNull()
    expect(pontos[0].melhorRssiVisivel).toBeNull()
  })

  it('usa a hora do carimbo, não a do navegador', () => {
    const { pontos } = lerCsv(`${cabecalho}\n${linha}`, 'ana.csv')
    expect(pontos[0].hora).toBe(8)
  })

  it('preserva vírgula dentro de campo entre aspas', () => {
    const comVirgula = linha.replace(/^Ana/, '"Silva, Ana"')
    const { pontos } = lerCsv(`${cabecalho}\n${comVirgula}`, 'ana.csv')
    expect(pontos[0].idAluno).toBe('Silva, Ana')
  })

  it('aceita CSV que voltou do Excel com ponto e vírgula', () => {
    const pv = `${cabecalho.replace(/,/g, ';')}\n${linha.replace(/,/g, ';')}`
    const { pontos } = lerCsv(pv, 'excel.csv')
    expect(pontos).toHaveLength(1)
    expect(pontos[0].idAluno).toBe('Ana')
  })

  it('rejeita arquivo que não é do SnIFfer', () => {
    const { pontos, avisos } = lerCsv('a,b,c\n1,2,3', 'lista.csv')
    expect(pontos).toHaveLength(0)
    expect(avisos[0]).toContain('não parece um CSV do SnIFfer')
  })

  it('descarta linha com classificação desconhecida', () => {
    const ruim = linha.replace(/VERDE$/, 'ROXO')
    const { pontos, avisos } = lerCsv(`${cabecalho}\n${ruim}`, 'ana.csv')
    expect(pontos).toHaveLength(0)
    expect(avisos.length).toBeGreaterThan(0)
  })

  // --- CSV de 30 colunas, com a camada alcançável ---

  const cabecalho30 =
    `${cabecalho},redes_abertas,redes_abertas_detalhe,melhor_aberta_ssid,` +
    'melhor_aberta_bssid,melhor_aberta_rssi,melhor_aberta_veredito,' +
    'veredito_origem,classificacao_alcancavel'

  const linha30 = `${linha},3,IFPB~aa:bb~-52,IFPB,aa:bb,-52,OK,BSSID,AMARELO`

  it('lê as colunas da camada alcançável', () => {
    const { pontos, avisos } = lerCsv(`${cabecalho30}\n${linha30}`, 'ana.csv')
    expect(avisos).toEqual([])
    expect(pontos[0].redesAbertas).toBe(3)
    expect(pontos[0].melhorAbertaSsid).toBe('IFPB')
    expect(pontos[0].melhorAbertaRssi).toBe(-52)
    expect(pontos[0].melhorAbertaVeredito).toBe('OK')
    expect(pontos[0].veredictoOrigem).toBe('BSSID')
    expect(pontos[0].classificacaoAlcancavel).toBe('AMARELO')
  })

  /** Retrocompatibilidade: os CSVs já coletados têm de continuar abrindo. */
  it('CSV antigo de 22 colunas continua sendo aceito', () => {
    const { pontos, avisos } = lerCsv(`${cabecalho}\n${linha}`, 'antigo.csv')
    expect(avisos).toEqual([])
    expect(pontos).toHaveLength(1)
    expect(pontos[0].classificacao).toBe('VERDE')
    expect(pontos[0].classificacaoAlcancavel).toBeNull()
    expect(pontos[0].redesAbertas).toBe(0)
  })

  it('veredito inválido vira null em vez de sujar o dado', () => {
    const torto = linha30.replace(',OK,BSSID,', ',TALVEZ,BSSID,')
    const { pontos } = lerCsv(`${cabecalho30}\n${torto}`, 'ana.csv')
    expect(pontos[0].melhorAbertaVeredito).toBeNull()
  })

  // --- robustez do parser ---

  it('precisao vazia vira null, nunca zero', () => {
    const semPrecisao = linha.replace(',5.0,TERREO,', ',,TERREO,')
    const { pontos } = lerCsv(`${cabecalho}\n${semPrecisao}`, 'ana.csv')
    expect(pontos[0].precisaoM).toBeNull()
  })

  /** Um CSV reaberto e salvo no Excel perde o formato ISO e o fuso do carimbo. */
  it('descarta timestamp reescrito pelo Excel em vez de adivinhar a hora', () => {
    const excel = linha.replace('2026-08-05T08:51:33-03:00', '05/08/2026 08:51')
    const { pontos, avisos } = lerCsv(`${cabecalho}\n${excel}`, 'excel.csv')
    expect(pontos).toHaveLength(0)
    expect(avisos.length).toBeGreaterThan(0)
  })

  it('timestamp sem offset também é descartado', () => {
    const semFuso = linha.replace('2026-08-05T08:51:33-03:00', '2026-08-05T08:51:33')
    expect(lerCsv(`${cabecalho}\n${semFuso}`, 'x.csv').pontos).toHaveLength(0)
  })

  it('latitude com ponto decimal não é confundida com separador de milhar', () => {
    const { pontos } = lerCsv(`${cabecalho}\n${linha}`, 'ana.csv')
    expect(pontos[0].latitude).toBeCloseTo(-6.89006, 5)
  })

  it('numero em formato pt-BR com milhar é lido corretamente', () => {
    const ptbr = linha.replace(',45,OK,VERDE', ',"1.234,5",OK,VERDE')
    const { pontos } = lerCsv(`${cabecalho}\n${ptbr}`, 'ana.csv')
    expect(pontos[0].latenciaMs).toBeCloseTo(1234.5, 1)
  })
})

describe('deduplicação entre arquivos', () => {
  /**
   * O app exporta o histórico INTEIRO a cada exportação. Dois exports do mesmo
   * aluno chegam como arquivos diferentes com os mesmos pontos dentro.
   */
  it('remove o mesmo ponto vindo de dois arquivos', () => {
    const original = ponto({ arquivo: 'ana_0930.csv' })
    const reexportado = { ...original, arquivo: 'ana_1100.csv' }

    const { pontos: unicos, removidos } = deduplicar([original, reexportado])
    expect(unicos).toHaveLength(1)
    expect(removidos).toBe(1)
  })

  it('mantém pontos distintos do mesmo dispositivo', () => {
    const a = ponto({ instante: 1000 })
    const b = ponto({ instante: 2000 })
    expect(deduplicar([a, b]).pontos).toHaveLength(2)
  })

  it('mantém pontos de dispositivos diferentes no mesmo instante', () => {
    const a = ponto({ idDispositivo: 'disp-1' })
    const b = ponto({ idDispositivo: 'disp-2' })
    expect(deduplicar([a, b]).pontos).toHaveLength(2)
  })

  /** Sem isto, o voto duplicado desempata para o lado otimista. */
  it('a duplicata não vira voto extra na apuração', () => {
    const verde = ponto({ idAluno: 'Ana', classificacao: 'VERDE' })
    const duplicado = { ...verde, arquivo: 'ana_de_novo.csv' }
    const vermelho = ponto({
      idAluno: 'Bruno',
      idDispositivo: 'disp-2',
      classificacao: 'VERMELHO',
    })

    const comDuplicata = apurar([verde, duplicado, vermelho], FILTROS_VAZIOS)
    expect(comDuplicata[0].classificacao).toBe('VERDE')

    const { pontos: limpos } = deduplicar([verde, duplicado, vermelho])
    const semDuplicata = apurar(limpos, FILTROS_VAZIOS)
    // Empate 1×1 rebaixa para o pior.
    expect(semDuplicata[0].classificacao).toBe('VERMELHO')
  })
})

describe('filtro de precisão', () => {
  it('precisão desconhecida não passa num filtro de precisão', () => {
    const semDado = [ponto({ precisaoM: null })]
    expect(filtrarPontos(semDado, FILTROS_VAZIOS)).toHaveLength(1)
    expect(filtrarPontos(semDado, { ...FILTROS_VAZIOS, precisaoMaximaM: 20 })).toHaveLength(0)
  })
})
