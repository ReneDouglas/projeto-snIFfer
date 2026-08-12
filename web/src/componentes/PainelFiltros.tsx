import type { Filtros } from '../dominio/filtros'
import { faixaHoraria } from '../dominio/filtros'
import {
  COR_QUALIDADE,
  ORDEM_QUALIDADE,
  ROTULO_ANDAR,
  ROTULO_CAMADA,
  rotuloQualidade,
  type Andar,
  type Classificacao,
} from '../dominio/tipos'

interface Opcoes {
  alunos: string[]
  horas: number[]
  andares: Andar[]
}

/**
 * Alterna um valor numa lista que representa "sem restrição" com null.
 *
 * Marcar todos volta a null em vez de guardar a lista cheia: assim, um CSV novo
 * que traga um aluno inédito continua aparecendo, em vez de ficar invisível por
 * não constar de um filtro montado antes dele existir.
 */
function alternar<T>(atual: T[] | null, valor: T, universo: T[]): T[] | null {
  const base = atual ?? universo
  const proximo = base.includes(valor) ? base.filter((v) => v !== valor) : [...base, valor]
  if (proximo.length === universo.length) return null
  return proximo
}

const marcado = <T,>(atual: T[] | null, valor: T) => atual === null || atual.includes(valor)

export function PainelFiltros({
  filtros,
  opcoes,
  onMudar,
  exibirAlunos = true,
}: {
  filtros: Filtros
  opcoes: Opcoes
  onMudar: (f: Filtros) => void
  exibirAlunos?: boolean
}) {
  return (
    <div className="filtros">
      <Grupo titulo="Camada">
        <div className="segmentos">
          {(['experiencia', 'alcancavel'] as const).map((opcao) => (
            <button
              key={opcao}
              className={filtros.camada === opcao ? 'segmento segmento--ativo' : 'segmento'}
              onClick={() => onMudar({ ...filtros, camada: opcao })}
            >
              {ROTULO_CAMADA[opcao]}
            </button>
          ))}
        </div>
        <small className="dica">
          <b>Experiência</b> é o que a rede conectada entregou ali. <b>Alcançável</b> é a melhor
          rede aberta com internet que se ouvia dali. Onde as duas divergem, havia rede boa e o
          celular escolheu outra.
        </small>
      </Grupo>

      <Grupo titulo="Qualidade">
        {ORDEM_QUALIDADE.map((q) => (
          <label key={q} className="opcao">
            <input
              type="checkbox"
              checked={marcado(filtros.qualidades, q)}
              onChange={() =>
                onMudar({
                  ...filtros,
                  qualidades: alternar<Classificacao>(filtros.qualidades, q, ORDEM_QUALIDADE),
                })
              }
            />
            <span className="bolinha" style={{ background: COR_QUALIDADE[q] }} />
            {rotuloQualidade(q, filtros.camada)}
          </label>
        ))}
      </Grupo>

      {exibirAlunos && (
        <Grupo titulo="Aluno" vazio={opcoes.alunos.length === 0}>
          {opcoes.alunos.map((aluno) => (
            <label key={aluno} className="opcao">
              <input
                type="checkbox"
                checked={marcado(filtros.alunos, aluno)}
                onChange={() =>
                  onMudar({ ...filtros, alunos: alternar(filtros.alunos, aluno, opcoes.alunos) })
                }
              />
              {aluno}
            </label>
          ))}
        </Grupo>
      )}

      <Grupo titulo="Faixa horária" vazio={opcoes.horas.length === 0}>
        {opcoes.horas.map((hora) => (
          <label key={hora} className="opcao">
            <input
              type="checkbox"
              checked={marcado(filtros.horas, hora)}
              onChange={() =>
                onMudar({ ...filtros, horas: alternar(filtros.horas, hora, opcoes.horas) })
              }
            />
            {faixaHoraria(hora)}
          </label>
        ))}
      </Grupo>

      <Grupo titulo="Pavimento" vazio={opcoes.andares.length === 0}>
        {opcoes.andares.map((andar) => (
          <label key={andar} className="opcao">
            <input
              type="checkbox"
              checked={marcado(filtros.andares, andar)}
              onChange={() =>
                onMudar({ ...filtros, andares: alternar(filtros.andares, andar, opcoes.andares) })
              }
            />
            {ROTULO_ANDAR[andar]}
          </label>
        ))}
      </Grupo>

      <Grupo titulo="Precisão do GPS">
        <label className="opcao opcao--coluna">
          <span>
            Descartar pontos com erro maior que{' '}
            <b>{filtros.precisaoMaximaM === null ? 'nenhum limite' : `${filtros.precisaoMaximaM} m`}</b>
          </span>
          <input
            type="range"
            min={5}
            max={55}
            step={5}
            value={filtros.precisaoMaximaM ?? 55}
            onChange={(e) => {
              const valor = Number(e.target.value)
              onMudar({ ...filtros, precisaoMaximaM: valor >= 55 ? null : valor })
            }}
          />
          <small>
            Indoor o GPS erra de 5 a 20 m. Apertar demais este limite pode esvaziar o mapa.
          </small>
        </label>
      </Grupo>
    </div>
  )
}

function Grupo({
  titulo,
  children,
  vazio = false,
}: {
  titulo: string
  children: React.ReactNode
  vazio?: boolean
}) {
  return (
    <section className="grupo">
      <h3>{titulo}</h3>
      {vazio ? <p className="vazio">Sem dados carregados.</p> : children}
    </section>
  )
}
