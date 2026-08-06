package br.edu.ifpb.sniffer.mapa

import android.content.Context
import org.json.JSONObject

/** Um vertice em graus. */
data class Coordenada(val latitude: Double, val longitude: Double)

/**
 * Uma feicao do campus. Carrega as tags cruas do OSM porque e delas que sai o
 * estilo: piscina, quadra, estacionamento e calcada pedem tratamentos distintos.
 */
data class FeicaoMapa(
    val categoria: String,
    val nome: String?,
    val fechada: Boolean,
    val building: String?,
    val highway: String?,
    val amenity: String?,
    val leisure: String?,
    val natural: String?,
    val landuse: String?,
    val vertices: List<Coordenada>
) {
    val centro: Coordenada by lazy {
        Coordenada(
            vertices.sumOf { it.latitude } / vertices.size,
            vertices.sumOf { it.longitude } / vertices.size
        )
    }

    /**
     * Area pela formula do cadarco, em graus quadrados. Serve so para ordenar
     * prioridade de rotulo -- predio maior fica com o nome quando dois colidem.
     */
    val areaAproximada: Double by lazy {
        if (!fechada || vertices.size < 3) return@lazy 0.0
        var soma = 0.0
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            soma += a.longitude * b.latitude - b.longitude * a.latitude
        }
        kotlin.math.abs(soma) / 2.0
    }
}

/** Limites geograficos do desenho, usados para enquadrar o mapa na tela. */
data class Limites(
    val latMin: Double,
    val latMax: Double,
    val lonMin: Double,
    val lonMax: Double
) {
    val latCentro get() = (latMin + latMax) / 2
    val lonCentro get() = (lonMin + lonMax) / 2
}

data class MapaCampusDados(val feicoes: List<FeicaoMapa>, val limites: Limites)

/**
 * Le o GeoJSON do campus empacotado em assets/campus.geojson.
 *
 * Extraido da API oficial do OpenStreetMap (way/554958596). Usa org.json, que ja
 * vem no Android -- 22 KB nao justificam trazer uma biblioteca de parsing.
 */
object CampusGeoJson {

    fun carregar(contexto: Context): MapaCampusDados {
        val texto = contexto.assets.open(ARQUIVO).bufferedReader().use { it.readText() }
        val raiz = JSONObject(texto)
        val listaFeicoes = raiz.getJSONArray("features")

        val feicoes = mutableListOf<FeicaoMapa>()
        for (i in 0 until listaFeicoes.length()) {
            val feicao = listaFeicoes.getJSONObject(i)
            val props = feicao.getJSONObject("properties")
            val geom = feicao.getJSONObject("geometry")
            val tipo = geom.getString("type")

            val anel = when (tipo) {
                "Polygon" -> geom.getJSONArray("coordinates").getJSONArray(0)
                "LineString" -> geom.getJSONArray("coordinates")
                else -> continue
            }

            val vertices = ArrayList<Coordenada>(anel.length())
            for (j in 0 until anel.length()) {
                val par = anel.getJSONArray(j)
                // GeoJSON e [longitude, latitude], nessa ordem.
                vertices.add(Coordenada(par.getDouble(1), par.getDouble(0)))
            }
            if (vertices.size < 2) continue

            feicoes.add(
                FeicaoMapa(
                    categoria = props.optString("categoria", "area"),
                    nome = props.texto("nome"),
                    fechada = tipo == "Polygon",
                    building = props.texto("building"),
                    highway = props.texto("highway"),
                    amenity = props.texto("amenity"),
                    leisure = props.texto("leisure"),
                    natural = props.texto("natural"),
                    landuse = props.texto("landuse"),
                    vertices = vertices
                )
            )
        }

        return MapaCampusDados(feicoes, calcularLimites(feicoes))
    }

    private fun JSONObject.texto(chave: String): String? =
        optString(chave).takeIf { it.isNotBlank() && it != "null" }

    /**
     * Enquadramento do mapa -- e tambem o que define "estou no campus".
     *
     * Usa o poligono do terreno (amenity=university), NAO todas as feicoes: a API
     * do OSM devolve as vias inteiras que cruzam o bbox consultado, com nos
     * centenas de metros alem dele. Enquadrar por elas daria 1030 m de extensao
     * contra os 250 m reais do campus, e os predios virariam um selo no centro.
     */
    private fun calcularLimites(feicoes: List<FeicaoMapa>): Limites {
        val referencia = feicoes.filter { it.amenity == "university" }
            .ifEmpty { feicoes.filter { it.building != null } }
            .ifEmpty { feicoes }
        val todos = referencia.flatMap { it.vertices }
        require(todos.isNotEmpty()) { "GeoJSON do campus sem geometria." }
        return Limites(
            latMin = todos.minOf { it.latitude },
            latMax = todos.maxOf { it.latitude },
            lonMin = todos.minOf { it.longitude },
            lonMax = todos.maxOf { it.longitude }
        )
    }

    private const val ARQUIVO = "campus.geojson"
}
