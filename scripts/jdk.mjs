import { existsSync } from 'node:fs'
import { spawnSync } from 'node:child_process'
import { homedir, platform } from 'node:os'
import { join } from 'node:path'

/**
 * O AGP 8.7 nao roda em JDK 25, e o JDK do sistema costuma ser mais novo que
 * isso. O Android Studio embarca um JBR 21 -- e o caminho mais confiavel.
 */
const CANDIDATOS = {
  darwin: [
    '/Applications/Android Studio.app/Contents/jbr/Contents/Home',
    join(homedir(), 'Applications/Android Studio.app/Contents/jbr/Contents/Home'),
  ],
  linux: [
    '/opt/android-studio/jbr',
    join(homedir(), 'android-studio/jbr'),
  ],
  win32: [
    'C:\\Program Files\\Android\\Android Studio\\jbr',
  ],
}

const VERSAO_MIN = 17
const VERSAO_MAX = 23

function versaoDo(javaHome) {
  const executavel = join(javaHome, 'bin', platform() === 'win32' ? 'java.exe' : 'java')
  if (!existsSync(executavel)) return null

  // `java -version` escreve em stderr, nao em stdout -- por isso lemos os dois.
  const resultado = spawnSync(executavel, ['-version'], { encoding: 'utf8' })
  const bruto = `${resultado.stdout ?? ''}${resultado.stderr ?? ''}`
  const achado = bruto.match(/version "(\d+)/)
  return achado ? Number(achado[1]) : null
}

const serve = (v) => v !== null && v >= VERSAO_MIN && v <= VERSAO_MAX

/** Resolve um JAVA_HOME compativel com o AGP, ou explica como resolver. */
export function resolverJavaHome() {
  if (process.env.JAVA_HOME && serve(versaoDo(process.env.JAVA_HOME))) {
    return process.env.JAVA_HOME
  }

  for (const caminho of CANDIDATOS[platform()] ?? []) {
    if (serve(versaoDo(caminho))) return caminho
  }

  const atual = process.env.JAVA_HOME
    ? `JAVA_HOME aponta para JDK ${versaoDo(process.env.JAVA_HOME) ?? '?'}`
    : 'JAVA_HOME nao esta definido'

  throw new Error(
    `Nenhum JDK compativel encontrado (preciso de ${VERSAO_MIN} a ${VERSAO_MAX}).\n` +
    `  ${atual}.\n` +
    `  Instale o Android Studio (traz um JBR 21) ou aponte JAVA_HOME para um JDK 17-21.`
  )
}
