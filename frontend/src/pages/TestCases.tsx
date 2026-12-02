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
  Typography,
} from '@mui/material'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import ReviewActions from '../components/ReviewActions'
import CodeBlock from '../components/CodeBlock'
import SearchBox from '../components/SearchBox'
import type { Application, TestCase } from '../types'
import {
  actionErrorMessage,
  approvalProgressNotice,
  approveTestCase,
  getApplications,
  listTestCases,
  rejectTestCase,
  runTestingAgent,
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

export default function TestCases() {
  const [testCases, setTestCases] = useState<TestCase[]>([])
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

  // client-side search and category filter.
  const [search, setSearch] = useState('')
  const [categoryFilter, setCategoryFilter] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [items, apps] = await Promise.all([listTestCases(), getApplications()])
      setTestCases(items)
      setApplications(apps)
      if (apps.length > 0) setSelectedApp((prev) => prev || apps[0].name)
    } catch {
      setError('Could not load test cases. Check that the backend is running.')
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
      const run = await runTestingAgent(selectedApp)
      setTestCases(await listTestCases())
      const count = Array.isArray(run.findingsJson.testCaseIds) ? run.findingsJson.testCaseIds.length : 0
      setActionNotice(`Testing Agent generated ${count} test case${count === 1 ? '' : 's'} for ${selectedApp} — awaiting review.`)
    } catch {
      setGenerateError('Could not generate test cases. Check that the backend is running.')
    } finally {
      setGenerating(false)
    }
  }, [selectedApp, generating])

  const applyResult = useCallback((updated: TestCase) => {
    setTestCases((prev) => prev.map((t) => (t.id === updated.id ? updated : t)))
  }, [])

  const categories = [...new Set(testCases.map((t) => t.category).filter(Boolean))].sort()
  const query = search.trim().toLowerCase()
  const filtered = testCases.filter((item) => {
    if (categoryFilter && item.category !== categoryFilter) return false
    if (!query) return true
    return [item.name, item.applicationName, item.category, item.requirementRef ?? '', item.coverageNote ?? '']
      .join(' ')
      .toLowerCase()
      .includes(query)
  })

  const approve = useCallback(async (item: TestCase) => {
    setActingId(item.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await approveTestCase(item.id)
      applyResult(updated)
      setActionNotice(
        approvalProgressNotice(updated) ?? `Test case “${updated.name}” approved.`,
      )
    } catch (err) {
      setActionError(actionErrorMessage(err, 'test case'))
    } finally {
      setActingId(null)
    }
  }, [applyResult])

  const reject = useCallback(async (item: TestCase) => {
    const reason = rejectReason.trim()
    if (!reason) {
      setActionError('Please give a short reason for rejecting this test case.')
      return
    }
    setActingId(item.id)
    setActionError(null)
    setActionNotice(null)
    try {
      const updated = await rejectTestCase(item.id, reason)
      applyResult(updated)
      setRejectingId(null)
      setRejectReason('')
      setActionNotice(`Test case “${updated.name}” rejected.`)
    } catch (err) {
      setActionError(actionErrorMessage(err, 'test case'))
    } finally {
      setActingId(null)
    }
  }, [rejectReason, applyResult])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Test cases</Typography>
        <Chip label="Human approval required" color="warning" variant="outlined" />
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The Testing Agent generates test cases for an application — category, steps and the
        expected result. Test cases stay PENDING until a human approves or rejects them here.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Generate test cases</Typography>
          {loading ? (
            <Skeleton variant="rounded" height={56} />
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No applications found.</Typography>
          ) : (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="testing-app-label">Application</InputLabel>
                <Select
                  labelId="testing-app-label"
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
        <Typography variant="h5" sx={{ flexGrow: 1 }}>All test cases</Typography>
        <SearchBox value={search} onChange={setSearch} label="Search test cases" placeholder="Name, application, requirement…" />
        <FormControl size="small" sx={{ minWidth: { xs: '100%', sm: 180 } }}>
          <InputLabel id="testing-category-label">Category</InputLabel>
          <Select
            labelId="testing-category-label"
            label="Category"
            value={categoryFilter}
            onChange={(e) => setCategoryFilter(e.target.value)}
          >
            <MenuItem value="">All categories</MenuItem>
            {categories.map((category) => (
              <MenuItem key={category} value={category}>{category}</MenuItem>
            ))}
          </Select>
        </FormControl>
        <Chip label={`${filtered.length} of ${testCases.length} test cases`} color="primary" variant="outlined" />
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
      ) : testCases.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No test cases yet — generate some for an application above.
        </Typography>
      ) : filtered.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No test cases match the current filters.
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
                    {item.name}
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    {item.applicationName}
                  </Typography>
                  <Chip label={item.category || '—'} size="small" color="primary" variant="outlined" />
                  <Chip label={item.status} size="small" color={statusColor(item.status)} />
                </Box>
              </AccordionSummary>
              <AccordionDetails>
                <Typography variant="subtitle1" gutterBottom>Steps</Typography>
                {item.steps.length === 0 ? (
                  <Typography variant="body2" color="text.secondary">No steps listed.</Typography>
                ) : (
                  <List dense>
                    {item.steps.map((step, i) => (
                      <ListItem key={`${item.id}-step-${i}`} divider>
                        <ListItemText primary={`${i + 1}. ${step}`} />
                      </ListItem>
                    ))}
                  </List>
                )}

                <Typography variant="body1" sx={{ mt: 1 }}>
                  <strong>Expected result:</strong> {item.expectedResult || '—'}
                </Typography>

                {/* traceability to requirements + coverage,
                    and the generated JUnit / API-automation templates and
                    SQL validation query, each downloadable. */}
                {(item.requirementRef || item.coverageNote) && (
                  <Box sx={{ mt: 2 }}>
                    <Typography variant="subtitle1" gutterBottom>Traceability</Typography>
                    {item.requirementRef && (
                      <Typography variant="body2">
                        <strong>Requirement:</strong> {item.requirementRef}
                      </Typography>
                    )}
                    {item.coverageNote && (
                      <Typography variant="body2">
                        <strong>Coverage:</strong> {item.coverageNote}
                      </Typography>
                    )}
                  </Box>
                )}
                <Box sx={{ mt: 2 }}>
                  <CodeBlock
                    title="JUnit template"
                    filename={`test-case-${item.id}.java`}
                    content={item.junitTemplate}
                  />
                  <CodeBlock
                    title="API automation template"
                    filename={`test-case-${item.id}-api.http`}
                    content={item.apiAutomationTemplate}
                  />
                  <CodeBlock
                    title="SQL validation query"
                    filename={`test-case-${item.id}-validation.sql`}
                    content={item.sqlValidationQuery}
                  />
                </Box>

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
