import { useCallback, useEffect, useState } from 'react'
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Divider,
  FormControl,
  InputLabel,
  List,
  ListItem,
  ListItemText,
  MenuItem,
  Select,
  Skeleton,
  TextField,
  Typography,
} from '@mui/material'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { Application, Recommendation } from '../types'
import {
  actionErrorMessage,
  approvalProgressNotice,
  approveRecommendation,
  getApplications,
  listRecommendations,
  rejectRecommendation,
  runRecommendation,
} from '../services/api'
import ProviderChip from '../components/ProviderChip'
import SearchBox from '../components/SearchBox'

function statusColor(status: string): 'success' | 'error' | 'warning' | 'default' {
  if (status === 'APPROVED') return 'success'
  if (status === 'REJECTED') return 'error'
  if (status === 'PENDING') return 'warning'
  return 'default'
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

export default function Recommendations() {
  const [recommendations, setRecommendations] = useState<Recommendation[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [applications, setApplications] = useState<Application[]>([])
  const [selectedApp, setSelectedApp] = useState('')
  const [generating, setGenerating] = useState(false)
  const [generateError, setGenerateError] = useState<string | null>(null)

  const [actingId, setActingId] = useState<number | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [actionNotice, setActionNotice] = useState<string | null>(null)
  const [rejectingId, setRejectingId] = useState<number | null>(null)
  const [rejectReason, setRejectReason] = useState('')

  // client-side search over recommendations.
  const [search, setSearch] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [recs, apps] = await Promise.all([listRecommendations(), getApplications()])
      setRecommendations(recs)
      setApplications(apps)
      if (apps.length > 0) setSelectedApp((prev) => prev || apps[0].name)
    } catch {
      setError('Could not load recommendations. Check that the backend is running.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const generate = useCallback(async () => {
    if (!selectedApp || generating) return
    setGenerating(true)
    setGenerateError(null)
    setActionNotice(null)
    try {
      const created = await runRecommendation(selectedApp)
      setRecommendations((prev) => [created, ...prev])
      setActionNotice(`Recommendation for ${created.applicationName} generated — awaiting review.`)
    } catch {
      setGenerateError('Could not generate a recommendation. Check that the backend is running.')
    } finally {
      setGenerating(false)
    }
  }, [selectedApp, generating])

  const applyResult = useCallback((updated: Recommendation) => {
    setRecommendations((prev) => prev.map((r) => (r.id === updated.id ? updated : r)))
  }, [])

  const query = search.trim().toLowerCase()
  const filtered = query
    ? recommendations.filter((rec) =>
        [rec.applicationName, rec.strategy, rec.rationale, ...(rec.benefits ?? []), ...(rec.risks ?? []), ...(rec.dependencies ?? [])]
          .join(' ')
          .toLowerCase()
          .includes(query),
      )
    : recommendations

  function DetailList({ title, items, empty }: { title: string; items: string[] | undefined; empty: string }) {
    if (!items || items.length === 0) {
      return (
        <Box sx={{ mt: 2 }}>
          <Typography variant="subtitle1" gutterBottom>{title}</Typography>
          <Typography variant="body2" color="text.secondary">{empty}</Typography>
        </Box>
      )
    }
    return (
      <Box sx={{ mt: 2 }}>
        <Typography variant="subtitle1" gutterBottom>{title}</Typography>
        <List dense>
          {items.map((item, i) => (
            <ListItem key={`${title}-${i}`} divider>
              <ListItemText primary={item} />
            </ListItem>
          ))}
        </List>
      </Box>
    )
  }

  const approve = useCallback(async (rec: Recommendation) => {
    setActingId(rec.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await approveRecommendation(rec.id)
      applyResult(updated)
      setActionNotice(
        approvalProgressNotice(updated) ??
          `Recommendation for ${updated.applicationName} approved.`,
      )
    } catch (err) {
      setActionError(actionErrorMessage(err))
    } finally {
      setActingId(null)
    }
  }, [applyResult])

  const reject = useCallback(async (rec: Recommendation) => {
    const reason = rejectReason.trim()
    if (!reason) {
      setActionError('Please give a short reason for rejecting this recommendation.')
      return
    }
    setActingId(rec.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await rejectRecommendation(rec.id, reason)
      applyResult(updated)
      setRejectingId(null)
      setRejectReason('')
      setActionNotice(`Recommendation for ${updated.applicationName} rejected.`)
    } catch (err) {
      setActionError(actionErrorMessage(err))
    } finally {
      setActingId(null)
    }
  }, [rejectReason, applyResult])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Upgrade advice</Typography>
        <Chip label="Human approval required" color="warning" variant="outlined" />
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The Modernization Recommendation Agent proposes a strategy for each legacy application,
        with its rationale and evidence. Nothing is acted on until a human approves or rejects it
        here — recommendations stay PENDING until then.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Generate a recommendation</Typography>
          {loading ? (
            <Skeleton variant="rounded" height={56} />
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No applications found.</Typography>
          ) : (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="rec-app-label">Application</InputLabel>
                <Select
                  labelId="rec-app-label"
                  label="Application"
                  value={selectedApp}
                  onChange={(e) => setSelectedApp(e.target.value)}
                  disabled={generating}
                >
                  {applications.map((app) => (
                    <MenuItem key={app.id} value={app.name}>
                      {app.name} — {app.domain} ({app.status.replaceAll('_', ' ')})
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
              <Button
                variant="contained"
                startIcon={generating ? <CircularProgress size={18} color="inherit" /> : <PlayArrowIcon />}
                onClick={generate}
                disabled={generating || !selectedApp}
              >
                {generating ? 'Generating…' : 'Generate'}
              </Button>
            </Box>
          )}
          {generateError && (
            <Alert severity="error" sx={{ mt: 2 }}>{generateError}</Alert>
          )}
        </CardContent>
      </Card>

      {actionNotice && (
        <Alert severity="success" sx={{ mb: 2 }} onClose={() => setActionNotice(null)}>
          {actionNotice}
        </Alert>
      )}
      {actionError && (
        <Alert severity="error" sx={{ mb: 2 }} onClose={() => setActionError(null)}>
          {actionError}
        </Alert>
      )}

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>All recommendations</Typography>
        <SearchBox value={search} onChange={setSearch} label="Search recommendations" placeholder="Application, strategy…" />
        <Chip label={`${filtered.length} of ${recommendations.length} recommendations`} color="primary" variant="outlined" />
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>Refresh</Button>
      </Box>

      {loading ? (
        <Skeleton variant="rounded" height={300} />
      ) : error ? (
        <Card>
          <CardContent>
            <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
            <Button variant="contained" onClick={load}>Retry</Button>
          </CardContent>
        </Card>
      ) : recommendations.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No recommendations yet — generate one for an application above.
        </Typography>
      ) : filtered.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No recommendations match the current search.
        </Typography>
      ) : (
        filtered.map((rec) => {
          const isActing = actingId === rec.id
          const isRejecting = rejectingId === rec.id
          return (
            <Accordion key={rec.id} sx={{ mb: 1 }}>
              <AccordionSummary expandIcon={<ExpandMoreIcon />}>
                <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', width: '100%' }}>
                  <Typography variant="subtitle1" sx={{ fontWeight: 600, flexGrow: 1 }}>
                    {rec.applicationName}
                  </Typography>
                  <Chip label={rec.strategy.replaceAll('_', ' ')} size="small" color="primary" variant="outlined" />
                  <Chip label={`Confidence ${Math.round(rec.confidence * 100)}%`} size="small" variant="outlined" />
                  <Chip label={`Effort: ${rec.effort || '—'}`} size="small" variant="outlined" />
                  {rec.status === 'PENDING' &&
                    typeof rec.approvalsReceived === 'number' &&
                    typeof rec.approvalsRequired === 'number' &&
                    rec.approvalsRequired > 0 && (
                      <Chip
                        label={`${rec.approvalsReceived} of ${rec.approvalsRequired} approvals`}
                        size="small"
                        color="info"
                        variant="outlined"
                      />
                    )}
                  <Chip label={rec.status} size="small" color={statusColor(rec.status)} />
                </Box>
              </AccordionSummary>
              <AccordionDetails>
                <Typography variant="body1" sx={{ whiteSpace: 'pre-wrap' }}>{rec.rationale}</Typography>

                {/* benefits / risks / dependencies as
                    separate sections, plus the estimate disclaimer. */}
                <DetailList title="Benefits" items={rec.benefits} empty="No benefits listed." />
                <DetailList title="Risks" items={rec.risks} empty="No risks listed." />
                <DetailList title="Dependencies" items={rec.dependencies} empty="No dependencies listed." />
                {rec.estimateDisclaimer && (
                  <Alert severity="warning" sx={{ mt: 2 }}>
                    {rec.estimateDisclaimer}
                  </Alert>
                )}

                <Divider sx={{ my: 2 }} />
                <Typography variant="subtitle1" gutterBottom>Evidence</Typography>
                {rec.evidence.length === 0 ? (
                  <Typography variant="body2" color="text.secondary">No evidence listed.</Typography>
                ) : (
                  <List dense>
                    {rec.evidence.map((item, i) => (
                      <ListItem key={`${rec.id}-ev-${i}`} divider>
                        <ListItemText primary={item} />
                      </ListItem>
                    ))}
                  </List>
                )}

                <Typography variant="caption" color="text.secondary" sx={{ mt: 2, display: 'block' }}>
                  Requested by {rec.requestedBy || '—'}
                  {rec.createdAt ? ` · ${formatTimestamp(rec.createdAt)}` : ''}
                  {rec.reviewedBy ? ` · Reviewed by ${rec.reviewedBy}` : ''}
                  {rec.reviewedAt ? ` · ${formatTimestamp(rec.reviewedAt)}` : ''}
                  {rec.reviewReason ? ` · Reason: ${rec.reviewReason}` : ''}
                </Typography>

                {rec.status === 'PENDING' && (
                  <Box sx={{ mt: 2 }}>
                    {isRejecting ? (
                      <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'flex-end' }}>
                        <TextField
                          label="Reason for rejection"
                          value={rejectReason}
                          onChange={(e) => setRejectReason(e.target.value)}
                          sx={{ flexGrow: 1, minWidth: { xs: '100%', sm: 240 } }}
                          disabled={isActing}
                        />
                        <Button
                          variant="contained"
                          color="error"
                          onClick={() => reject(rec)}
                          disabled={isActing || !rejectReason.trim()}
                        >
                          {isActing ? 'Rejecting…' : 'Confirm reject'}
                        </Button>
                        <Button
                          variant="text"
                          onClick={() => {
                            setRejectingId(null)
                            setRejectReason('')
                          }}
                          disabled={isActing}
                        >
                          Cancel
                        </Button>
                      </Box>
                    ) : (
                      <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap' }}>
                        <Button
                          variant="contained"
                          color="success"
                          onClick={() => approve(rec)}
                          disabled={isActing}
                        >
                          {isActing ? 'Approving…' : 'Approve'}
                        </Button>
                        <Button
                          variant="outlined"
                          color="error"
                          onClick={() => {
                            setRejectingId(rec.id)
                            setRejectReason('')
                            setActionError(null)
                          }}
                          disabled={isActing}
                        >
                          Reject
                        </Button>
                      </Box>
                    )}
                  </Box>
                )}
              </AccordionDetails>
            </Accordion>
          )
        })
      )}
    </Box>
  )
}
