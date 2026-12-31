import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// In development, API calls go to the Spring Boot backend on :8080.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['src/test/setup.ts'],
  },
})
