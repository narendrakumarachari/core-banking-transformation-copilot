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
  ListItemText,
  MenuItem,
  Select,
  Skeleton,
  TextField,
  Typography,
} from '@mui/material'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { AgentRun, Application } from '../types'
import { getApplications, runLegacyAnalysis } from '../services/api'
import ProviderChip from '../components/ProviderChip'

function Section({ title, items, empty }: { title: string; items: string[]; empty: string }) {
  return (
    <Box sx={{ mt: 2 }}>
      <Typography variant="subtitle1" gutterBottom>{title}</Typography>
      {items.length === 0 ? (
        <Typography variant="body2" color="text.secondary">{empty}</Typography>
      ) : (
        <List dense>
          {items.map((item, i) => (
            <ListItem key={`${title}-${i}`} divider>
              <ListItemText primary={item} />
            </ListItem>
          ))}
        </List>
      )}
    </Box>
  )
}

export default function LegacyAnalysis() {
  const [applications, setApplications] = useState<Application[]>([])
  const [appsLoading, setAppsLoading] = useState(true)
  const [appsError, setAppsError] = useState<string | null>(null)
  const [selected, setSelected] = useState('')
  const [running, setRunning] = useState(false)
  const [run, setRun] = useState<AgentRun | null>(null)
  const [runError, setRunError] = useState<string | null>(null)

  // optional source code upload — when supplied, the
  // backend analyses this code instead of the seeded sample.
  const [fileName, setFileName] = useState('')
  const [sourceCode, setSourceCode] = useState('')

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

  useEffect(() => {
    loadApplications()
  }, [loadApplications])

  const runAnalysis = useCallback(async () => {
    if (!selected || running) return
    setRunning(true)
    setRunError(null)
    setRun(null)
    try {
      setRun(
        await runLegacyAnalysis(
          selected,
          sourceCode.trim().length > 0
            ? { sourceCode, fileName: fileName.trim() || 'uploaded-source.txt' }
            : undefined,
        ),
      )
    } catch {
      setRunError('Could not run the Legacy Code Analysis Agent. Check that the backend is running.')
    } finally {
      setRunning(false)
    }
  }, [selected, running, sourceCode, fileName])

  const findings = run?.findings

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Code check</Typography>
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The Legacy Code Analysis Agent inspects an application&apos;s code, surfaces its patterns
        and business rules, and flags complexity and risk. Results are synthetic demo analysis
        and are unverified until a human reviews them.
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
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="legacy-app-label">Application</InputLabel>
                <Select
                  labelId="legacy-app-label"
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
          )}
          {/* optional source code to analyse. Leave empty
              to analyse the application's seeded sample instead. */}
          <Box sx={{ mt: 2, display: 'flex', gap: 2, flexWrap: 'wrap' }}>
            <TextField
              label="Source file name (optional)"
              value={fileName}
              onChange={(e) => setFileName(e.target.value)}
              placeholder="e.g. PaymentProcessor.cob"
              size="small"
              sx={{ minWidth: { xs: '100%', sm: 260 }, flexGrow: 1 }}
              disabled={running}
            />
          </Box>
          <TextField
            label="Source code to analyse (optional)"
            value={sourceCode}
            onChange={(e) => setSourceCode(e.target.value)}
            placeholder="Paste legacy source code here to analyse it instead of the seeded sample…"
            multiline
            rows={6}
            fullWidth
            sx={{ mt: 2 }}
            disabled={running}
          />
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

      {run && findings && !running && (
        <Card>
          <CardContent>
            <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: 1 }}>
              <Typography variant="h6" sx={{ flexGrow: 1 }}>
                Analysis of {run.targetName}
              </Typography>
              <Chip label={run.status} size="small" color="success" variant="outlined" />
              <ProviderChip size="small" />
            </Box>
            <Typography variant="body1" sx={{ whiteSpace: 'pre-wrap' }}>{run.summary}</Typography>
            <Typography variant="caption" color="text.secondary" sx={{ mt: 1, display: 'block' }}>
              Requested by {run.requestedBy || '—'}
              {run.completedAt ? ` · Completed ${new Date(run.completedAt).toLocaleString()}` : ''}
            </Typography>

            <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mt: 2 }}>
              {/* Live findings carry `languages` (a list) and complexity is
                  1–10 — the old chips read a `language` string (always "—")
                  and showed complexity as /100. */}
              <Chip label={`Languages: ${findings.languages.join(', ') || '—'}`} variant="outlined" />
              <Chip label={`Lines: ${findings.totalLines.toLocaleString()}`} variant="outlined" />
              <Chip label={`Complexity: ${findings.complexityScore}/10`} variant="outlined" />
              {typeof findings.sampleCount === 'number' && (
                <Chip label={`Samples: ${findings.sampleCount}`} variant="outlined" />
              )}
            </Box>
            {findings.complexityExplanation && (
              <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
                Complexity: {findings.complexityExplanation}
              </Typography>
            )}

            <Divider sx={{ my: 2 }} />
            <Section title="Detected patterns" items={findings.patterns} empty="No patterns detected." />
            <Section title="Discovered business rules" items={findings.businessRules} empty="No business rules discovered." />
            <Section title="Dependencies" items={findings.dependencies} empty="No dependencies listed." />

            {/* dependency graph + file/line evidence. */}
            {findings.dependencyGraph && (
              <Box sx={{ mt: 2 }}>
                <Typography variant="subtitle1" gutterBottom>Dependency graph</Typography>
                {findings.dependencyGraph.nodes.length === 0 ? (
                  <Typography variant="body2" color="text.secondary">No dependency nodes.</Typography>
                ) : (
                  <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mb: 1 }}>
                    {findings.dependencyGraph.nodes.map((node) => (
                      <Chip key={node.id} label={`${node.label}${node.type ? ` (${node.type})` : ''}`} size="small" variant="outlined" />
                    ))}
                  </Box>
                )}
                {findings.dependencyGraph.edges.length > 0 && (
                  <List dense>
                    {findings.dependencyGraph.edges.map((edge, i) => (
                      <ListItem key={`edge-${i}`} divider>
                        <ListItemText primary={`${edge.from} → ${edge.to}`} />
                      </ListItem>
                    ))}
                  </List>
                )}
              </Box>
            )}
            {(findings.evidence?.length ?? 0) > 0 && (
              <Box sx={{ mt: 2 }}>
                <Typography variant="subtitle1" gutterBottom>Evidence</Typography>
                <List dense>
                  {findings.evidence!.map((item, i) => (
                    <ListItem key={`evidence-${i}`} divider>
                      <ListItemText
                        primary={`${item.file}:${item.line}`}
                        secondary={item.excerpt}
                      />
                    </ListItem>
                  ))}
                </List>
              </Box>
            )}

            <Box sx={{ mt: 2 }}>
              <Typography variant="subtitle1" gutterBottom>Risk flags</Typography>
              {findings.riskFlags.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No risk flags.</Typography>
              ) : (
                <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap' }}>
                  {findings.riskFlags.map((flag, i) => (
                    <Chip key={`risk-${i}`} label={flag} size="small" color="warning" variant="outlined" />
                  ))}
                </Box>
              )}
            </Box>
          </CardContent>
        </Card>
      )}

      {!run && !running && !runError && (
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={loadApplications}>
          Refresh applications
        </Button>
      )}
    </Box>
  )
}
