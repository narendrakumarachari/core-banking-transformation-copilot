import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  LinearProgress,
  Paper,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { Application } from '../types'
import { demoApplications, getApplications, isBackendUnavailable } from '../services/api'
import SearchBox from '../components/SearchBox'

function riskChip(risk: string) {
  const color =
    risk === 'CRITICAL' ? 'error' : risk === 'HIGH' ? 'warning' : risk === 'MEDIUM' ? 'info' : 'success'
  return <Chip label={risk} size="small" color={color} variant="outlined" />
}

export default function Applications() {
  const [applications, setApplications] = useState<Application[]>([])
  const [loading, setLoading] = useState(true)
  const [usingDemoData, setUsingDemoData] = useState(false)
  const [error, setError] = useState<string | null>(null)

  // client-side search over the inventory.
  const [search, setSearch] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      setApplications(await getApplications())
      setUsingDemoData(false)
    } catch (err) {
      if (isBackendUnavailable(err)) {
        setApplications(demoApplications)
        setUsingDemoData(true)
      } else {
        setError('Could not load the application inventory. Please try again.')
      }
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const query = search.trim().toLowerCase()
  const filtered = query
    ? applications.filter((app) =>
        [app.name, app.code, app.type, app.domain, app.status, app.riskLevel, app.modernizationStrategy, app.owner]
          .join(' ')
          .toLowerCase()
          .includes(query),
      )
    : applications

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Systems list</Typography>
        {usingDemoData && (
          <Chip label="Demo data" color="secondary" variant="outlined" />
        )}
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>Refresh</Button>
      </Box>

      {usingDemoData && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          Backend unavailable — showing demo data. Start the Spring Boot backend on
          http://localhost:8080 to see live data.
        </Alert>
      )}

      <Card>
        <CardContent>
          <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', mb: 2, alignItems: 'center' }}>
            <SearchBox value={search} onChange={setSearch} label="Search applications" placeholder="Name, domain, type…" />
            <Chip label={`${filtered.length} of ${applications.length} applications`} color="primary" variant="outlined" />
          </Box>
          {loading ? (
            <Skeleton variant="rounded" height={300} />
          ) : error ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
              <Button variant="contained" onClick={load}>Retry</Button>
            </>
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              No applications found.
            </Typography>
          ) : filtered.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              No applications match the current search.
            </Typography>
          ) : (
            <TableContainer component={Paper} variant="outlined">
              <Table aria-label="Application inventory">
                <TableHead>
                  <TableRow>
                    <TableCell>Application</TableCell>
                    <TableCell>Type</TableCell>
                    <TableCell>Status</TableCell>
                    <TableCell>Risk</TableCell>
                    <TableCell>Strategy</TableCell>
                    <TableCell>Migration</TableCell>
                    <TableCell>Owner</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {filtered.map((app) => (
                    <TableRow key={app.id}>
                      <TableCell>
                        {app.name}
                        {app.code ? ` (${app.code})` : ''}
                      </TableCell>
                      <TableCell>{app.type}</TableCell>
                      <TableCell>{app.status.replaceAll('_', ' ')}</TableCell>
                      <TableCell>{riskChip(app.riskLevel)}</TableCell>
                      <TableCell>{app.modernizationStrategy ? app.modernizationStrategy.replaceAll('_', ' ') : '—'}</TableCell>
                      <TableCell>
                        <LinearProgress variant="determinate" value={app.migrationProgressPct} sx={{ width: 90 }} />
                        <Typography variant="caption">{app.migrationProgressPct}%</Typography>
                      </TableCell>
                      <TableCell>{app.owner}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          )}
        </CardContent>
      </Card>
    </Box>
  )
}
