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
  Typography,
} from '@mui/material'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import ReviewActions from '../components/ReviewActions'
import CodeBlock from '../components/CodeBlock'
import SearchBox from '../components/SearchBox'
import type { ApiPlan, Application } from '../types'
import {
  actionErrorMessage,
  approvalProgressNotice,
  approveApiPlan,
  getApplications,
  listApiPlans,
  rejectApiPlan,
  runApiModernization,
} from '../services/api'
import ProviderChip from '../components/ProviderChip'

function statusColor(status: string): 'success' | 'error' | 'warning' | 'default' {
  if (status === 'APPROVED') return 'success'
  if (status === 'REJECTED') return 'error'
  if (status === 'PENDING') return 'warning'
  return 'default'
}

function formatTimestamp(value: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

export default function ApiPlans() {
  const [plans, setPlans] = useState<ApiPlan[]>([])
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

  // client-side search over API plans.
  const [search, setSearch] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [items, apps] = await Promise.all([listApiPlans(), getApplications()])
      setPlans(items)
      setApplications(apps)
      if (apps.length > 0) setSelectedApp((prev) => prev || apps[0].name)
    } catch {
      setError('Could not load API plans. Check that the backend is running.')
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
      const run = await runApiModernization(selectedApp)
      setPlans(await listApiPlans())
      const count = Array.isArray(run.findingsJson.planIds) ? run.findingsJson.planIds.length : 0
      setActionNotice(`API Modernization Agent generated ${count} API plan${count === 1 ? '' : 's'} for ${selectedApp} — awaiting review.`)
    } catch {
      setGenerateError('Could not generate API plans. Check that the backend is running.')
    } finally {
      setGenerating(false)
    }
  }, [selectedApp, generating])

  const applyResult = useCallback((updated: ApiPlan) => {
    setPlans((prev) => prev.map((p) => (p.id === updated.id ? updated : p)))
  }, [])

  const query = search.trim().toLowerCase()
  const filtered = query
    ? plans.filter((item) =>
        [item.applicationName, item.legacyInterface, item.httpMethod, item.restPath, item.description]
          .join(' ')
          .toLowerCase()
          .includes(query),
      )
    : plans

  const approve = useCallback(async (item: ApiPlan) => {
    setActingId(item.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await approveApiPlan(item.id)
      applyResult(updated)
      setActionNotice(
        approvalProgressNotice(updated) ??
          `API plan ${updated.httpMethod} ${updated.restPath} approved.`,
      )
    } catch (err) {
      setActionError(actionErrorMessage(err, 'API plan'))
    } finally {
      setActingId(null)
    }
  }, [applyResult])

  const reject = useCallback(async (item: ApiPlan) => {
    const reason = rejectReason.trim()
    if (!reason) {
      setActionError('Please give a short reason for rejecting this API plan.')
      return
    }
    setActingId(item.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await rejectApiPlan(item.id, reason)
      applyResult(updated)
      setRejectingId(null)
      setRejectReason('')
      setActionNotice(`API plan ${updated.httpMethod} ${updated.restPath} rejected.`)
    } catch (err) {
      setActionError(actionErrorMessage(err, 'API plan'))
    } finally {
      setActingId(null)
    }
  }, [rejectReason, applyResult])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>New APIs</Typography>
        <Chip label="Human approval required" color="warning" variant="outlined" />
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The API Modernization Agent turns legacy interfaces into REST API plans — method, path
        and a description of what the endpoint does. Plans stay PENDING until a human approves
        or rejects them here.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Generate API plans</Typography>
          {loading ? (
            <Skeleton variant="rounded" height={56} />
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No applications found.</Typography>
          ) : (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="api-app-label">Application</InputLabel>
                <Select
                  labelId="api-app-label"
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
        <Typography variant="h5" sx={{ flexGrow: 1 }}>All API plans</Typography>
        <SearchBox value={search} onChange={setSearch} label="Search API plans" placeholder="Path, method, interface…" />
        <Chip label={`${filtered.length} of ${plans.length} plans`} color="primary" variant="outlined" />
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
      ) : plans.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No API plans yet — generate some for an application above.
        </Typography>
      ) : filtered.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No API plans match the current search.
        </Typography>
      ) : (
        filtered.map((item) => {
          const isActing = actingId === item.id
          const isRejecting = rejectingId === item.id
          return (
            <Accordion key={item.id} sx={{ mb: 1 }}>
              <AccordionSummary expandIcon={<ExpandMoreIcon />}>
                <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', width: '100%' }}>
                  <Typography variant="subtitle1" sx={{ fontWeight: 600, flexGrow: 1 }}>
                    {item.applicationName}
                  </Typography>
                  <Chip label={item.httpMethod || '—'} size="small" color="primary" variant="outlined" />
                  <Typography variant="body2" color="text.secondary">
                    {item.restPath || '—'}
                  </Typography>
                  <Chip label={item.status} size="small" color={statusColor(item.status)} />
                </Box>
              </AccordionSummary>
              <AccordionDetails>
                <Typography variant="body1">
                  <strong>Legacy interface:</strong> {item.legacyInterface || '—'}
                </Typography>
                <Typography variant="body1" sx={{ mt: 1, whiteSpace: 'pre-wrap' }}>
                  {item.description || 'No description.'}
                </Typography>

                {/* generated OpenAPI spec and Spring Boot
                    templates (each downloadable), plus backward-compat and
                    versioning notes. */}
                <Box sx={{ mt: 2 }}>
                  <CodeBlock
                    title="OpenAPI specification"
                    filename={`api-plan-${item.id}-openapi.yaml`}
                    content={item.openApiSpec}
                  />
                  <CodeBlock
                    title="Controller template"
                    filename={`api-plan-${item.id}-controller.java`}
                    content={item.controllerTemplate}
                  />
                  <CodeBlock
                    title="DTO template"
                    filename={`api-plan-${item.id}-dto.java`}
                    content={item.dtoTemplate}
                  />
                  <CodeBlock
                    title="Service interface template"
                    filename={`api-plan-${item.id}-service.java`}
                    content={item.serviceInterfaceTemplate}
                  />
                </Box>
                {(item.backwardCompatNotes || item.versioningNotes) && (
                  <Box sx={{ mt: 1 }}>
                    {item.backwardCompatNotes && (
                      <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}>
                        <strong>Backward compatibility:</strong> {item.backwardCompatNotes}
                      </Typography>
                    )}
                    {item.versioningNotes && (
                      <Typography variant="body2" sx={{ mt: 1, whiteSpace: 'pre-wrap' }}>
                        <strong>Versioning:</strong> {item.versioningNotes}
                      </Typography>
                    )}
                  </Box>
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
              </AccordionDetails>
            </Accordion>
          )
        })
      )}
    </Box>
  )
}
