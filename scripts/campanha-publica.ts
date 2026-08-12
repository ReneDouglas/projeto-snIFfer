import { mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { dirname, relative, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'
import { deduplicar, deduplicarRedes, lerCsv } from '../web/src/dominio/csv'
import { recalcularAlcancavel } from '../web/src/dominio/redes'
import type { Ponto, RegistroRede } from '../web/src/dominio/tipos'

const raiz = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const pastaColeta = resolve(raiz, 'dados/campo/relatorios-campo-alunos')
const destino = resolve(raiz, 'web/src/dados/campanha-publica.json')

function dentroDaRaiz(caminho: string): string {
  const trecho = relative(raiz, caminho)
  if (trecho === '' || trecho === '..' || trecho.startsWith(`..${sep}`) || resolve(caminho) !== caminho) {
    throw new Error(`Caminho fora do projeto: ${caminho}`)
  }
  return caminho
}

const arquivos = readdirSync(dentroDaRaiz(pastaColeta), { withFileTypes: true })
  .filter((entrada) => entrada.isFile() && entrada.name.toLowerCase().endsWith('.csv'))
  .map((entrada) => entrada.name)
  .sort((a, b) => a.localeCompare(b, 'pt-BR'))

if (arquivos.length === 0) {
  throw new Error(`Nenhum CSV encontrado em ${pastaColeta}`)
}

const pontosLidos: Ponto[] = []
const redesLidas: RegistroRede[] = []
const identificadoresPrivados = new Set<string>()

for (const arquivo of arquivos) {
  const caminho = dentroDaRaiz(resolve(pastaColeta, arquivo))
  const resultado = lerCsv(readFileSync(caminho, 'utf8'), arquivo)
  if (resultado.avisos.length > 0) {
    throw new Error(`Falha ao preparar ${arquivo}:\n${resultado.avisos.join('\n')}`)
  }

  for (const ponto of resultado.pontos) {
    ;[ponto.idAluno, ponto.idDispositivo, ponto.sessaoId, ponto.arquivo]
      .filter(Boolean)
      .forEach((valor) => identificadoresPrivados.add(valor))
  }
  for (const rede of resultado.redes) {
    ;[rede.idAluno, rede.idDispositivo, rede.sessaoId, rede.arquivo]
      .filter(Boolean)
      .forEach((valor) => identificadoresPrivados.add(valor))
  }

  pontosLidos.push(...resultado.pontos)
  redesLidas.push(...resultado.redes)
}

const pontosUnicos = deduplicar(pontosLidos)
const redesUnicas = deduplicarRedes(redesLidas)
const pontosCorrigidos = recalcularAlcancavel(pontosUnicos.pontos, redesUnicas.redes)

const pontosPublicos = pontosCorrigidos
  .map((ponto) => ({
    dataLocal: ponto.dataLocal,
    hora: ponto.hora,
    latitude: ponto.latitude,
    longitude: ponto.longitude,
    precisaoM: ponto.precisaoM,
    andar: ponto.andar,
    classificacao: ponto.classificacao,
    classificacaoAlcancavel: ponto.classificacaoAlcancavel,
  }))
  .sort((a, b) =>
    a.dataLocal.localeCompare(b.dataLocal) ||
    a.hora - b.hora ||
    a.andar.localeCompare(b.andar) ||
    a.latitude - b.latitude ||
    a.longitude - b.longitude,
  )

const redesPublicas = redesUnicas.redes
  .map((rede) => ({
    dataLocal: rede.dataLocal,
    hora: rede.hora,
    andar: rede.andar,
    ssid: rede.ssid,
    bssid: rede.bssid,
    melhorRssi: rede.melhorRssi,
    ultimoRssi: rede.ultimoRssi,
    qtdObservacoes: rede.qtdObservacoes,
    ultimaPrecisaoM: rede.ultimaPrecisaoM,
    qtdOk: rede.qtdOk,
    qtdTimeout: rede.qtdTimeout,
    qtdPortalCativo: rede.qtdPortalCativo,
    qtdErroRede: rede.qtdErroRede,
    qtdSemWifi: rede.qtdSemWifi,
    qtdLatencias: rede.qtdLatencias,
    somaLatenciasMs: rede.somaLatenciasMs,
    ultimaLatenciaMs: rede.ultimaLatenciaMs,
    ultimoResultado: rede.ultimoResultado,
    estadoValidacao: rede.estadoValidacao,
  }))
  .sort((a, b) =>
    a.dataLocal.localeCompare(b.dataLocal) ||
    a.hora - b.hora ||
    a.andar.localeCompare(b.andar) ||
    a.ssid.localeCompare(b.ssid, 'pt-BR') ||
    a.bssid.localeCompare(b.bssid),
  )

const datas = [...new Set(pontosPublicos.map((ponto) => ponto.dataLocal))].sort()
const campanha = {
  versao: 1,
  titulo: 'Campanha de cobertura Wi-Fi do IFPB Campus Cajazeiras',
  descricao: 'Coleta realizada por estudantes na disciplina Redes de Computadores.',
  datas,
  pontos: pontosPublicos,
  redes: redesPublicas,
}

const json = `${JSON.stringify(campanha)}\n`
const chavesProibidas = ['idAluno', 'idDispositivo', 'sessaoId', 'arquivo', 'instante']
for (const chave of chavesProibidas) {
  if (json.includes(`"${chave}"`)) throw new Error(`Campo privado presente na saída: ${chave}`)
}
for (const identificador of identificadoresPrivados) {
  if (identificador.length >= 4 && json.includes(identificador)) {
    throw new Error('Um identificador privado permaneceu no conjunto público.')
  }
}

mkdirSync(dirname(dentroDaRaiz(destino)), { recursive: true })
writeFileSync(destino, json, { encoding: 'utf8', mode: 0o644 })

console.log(`Campanha pública gerada a partir de ${arquivos.length} CSVs cumulativos.`)
console.log(`Pontos: ${pontosPublicos.length} (${pontosUnicos.removidos} duplicados removidos).`)
console.log(`Redes: ${redesPublicas.length} (${redesUnicas.removidas} duplicadas removidas).`)
console.log(`Saída anonimizada: ${relative(raiz, destino)}`)
