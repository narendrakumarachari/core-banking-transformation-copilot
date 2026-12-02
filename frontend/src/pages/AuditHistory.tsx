import axios from 'axios'
import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  FormControl,
  InputLabel,
  MenuItem,
  Select,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { AuditEvent } from '../types'
import { listAuditEvents, verifyAuditChain, type AuditChainVerification } from '../services/api'
import VerifiedUserIcon from '@mui/icons-material/VerifiedUser'
import SearchBox from '../components/SearchBox'
import ProviderChip from '../components/ProviderChip'

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

/**
 * Audit History — replaces the Placeholder at
 * /module/audit. Real rows from GET /api/v1/audit, with actor / action /
 * date filters. The backend restricts this endpoint to ADMINISTRATOR and
 * COMPLIANCE_OFFICER, so other roles see a plain 403 explanation.
 */
export default function AuditHistory() {
  const [events, setEvents] = useState<AuditEvent[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [search, setSearch] = useState('')
  const [actorFilter, setActorFilter] = useState('')
  const [actionFilter, setActionFilter] = useState('')
  const [dateFilter, setDateFilter] = useState('')
  const [integrity, setIntegrity] = useState<AuditChainVerification | null>(null)
  const [verifying, setVerifying] = useState(false)

  const verify = async () => {
    setVerifying(true)
    try {
      setIntegrity(await verifyAuditChain())
    } catch {
      setIntegrity({ intact: false, chainedRows: 0, legacyRows: 0, firstBrokenId: null, headMatches: false,
        message: 'Could not run the integrity check.' })
    } finally {
      setVerifying(false)
    }
  }

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      setEvents(await listAuditEvents())
    } catch (err) {
      if (axios.isAxiosError(err) && err.response?.status === 403) {
        setError('Your role cannot view audit history — ADMINISTRATOR or COMPLIANCE_OFFICER only.')
      } else {
        setError('Could not load audit history. Check that the backend is running.')
      }
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const actors = [...new Set(events.map((e) => e.username).filter(Boolean))].sort()
  const actions = [...new Set(events.map((e) => e.action).filter(Boolean))].sort()
  const query = search.trim().toLowerCase()
  const filtered = events.filter((event) => {
    if (actorFilter && event.username !== actorFilter) return false
    if (actionFilter && event.action !== actionFilter) return false
    if (dateFilter && !event.createdAt.startsWith(dateFilter)) return false
    if (!query) return true
    return [event.username, event.action, event.details].join(' ').toLowerCase().includes(query)
  })

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Activity log</Typography>
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        Every recorded audit event — logins, agent runs, approvals, creates and
        delegation changes — newest first. Restricted to ADMINISTRATOR and
        COMPLIANCE_OFFICER roles.
      </Typography>

      <Card>
        <CardContent>
          <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', mb: 2, alignItems: 'center' }}>
            <SearchBox value={search} onChange={setSearch} label="Search audit events" placeholder="Actor, action, details…" />
            <FormControl size="small" sx={{ minWidth: { xs: '100%', sm: 200 } }}>
              <InputLabel id="audit-actor-label">Actor</InputLabel>
              <Select
                labelId="audit-actor-label"
                label="Actor"
                value={actorFilter}
                onChange={(e) => setActorFilter(e.target.value)}
              >
                <MenuItem value="">All actors</MenuItem>
                {actors.map((actor) => (
                  <MenuItem key={actor} value={actor}>{actor}</MenuItem>
                ))}
              </Select>
            </FormControl>
            <FormControl size="small" sx={{ minWidth: { xs: '100%', sm: 200 } }}>
              <InputLabel id="audit-action-label">Action</InputLabel>
              <Select
                labelId="audit-action-label"
                label="Action"
                value={actionFilter}
                onChange={(e) => setActionFilter(e.target.value)}
              >
                <MenuItem value="">All actions</MenuItem>
                {actions.map((action) => (
                  <MenuItem key={action} value={action}>{action}</MenuItem>
                ))}
              </Select>
            </FormControl>
            <TextField
              label="Date"
              type="date"
              value={dateFilter}
              onChange={(e) => setDateFilter(e.target.value)}
              size="small"
              slotProps={{ inputLabel: { shrink: true } }}
            />
            <Chip label={`${filtered.length} of ${events.length} events`} color="primary" variant="outlined" />
            <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>Refresh</Button>
            <Button variant="contained" startIcon={<VerifiedUserIcon />} onClick={verify} disabled={verifying}>
              {verifying ? 'Verifying…' : 'Verify integrity'}
            </Button>
          </Box>
          {integrity && (
            <Alert severity={integrity.intact ? 'success' : 'error'} sx={{ mb: 2 }}>
              {integrity.message} Each row is SHA-256 chained to the previous one; on PostgreSQL the
              database also rejects any UPDATE, DELETE or TRUNCATE of audit rows.
            </Alert>
          )}
          {loading ? (
            <Skeleton variant="rounded" height={300} />
          ) : error ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
              <Button variant="contained" onClick={load}>Retry</Button>
            </>
          ) : events.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No audit events recorded yet.</Typography>
          ) : filtered.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              No audit events match the current filters.
            </Typography>
          ) : (
            <TableContainer>
              <Table aria-label="Audit history">
                <TableHead>
                  <TableRow>
                    <TableCell>ID</TableCell>
                    <TableCell>Actor</TableCell>
                    <TableCell>Action</TableCell>
                    <TableCell>Details</TableCell>
                    <TableCell>Date</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {filtered.map((event) => (
                    <TableRow key={event.id}>
                      <TableCell>{event.id}</TableCell>
                      <TableCell>{event.username}</TableCell>
                      <TableCell>{event.action}</TableCell>
                      <TableCell>{event.details || '—'}</TableCell>
                      <TableCell>{formatTimestamp(event.createdAt)}</TableCell>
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
