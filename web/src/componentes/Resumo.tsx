import {
  COR_QUALIDADE,
  ORDEM_QUALIDADE,
  ROTULO_CAMADA,
  rotuloQualidade,
  type Camada,
  type Celula,
  type Ponto,
} from '../dominio/tipos'

export function Resumo({
  celulas,
  pontosFiltrados,
  totalPontos,
  resolucaoM,
  camada,
  exibirOrigens = true,
}: {
  celulas: Celula[]
  pontosFiltrados: Ponto[]
  totalPontos: number
  resolucaoM: number
  camada: Camada
  exibirOrigens?: boolean
}) {
  const total = celulas.length
  const amostrasPorCelula = total > 0 ? celulas.reduce((s, c) => s + c.amostras, 0) / total : 0
  // Só há disputa quando a célula recebeu mais de uma amostra; abaixo disso a
  // regra da maioria não decide nada e o mapa é apenas o último ponto gravado.
  const comDisputa = celulas.filter((c) => c.amostras > 1).length
  // Somar as amostras DAS CÉLULAS, e não os pontos filtrados: as células já
  // passaram pelo filtro de qualidade e os pontos não. Misturar as duas origens
  // fazia o painel dizer "255 amostras" para um mapa que mostrava 24.
  const amostrasNasCelulas = celulas.reduce((s, c) => s + c.amostras, 0)
  const porQualidade = ORDEM_QUALIDADE.map((q) => ({
    qualidade: q,
    quantidade: celulas.filter((c) => c.classificacao === q).length,
  }))
  const empates = celulas.filter((c) => c.empate).length
  // Distingue "filtro apertado demais" de "os arquivos não têm essa camada" —
  // sem isso o professor mexe nos filtros indefinidamente atrás de uma causa
  // que não está ali.
  const semDadoDaCamada = camada === 'alcancavel' && pontosFiltrados.length === 0
  const alunos = new Set(celulas.flatMap((c) => c.alunos)).size

  return (
    <section className="grupo">
      <h3>Cobertura apurada · {ROTULO_CAMADA[camada]}</h3>

      {total === 0 ? (
        <p className="vazio">
          {semDadoDaCamada
            ? 'Nenhum dos CSVs carregados traz a camada Alcançável. Ela exige a versão nova do app (30 colunas).'
            : 'Nenhuma célula com os filtros atuais.'}
        </p>
      ) : (
        <>
          <div className="barra">
            {porQualidade
              .filter((f) => f.quantidade > 0)
              .map((f) => (
                <div
                  key={f.qualidade}
                  style={{
                    flexGrow: f.quantidade,
                    background: COR_QUALIDADE[f.qualidade],
                  }}
                  title={`${rotuloQualidade(f.qualidade, camada)}: ${f.quantidade}`}
                />
              ))}
          </div>

          <table className="numeros">
            <tbody>
              {porQualidade.map((f) => (
                <tr key={f.qualidade}>
                  <td>
                    <span className="bolinha" style={{ background: COR_QUALIDADE[f.qualidade] }} />
                    {rotuloQualidade(f.qualidade, camada)}
                  </td>
                  <td className="numero">{f.quantidade}</td>
                  <td className="numero fraco">
                    {total > 0 ? `${((f.quantidade / total) * 100).toFixed(0)}%` : '—'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}

      <dl className="totais">
        <div>
          <dt>Células de {resolucaoM} m</dt>
          <dd>{total}</dd>
        </div>
        <div>
          <dt>Amostras usadas</dt>
          <dd>
            {amostrasNasCelulas}
            {totalPontos !== amostrasNasCelulas && (
              <span className="fraco"> de {totalPontos}</span>
            )}
          </dd>
        </div>
        {exibirOrigens && (
          <div>
            <dt>Alunos</dt>
            <dd>{alunos}</dd>
          </div>
        )}
        <div>
          <dt>Amostras por célula</dt>
          <dd>{amostrasPorCelula.toFixed(1)}</dd>
        </div>
        <div>
          <dt>Células com disputa</dt>
          <dd>
            {comDisputa}
            {total > 0 && (
              <span className="fraco"> ({((comDisputa / total) * 100).toFixed(0)}%)</span>
            )}
          </dd>
        </div>
        <div>
          <dt>Empates rebaixados</dt>
          <dd>{empates}</dd>
        </div>
      </dl>

      {total > 0 && comDisputa === 0 && (
        <p className="dica">
          Nenhuma célula recebeu mais de uma amostra, então a regra da maioria não teve o que
          decidir — o mapa mostra medições isoladas, não consenso.{' '}
          {exibirOrigens
            ? 'Costuma indicar que as rotas dos alunos não se sobrepuseram.'
            : 'Costuma indicar que os percursos não se sobrepuseram.'}
        </p>
      )}
    </section>
  )
}
