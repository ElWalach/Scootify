import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'
import { configDefaults } from 'vitest/config'

// https://vite.dev/config/
export default defineConfig({
  // '/' in dev. The Maven build sets VITE_BASE=/scootify/ so the SPA is served from the WAR under /scootify/.
  base: process.env.VITE_BASE ?? '/',
  plugins: [react(), tailwindcss()],
  server: {
    proxy: {
      '/api': {
        target: process.env.VITE_BACKEND_URL ?? 'http://localhost:8080/scootify',
        changeOrigin: true,
        cookiePathRewrite: { '/scootify': '/' },
      },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    // Playwright specs (e2e/) run with `npm run e2e`, not under Vitest.
    exclude: [...configDefaults.exclude, 'e2e/**'],
  },
})
