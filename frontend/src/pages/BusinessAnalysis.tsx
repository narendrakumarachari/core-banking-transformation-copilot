import { useCallback, useEffect, useState } from 'react'
import {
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
  ListItemButton,
  ListItemText,
  MenuItem,
  Select,
  Skeleton,
  TextField,
  Typography,
} from '@mui/material'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { Application, BusinessAnalysis, BusinessStatement } from '../types'
import {
  businessAnalysisErrorMessage,
  getApplications,
  getBusinessAnalysis,
  isBackendUnavailable,
  listBusinessAnalyses,
  runBusinessAnalysis,
} from '../services/api'
import ProviderChip from '../components/ProviderChip'

import { SUGGESTED_TOPICS } from '../data/businessAnalysisTopics'

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

function statementSource(item: BusinessStatement): string {
  return [item.documentTitle, item.source].filter(Boolean).join(' — ')
}

function Section({ title, items, empty }: { title: string; items: BusinessStatement[]; empty: string }) {
  return (
    <Box sx={{ mt: 2 }}>
      <Typography variant="subtitle1" gutterBottom>{title}</Typography>
      {items.length === 0 ? (
        <Typography variant="body2" color="text.secondary">{empty}</Typography>
      ) : (
        <List dense>
          {items.map((item, i) => (
            <ListItem key={`${title}-${i}`} divider>
              <ListItemText
                primary={`${i + 1}. ${item.text}`}
                secondary={statementSource(item) || undefined}
              />
            </ListItem>
          ))}
        </List>
      )}
    </Box>
  )
}

export default function BusinessAnalysisPage() {
  const [applications, setApplications] = useState<Application[]>([])
  const [appsLoading, setAppsLoading] = useState(true)
  const [appsError, setAppsError] = useState<string | null>(null)
  const [selected, setSelected] = useState('')
  const [topic, setTopic] = useState('')
  const [running, setRunning] = useState(false)
  const [result, setResult] = useState<BusinessAnalysis | null>(null)
  const [runError, setRunError] = useState<string | null>(null)
  const [history, setHistory] = useState<BusinessAnalysis[]>([])
  const [historyLoading, setHistoryLoading] = useState(true)
  const [historyError, setHistoryError] = useState<string | null>(null)
  const [loadingDetail, setLoadingDetail] = useState(false)

  const loadApplications = useCallback(async () => {
    setAppsLoading(true)
    setAppsError(null)
    try {
      const apps = await getApplications()
      setApplications(apps)
      if (apps.length > 0) setSelected((prev) => prev || apps[0].name)
    } catch {
      setAppsError('Could not load the application inventory. Check that the backend is running.')
    } finally {
      setAppsLoading(false)
    }
  }, [])

  const loadHistory = useCallback(async () => {
    setHistoryLoading(true)
    setHistoryError(null)
    try {
      setHistory(await listBusinessAnalyses())
    } catch (error) {
      // History is secondary — a down backend already blocks runs; keep the
      // page usable and say so rather than failing the whole page.
      if (isBackendUnavailable(error)) {
        setHistoryError('Past analyses are unavailable while the backend is unreachable.')
      } else {
        setHistoryError('Could not load past analyses.')
      }
    } finally {
      setHistoryLoading(false)
    }
  }, [])

  useEffect(() => {
    loadApplications()
    loadHistory()
  }, [loadApplications, loadHistory])

  const runAnalysis = useCallback(async () => {
    if (!selected || running) return
    const trimmedTopic = topic.trim()
    if (trimmedTopic.length === 0) {
      setRunError('Topic is required — enter a topic of up to 500 characters.')
      return
    }
    setRunning(true)
    setRunError(null)
    setResult(null)
    try {
      const analysis = await runBusinessAnalysis(selected, trimmedTopic)
      setResult(analysis)
      setHistory((prev) => [analysis, ...prev.filter((item) => item.id !== analysis.id)])
    } catch (error) {
      setRunError(businessAnalysisErrorMessage(error))
    } finally {
      setRunning(false)
    }
  }, [selected, topic, running])

  const openHistoryItem = useCallback(async (id: number) => {
    setLoadingDetail(true)
    setRunError(null)
    try {
      setResult(await getBusinessAnalysis(id))
    } catch (error) {
      setRunError(businessAnalysisErrorMessage(error))
    } finally {
      setLoadingDetail(false)
    }
  }, [])

  const suggestions = SUGGESTED_TOPICS[selected] ?? []
  const documented = result?.documentedVsAssumed.filter((item) => item.label === 'documented') ?? []
  const assumed = result?.documentedVsAssumed.filter((item) => item.label === 'assumed') ?? []

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>How it works</Typography>
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The Business Analysis Agent explains how an application&apos;s business workflows work,
        from the ABC Bank knowledge base: ordered workflow steps, lifecycle states and the
        business rules behind them, with citations. Every statement is labelled documented
        (from a source document) or assumed (a gap in the documents — not a fact). Results are
        synthetic demo analysis and are unverified until a human reviews them.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          {appsLoading ? (
            <Skeleton variant="rounded" height={56} />
          ) : appsError ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{appsError}</Alert>
              <Button variant="contained" onClick={loadApplications}>Retry</Button>
            </>
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No applications found.</Typography>
          ) : (
            <Box sx={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
              <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
                <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                  <InputLabel id="business-analysis-app-label">Application</InputLabel>
                  <Select
                    labelId="business-analysis-app-label"
                    label="Application"
                    value={selected}
                    onChange={(e) => setSelected(e.target.value)}
                    disabled={running}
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
                  startIcon={running ? <CircularProgress size={18} color="inherit" /> : <PlayArrowIcon />}
                  onClick={runAnalysis}
                  disabled={running || !selected}
                >
                  {running ? 'Analyzing…' : 'Run analysis'}
                </Button>
              </Box>

              <TextField
                label="Topic"
                placeholder="e.g. interest lifecycle"
                value={topic}
                onChange={(e) => setTopic(e.target.value.slice(0, 500))}
                disabled={running}
                fullWidth
                helperText="What should the agent explain? Up to 500 characters."
                slotProps={{ inputLabel: { shrink: true } }}
              />

              {suggestions.length > 0 && (
                <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center' }}>
                  <Typography variant="body2" color="text.secondary">Suggested topics:</Typography>
                  {suggestions.map((suggestion) => (
                    <Chip
                      key={suggestion}
                      label={suggestion}
                      size="small"
                      variant={topic === suggestion ? 'filled' : 'outlined'}
                      color={topic === suggestion ? 'primary' : 'default'}
                      onClick={() => setTopic(suggestion)}
                      disabled={running}
                    />
                  ))}
                </Box>
              )}
            </Box>
          )}
        </CardContent>
      </Card>

      {runError && (
        <Alert
          severity="error"
          sx={{ mb: 2 }}
          action={<Button color="inherit" size="small" onClick={runAnalysis}>Retry</Button>}
        >
          {runError}
        </Alert>
      )}

      {running && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Skeleton variant="text" width="90%" />
            <Skeleton variant="text" width="70%" />
            <Skeleton variant="text" width="80%" />
          </CardContent>
        </Card>
      )}

      {result && !running && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: 1 }}>
              <Typography variant="h6" sx={{ flexGrow: 1 }}>
                {result.topic} — {result.applicationName}
              </Typography>
              <Chip label={result.status} size="small" color="success" variant="outlined" />
              <Chip
                label={`Confidence: ${Math.round(result.confidence * 100)}%`}
                size="small"
                variant="outlined"
              />
              <ProviderChip size="small" />
            </Box>
            <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
              {result.createdAt ? `Analyzed ${formatTimestamp(result.createdAt)}` : ''}
            </Typography>

            <Section
              title="Workflow steps"
              items={result.workflowSteps}
              empty="No workflow steps documented for this topic."
            />

            <Box sx={{ mt: 2 }}>
              <Typography variant="subtitle1" gutterBottom>Lifecycle states</Typography>
              {result.lifecycleStates.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No lifecycle states documented.</Typography>
              ) : (
                <List dense>
                  {result.lifecycleStates.map((state, i) => (
                    <ListItem key={`lifecycle-${i}`} divider>
                      <ListItemText
                        primary={state.text}
                        secondary={statementSource(state) || undefined}
                      />
                    </ListItem>
                  ))}
                </List>
              )}
            </Box>

            <Divider sx={{ my: 2 }} />
            <Box sx={{ mt: 2 }}>
              <Typography variant="subtitle1" gutterBottom>Business rules</Typography>
              {result.businessRules.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No business rules documented for this topic.</Typography>
              ) : (
                <List dense>
                  {result.businessRules.map((rule, i) => (
                    <ListItem key={`rule-${i}`} divider>
                      <ListItemText
                        primary={rule.text}
                        secondary={statementSource(rule) || undefined}
                      />
                    </ListItem>
                  ))}
                </List>
              )}
            </Box>

            <Divider sx={{ my: 2 }} />
            <Box sx={{ mt: 2 }}>
              <Typography variant="subtitle1" gutterBottom>Sources</Typography>
              {result.citations.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No source documents cited.</Typography>
              ) : (
                <List dense>
                  {result.citations.map((citation, i) => (
                    <ListItem key={`citation-${i}`} divider>
                      <ListItemText
                        primary={citation.documentTitle || citation.source || 'Untitled document'}
                        secondary={citation.excerpt}
                      />
                      {citation.score > 0 && (
                        <Chip label={`${Math.round(citation.score * 100)}%`} size="small" variant="outlined" />
                      )}
                    </ListItem>
                  ))}
                </List>
              )}
            </Box>

            <Divider sx={{ my: 2 }} />
            <Box sx={{ mt: 2 }}>
              <Typography variant="subtitle1" gutterBottom>Documented vs assumed</Typography>
              <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
                Assumed statements are gaps in the documents, not facts — verify them before acting on them.
              </Typography>
              {documented.length === 0 && assumed.length === 0 ? (
                <Typography variant="body2" color="text.secondary">Nothing labelled.</Typography>
              ) : (
                <List dense>
                  {documented.map((item, i) => (
                    <ListItem key={`documented-${i}`} divider>
                      <ListItemText primary={item.statement} />
                      <Chip label="Documented" size="small" color="success" variant="outlined" />
                    </ListItem>
                  ))}
                  {assumed.map((item, i) => (
                    <ListItem key={`assumed-${i}`} divider sx={{ bgcolor: 'warning.light', opacity: 0.9 }}>
                      <ListItemText primary={item.statement} />
                      <Chip label="Assumed" size="small" color="warning" variant="outlined" />
                    </ListItem>
                  ))}
                </List>
              )}
            </Box>
          </CardContent>
        </Card>
      )}

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 1 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>Past analyses</Typography>
        <Chip label={`${history.length} analyses`} color="primary" variant="outlined" />
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={loadHistory}>Refresh</Button>
      </Box>

      {historyLoading || loadingDetail ? (
        <Skeleton variant="rounded" height={120} />
      ) : historyError ? (
        <Alert severity="warning">{historyError}</Alert>
      ) : history.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No analyses yet — run the agent above.
        </Typography>
      ) : (
        <List>
          {history.map((item) => (
            <ListItem key={item.id} divider disablePadding>
              <ListItemButton onClick={() => openHistoryItem(item.id)}>
                <ListItemText
                  primary={`${item.topic} — ${item.applicationName}`}
                  secondary={`${item.status}${item.createdAt ? ` · ${formatTimestamp(item.createdAt)}` : ''} · Confidence ${Math.round(item.confidence * 100)}%`}
                />
                <Chip label={item.status} size="small" variant="outlined" />
              </ListItemButton>
            </ListItem>
          ))}
        </List>
      )}
    </Box>
  )
}
