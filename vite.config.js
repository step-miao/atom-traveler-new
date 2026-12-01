import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const { PORT = '10001' } = loadEnv(mode, process.cwd(), 'PORT')

  return {
    plugins: [vue()],
    server: {
      proxy: {
        '/api/travel-ai': `http://127.0.0.1:${PORT}`,
        '/api/spot-analysis': `http://127.0.0.1:${PORT}`,
        '/api/route-plan': `http://127.0.0.1:${PORT}`
      }
    }
  }
})
