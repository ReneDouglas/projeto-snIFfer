import { spawnSync } from 'node:child_process'
import { platform } from 'node:os'
import { fileURLToPath } from 'node:url'
import { dirname, join, resolve } from 'node:path'
import { resolverJavaHome } from './jdk.mjs'

export const RAIZ = resolve(dirname(fileURLToPath(import.meta.url)), '..')

/** Roda o wrapper do Gradle com um JDK que o AGP aceita. */
export function gradle(tarefas, { silencioso = false } = {}) {
  const javaHome = resolverJavaHome()
  const wrapper = join(RAIZ, platform() === 'win32' ? 'gradlew.bat' : 'gradlew')

  if (!silencioso) {
    console.log(`> gradlew ${tarefas.join(' ')}  (JDK em ${javaHome})`)
  }

  const resultado = spawnSync(wrapper, tarefas, {
    cwd: RAIZ,
    stdio: 'inherit',
    env: { ...process.env, JAVA_HOME: javaHome },
  })

  if (resultado.error) throw resultado.error
  if (resultado.status !== 0) process.exit(resultado.status ?? 1)
}

// Uso direto: node scripts/gradle.mjs <tarefas...>
if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const tarefas = process.argv.slice(2)
  if (tarefas.length === 0) {
    console.error('Informe ao menos uma tarefa. Ex: node scripts/gradle.mjs testDebugUnitTest')
    process.exit(1)
  }
  gradle(tarefas)
}
