import { randomBytes } from 'node:crypto'
import { existsSync, mkdirSync, writeFileSync } from 'node:fs'
import { spawnSync } from 'node:child_process'
import { join } from 'node:path'
import { platform } from 'node:os'
import { resolverJavaHome } from './jdk.mjs'
import { RAIZ } from './gradle.mjs'

const PASTA = join(RAIZ, 'keystore')
const CHAVE = join(PASTA, 'sniffer-release.jks')
const PROPRIEDADES = join(RAIZ, 'keystore.properties')
const ALIAS = 'sniffer'

/** 30 anos: um APK distribuido por link nunca deve expirar no meio do semestre. */
const VALIDADE_DIAS = 10950

const DN = [
  'CN=SnIFfer',
  'OU=Redes de Computadores',
  'O=IFPB Campus Cajazeiras',
  'L=Cajazeiras',
  'ST=PB',
  'C=BR',
].join(', ')

export function garantirKeystore({ silencioso = false } = {}) {
  if (existsSync(CHAVE) && existsSync(PROPRIEDADES)) {
    if (!silencioso) console.log('Keystore ja existe, mantendo.')
    return false
  }

  if (existsSync(CHAVE) !== existsSync(PROPRIEDADES)) {
    throw new Error(
      'keystore/sniffer-release.jks e keystore.properties precisam existir juntos.\n' +
      '  Um dos dois sumiu. Restaure do backup ou apague o outro para gerar um par novo\n' +
      '  (gerar um par novo invalida atualizacoes dos APKs ja distribuidos).'
    )
  }

  const javaHome = resolverJavaHome()
  const keytool = join(javaHome, 'bin', platform() === 'win32' ? 'keytool.exe' : 'keytool')
  const senha = randomBytes(24).toString('base64url')

  mkdirSync(PASTA, { recursive: true })

  const resultado = spawnSync(keytool, [
    '-genkeypair',
    '-keystore', CHAVE,
    '-alias', ALIAS,
    '-keyalg', 'RSA',
    '-keysize', '4096',
    '-validity', String(VALIDADE_DIAS),
    '-storepass', senha,
    '-keypass', senha,
    '-dname', DN,
  ], { stdio: ['ignore', 'pipe', 'pipe'], encoding: 'utf8' })

  if (resultado.status !== 0) {
    throw new Error(`keytool falhou:\n${resultado.stderr || resultado.stdout}`)
  }

  writeFileSync(
    PROPRIEDADES,
    [
      '# Credenciais de assinatura do APK de release.',
      '# NAO versionar: esta no .gitignore.',
      '#',
      '# Guarde uma copia deste arquivo E de keystore/sniffer-release.jks fora do',
      '# projeto. Perder a chave significa que os alunos precisarao DESINSTALAR o',
      '# app para receber qualquer atualizacao -- o Android recusa atualizar um APK',
      '# assinado por outra chave.',
      '',
      'storeFile=keystore/sniffer-release.jks',
      `storePassword=${senha}`,
      `keyAlias=${ALIAS}`,
      `keyPassword=${senha}`,
      '',
    ].join('\n'),
    { mode: 0o600 }
  )

  console.log('Keystore criada:')
  console.log(`  chave      keystore/sniffer-release.jks  (RSA 4096, valida por 30 anos)`)
  console.log(`  credenciais keystore.properties          (permissao 600)`)
  console.log('')
  console.log('IMPORTANTE: faca backup dos dois arquivos fora do projeto.')
  console.log('Ambos estao no .gitignore e nunca devem ir para o repositorio.')
  return true
}

if (process.argv[1]?.endsWith('keystore.mjs')) {
  garantirKeystore()
}
