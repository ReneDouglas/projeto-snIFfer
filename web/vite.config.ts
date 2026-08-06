import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  // Caminhos relativos: o build sai como pagina estatica que roda ate abrindo
  // o index.html direto do disco, sem servidor.
  base: './',
  build: { outDir: 'dist' },
})
