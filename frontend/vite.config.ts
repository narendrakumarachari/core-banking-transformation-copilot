import { networkInterfaces } from 'node:os'
import type { IncomingMessage, ServerResponse } from 'node:http'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
import type { Plugin } from 'vite'

const PORT = 5173

function lanHandler(_req: IncomingMessage, res: ServerResponse) {
  const urls = Object.values(networkInterfaces())
    .flat()
    .filter((n) => n && n.family === 'IPv4' && !n.internal && !n.address.startsWith('169.254.'))
    .map((n) => `http://${n!.address}:${PORT}`)
  res.setHeader('Content-Type', 'application/json')
  res.end(JSON.stringify(urls))
}

// GET /__lan lists this laptop's LAN addresses so the /join page can offer
// "same Wi-Fi" QR codes. Available in both the dev server and `vite preview`.
function lanAddresses(): Plugin {
  return {
    name: 'icbtc-lan-addresses',
    configureServer(server) {
      server.middlewares.use('/__lan', lanHandler)
    },
    configurePreviewServer(server) {
      server.middlewares.use('/__lan', lanHandler)
    },
  }
}

// All API calls go to the API gateway (:8080), which routes them to the
// microservices (core-banking, notification, data-quality).
// Match '/api/v1' (not bare '/api') so SPA routes such as '/apis' stay in the app.
const proxy = {
  '/api/v1': {
    target: 'http://localhost:8080',
    changeOrigin: true,
  },
  // Aggregated health of every microservice (served by the gateway itself).
  '/gateway/health': {
    target: 'http://localhost:8080',
    changeOrigin: true,
  },
}

// Phones reach the app through the dev tunnel or (same Wi-Fi) the LAN address.
const allowedHosts = ['.devtunnels.ms', '.trycloudflare.com']

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), lanAddresses()],
  server: {
    port: PORT,
    host: true,
    allowedHosts,
    proxy,
  },
  // Used for the panel demo: a production build (no dev server, no source
  // maps, no HMR socket) served with the same proxy.
  preview: {
    port: PORT,
    host: true,
    allowedHosts,
    proxy,
  },
})
