import { useState } from 'react'
import type { FormEvent } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Container,
  TextField,
  Typography,
} from '@mui/material'
import AccountBalanceIcon from '@mui/icons-material/AccountBalance'
import LockIcon from '@mui/icons-material/Lock'
import { useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { authErrorMessage } from '../services/api'
import { DEMO_USERS } from '../data/demo'

export default function Login() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  // /login?as=analyst@abcbank.demo pre-fills a demo role (used by the QR codes on /join).
  const [username, setUsername] = useState(() => {
    const as = new URLSearchParams(location.search).get('as')
    return as && DEMO_USERS.some((u) => u.username === as) ? as : 'admin@abcbank.demo'
  })
  // No pre-filled password: the demo password lives only in the
  // backend's ICBTC_DEMO_PASSWORD and is typed in by the user.
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  const from = (location.state as { from?: { pathname?: string } } | null)?.from?.pathname ?? '/dashboard'

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault()
    setError(null)
    if (!username.trim() || !password) {
      setError('Enter your username and password.')
      return
    }
    setLoading(true)
    try {
      await login(username.trim(), password)
      navigate(from, { replace: true })
    } catch (err) {
      setError(authErrorMessage(err))
    } finally {
      setLoading(false)
    }
  }

  return (
    <Box
      sx={{
        minHeight: '100vh',
        display: 'flex',
        alignItems: 'center',
        background: 'linear-gradient(160deg, #0b2a4a 0%, #0e7c7b 100%)',
        py: 4,
      }}
    >
      <Container maxWidth="sm">
        <Card>
          <CardContent sx={{ p: { xs: 3, sm: 4 } }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, mb: 1 }}>
              <AccountBalanceIcon color="primary" fontSize="large" />
              <Box>
                <Typography variant="h5" component="h1">
                  ICBTC — ABC Bank
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  Intelligent Core Banking Transformation Copilot
                </Typography>
              </Box>
            </Box>
            <Typography variant="body2" color="text.secondary" sx={{ mb: 3 }}>
              Sign in to access the transformation dashboard. Access is role-based and audited.
            </Typography>

            {error && (
              <Alert severity="error" sx={{ mb: 2 }} role="alert">
                {error}
              </Alert>
            )}

            <Box component="form" onSubmit={handleSubmit} noValidate>
              <TextField
                fullWidth
                label="Username"
                type="email"
                autoComplete="username"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                margin="normal"
                required
                disabled={loading}
              />
              <TextField
                fullWidth
                label="Password"
                type="password"
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                margin="normal"
                required
                disabled={loading}
              />
              <Button
                type="submit"
                fullWidth
                variant="contained"
                size="large"
                startIcon={loading ? <CircularProgress size={20} color="inherit" /> : <LockIcon />}
                disabled={loading}
                sx={{ mt: 2, py: 1.4 }}
              >
                {loading ? 'Signing in…' : 'Sign in'}
              </Button>
            </Box>

            <Box sx={{ mt: 3, pt: 2, borderTop: 1, borderColor: 'divider' }}>
              <Typography variant="subtitle2" gutterBottom>
                Demo credentials — synthetic ABC Bank demo only
              </Typography>
              <Typography variant="body2" color="text.secondary" gutterBottom>
                Default account: <strong>admin@abcbank.demo</strong>, password <strong>testing</strong>.
              </Typography>
              <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
                Tap a role to fill its username. The password for every role is <strong>testing</strong>.
              </Typography>
              <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
                {DEMO_USERS.map((demoUser) => (
                  <Chip
                    key={demoUser.username}
                    label={demoUser.label}
                    variant={username === demoUser.username ? 'filled' : 'outlined'}
                    color={username === demoUser.username ? 'primary' : 'default'}
                    onClick={() => {
                      setUsername(demoUser.username)
                      setError(null)
                    }}
                  />
                ))}
              </Box>
            </Box>
          </CardContent>
        </Card>
        <Typography variant="caption" sx={{ display: 'block', textAlign: 'center', mt: 2, color: 'rgba(255,255,255,0.85)' }}>
          Fictional ABC Bank. All data in this demo is synthetic — no real customer information.
        </Typography>
      </Container>
    </Box>
  )
}
