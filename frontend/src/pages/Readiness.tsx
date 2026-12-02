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
  LinearProgress,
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
import type { Application, ReadinessAssessment, ReadinessDimensions } from '../types'
import {
  getApplications,
  listReadiness,
  runReadiness,
} from '../services/api'
import ProviderChip from '../components/ProviderChip'
import SearchBox from '../components/SearchBox'

function checklistColor(status: string): 'success' | 'error' | 'warning' | 'default' {
  if (status === 'COMPLETED') return 'success'
  if (status === 'FAILED') return 'error'
  if (status === 'PENDING') return 'warning'
  return 'default'
}

function ChecklistSection({ item }: { item: ReadinessAssessment }) {
  const checklist = item.checklist ?? []
  return (
    <>
      <Divider sx={{ my: 2 }} />
      <Typography variant="subtitle1" gutterBottom>
        Readiness checklist ({checklist.filter((c) => c.status === 'COMPLETED').length} of {checklist.length} completed)
      </Typography>
      {checklist.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No checklist from this backend yet.
        </Typography>
      ) : (
        <List dense>
          {checklist.map((entry, i) => (
            <ListItem key={`${item.id}-check-${i}`} divider>
              <ListItemText primary={entry.item} secondary={entry.detail || undefined} />
              <Chip label={entry.status || '—'} size="small" color={checklistColor(entry.status)} />
            </ListItem>
          ))}
        </List>
      )}
      {(item.openRisks?.length ?? 0) > 0 && (
        <Box sx={{ mt: 2 }}>
          <Typography variant="subtitle1" gutterBottom>Open risks</Typography>
          <List dense>
            {item.openRisks!.map((risk, i) => (
              <ListItem key={`${item.id}-risk-${i}`} divider>
                <ListItemText primary={risk} />
              </ListItem>
            ))}
          </List>
        </Box>
      )}
      {(item.requiredApprovals?.length ?? 0) > 0 && (
        <Box sx={{ mt: 2 }}>
          <Typography variant="subtitle1" gutterBottom>Required approvals</Typography>
          <List dense>
            {item.requiredApprovals!.map((approval, i) => (
              <ListItem key={`${item.id}-appr-${i}`} divider>
                <ListItemText primary={approval} />
              </ListItem>
            ))}
          </List>
        </Box>
      )}
      {(item.nextActions?.length ?? 0) > 0 && (
        <Box sx={{ mt: 2 }}>
          <Typography variant="subtitle1" gutterBottom>Next actions</Typography>
          <List dense>
            {item.nextActions!.map((action, i) => (
              <ListItem key={`${item.id}-next-${i}`} divider>
                <ListItemText primary={action} />
              </ListItem>
            ))}
          </List>
        </Box>
      )}
      {item.goLiveRecommendation && (
        <Box sx={{ mt: 2 }}>
          <Typography variant="subtitle1" gutterBottom>Go-live recommendation</Typography>
          <Typography variant="body1">{item.goLiveRecommendation}</Typography>
          <Alert severity="warning" sx={{ mt: 1 }}>
            {item.disclaimer || 'A go-live recommendation is never production authorization.'}
          </Alert>
        </Box>
      )}
    </>
  )
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

const DIMENSION_LABELS: { key: Exclude<keyof ReadinessDimensions, 'weights'>; label: string }[] = [
  { key: 'codeAnalysability', label: 'Code analysability' },
  { key: 'riskInverted', label: 'Risk (inverted)' },
  { key: 'dataMigration', label: 'Data migration' },
  { key: 'testReadiness', label: 'Test readiness' },
  { key: 'recommendationDecided', label: 'Recommendations decided' },
]

function DimensionBar({ label, value }: { label: string; value: number }) {
  return (
    <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, mb: 1 }}>
      <Typography variant="body2" sx={{ minWidth: 90 }}>{label}</Typography>
      <LinearProgress
        variant="determinate"
        value={Math.max(0, Math.min(100, value))}
        sx={{ flexGrow: 1, height: 8, borderRadius: 4 }}
      />
      <Typography variant="body2" sx={{ minWidth: 36, textAlign: 'right' }}>
        {Math.round(value)}
      </Typography>
    </Box>
  )
}

export default function Readiness() {
  const [assessments, setAssessments] = useState<ReadinessAssessment[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [applications, setApplications] = useState<Application[]>([])
  const [selectedApp, setSelectedApp] = useState('')
  const [assessing, setAssessing] = useState(false)
  const [assessError, setAssessError] = useState<string | null>(null)
  const [assessNotice, setAssessNotice] = useState<string | null>(null)

  // client-side search over the assessments list.
  const [search, setSearch] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [items, apps] = await Promise.all([listReadiness(), getApplications()])
      setAssessments(items)
      setApplications(apps)
    } catch {
      setError('Could not load readiness assessments. Check that the backend is running.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const assess = useCallback(async () => {
    if (assessing) return
    setAssessing(true)
    setAssessError(null)
    setAssessNotice(null)
    try {
      const run = await runReadiness(selectedApp || undefined)
      setAssessments(await listReadiness())
      const count = Array.isArray(run.findingsJson.assessments) ? run.findingsJson.assessments.length : 0
      setAssessNotice(
        `Readiness Agent assessed ${selectedApp ? selectedApp : `${count} applications`} — latest scores are listed below.`,
      )
    } catch {
      setAssessError('Could not assess readiness. Check that the backend is running.')
    } finally {
      setAssessing(false)
    }
  }, [selectedApp, assessing])

  const query = search.trim().toLowerCase()
  const filtered = query
    ? assessments.filter((item) =>
        [item.applicationName, item.goLiveRecommendation ?? '', ...(item.openRisks ?? []), ...(item.nextActions ?? [])]
          .join(' ')
          .toLowerCase()
          .includes(query),
      )
    : assessments

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Readiness score</Typography>
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The Readiness Agent scores modernization readiness per application across code, risk,
        migration, testing and decisions — for one application, or for all of them at once.
        Assessments are read-only; they inform decisions, they are not themselves approved
        or rejected here.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Assess readiness</Typography>
          {loading ? (
            <Skeleton variant="rounded" height={56} />
          ) : (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="readiness-app-label">Application</InputLabel>
                <Select
                  labelId="readiness-app-label"
                  label="Application"
                  value={selectedApp}
                  onChange={(e) => setSelectedApp(e.target.value)}
                  disabled={assessing}
                >
                  <MenuItem value="">All applications</MenuItem>
                  {applications.map((app) => (
                    <MenuItem key={app.id} value={app.name}>
                      {app.name} — {app.domain} ({app.status.replaceAll('_', ' ')})
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
              <Button
                variant="contained"
                startIcon={assessing ? <CircularProgress size={18} color="inherit" /> : <PlayArrowIcon />}
                onClick={assess}
                disabled={assessing}
              >
                {assessing ? 'Assessing…' : 'Assess readiness'}
              </Button>
            </Box>
          )}
          {assessError && (
            <Alert severity="error" sx={{ mt: 2 }}>{assessError}</Alert>
          )}
        </CardContent>
      </Card>

      {assessNotice && (
        <Alert severity="success" sx={{ mb: 2 }} onClose={() => setAssessNotice(null)}>
          {assessNotice}
        </Alert>
      )}

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>All readiness assessments</Typography>
        <SearchBox value={search} onChange={setSearch} label="Search assessments" placeholder="Application, risk, action…" />
        <Chip label={`${filtered.length} of ${assessments.length} assessments`} color="primary" variant="outlined" />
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
      ) : assessments.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No readiness assessments yet — assess an application above, or all of them.
        </Typography>
      ) : filtered.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No assessments match the current search.
        </Typography>
      ) : (
        filtered.map((item) => (
          <Accordion key={item.id} sx={{ mb: 1 }}>
            <AccordionSummary expandIcon={<ExpandMoreIcon />}>
              <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', width: '100%' }}>
                <Typography variant="subtitle1" sx={{ fontWeight: 600, flexGrow: 1 }}>
                  {item.applicationName}
                </Typography>
                <Chip label={`Readiness ${item.score}/100`} size="small" color="primary" variant="outlined" />
              </Box>
            </AccordionSummary>
            <AccordionDetails>
              <Typography variant="subtitle1" gutterBottom>Dimensions</Typography>
              {DIMENSION_LABELS.map(({ key, label }) => (
                <DimensionBar key={key} label={label} value={item.dimensions[key]} />
              ))}

              {/* checklist, open risks, required approvals,
                  next actions, go-live recommendation + disclaimer. */}
              <ChecklistSection item={item} />

              <Divider sx={{ my: 2 }} />
              <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                Assessed by {item.assessedBy || '—'}
                {item.assessedAt ? ` · ${formatTimestamp(item.assessedAt)}` : ''}
              </Typography>
            </AccordionDetails>
          </Accordion>
        ))
      )}
    </Box>
  )
}
