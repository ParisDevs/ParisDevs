import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

const API_TARGET = 'http://localhost:8080'

function apiProxy() {
  return {
    target: API_TARGET,
    changeOrigin: true,
    // Navegação do SPA (GET que aceita HTML) deve cair no index.html,
    // não no back-end, mesmo quando o caminho começa com /extratos etc.
    bypass(req) {
      const accept = String(req.headers.accept || '')
      if (req.method === 'GET' && accept.includes('text/html')) {
        return '/index.html'
      }
      return undefined
    },
  }
}

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      '@': `${import.meta.dirname}/src`,
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/usuarios': apiProxy(),
      '/filiais': apiProxy(),
      '/contasBancarias': apiProxy(),
      '/operacoes': apiProxy(),
      '/extratos': apiProxy(),
      '/dashboard/kpis': apiProxy(),
      '/dre': apiProxy(),
      '/assistente': apiProxy(),
      '/conexoes': apiProxy(),
      '/equipe': apiProxy(),
    },
  },
})
