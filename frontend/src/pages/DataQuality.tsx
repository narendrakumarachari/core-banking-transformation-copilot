import { useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import { aiErrorMessage, dqDryRun, dqDualRun, dqLineage, dqProfile, dqReprofile } from '../services/api.ai'

interface Issue {
  id: string
  table: string
  column: string
  rule: string
  severity: string
  count: number
  pct: number
  sampleKeys: string[]
  recommendation: string
}

const SEV_COLOR: Record<string, 'error' | 'warning' | 'info' | 'default'> = {
  CRITICAL: 'error',
  HIGH: 'warning',
  MEDIUM: 'info',
}

export default function DataQuality() {
  const [profile, setProfile] = useState<{ headline: string; issues: Issue[]; rows: Record<string, number> } | null>(null)
  const [dryRun, setDryRun] = useState<Record<string, unknown> | null>(null)
  const [dualRun, setDualRun] = useState<Record<string, unknown> | null>(null)
  const [lineage, setLineage] = useState<{ source: string; transformation: string; target: string }[]>([])
  const [busy, setBusy] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    dqProfile().then(setProfile).catch((e) => setError(aiErrorMessage(e, 'data-quality-service unavailable')))
    dqLineage().then(setLineage).catch(() => setLineage([]))
  }, [])

  const act = async (name: string, fn: () => Promise<unknown>, set: (v: never) => void) => {
    setBusy(name)
    setError(null)
    try {
      set((await fn()) as never)
    } catch (e) {
      setError(aiErrorMessage(e, `${name} failed`))
    } finally {
      setBusy(null)
    }
  }

  return (
    <Box>
      <Typography variant="h4" gutterBottom>Data health check</Typography>
      <Typography color="text.secondary" sx={{ mb: 2 }}>
        Served by the data-quality microservice over a synthetic legacy dataset with planted defects. Results are
        published to Kafka; data engineers are notified automatically.
      </Typography>
      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
      <Stack direction="row" spacing={1} sx={{ mb: 2, flexWrap: 'wrap' }} useFlexGap>
        <Button variant="outlined" disabled={!!busy} onClick={() => act('Re-profile', dqReprofile, setProfile)}>
          {busy === 'Re-profile' ? <CircularProgress size={18} /> : 'Re-profile and notify'}
        </Button>
        <Button variant="contained" disabled={!!busy} onClick={() => act('Dry-run', dqDryRun, setDryRun)}>
          {busy === 'Dry-run' ? <CircularProgress size={18} color="inherit" /> : 'Run migration dry-run'}
        </Button>
        <Button variant="contained" color="secondary" disabled={!!busy} onClick={() => act('Dual-run', () => dqDualRun(31), setDualRun)}>
          {busy === 'Dual-run' ? <CircularProgress size={18} color="inherit" /> : 'Run interest dual-run (31 days)'}
        </Button>
      </Stack>

      {dryRun && (
        <Alert severity={dryRun.balanced ? 'success' : 'warning'} sx={{ mb: 2 }}>
          <strong>{String(dryRun.headline)}</strong>
          <Box component="pre" sx={{ m: 0, mt: 1, fontSize: 12, whiteSpace: 'pre-wrap' }}>
            {JSON.stringify({ quarantineReasons: dryRun.quarantineReasons, controlTotals: dryRun.controlTotals }, null, 2)}
          </Box>
        </Alert>
      )}
      {dualRun && (
        <Alert severity={dualRun.balanced ? 'success' : 'warning'} sx={{ mb: 2 }}>
          <strong>{String(dualRun.headline)}</strong>
          <Typography variant="body2" sx={{ mt: 1 }}>{String(dualRun.decision)}</Typography>
        </Alert>
      )}

      {profile && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Typography variant="h6">Profile: {profile.headline}</Typography>
            <Box sx={{ overflowX: 'auto' }}>
            <Table size="small" sx={{ mt: 1 }}>
              <TableHead>
                <TableRow>
                  <TableCell>Rule</TableCell>
                  <TableCell>Column</TableCell>
                  <TableCell>Severity</TableCell>
                  <TableCell align="right">Rows</TableCell>
                  <TableCell>Samples</TableCell>
                  <TableCell>Recommendation</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {profile.issues.map((i) => (
                  <TableRow key={i.id}>
                    <TableCell>{i.id} {i.rule}</TableCell>
                    <TableCell>{i.table}.{i.column}</TableCell>
                    <TableCell><Chip size="small" label={i.severity} color={SEV_COLOR[i.severity] ?? 'default'} /></TableCell>
                    <TableCell align="right">{i.count} ({i.pct}%)</TableCell>
                    <TableCell sx={{ fontSize: 12 }}>{i.sampleKeys.join(', ')}</TableCell>
                    <TableCell sx={{ fontSize: 12 }}>{i.recommendation}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            </Box>
          </CardContent>
        </Card>
      )}

      {lineage.length > 0 && (
        <Card>
          <CardContent>
            <Typography variant="h6">Field lineage (source -&gt; transformation -&gt; target)</Typography>
            <Box sx={{ overflowX: 'auto' }}>
            <Table size="small">
              <TableBody>
                {lineage.map((l) => (
                  <TableRow key={l.source}>
                    <TableCell>{l.source}</TableCell>
                    <TableCell>{l.transformation}</TableCell>
                    <TableCell>{l.target}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            </Box>
          </CardContent>
        </Card>
      )}
    </Box>
  )
}
