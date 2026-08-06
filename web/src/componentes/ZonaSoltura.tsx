import { useRef, useState } from 'react'

export function ZonaSoltura({
  onArquivos,
  quantidade,
}: {
  onArquivos: (arquivos: File[]) => void
  quantidade: number
}) {
  const [ativa, setAtiva] = useState(false)
  const entrada = useRef<HTMLInputElement>(null)

  const receber = (lista: FileList | null) => {
    if (!lista) return
    const csvs = [...lista].filter((a) => a.name.toLowerCase().endsWith('.csv'))
    if (csvs.length > 0) onArquivos(csvs)
  }

  return (
    <div
      className={`soltura ${ativa ? 'soltura--ativa' : ''}`}
      onDragOver={(e) => {
        e.preventDefault()
        setAtiva(true)
      }}
      onDragLeave={() => setAtiva(false)}
      onDrop={(e) => {
        e.preventDefault()
        setAtiva(false)
        receber(e.dataTransfer.files)
      }}
      onClick={() => entrada.current?.click()}
    >
      <input
        ref={entrada}
        type="file"
        accept=".csv,text/csv"
        multiple
        hidden
        onChange={(e) => {
          receber(e.target.files)
          e.target.value = ''
        }}
      />
      <strong>Arraste os CSVs aqui</strong>
      <span>ou clique para escolher</span>
      {quantidade > 0 && <span className="soltura__contagem">{quantidade} arquivo(s) carregado(s)</span>}
    </div>
  )
}
