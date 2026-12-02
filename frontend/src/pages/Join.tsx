import { useEffect, useMemo, useState } from 'react'
import { Box, Button, Chip, Container, Stack, TextField, Typography } from '@mui/material'
import QRCode from 'qrcode'
import { DEMO_USERS } from '../data/demo'

/**
 * Presenter "join" screen (/join, no login needed).
 * Put it on the projector: panelists scan a QR with their phone camera and land on
 * the login page with their role's username already filled in.
 *
 * Which address the QR codes point to:
 *   1. ?url=https://... on this page's address, else
 *   2. the last address typed into the box on this page (saved in this browser), else
 *   3. the address this page was opened on (open /join on your dev tunnel URL and it just works).
 * When opened on localhost, the box asks for the tunnel URL, because a phone cannot reach "localhost".
 * there is deliberately no Administrator QR code - panelists get business roles only.
 */
const STORAGE_KEY = 'icbtc.join.baseUrl'

function normalise(url: string): string {
  return url.trim().replace(/\/+$/, '').replace(/\/(login|join)$/, '')
}

function isLocal(url: string): boolean {
  return /\/\/(localhost|127\.0\.0\.1|\[::1\])(:|\/|$)/.test(url)
}

function Qr({ text, size }: { text: string; size: number }) {
  const [svg, setSvg] = useState('')
  useEffect(() => {
    QRCode.toString(text, { type: 'svg', margin: 1, errorCorrectionLevel: 'M' })
      .then(setSvg)
      .catch(() => setSvg(''))
  }, [text])
  return (
    <Box
      sx={{ width: size, height: size, bgcolor: '#fff', p: 1, borderRadius: 2, '& svg': { width: '100%', height: '100%' } }}
      dangerouslySetInnerHTML={{ __html: svg }}
    />
  )
}

export default function Join() {
  const initial = useMemo(() => {
    const fromQuery = new URLSearchParams(window.location.search).get('url')
    if (fromQuery) {
      localStorage.setItem(STORAGE_KEY, normalise(fromQuery))
      return normalise(fromQuery)
    }
    if (!isLocal(window.location.origin)) return window.location.origin
    return localStorage.getItem(STORAGE_KEY) ?? window.location.origin
  }, [])
  const [base, setBase] = useState(initial)
  const [lanUrls, setLanUrls] = useState<string[]>([])

  // Dev-server-only endpoint (vite.config.ts) that lists this laptop's Wi-Fi/LAN addresses.
  useEffect(() => {
    fetch('/__lan')
      .then((r) => (r.ok ? r.json() : []))
      .then((urls: string[]) => setLanUrls(Array.isArray(urls) ? urls : []))
      .catch(() => setLanUrls([]))
  }, [])

  const update = (value: string) => {
    const v = normalise(value)
    setBase(v)
    localStorage.setItem(STORAGE_KEY, v)
  }

  const local = isLocal(base)
  const loginUrl = `${base}/login`

  return (
    <Box sx={{ minHeight: '100vh', background: 'linear-gradient(160deg, #0b2a4a 0%, #0e7c7b 100%)', color: '#fff', py: 4 }}>
      <Container maxWidth="lg">
        <Typography variant="h3" component="h1" sx={{ fontWeight: 700, textAlign: 'center' }}>
          Try ICBTC live on your phone
        </Typography>
        <Typography variant="h6" sx={{ textAlign: 'center', opacity: 0.85, mb: 3 }}>
          Point your camera at a code, tap the link, and sign in with the password <strong>testing</strong>.
        </Typography>

        <Stack direction={{ xs: 'column', md: 'row' }} spacing={4} sx={{ alignItems: 'center', justifyContent: 'center' }}>
          <Box sx={{ textAlign: 'center' }}>
            <Qr text={loginUrl} size={320} />
            <Typography variant="h6" sx={{ mt: 1, wordBreak: 'break-all', maxWidth: 340 }}>
              {loginUrl}
            </Typography>
            {local && (
              <Typography sx={{ color: '#ffd54f', mt: 1, maxWidth: 340 }}>
                Phones cannot open "localhost". Paste your dev tunnel URL below, or pick a Wi-Fi address.
              </Typography>
            )}
          </Box>

          <Box sx={{ flex: 1, maxWidth: 640 }}>
            <Typography variant="h5" sx={{ mb: 1 }}>
              Or scan your role
            </Typography>
            <Box sx={{ display: 'grid', gridTemplateColumns: { xs: 'repeat(2, 1fr)', sm: 'repeat(4, 1fr)' }, gap: 2 }}>
              {DEMO_USERS.filter((u) => u.role !== 'ADMINISTRATOR').map((u) => (
                <Box key={u.username} sx={{ textAlign: 'center' }}>
                  <Qr text={`${loginUrl}?as=${encodeURIComponent(u.username)}`} size={130} />
                  <Typography variant="body2" sx={{ mt: 0.5, fontWeight: 600 }}>
                    {u.label}
                  </Typography>
                </Box>
              ))}
            </Box>
          </Box>
        </Stack>

        <Box sx={{ mt: 4, p: 2, bgcolor: 'rgba(0,0,0,0.25)', borderRadius: 2 }}>
          <Typography variant="subtitle2" sx={{ mb: 1, opacity: 0.85 }}>
            Presenter settings (only you see these on the projector)
          </Typography>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ alignItems: { sm: 'center' } }}>
            <TextField
              size="small"
              fullWidth
              label="Public address the codes point to"
              value={base}
              onChange={(e) => update(e.target.value)}
              placeholder="https://xxxx-5173.use2.devtunnels.ms"
              sx={{ bgcolor: '#fff', borderRadius: 1 }}
            />
            <Button variant="contained" color="secondary" onClick={() => update(window.location.origin)}>
              This page's address
            </Button>
          </Stack>
          {lanUrls.length > 0 && (
            <Stack direction="row" spacing={1} sx={{ mt: 1, flexWrap: 'wrap' }} useFlexGap>
              <Typography variant="body2" sx={{ opacity: 0.85, alignSelf: 'center' }}>
                Same Wi-Fi only:
              </Typography>
              {lanUrls.map((u) => (
                <Chip key={u} label={u} onClick={() => update(u)} sx={{ bgcolor: '#fff' }} />
              ))}
            </Stack>
          )}
        </Box>
      </Container>
    </Box>
  )
}
