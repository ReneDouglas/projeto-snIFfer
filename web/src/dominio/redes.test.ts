import { describe, expect, it } from 'vitest'
import { lerCsv } from './csv'
import { consolidarRelatorio, recalcularAlcancavel } from './redes'
import type { Ponto, RegistroRede } from './tipos'

function rede(parcial: Partial<RegistroRede> = {}): RegistroRede {
  return {
    idAluno: 'Ana',
    idDispositivo: 'disp-1',
    sessaoId: '1',
    dataLocal: '2026-08-10',
    hora: 11,
    andar: 'TERREO',
    ssid: 'IFPB-INFO5',
    bssid: 'AA:BB:CC:DD:EE:01',
    primeiraObservacao: 1,
    ultimaObservacao: 2,
    melhorRssi: -52,
    ultimoRssi: -55,
    qtdObservacoes: 3,
    ultimaPrecisaoM: 5,
    qtdOk: 0,
    qtdTimeout: 0,
    qtdPortalCativo: 0,
    qtdErroRede: 0,
    qtdSemWifi: 0,
    qtdLatencias: 0,
    somaLatenciasMs: 0,
    ultimaLatenciaMs: null,
    ultimoResultado: null,
    ultimoTeste: null,
    estadoValidacao: 'NAO_TESTADA',
    ultimaTentativa: null,
    arquivo: 'ana.csv',
    ...parcial,
  }
}

function ponto(parcial: Partial<Ponto> = {}): Ponto {
  return {
    idAluno: 'Ana',
    idDispositivo: 'disp-1',
    sessaoId: '1',
    instante: 1,
    dataLocal: '2026-08-10',
    hora: 11,
    latitude: -6.89,
    longitude: -38.54,
    precisaoM: 5,
    andar: 'TERREO',
    wifiConectado: false,
    ssid: null,
    bssid: null,
    rssi: null,
    canal: null,
    melhorRssiVisivel: null,
    deltaSticky: null,
    qtdApsVisiveis: 2,
    latenciaMs: null,
    resultadoTeste: 'SEM_WIFI',
    classificacao: 'CINZA',
    redesAbertas: 1,
    redesAbertasDetalhe: [
      { ssid: 'IFPB-INFO5', bssid: 'AA:BB:CC:DD:EE:02', rssi: -61 },
    ],
    melhorAbertaSsid: 'IFPB-INFO5',
    melhorAbertaRssi: -61,
    melhorAbertaVeredito: 'NAO_TESTADA',
    veredictoOrigem: null,
    classificacaoAlcancavel: 'VERMELHO',
    arquivo: 'ana.csv',
    ...parcial,
  }
}

describe('relatorio consolidado de redes', () => {
  it('separa teste direto, presuncao, falha de associacao e intermitencia', () => {
    const dados = consolidarRelatorio([
      rede({ qtdOk: 1, qtdTimeout: 1, qtdLatencias: 1, somaLatenciasMs: 40 }),
      rede({ bssid: 'AA:BB:CC:DD:EE:02' }),
      rede({
        ssid: 'Visitantes',
        bssid: 'AA:BB:CC:DD:EE:03',
        estadoValidacao: 'SEM_ASSOCIACAO',
      }),
      rede({ ssid: 'Livre', bssid: 'AA:BB:CC:DD:EE:04' }),
      rede({ ssid: 'SemSaida', bssid: 'AA:BB:CC:DD:EE:05', qtdErroRede: 1 }),
    ])

    expect(dados.detectadas).toBe(5)
    expect(dados.testadasDiretamente).toBe(2)
    expect(dados.presumidasPorSsid).toBe(1)
    expect(dados.semAssociacao).toBe(1)
    expect(dados.naoTestadas).toBe(1)
    expect(dados.semInternet).toBe(1)
    expect(dados.intermitentes).toBe(1)
    expect(dados.percentualValidacaoDireta).toBe(40)
    expect(dados.melhorConfirmada?.ssid).toBe('IFPB-INFO5')
  })
})

describe('recalculo retroativo da camada alcancavel', () => {
  it('usa sucesso de AP irmao pelo SSID na mesma data e hora', () => {
    const corrigido = recalcularAlcancavel(
      [ponto()],
      [rede({ qtdOk: 1, ultimoResultado: 'OK', estadoValidacao: 'TESTADA' })],
    )[0]

    expect(corrigido.classificacaoAlcancavel).toBe('VERDE')
    expect(corrigido.melhorAbertaVeredito).toBe('OK')
    expect(corrigido.veredictoOrigem).toBe('SSID')
  })

  it('nao mistura vereditos de horas diferentes', () => {
    const inalterado = recalcularAlcancavel(
      [ponto()],
      [rede({ hora: 10, qtdOk: 1, estadoValidacao: 'TESTADA' })],
    )[0]
    expect(inalterado.classificacaoAlcancavel).toBe('VERMELHO')
  })
})

describe('CSV misto', () => {
  it('separa linhas REDE das linhas PONTO', () => {
    const cabecalho = [
      'tipo_registro',
      'id_aluno',
      'id_dispositivo',
      'sessao_id',
      'timestamp',
      'latitude',
      'longitude',
      'precisao_m',
      'andar',
      'classificacao',
      'ssid',
      'bssid',
      'data_local',
      'hora_local',
      'primeira_observacao',
      'ultima_observacao',
      'melhor_rssi_rede',
      'ultimo_rssi_rede',
      'qtd_observacoes_rede',
      'qtd_ok',
      'qtd_timeout',
      'qtd_portal_cativo',
      'qtd_erro_rede',
      'qtd_sem_wifi',
      'qtd_latencias',
      'soma_latencias_ms',
      'estado_validacao',
    ]
    const ponto = [
      'PONTO',
      'Ana',
      'disp-1',
      '1',
      '2026-08-10T11:10:00-03:00',
      '-6.89',
      '-38.54',
      '5',
      'TERREO',
      'VERDE',
    ]
    const linhaRede = [
      'REDE',
      'Ana',
      'disp-1',
      '1',
      '',
      '',
      '',
      '',
      'TERREO',
      '',
      'IFPB-INFO5',
      'AA:BB:CC:DD:EE:01',
      '2026-08-10',
      '11',
      '2026-08-10T11:10:00-03:00',
      '2026-08-10T11:11:00-03:00',
      '-50',
      '-55',
      '3',
      '1',
      '0',
      '0',
      '0',
      '0',
      '1',
      '40',
      'TESTADA',
    ]
    const preencher = (linha: string[]) =>
      [...linha, ...Array(Math.max(0, cabecalho.length - linha.length)).fill('')].join(',')
    const resultado = lerCsv(
      `${cabecalho.join(',')}\n${preencher(ponto)}\n${preencher(linhaRede)}`,
      'novo.csv',
    )

    expect(resultado.avisos).toEqual([])
    expect(resultado.pontos).toHaveLength(1)
    expect(resultado.redes).toHaveLength(1)
    expect(resultado.redes[0].qtdOk).toBe(1)
  })
})
