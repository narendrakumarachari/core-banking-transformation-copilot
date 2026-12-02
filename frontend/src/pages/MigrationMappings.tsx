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
  MenuItem,
  Select,
  Skeleton,
  TextField,
  Typography,
} from '@mui/material'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import ReviewActions from '../components/ReviewActions'
import SearchBox from '../components/SearchBox'
import type { Application, MigrationMapping } from '../types'
import {
  actionErrorMessage,
  approvalProgressNotice,
  approveMigrationMapping,
  getApplications,
  listMigrationMappings,
  rejectMigrationMapping,
  requestMappingClarification,
  runDataMigration,
} from '../services/api'
import ProviderChip from '../components/ProviderChip'

function statusColor(status: string): 'success' | 'error' | 'warning' | 'info' | 'default' {
  if (status === 'APPROVED') return 'success'
  if (status === 'REJECTED') return 'error'
  if (status === 'PENDING') return 'warning'
  if (status === 'AI_SUGGESTED') return 'info'
  if (status === 'NEEDS_CLARIFICATION') return 'warning'
  return 'default'
}

function validationColor(status: string | null | undefined): 'success' | 'warning' | 'default' {
  if (status === 'VALID') return 'success'
  if (status === 'NEEDS_CLARIFICATION') return 'warning'
  return 'default'
}

function formatTimestamp(value: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

export default function MigrationMappings() {
  const [mappings, setMappings] = useState<MigrationMapping[]>([])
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

  // clarification flow + client-side search.
  const [clarifyingId, setClarifyingId] = useState<number | null>(null)
  const [clarifyReason, setClarifyReason] = useState('')
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [items, apps] = await Promise.all([listMigrationMappings(), getApplications()])
      setMappings(items)
      setApplications(apps)
      if (apps.length > 0) setSelectedApp((prev) => prev || apps[0].name)
    } catch {
      setError('Could not load field mappings. Check that the backend is running.')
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
      const run = await runDataMigration(selectedApp)
      const fresh = await listMigrationMappings()
      setMappings(fresh)
      // Live run findings carry mappingCount (and mappingIds) — there is
      // no `mappings` array, so the old code always reported 0.
      const count =
        typeof run.findingsJson.mappingCount === 'number'
          ? run.findingsJson.mappingCount
          : Array.isArray(run.findingsJson.mappingIds)
            ? run.findingsJson.mappingIds.length
            : 0
      setActionNotice(`Data Migration Agent generated ${count} field mapping${count === 1 ? '' : 's'} for ${selectedApp} — awaiting review.`)
    } catch {
      setGenerateError('Could not generate field mappings. Check that the backend is running.')
    } finally {
      setGenerating(false)
    }
  }, [selectedApp, generating])

  const applyResult = useCallback((updated: MigrationMapping) => {
    setMappings((prev) => prev.map((m) => (m.id === updated.id ? updated : m)))
  }, [])

  const statuses = [...new Set(mappings.map((m) => m.status).filter(Boolean))].sort()
  const query = search.trim().toLowerCase()
  const filtered = mappings.filter((item) => {
    if (statusFilter && item.status !== statusFilter) return false
    if (!query) return true
    return [item.applicationName, item.sourceField, item.targetEntity, item.targetField, item.transformation, item.aiExplanation ?? '']
      .join(' ')
      .toLowerCase()
      .includes(query)
  })

  const clarify = useCallback(async (item: MigrationMapping) => {
    const reason = clarifyReason.trim()
    if (!reason) {
      setActionError('Please give a short reason for requesting clarification.')
      return
    }
    setActingId(item.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await requestMappingClarification(item.id, reason)
      applyResult(updated)
      setClarifyingId(null)
      setClarifyReason('')
      setActionNotice(`Clarification requested for ${updated.sourceField} → ${updated.targetEntity}.${updated.targetField}.`)
    } catch (err) {
      setActionError(actionErrorMessage(err, 'mapping'))
    } finally {
      setActingId(null)
    }
  }, [clarifyReason, applyResult])

  const approve = useCallback(async (item: MigrationMapping) => {
    setActingId(item.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await approveMigrationMapping(item.id)
      applyResult(updated)
      setActionNotice(
        approvalProgressNotice(updated) ??
          `Mapping ${updated.sourceField} → ${updated.targetEntity}.${updated.targetField} approved.`,
      )
    } catch (err) {
      setActionError(actionErrorMessage(err, 'mapping'))
    } finally {
      setActingId(null)
    }
  }, [applyResult])

  const reject = useCallback(async (item: MigrationMapping) => {
    const reason = rejectReason.trim()
    if (!reason) {
      setActionError('Please give a short reason for rejecting this mapping.')
      return
    }
    setActingId(item.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await rejectMigrationMapping(item.id, reason)
      applyResult(updated)
      setRejectingId(null)
      setRejectReason('')
      setActionNotice(`Mapping ${updated.sourceField} → ${updated.targetEntity}.${updated.targetField} rejected.`)
    } catch (err) {
      setActionError(actionErrorMessage(err, 'mapping'))
    } finally {
      setActingId(null)
    }
  }, [rejectReason, applyResult])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Field matching</Typography>
        <Chip label="Human approval required" color="warning" variant="outlined" />
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The Data Migration Agent suggests field mappings from legacy fields to the modern domain
        model, with a transformation and a confidence score per mapping. Mappings stay PENDING
        until a human approves or rejects them here.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Generate field mappings</Typography>
          {loading ? (
            <Skeleton variant="rounded" height={56} />
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No applications found.</Typography>
          ) : (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="migration-app-label">Application</InputLabel>
                <Select
                  labelId="migration-app-label"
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
        <Typography variant="h5" sx={{ flexGrow: 1 }}>All field mappings</Typography>
        <SearchBox value={search} onChange={setSearch} label="Search mappings" placeholder="Field, entity, transformation…" />
        <FormControl size="small" sx={{ minWidth: { xs: '100%', sm: 180 } }}>
          <InputLabel id="migration-status-label">Status</InputLabel>
          <Select
            labelId="migration-status-label"
            label="Status"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
          >
            <MenuItem value="">All statuses</MenuItem>
            {statuses.map((status) => (
              <MenuItem key={status} value={status}>{status.replaceAll('_', ' ')}</MenuItem>
            ))}
          </Select>
        </FormControl>
        <Chip label={`${filtered.length} of ${mappings.length} mappings`} color="primary" variant="outlined" />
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
      ) : mappings.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No field mappings yet — generate some for an application above.
        </Typography>
      ) : filtered.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No mappings match the current filters.
        </Typography>
      ) : (
        filtered.map((item) => {
          const isActing = actingId === item.id
          const isRejecting = rejectingId === item.id
          const isClarifying = clarifyingId === item.id
          // approve/reject work from AI_SUGGESTED as well
          // as PENDING; clarification is offered from those two states.
          const canReview = item.status === 'PENDING' || item.status === 'AI_SUGGESTED'
          return (
            <Accordion key={item.id} sx={{ mb: 1 }}>
              <AccordionSummary expandIcon={<ExpandMoreIcon />}>
                <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', width: '100%' }}>
                  <Typography variant="subtitle1" sx={{ fontWeight: 600, flexGrow: 1 }}>
                    {item.applicationName}
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    {item.sourceField} → {item.targetEntity}.{item.targetField}
                  </Typography>
                  <Chip label={`Confidence ${Math.round(item.confidence * 100)}%`} size="small" variant="outlined" />
                  <Chip label={item.status === 'AI_SUGGESTED' ? 'AWAITING REVIEW' : item.status.replaceAll('_', ' ')} size="small" color={statusColor(item.status)} />
                </Box>
              </AccordionSummary>
              <AccordionDetails>
                <Typography variant="body1">
                  <strong>Transformation:</strong> {item.transformation || '—'}
                </Typography>
                {/* source/target types, AI explanation,
                    validation status. */}
                <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mt: 2 }}>
                  <Chip label={`Source type: ${item.sourceType || '—'}`} variant="outlined" />
                  <Chip label={`Target type: ${item.targetType || '—'}`} variant="outlined" />
                  <Chip
                    label={`Validation: ${(item.validationStatus || 'UNVALIDATED').replaceAll('_', ' ')}`}
                    size="small"
                    color={validationColor(item.validationStatus)}
                    variant="outlined"
                  />
                </Box>
                {item.aiExplanation && (
                  <Typography variant="body1" sx={{ mt: 2, whiteSpace: 'pre-wrap' }}>
                    <strong>{item.aiExplanation.startsWith('AI-') ? 'AI explanation' : 'Rule-engine explanation'}:</strong> {item.aiExplanation}
                  </Typography>
                )}

                <Divider sx={{ my: 2 }} />
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                  {item.reviewedBy ? `Reviewed by ${item.reviewedBy}` : 'Not yet reviewed'}
                  {item.reviewedAt ? ` · ${formatTimestamp(item.reviewedAt)}` : ''}
                  {item.reviewReason ? ` · Reason: ${item.reviewReason}` : ''}
                </Typography>

                <ReviewActions
                  status={item.status}
                  acting={isActing}
                  rejecting={isRejecting}
                  rejectReason={rejectReason}
                  approvalsReceived={item.approvalsReceived}
                  approvalsRequired={item.approvalsRequired}
                  reviewableStatuses={['PENDING', 'AI_SUGGESTED']}
                  onApprove={() => approve(item)}
                  onStartReject={() => {
                    setRejectingId(item.id)
                    setRejectReason('')
                    setActionError(null)
                  }}
                  onCancelReject={() => {
                    setRejectingId(null)
                    setRejectReason('')
                  }}
                  onRejectReasonChange={setRejectReason}
                  onConfirmReject={() => reject(item)}
                />
                {canReview && (
                  <Box sx={{ mt: 2 }}>
                    {isClarifying ? (
                      <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'flex-end' }}>
                        <TextField
                          label="What needs clarification?"
                          value={clarifyReason}
                          onChange={(e) => setClarifyReason(e.target.value)}
                          sx={{ flexGrow: 1, minWidth: { xs: '100%', sm: 240 } }}
                          disabled={isActing}
                        />
                        <Button
                          variant="contained"
                          onClick={() => clarify(item)}
                          disabled={isActing || !clarifyReason.trim()}
                        >
                          {isActing ? 'Requesting…' : 'Confirm request'}
                        </Button>
                        <Button
                          variant="text"
                          onClick={() => {
                            setClarifyingId(null)
                            setClarifyReason('')
                          }}
                          disabled={isActing}
                        >
                          Cancel
                        </Button>
                      </Box>
                    ) : (
                      <Button
                        variant="outlined"
                        onClick={() => {
                          setClarifyingId(item.id)
                          setClarifyReason('')
                          setActionError(null)
                        }}
                        disabled={isActing}
                      >
                        Request Clarification
                      </Button>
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
