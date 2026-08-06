import { copyFileSync, existsSync, mkdirSync, readFileSync, readdirSync, statSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { homedir, platform } from 'node:os'
import { join } from 'node:path'
import { gradle, RAIZ } from './gradle.mjs'
import { garantirKeystore } from './keystore.mjs'

const variante = (process.argv[2] ?? '').toLowerCase()
if (!['debug', 'release'].includes(variante)) {
  console.error('Uso: node scripts/apk.mjs debug|release')
  process.exit(1)
}

// A release precisa estar assinada antes de ser gerada, senao o Gradle produz
// um -unsigned.apk que nenhum aluno consegue instalar.
if (variante === 'release') {
  garantirKeystore({ silencioso: true })
}

const tarefa = variante === 'debug' ? 'assembleDebug' : 'assembleRelease'
gradle([tarefa])

const saidaGradle = join(RAIZ, 'app', 'build', 'outputs', 'apk', variante)
const encontrados = existsSync(saidaGradle)
  ? readdirSync(saidaGradle).filter((n) => n.endsWith('.apk'))
  : []

if (encontrados.length === 0) {
  console.error(`Nenhum APK em ${saidaGradle}`)
  process.exit(1)
}

const naoAssinado = encontrados.find((n) => n.includes('unsigned'))
if (variante === 'release' && naoAssinado) {
  console.error(`\nO Gradle gerou ${naoAssinado}: a configuracao de assinatura nao foi aplicada.`)
  console.error('Confira se keystore.properties existe na raiz do projeto.')
  process.exit(1)
}

const origem = join(saidaGradle, encontrados[0])

const versao = readFileSync(join(RAIZ, 'app', 'build.gradle.kts'), 'utf8')
  .match(/versionName\s*=\s*"([^"]+)"/)?.[1] ?? '0'

const destinoPasta = join(RAIZ, 'dist')
mkdirSync(destinoPasta, { recursive: true })
const nomeFinal = `sniffer-${versao}-${variante}.apk`
const destino = join(destinoPasta, nomeFinal)
copyFileSync(origem, destino)

const mb = (statSync(destino).size / (1024 * 1024)).toFixed(1)
console.log(`\nAPK: dist/${nomeFinal}  (${mb} MB)`)

if (variante === 'release') {
  verificarAssinatura(destino)
}

/** Confirma que o APK esta mesmo assinado -- e nao so nomeado como se estivesse. */
function verificarAssinatura(caminho) {
  const buildTools = join(homedir(), 'Library', 'Android', 'sdk', 'build-tools')
  const sdk = process.env.ANDROID_SDK_ROOT ?? process.env.ANDROID_HOME
  const pastas = [sdk ? join(sdk, 'build-tools') : null, buildTools].filter(Boolean)

  for (const pasta of pastas) {
    if (!existsSync(pasta)) continue
    const versoes = readdirSync(pasta).sort().reverse()
    for (const v of versoes) {
      const bin = join(pasta, v, platform() === 'win32' ? 'apksigner.bat' : 'apksigner')
      if (!existsSync(bin)) continue
      try {
        const saida = execFileSync(bin, ['verify', '--print-certs', caminho], { encoding: 'utf8' })
        const dono = saida.match(/Signer #1 certificate DN: (.+)/)?.[1] ?? '(desconhecido)'
        console.log(`Assinatura verificada -> ${dono}`)
      } catch (erro) {
        console.error(`\nAPK NAO passou na verificacao de assinatura:\n${erro.stdout || erro.message}`)
        process.exit(1)
      }
      return
    }
  }
  console.log('(apksigner nao encontrado; assinatura nao verificada)')
}
