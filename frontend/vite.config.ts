import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In development, API calls go to the Spring Boot backend on :8080.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
