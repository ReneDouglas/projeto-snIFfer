import { useEffect } from 'react'
import { GeoJSON, MapContainer, useMap } from 'react-leaflet'
import L from 'leaflet'
import type { Feature, FeatureCollection, Geometry } from 'geojson'
import type { Camada, Celula } from '../dominio/tipos'
import { CamadaPincel } from './CamadaPincel'

// Mesma paleta do app, calibrada pelo render do OpenStreetMap.
const ESTILO_CAMPUS: Record<string, L.PathOptions> = {
  terreno: { fillColor: '#F8F4D6', fillOpacity: 1, color: '#E5DEB0', weight: 1 },
  predio: { fillColor: '#D9CFC7', fillOpacity: 1, color: '#BCAAA0', weight: 1.2 },
  parque: { fillColor: '#C9E6C4', fillOpacity: 1, color: 'transparent', weight: 0 },
  mata: { fillColor: '#A9CBA2', fillOpacity: 1, color: 'transparent', weight: 0 },
  quadra: { fillColor: '#74D6B4', fillOpacity: 1, color: 'transparent', weight: 0 },
  piscina: { fillColor: '#A6DBE8', fillOpacity: 1, color: 'transparent', weight: 0 },
  estacionamento: { fillColor: '#E9E5DD', fillOpacity: 1, color: 'transparent', weight: 0 },
  via: { color: '#C9C2B9', weight: 5, fill: false },
  calcada: { color: '#E49B9B', weight: 1.5, dashArray: '5 4', fill: false },
}

function estiloDaFeicao(feicao?: Feature<Geometry, any>): L.PathOptions {
  const p = feicao?.properties ?? {}
  if (p.building) return ESTILO_CAMPUS.predio
  if (p.highway === 'footway' || p.highway === 'path') return ESTILO_CAMPUS.calcada
  if (p.highway) return ESTILO_CAMPUS.via
  if (p.leisure === 'swimming_pool') return ESTILO_CAMPUS.piscina
  if (p.leisure === 'pitch') return ESTILO_CAMPUS.quadra
  if (p.natural === 'wood') return ESTILO_CAMPUS.mata
  if (p.leisure === 'park' || p.leisure === 'common') return ESTILO_CAMPUS.parque
  if (p.amenity === 'parking' || p.amenity === 'motorcycle_parking') {
    return ESTILO_CAMPUS.estacionamento
  }
  if (p.amenity === 'university') return ESTILO_CAMPUS.terreno
  return { color: 'transparent', fill: false }
}

/**
 * Enquadra pelo polígono do terreno, não por todas as feições.
 *
 * A API do OSM devolve as vias inteiras que cruzam o bbox consultado, com nós
 * centenas de metros além dele: enquadrar por elas daria ~1 km de extensão
 * contra os 250 m reais, e o campus viraria um selo no centro da tela.
 */
function AjustarAoCampus({ campus }: { campus: FeatureCollection }) {
  const mapa = useMap()

  useEffect(() => {
    const terreno = campus.features.filter(
      (f) => (f.properties as any)?.amenity === 'university',
    )
    const alvo = terreno.length > 0 ? terreno : campus.features
    if (alvo.length === 0) return
    const camada = L.geoJSON({ type: 'FeatureCollection', features: alvo } as FeatureCollection)
    mapa.fitBounds(camada.getBounds(), { padding: [24, 24] })
  }, [campus, mapa])

  return null
}

export function Mapa({
  campus,
  celulas,
  resolucaoM,
  camada,
  exibirOrigens = true,
}: {
  campus: FeatureCollection | null
  celulas: Celula[]
  resolucaoM: number
  camada: Camada
  exibirOrigens?: boolean
}) {
  return (
    <MapContainer className="mapa" preferCanvas center={[-6.89006, -38.54452]} zoom={18}>
      {campus && (
        <>
          <GeoJSON data={campus} style={estiloDaFeicao} interactive={false} />
          <AjustarAoCampus campus={campus} />
        </>
      )}
      <CamadaPincel
        celulas={celulas}
        resolucaoM={resolucaoM}
        camada={camada}
        exibirOrigens={exibirOrigens}
      />
    </MapContainer>
  )
}
