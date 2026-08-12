import campanha from '../dados/campanha-publica.json'
import type { Andar, Classificacao, EstadoValidacao, Ponto, RegistroRede } from './tipos'

interface PontoPublico {
  dataLocal: string
  hora: number
  latitude: number
  longitude: number
  precisaoM: number | null
  andar: Andar
  classificacao: Classificacao
  classificacaoAlcancavel: Classificacao | null
}

interface RedePublica {
  dataLocal: string
  hora: number
  andar: Andar
  ssid: string
  bssid: string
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
  estadoValidacao: EstadoValidacao
}

interface CampanhaPublica {
  versao: number
  titulo: string
  descricao: string
  datas: string[]
  pontos: PontoPublico[]
  redes: RedePublica[]
}

const dados = campanha as CampanhaPublica
const ORIGEM_PUBLICA = 'campanha-publica'

export const CAMPANHA_PUBLICA = {
  titulo: dados.titulo,
  descricao: dados.descricao,
  datas: dados.datas,
  pontos: dados.pontos.map<Ponto>((ponto) => ({
    ...ponto,
    idAluno: ORIGEM_PUBLICA,
    idDispositivo: '',
    sessaoId: '',
    instante: 0,
    wifiConectado: false,
    ssid: null,
    bssid: null,
    rssi: null,
    canal: null,
    melhorRssiVisivel: null,
    deltaSticky: null,
    qtdApsVisiveis: 0,
    latenciaMs: null,
    resultadoTeste: '',
    redesAbertas: 0,
    redesAbertasDetalhe: [],
    melhorAbertaSsid: null,
    melhorAbertaRssi: null,
    melhorAbertaVeredito: null,
    veredictoOrigem: null,
    arquivo: ORIGEM_PUBLICA,
  })),
  redes: dados.redes.map<RegistroRede>((rede) => ({
    ...rede,
    idAluno: ORIGEM_PUBLICA,
    idDispositivo: '',
    sessaoId: '',
    primeiraObservacao: 0,
    ultimaObservacao: 0,
    ultimoTeste: null,
    ultimaTentativa: null,
    arquivo: ORIGEM_PUBLICA,
  })),
}
