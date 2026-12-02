import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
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
import DownloadIcon from '@mui/icons-material/Download'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { Application } from '../types'
import type { CodeTemplate } from '../types.tools'
import { getApplications } from '../services/api'
import {
  toolsErrorMessage,
  generateCodeTemplates,
  getLatestCodeTemplates,
} from '../services/api.tools'
import ProviderChip from '../components/ProviderChip'

function downloadText(filename: string, content: string) {
  const blob = new Blob([content], { type: 'text/plain;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

function CodeBlock({ title, filename, content }: { title: string; filename: string; content: string }) {
  return (
    <Card sx={{ mb: 2 }}>
      <CardContent>
        <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: 1 }}>
          <Typography variant="subtitle1" sx={{ flexGrow: 1 }}>{title}</Typography>
          <Button
            variant="outlined"
            size="small"
            startIcon={<DownloadIcon />}
            onClick={() => downloadText(filename, content)}
            disabled={!content}
          >
            Download
          </Button>
        </Box>
        {content ? (
          <Box
            component="pre"
            sx={{
              whiteSpace: 'pre-wrap',
              wordBreak: 'break-word',
              maxHeight: 400,
              overflow: 'auto',
              backgroundColor: 'action.hover',
              p: 2,
              borderRadius: 1,
              fontSize: '0.85rem',
              m: 0,
            }}
          >
            {content}
          </Box>
        ) : (
          <Typography variant="body2" color="text.secondary">No content generated.</Typography>
        )}
      </CardContent>
    </Card>
  )
}

export default function CodeTemplates() {
  const [applications, setApplications] = useState<Application[]>([])
  const [selectedApp, setSelectedApp] = useState('')
  const [appsLoading, setAppsLoading] = useState(true)
  const [appsError, setAppsError] = useState<string | null>(null)

  const [template, setTemplate] = useState<CodeTemplate | null>(null)
  const [loadingLatest, setLoadingLatest] = useState(false)
  const [generating, setGenerating] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const loadApps = useCallback(async () => {
    setAppsLoading(true)
    setAppsError(null)
    try {
      const apps = await getApplications()
      setApplications(apps)
      if (apps.length > 0) setSelectedApp((prev) => prev || apps[0].name)
    } catch {
      setAppsError('Could not load applications. Check that the backend is running.')
    } finally {
      setAppsLoading(false)
    }
  }, [])

  useEffect(() => {
    loadApps()
  }, [loadApps])

  const loadLatest = useCallback(async (appName: string) => {
    if (!appName) return
    setLoadingLatest(true)
    setError(null)
    try {
      setTemplate(await getLatestCodeTemplates(appName))
    } catch (err) {
      // 404 means no template has been generated for this application yet —
      // that is an empty state, not an error.
      if (err && typeof err === 'object' && 'response' in err) {
        const status = (err as { response?: { status?: number } }).response?.status
        if (status === 404) {
          setTemplate(null)
          return
        }
      }
      setError(toolsErrorMessage(err, 'Could not load the latest template.'))
    } finally {
      setLoadingLatest(false)
    }
  }, [])

  useEffect(() => {
    if (selectedApp) loadLatest(selectedApp)
  }, [selectedApp, loadLatest])

  const generate = useCallback(async () => {
    if (!selectedApp || generating) return
    setGenerating(true)
    setError(null)
    setNotice(null)
    try {
      const generated = await generateCodeTemplates(selectedApp)
      setTemplate(generated)
      setNotice(
        `Generated migration templates for ${selectedApp} from ${generated.mappingCount} mapping${generated.mappingCount === 1 ? '' : 's'}${generated.usedApprovedOnly ? ' (approved mappings only)' : ''} — review before use.`,
      )
    } catch (err) {
      setError(toolsErrorMessage(err, 'Could not generate templates. Check that the backend is running.'))
    } finally {
      setGenerating(false)
    }
  }, [selectedApp, generating])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Move scripts</Typography>
        <Chip label="Human approval required" color="warning" variant="outlined" />
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        Generate SQL transformation templates and a Java mapping class from the approved field
        mappings for an application, plus validation rules and a reconciliation report. Generated
        templates are a starting point — review them before use.
      </Typography>


      <Alert severity="warning" sx={{ mb: 2 }}>
        Generated template — review before use. Templates are generated from approved mappings
        only when the backend reports so; always review the SQL and Java code before running it
        against real data.
      </Alert>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Generate templates</Typography>
          {appsLoading ? (
            <Skeleton variant="rounded" height={56} />
          ) : appsError ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{appsError}</Alert>
              <Button variant="contained" onClick={loadApps}>Retry</Button>
            </>
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No applications found.</Typography>
          ) : (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="templates-app-label">Application</InputLabel>
                <Select
                  labelId="templates-app-label"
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
              <Button
                variant="outlined"
                startIcon={<RefreshIcon />}
                onClick={() => loadLatest(selectedApp)}
                disabled={loadingLatest || !selectedApp}
              >
                Refresh
              </Button>
            </Box>
          )}
          {error && (
            <Alert severity="error" sx={{ mt: 2 }}>{error}</Alert>
          )}
          {notice && (
            <Alert severity="success" sx={{ mt: 2 }} onClose={() => setNotice(null)}>
              {notice}
            </Alert>
          )}
        </CardContent>
      </Card>

      {loadingLatest ? (
        <Skeleton variant="rounded" height={300} />
      ) : !template ? (
        <Typography variant="body2" color="text.secondary">
          No template generated yet for {selectedApp || 'this application'} — generate one above.
        </Typography>
      ) : (
        <Box>
          <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: 2 }}>
            <Typography variant="h5" sx={{ flexGrow: 1 }}>
              {template.applicationName}
            </Typography>
            <Chip label={`${template.mappingCount} mappings`} color="primary" variant="outlined" />
            <Chip
              label={template.usedApprovedOnly ? 'Approved mappings only' : 'Includes unapproved mappings'}
              color={template.usedApprovedOnly ? 'success' : 'warning'}
            />
            <Chip label={formatTimestamp(template.generatedAt)} variant="outlined" />
          </Box>

          <CodeBlock
            title="SQL transformation template"
            filename={`${template.applicationName.replaceAll(/\s+/g, '-').toLowerCase()}-migration.sql`}
            content={template.sqlTemplate}
          />
          <CodeBlock
            title="Java mapping class"
            filename={`${template.applicationName.replaceAll(/\s+/g, '')}Mapping.java`}
            content={template.javaMappingClass}
          />

          <Card sx={{ mb: 2 }}>
            <CardContent>
              <Typography variant="subtitle1" gutterBottom>
                Validation rules ({template.validationRules.length})
              </Typography>
              {template.validationRules.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No validation rules listed.</Typography>
              ) : (
                <List dense>
                  {template.validationRules.map((rule, i) => (
                    <ListItem key={`rule-${i}`} divider>
                      <ListItemText primary={rule} />
                    </ListItem>
                  ))}
                </List>
              )}
            </CardContent>
          </Card>

          <Card sx={{ mb: 2 }}>
            <CardContent>
              <Typography variant="subtitle1" gutterBottom>Reconciliation report</Typography>
              {template.reconciliationReport ? (
                <Typography variant="body1" sx={{ whiteSpace: 'pre-wrap' }}>
                  {template.reconciliationReport}
                </Typography>
              ) : (
                <Typography variant="body2" color="text.secondary">No reconciliation report.</Typography>
              )}
            </CardContent>
          </Card>
        </Box>
      )}
    </Box>
  )
}
