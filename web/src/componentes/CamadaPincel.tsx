import { useEffect } from 'react'
import { useMap } from 'react-leaflet'
import L from 'leaflet'
import { indicesDaCelula } from '../dominio/merge'
import {
  COR_QUALIDADE,
  ORDEM_QUALIDADE,
  rotuloQualidade,
  type Camada,
  type Celula,
} from '../dominio/tipos'

/** Mesma transparência do app mobile (ALPHA_PINTURA em MapaCampus.kt). */
const ALPHA_PINTURA = 0.6

function descricao(celula: Celula, camada: Camada, exibirOrigens: boolean): HTMLElement {
  const votos = ORDEM_QUALIDADE.filter((q) => celula.votos[q] > 0)
    .map((q) => `${rotuloQualidade(q, camada)}: ${celula.votos[q]}`)
    .join(' · ')

  const conteudo = document.createElement('div')
  const adicionar = (texto: string, tag: 'span' | 'strong' | 'small' | 'i' = 'span') => {
    const linha = document.createElement(tag)
    linha.textContent = texto
    linha.style.display = 'block'
    conteudo.appendChild(linha)
  }

  adicionar(rotuloQualidade(celula.classificacao, camada), 'strong')
  adicionar(
    exibirOrigens
      ? `${celula.amostras} amostra(s) de ${celula.alunos.length} aluno(s)`
      : `${celula.amostras} amostra(s) consolidadas`,
  )
  adicionar(votos)
  if (celula.empate) adicionar('empate — classificação rebaixada', 'i')
  if (exibirOrigens) adicionar(celula.alunos.join(', '), 'small')
  return conteudo
}

/**
 * Desenha a cobertura como o app mobile desenha: discos opacos que se sobrepõem
 * em pincelada, e não quadradinhos de grid.
 *
 * Duas coisas exigem canvas próprio em vez de polígonos do Leaflet:
 *
 * 1. **Composição.** A tinta é translúcida, mas a transparência tem de ser da
 *    CAMADA, não de cada disco. Com alpha por disco, a sobreposição acumula e a
 *    região onde vários círculos se cruzam fica mais escura — o mapa passaria a
 *    sugerir intensidade onde só há vizinhança. Desenhamos opaco num canvas
 *    fora da tela e compomos o conjunto uma única vez (é o mesmo truque do
 *    saveLayer usado no Android).
 * 2. **Volume.** Milhares de discos como camadas vetoriais do Leaflet travam a
 *    tela; num canvas só, saem em um passe.
 */
export function CamadaPincel({
  celulas,
  resolucaoM,
  camada,
  exibirOrigens = true,
}: {
  celulas: Celula[]
  resolucaoM: number
  camada: Camada
  exibirOrigens?: boolean
}) {
  const mapa = useMap()

  useEffect(() => {
    const canvas = L.DomUtil.create('canvas', 'leaflet-layer camada-pincel') as HTMLCanvasElement
    canvas.style.pointerEvents = 'none'
    // O Canvas vetorial do GeoJSON pode ser anexado ao mesmo pane depois deste
    // efeito. Sem z-index explícito, ele cobre toda a tinta de cobertura.
    canvas.style.zIndex = '200'
    mapa.getPanes().overlayPane.appendChild(canvas)

    const indice = new Map(celulas.map((c) => [c.chave, c]))
    const dica = L.tooltip({ sticky: true, direction: 'top', opacity: 0.95 })

    const pixelsPorMetro = () => {
      const centro = mapa.getCenter()
      const vizinho = L.latLng(centro.lat, centro.lng + 0.001)
      const metros = mapa.distance(centro, vizinho)
      const pixels =
        mapa.latLngToContainerPoint(vizinho).x - mapa.latLngToContainerPoint(centro).x
      return metros > 0 ? pixels / metros : 0
    }

    const desenhar = () => {
      const tamanho = mapa.getSize()
      const dpr = window.devicePixelRatio || 1

      canvas.width = tamanho.x * dpr
      canvas.height = tamanho.y * dpr
      canvas.style.width = `${tamanho.x}px`
      canvas.style.height = `${tamanho.y}px`
      L.DomUtil.setPosition(canvas, mapa.containerPointToLayerPoint([0, 0]))

      const ctx = canvas.getContext('2d')
      if (!ctx) return
      ctx.setTransform(1, 0, 0, 1, 0, 0)
      ctx.clearRect(0, 0, canvas.width, canvas.height)
      if (celulas.length === 0) return

      // O raio acompanha a resolução: a 3 m fica idêntico ao pincel do mobile,
      // e discos vizinhos sempre se sobrepõem em 50%, sem furos na pintura.
      const raio = resolucaoM * pixelsPorMetro() * dpr
      if (raio < 0.4) return

      const fora = document.createElement('canvas')
      fora.width = canvas.width
      fora.height = canvas.height
      const ctxFora = fora.getContext('2d')
      if (!ctxFora) return

      const margem = raio + 2
      for (const celula of celulas) {
        const ponto = mapa.latLngToContainerPoint([celula.latitude, celula.longitude])
        const x = ponto.x * dpr
        const y = ponto.y * dpr
        if (x < -margem || y < -margem || x > canvas.width + margem || y > canvas.height + margem) {
          continue
        }
        ctxFora.fillStyle = COR_QUALIDADE[celula.classificacao]
        ctxFora.beginPath()
        ctxFora.arc(x, y, raio, 0, Math.PI * 2)
        ctxFora.fill()
      }

      // A transparência entra aqui, uma vez só, sobre o conjunto inteiro.
      ctx.globalAlpha = ALPHA_PINTURA
      ctx.drawImage(fora, 0, 0)
      ctx.globalAlpha = 1
    }

    const aoMover = (evento: L.LeafletMouseEvent) => {
      const { i, j } = indicesDaCelula(evento.latlng.lat, evento.latlng.lng, resolucaoM)
      const celula = indice.get(`${i}:${j}`)
      if (celula) {
        dica.setLatLng(evento.latlng).setContent(descricao(celula, camada, exibirOrigens))
        if (!mapa.hasLayer(dica)) dica.addTo(mapa)
      } else if (mapa.hasLayer(dica)) {
        dica.remove()
      }
    }

    const esconder = () => {
      canvas.style.opacity = '0'
    }
    const mostrar = () => {
      canvas.style.opacity = '1'
      desenhar()
    }

    mapa.on('move resize viewreset', desenhar)
    mapa.on('zoomstart', esconder)
    mapa.on('zoomend', mostrar)
    mapa.on('mousemove', aoMover)
    const aoSair = () => dica.remove()
    mapa.on('mouseout', aoSair)

    desenhar()

    return () => {
      mapa.off('move resize viewreset', desenhar)
      mapa.off('zoomstart', esconder)
      mapa.off('zoomend', mostrar)
      mapa.off('mousemove', aoMover)
      mapa.off('mouseout', aoSair)
      dica.remove()
      canvas.remove()
    }
  }, [mapa, celulas, resolucaoM, camada, exibirOrigens])

  return null
}
