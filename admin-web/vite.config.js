import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    plugins: [vue()],
    server: {
      port: 5173,
      strictPort: true,
      proxy: Object.fromEntries(['/api', '/media'].map(prefix => [prefix, { target: env.API_PROXY_TARGET || 'http://127.0.0.1:8080', changeOrigin: true }])),
    },
    preview: { port: 4173 },
    build: {
      rollupOptions: {
        output: {
          manualChunks(id) {
            if (id.includes('node_modules')) {
              if (id.includes('element-plus') || id.includes('@element-plus')) return 'element-plus'
              if (id.includes('echarts') || id.includes('zrender')) return 'charts'
              return 'vendor'
            }
          },
        },
      },
      chunkSizeWarningLimit: 1000,
    },
  }
})
