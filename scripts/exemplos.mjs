import { copyFileSync, mkdirSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { RAIZ } from './gradle.mjs'

/**
 * Gera CSVs de exemplo no formato exato do app, para testar o dashboard sem
 * precisar ir ao campus. Tres alunos com rotas que se cruzam de proposito --
 * so assim o merge por maioria tem o que resolver.
 */

const SAIDA = join(RAIZ, 'dados', 'exemplos')

/**
 * APs ficticios. Duas redes ABERTAS de proposito, uma com internet e outra sem:
 * e o que faz as camadas "experiencia" e "alcancavel" divergirem no exemplo.
 */
const PONTOS_ACESSO = [
  { lat: -6.89020, lon: -38.54455, potencia: -50, ssid: 'IFPB-Alunos', bssid: '00:1a:2b:3c:4d:01', temInternet: true },
  { lat: -6.88990, lon: -38.54392, potencia: -50, ssid: 'IFPB-Visitantes', bssid: '00:1a:2b:3c:4d:02', temInternet: false },
]

const METROS_LAT = 111320
const METROS_LON = 111320 * Math.cos((-6.89 * Math.PI) / 180)

const distanciaM = (a, b) =>
  Math.hypot((a.lat - b.lat) * METROS_LAT, (a.lon - b.lon) * METROS_LON)

/** Perda de percurso simplificada: cai ~20*log10(d) a partir de 1 m. */
function rssiDe(ap, posicao) {
  const d = Math.max(1, distanciaM(posicao, ap))
  return Math.round(ap.potencia - 20 * Math.log10(d))
}

/** Redes abertas audiveis daqui, da mais forte para a mais fraca. */
function abertasEm(posicao) {
  return PONTOS_ACESSO
    .map((ap) => ({ ...ap, rssi: rssiDe(ap, posicao) }))
    .filter((ap) => ap.rssi > -85)
    .sort((a, b) => b.rssi - a.rssi)
}

function rssiEm(posicao) {
  const abertas = abertasEm(posicao)
  return abertas.length > 0 ? abertas[0].rssi : -95
}

/** Matriz REDUZIDA: sinal + internet confirmada, sem latencia. */
function classificarAlcancavel(melhorComInternet, haAbertas) {
  if (melhorComInternet === null) return haAbertas ? 'VERMELHO' : 'CINZA'
  return melhorComInternet >= -65 ? 'VERDE' : 'AMARELO'
}

function classificar(rssi, latencia, resultado) {
  if (rssi === null) return 'CINZA'
  const sinal = rssi >= -65 ? 'FORTE' : rssi >= -80 ? 'FRACO' : 'MUITO_FRACO'
  const lat =
    resultado !== 'OK' || latencia === null ? 'RUIM' : latencia < 100 ? 'BOA' : latencia <= 400 ? 'LENTA' : 'RUIM'
  const matriz = {
    FORTE: { BOA: 'VERDE', LENTA: 'AMARELO', RUIM: 'VERMELHO' },
    FRACO: { BOA: 'AMARELO', LENTA: 'AMARELO', RUIM: 'VERMELHO' },
    MUITO_FRACO: { BOA: 'AMARELO', LENTA: 'VERMELHO', RUIM: 'VERMELHO' },
  }
  return matriz[sinal][lat]
}

/** Gerador determinístico: rodar duas vezes produz o mesmo exemplo. */
function aleatorio(semente) {
  let estado = semente
  return () => {
    estado = (estado * 1103515245 + 12345) & 0x7fffffff
    return estado / 0x7fffffff
  }
}

const CABECALHO =
  'id_aluno,id_dispositivo,sessao_id,timestamp,latitude,longitude,precisao_m,' +
  'andar,wifi_conectado,ssid,bssid,rssi,frequencia_mhz,canal,link_speed_mbps,' +
  'melhor_bssid_visivel,melhor_rssi_visivel,delta_sticky,qtd_aps_visiveis,' +
  'latencia_ms,resultado_teste,' +
  'redes_abertas,redes_abertas_detalhe,melhor_aberta_ssid,melhor_aberta_bssid,' +
  'melhor_aberta_rssi,melhor_aberta_veredito,veredito_origem,' +
  'classificacao,classificacao_alcancavel'

const escapar = (v) => (/[",\n]/.test(v) ? `"${v.replace(/"/g, '""')}"` : v)

function gerar({ aluno, arquivo, semente, hora, andar, inicio, fim, desvioM, passos }) {
  const rnd = aleatorio(semente)
  const dispositivo = `dispositivo-${semente}`
  const sessao = 1785900000000 + semente * 100000
  const linhas = [CABECALHO]

  for (let i = 0; i < passos; i++) {
    const t = i / (passos - 1)
    // Desvio lateral constante por aluno: rotas paralelas que se cruzam em parte.
    const desvio = desvioM / METROS_LAT
    const lat = inicio.lat + (fim.lat - inicio.lat) * t + desvio + (rnd() - 0.5) * 0.000012
    const lon = inicio.lon + (fim.lon - inicio.lon) * t + (rnd() - 0.5) * 0.000012

    const abertas = abertasEm({ lat, lon })
    const semCobertura = rnd() < 0.05
    const rssi = semCobertura ? null : rssiEm({ lat, lon })

    // Camada alcancavel: melhor rede aberta COM internet audivel daqui.
    const comInternet = abertas.filter((ap) => ap.temInternet)
    const melhorAberta = comInternet.length > 0 ? comInternet[0] : null
    // Sem nenhuma com internet, reporta a mais forte assim mesmo com o veredito
    // real -- senao a coluna nunca poderia valer SEM_INTERNET.
    const reportada = melhorAberta ?? (abertas.length > 0 ? abertas[0] : null)
    const alcancavel = classificarAlcancavel(
      melhorAberta ? melhorAberta.rssi : null,
      abertas.length > 0,
    )

    let resultado = 'OK'
    let latencia = Math.round(30 + rnd() * 90 + Math.max(0, -(rssi ?? -100) - 60) * 9)
    if (semCobertura) {
      resultado = 'SEM_WIFI'
      latencia = null
    } else if (rnd() < 0.06) {
      resultado = 'TIMEOUT'
      latencia = null
    }

    const classificacao = classificar(rssi, latencia, resultado)
    const instante = new Date(Date.UTC(2026, 7, 5, hora + 3, Math.floor(i * (45 / passos)), (i * 17) % 60))
    const carimbo = instante.toISOString().replace(/\.\d{3}Z$/, '-03:00').replace(/T(\d{2})/, (_, h) =>
      `T${String((Number(h) + 21) % 24).padStart(2, '0')}`,
    )

    linhas.push(
      [
        escapar(aluno),
        dispositivo,
        String(sessao),
        carimbo,
        lat.toFixed(7),
        lon.toFixed(7),
        (4 + rnd() * 14).toFixed(1),
        andar,
        String(!semCobertura),
        semCobertura ? '' : 'IFPB-Alunos',
        semCobertura ? '' : '00:1a:2b:3c:4d:5e',
        rssi === null ? '' : String(rssi),
        semCobertura ? '' : '2437',
        semCobertura ? '' : '6',
        semCobertura ? '' : '72',
        '',
        '',
        '',
        String(semCobertura ? 0 : 2 + Math.floor(rnd() * 4)),
        latencia === null ? '' : String(latencia),
        resultado,
        String(abertas.length),
        abertas.map((ap) => `${ap.ssid}~${ap.bssid}~${ap.rssi}`).join(';'),
        reportada ? reportada.ssid : '',
        reportada ? reportada.bssid : '',
        reportada ? String(reportada.rssi) : '',
        melhorAberta ? 'OK' : abertas.length > 0 ? 'SEM_INTERNET' : 'NAO_TESTADA',
        melhorAberta ? 'BSSID' : abertas.length > 0 ? 'SSID' : 'NENHUM',
        classificacao,
        alcancavel,
      ].join(','),
    )
  }

  mkdirSync(SAIDA, { recursive: true })
  writeFileSync(join(SAIDA, arquivo), `${linhas.join('\n')}\n`)
  return linhas.length - 1
}

const CORREDOR_INICIO = { lat: -6.89025, lon: -38.54465 }
const CORREDOR_FIM = { lat: -6.88985, lon: -38.54385 }

const alunos = [
  { aluno: 'Ana Ribeiro', arquivo: 'sniffer_ana_20260805_081500.csv', semente: 11, hora: 8, andar: 'TERREO', desvioM: 0, passos: 90 },
  { aluno: 'Bruno Alves', arquivo: 'sniffer_bruno_20260805_083000.csv', semente: 29, hora: 8, andar: 'TERREO', desvioM: 1.5, passos: 85 },
  { aluno: 'Caio Nunes', arquivo: 'sniffer_caio_20260805_093000.csv', semente: 47, hora: 9, andar: 'ANDAR_1', desvioM: -1.5, passos: 80 },
]

let total = 0
for (const config of alunos) {
  const linhas = gerar({ ...config, inicio: CORREDOR_INICIO, fim: CORREDOR_FIM })
  total += linhas
  console.log(`  ${config.arquivo.padEnd(42)} ${String(linhas).padStart(3)} pontos  ${config.aluno}`)
}

// Copia para o dashboard, que serve o botao "carregar exemplo" sem exigir que o
// professor cace arquivos no disco antes de ver como a coisa funciona.
const PUBLICO = join(RAIZ, 'web', 'public', 'exemplos')
mkdirSync(PUBLICO, { recursive: true })
for (const { arquivo } of alunos) {
  copyFileSync(join(SAIDA, arquivo), join(PUBLICO, arquivo))
}
writeFileSync(
  join(PUBLICO, 'index.json'),
  `${JSON.stringify(alunos.map((a) => a.arquivo), null, 2)}\n`,
)

console.log(`\n${total} pontos em dados/exemplos/ (e em web/public/exemplos/)`)
