import { consolidarRelatorio } from '../dominio/redes'
import type { RegistroRede } from '../dominio/tipos'

export function RelatorioRedes({
  redes,
  exibirFiltroAluno = true,
}: {
  redes: RegistroRede[]
  exibirFiltroAluno?: boolean
}) {
  const dados = consolidarRelatorio(redes)

  return (
    <section className="grupo relatorio-redes">
      <h3>Validação de redes abertas</h3>

      {dados.detectadas === 0 ? (
        <p className="vazio">
          Os arquivos atuais não trazem o histórico por rede. Esse relatório exige a versão nova
          do aplicativo.
        </p>
      ) : (
        <>
          <div className="validacao-cabecalho">
            <strong>{dados.percentualValidacaoDireta.toFixed(0)}%</strong>
            <span>
              validação direta · {dados.testadasDiretamente} de {dados.detectadas} APs
            </span>
          </div>
          <div
            className="validacao-barra"
            role="progressbar"
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={Math.round(dados.percentualValidacaoDireta)}
          >
            <span style={{ width: `${dados.percentualValidacaoDireta}%` }} />
          </div>

          <dl className="totais totais--redes">
            <div>
              <dt>APs detectados</dt>
              <dd>{dados.detectadas}</dd>
            </div>
            <div>
              <dt>Testados no BSSID</dt>
              <dd>{dados.testadasDiretamente}</dd>
            </div>
            <div>
              <dt>Presumidos pelo SSID</dt>
              <dd>{dados.presumidasPorSsid}</dd>
            </div>
            <div>
              <dt>Não associaram</dt>
              <dd>{dados.semAssociacao}</dd>
            </div>
            <div>
              <dt>Sem internet</dt>
              <dd>{dados.semInternet}</dd>
            </div>
            <div>
              <dt>Intermitentes</dt>
              <dd>{dados.intermitentes}</dd>
            </div>
            <div>
              <dt>Não testados</dt>
              <dd>{dados.naoTestadas}</dd>
            </div>
          </dl>

          {dados.melhorConfirmada && (
            <div className="melhor-rede">
              <span>Melhor rede confirmada</span>
              <strong>{dados.melhorConfirmada.ssid}</strong>
              <code>{dados.melhorConfirmada.bssid}</code>
              <small>
                {dados.melhorConfirmada.rssi} dBm
                {dados.melhorConfirmada.latenciaMediaMs !== null &&
                  ` · ${dados.melhorConfirmada.latenciaMediaMs} ms em média`}
              </small>
            </div>
          )}

          <p className="dica">
            “Presumido pelo SSID” não substitui um teste direto: outro AP com o mesmo nome entregou
            internet. “Não associou” também não prova ausência de internet; o Android não garantiu
            a conexão dentro do tempo da fila. Os filtros de{' '}
            {exibirFiltroAluno ? 'aluno, horário' : 'horário'}, pavimento e precisão também recortam
            este relatório; qualidade e camada pertencem somente ao mapa. Para respeitar a validade
            horária, cada BSSID é contado uma vez por data e faixa de hora.
          </p>
        </>
      )}
    </section>
  )
}
