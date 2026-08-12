import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { readFileSync } from 'node:fs'

export default defineConfig(({ mode }) => {
  const publico = mode === 'public'

  return {
    plugins: [
      react(),
      ...(publico
        ? [
            {
              name: 'campus-no-build-publico',
              generateBundle() {
                this.emitFile({
                  type: 'asset',
                  fileName: 'campus.geojson',
                  source: readFileSync(new URL('./public/campus.geojson', import.meta.url), 'utf8'),
                })
              },
            },
          ]
        : []),
    ],
    // No modo público, não copie os CSVs sintéticos de demonstração. Apenas o
    // mapa do campus é emitido pelo plugin acima.
    publicDir: publico ? false : 'public',
    // Caminhos relativos: o build funciona na subpasta /projeto-snIFfer/ do Pages.
    base: './',
    build: { outDir: 'dist' },
  }
})
