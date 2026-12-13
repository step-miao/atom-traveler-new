import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const { PORT = '10001' } = loadEnv(mode, process.cwd(), 'PORT')

  return {
    plugins: [vue()],
    server: {
      proxy: {
        '/api/auth': `http://127.0.0.1:${PORT}`,
        '/api/system': `http://127.0.0.1:${PORT}`,
        '/api/admin': `http://127.0.0.1:${PORT}`,
        '/api/travel-ai': `http://127.0.0.1:${PORT}`,
        '/api/spot-analysis': `http://127.0.0.1:${PORT}`,
        '/api/route-plan': `http://127.0.0.1:${PORT}`,
        '/api/path-completion': `http://127.0.0.1:${PORT}`,
        '/api/trajectory-analysis': `http://127.0.0.1:${PORT}`
      }
    }
  }
})
