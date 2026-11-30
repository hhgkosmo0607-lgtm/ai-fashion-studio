import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    // the API is only on this Mac; the dev server forwards to it
    proxy: { '/api': 'http://127.0.0.1:8080' },
  },
  build: {
    // Spring Boot serves the built app from its static folder
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true,
  },
  test: {
    environment: 'jsdom',
  },
})
