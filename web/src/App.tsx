import { useEffect, useMemo, useRef, useState } from 'react'
import type { FeatureCollection } from 'geojson'
import { deduplicar, lerCsv } from './dominio/csv'
import {
  FILTROS_VAZIOS,
  filtrarPontos,
  apurar,
  opcoesDisponiveis,
  pontosDaCamada,
  type Filtros,
} from './dominio/filtros'
import type { Ponto } from './dominio/tipos'
import { RESOLUCAO_M } from './dominio/merge'
import { Mapa } from './componentes/Mapa'
import { PainelFiltros } from './componentes/PainelFiltros'
import { Resumo } from './componentes/Resumo'
import { ZonaSoltura } from './componentes/ZonaSoltura'

export function App() {
  const [campus, setCampus] = useState<FeatureCollection | null>(null)
  const [pontos, setPontos] = useState<Ponto[]>([])
  const [arquivos, setArquivos] = useState<string[]>([])
  const [avisos, setAvisos] = useState<string[]>([])
  const [filtros, setFiltros] = useState<Filtros>(FILTROS_VAZIOS)

  // Espelho síncrono de `pontos`. `receberArquivos` é async (aguarda a leitura de
  // cada arquivo), então duas soltas seguidas capturariam o mesmo `pontos` do
  // render e a segunda apagaria o lote da primeira. A ref é atualizada na hora.
  const pontosRef = useRef<Ponto[]>([])

  useEffect(() => {
    fetch('./campus.geojson')
      .then((r) => r.json())
      .then(setCampus)
      .catch(() => setAvisos((a) => [...a, 'Não consegui carregar o mapa do campus.']))
  }, [])

  const opcoes = useMemo(() => opcoesDisponiveis(pontos), [pontos])
  const celulas = useMemo(() => apurar(pontos, filtros), [pontos, filtros])
  // Só os pontos que realmente votaram na camada ativa: pontos de CSV antigo não
  // têm dado de alcançável e não podem entrar na contagem do resumo.
  const pontosFiltrados = useMemo(
    () => pontosDaCamada(filtrarPontos(pontos, filtros), filtros.camada),
    [pontos, filtros],
  )

  async function receberArquivos(lista: File[]) {
    const novosAvisos: string[] = []
    const lidos: Ponto[] = []
    const nomes: string[] = []

    for (const arquivo of lista) {
      const { pontos: lidosDoArquivo, avisos: avisosDoArquivo } = lerCsv(
        await arquivo.text(),
        arquivo.name,
      )
      lidos.push(...lidosDoArquivo)
      novosAvisos.push(...avisosDoArquivo)
      if (lidosDoArquivo.length > 0) nomes.push(arquivo.name)
    }

    // Recarregar o mesmo arquivo substitui em vez de duplicar: o professor vai
    // reenviar o CSV corrigido de um aluno mais de uma vez. E o app exporta o
    // histórico inteiro toda vez, então dois exports do mesmo aluno trazem os
    // mesmos pontos sob nomes de arquivo diferentes — daí o deduplicar.
    const juntos = [...pontosRef.current.filter((p) => !nomes.includes(p.arquivo)), ...lidos]
    const { pontos: unicos, removidos } = deduplicar(juntos)
    if (removidos > 0) {
      novosAvisos.push(`${removidos} ponto(s) repetido(s) descartado(s) entre arquivos.`)
    }

    pontosRef.current = unicos
    setPontos(unicos)
    setArquivos((antigos) => [...new Set([...antigos, ...nomes])])
    // Acumula: um arquivo rejeitado não pode sumir do painel quando o professor
    // arrasta o lote seguinte.
    setAvisos((antigos) => [...antigos, ...novosAvisos])
  }

  /** Carrega os CSVs sintéticos de dados/exemplos para demonstrar sem coleta real. */
  async function carregarExemplos() {
    try {
      const nomes: string[] = await (await fetch('./exemplos/index.json')).json()
      const arquivos = await Promise.all(
        nomes.map(async (nome) => {
          const texto = await (await fetch(`./exemplos/${nome}`)).text()
          return new File([texto], nome, { type: 'text/csv' })
        }),
      )
      await receberArquivos(arquivos)
    } catch {
      // Acumula, como nos demais avisos: substituir apagaria a mensagem sobre um
      // CSV de aluno que acabou de ser rejeitado.
      setAvisos((antigos) => [
        ...antigos,
        'Não encontrei os exemplos. Rode `node scripts/exemplos.mjs`.',
      ])
    }
  }

  function limpar() {
    pontosRef.current = []
    setPontos([])
    setArquivos([])
    setAvisos([])
    setFiltros(FILTROS_VAZIOS)
  }

  return (
    <div className="app">
      <aside className="painel">
        <header className="cabecalho">
          <h1>SnIFfer</h1>
          <p>Mapa de cobertura Wi-Fi — IFPB Campus Cajazeiras</p>
        </header>

        <ZonaSoltura onArquivos={receberArquivos} quantidade={arquivos.length} />

        {pontos.length === 0 && (
          <button className="exemplo" onClick={carregarExemplos}>
            Carregar dados de exemplo
          </button>
        )}

        {avisos.length > 0 && (
          <div className="avisos">
            {avisos.map((aviso, i) => (
              <p key={i}>{aviso}</p>
            ))}
          </div>
        )}

        {pontos.length > 0 && (
          <>
            <Resumo
              celulas={celulas}
              pontosFiltrados={pontosFiltrados}
              totalPontos={pontos.length}
              resolucaoM={RESOLUCAO_M}
              camada={filtros.camada}
            />
            <PainelFiltros filtros={filtros} opcoes={opcoes} onMudar={setFiltros} />
            <button className="limpar" onClick={limpar}>
              Limpar tudo
            </button>
          </>
        )}

        <footer className="rodape">
          Mapa © colaboradores do OpenStreetMap (ODbL). Nada sai deste navegador — os CSVs não são
          enviados a servidor nenhum.
        </footer>
      </aside>

      <main className="conteudo">
        <Mapa campus={campus} celulas={celulas} resolucaoM={RESOLUCAO_M} camada={filtros.camada} />
        {pontos.length === 0 && (
          <div className="convite">
            <p>Arraste os arquivos CSV dos alunos para o painel ao lado.</p>
            <small>O mesmo metro quadrado medido por vários alunos é resolvido pela maioria.</small>
          </div>
        )}
      </main>
    </div>
  )
}
