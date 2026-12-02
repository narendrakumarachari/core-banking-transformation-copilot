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
  ListItemButton,
  ListItemText,
  MenuItem,
  Select,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { Application } from '../types'
import type { ValidationRun } from '../types.tools'
import { getApplications } from '../services/api'
import {
  toolsErrorMessage,
  getValidationRun,
  listValidationRuns,
  runValidations,
} from '../services/api.tools'
import ProviderChip from '../components/ProviderChip'

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

function RunSummary({ run }: { run: ValidationRun }) {
  return (
    <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: 2 }}>
      <Typography variant="h5" sx={{ flexGrow: 1 }}>
        {run.applicationName}
      </Typography>
      <Chip label={`${run.passedCount} passed`} color="success" />
      <Chip label={`${run.failedCount} failed`} color={run.failedCount > 0 ? 'error' : 'default'} />
      <Chip label={`${run.totalCount} total`} color="primary" variant="outlined" />
      <Chip label={formatTimestamp(run.runAt)} variant="outlined" />
    </Box>
  )
}

export default function Validations() {
  const [applications, setApplications] = useState<Application[]>([])
  const [selectedApp, setSelectedApp] = useState('')
  const [appsLoading, setAppsLoading] = useState(true)
  const [appsError, setAppsError] = useState<string | null>(null)

  const [running, setRunning] = useState(false)
  const [runError, setRunError] = useState<string | null>(null)
  const [currentRun, setCurrentRun] = useState<ValidationRun | null>(null)

  const [pastRuns, setPastRuns] = useState<ValidationRun[]>([])
  const [pastLoading, setPastLoading] = useState(true)
  const [pastError, setPastError] = useState<string | null>(null)

  const load = useCallback(async () => {
    setAppsLoading(true)
    setAppsError(null)
    setPastLoading(true)
    setPastError(null)
    try {
      const apps = await getApplications()
      setApplications(apps)
      if (apps.length > 0) setSelectedApp((prev) => prev || apps[0].name)
    } catch {
      setAppsError('Could not load applications. Check that the backend is running.')
    } finally {
      setAppsLoading(false)
    }
    try {
      setPastRuns(await listValidationRuns())
    } catch {
      setPastError('Could not load past validation runs. Check that the backend is running.')
    } finally {
      setPastLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const run = useCallback(async () => {
    if (!selectedApp || running) return
    setRunning(true)
    setRunError(null)
    setCurrentRun(null)
    try {
      const result = await runValidations(selectedApp)
      setCurrentRun(result)
      setPastRuns((prev) => [result, ...prev.filter((r) => r.id !== result.id)])
    } catch (err) {
      setRunError(toolsErrorMessage(err, 'Validation run failed. Check that the backend is running.'))
    } finally {
      setRunning(false)
    }
  }, [selectedApp, running])

  const openPast = useCallback(async (id: number) => {
    try {
      setCurrentRun(await getValidationRun(id))
    } catch {
      setRunError('Could not load that validation run.')
    }
  }, [])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Test runs</Typography>
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        Run the generated test cases for an application against the synthetic banking data and
        see each case pass or fail, with the expected result next to the actual result. This is
        step 10 of the 12-step end-to-end demo.
      </Typography>


      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Run validations</Typography>
          {appsLoading ? (
            <Skeleton variant="rounded" height={56} />
          ) : appsError ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{appsError}</Alert>
              <Button variant="contained" onClick={load}>Retry</Button>
            </>
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No applications found.</Typography>
          ) : (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="validations-app-label">Application</InputLabel>
                <Select
                  labelId="validations-app-label"
                  label="Application"
                  value={selectedApp}
                  onChange={(e) => setSelectedApp(e.target.value)}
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
                onClick={run}
                disabled={running || !selectedApp}
              >
                {running ? 'Running…' : 'Run validations'}
              </Button>
            </Box>
          )}
          {runError && (
            <Alert severity="error" sx={{ mt: 2 }}>{runError}</Alert>
          )}
        </CardContent>
      </Card>

      {currentRun && (
        <Box sx={{ mb: 2 }}>
          <RunSummary run={currentRun} />
          {currentRun.failedCount > 0 && (
            <Alert severity="warning" sx={{ mb: 2 }}>
              {currentRun.failedCount} of {currentRun.totalCount} validation case
              {currentRun.totalCount === 1 ? '' : 's'} failed — review the failures below before
              relying on this application&apos;s migration.
            </Alert>
          )}
          <Card sx={{ mb: 2 }}>
            <CardContent>
              <Typography variant="subtitle1" gutterBottom>
                Results ({currentRun.results.length})
              </Typography>
              {currentRun.results.length === 0 ? (
                <Typography variant="body2" color="text.secondary">
                  No validation cases ran for this application.
                </Typography>
              ) : (
                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Test case</TableCell>
                        <TableCell>Category</TableCell>
                        <TableCell>Result</TableCell>
                        <TableCell>Expected</TableCell>
                        <TableCell>Actual</TableCell>
                        <TableCell>Detail</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {currentRun.results.map((c) => (
                        <TableRow key={c.testCaseId}>
                          <TableCell>{c.name || `Case ${c.testCaseId}`}</TableCell>
                          <TableCell>{c.category || '—'}</TableCell>
                          <TableCell>
                            <Chip
                              label={c.passed ? 'Passed' : 'Failed'}
                              size="small"
                              color={c.passed ? 'success' : 'error'}
                            />
                          </TableCell>
                          <TableCell>{c.expectedResult || '—'}</TableCell>
                          <TableCell>{c.actualResult || '—'}</TableCell>
                          <TableCell>{c.detail || '—'}</TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>
              )}
            </CardContent>
          </Card>
        </Box>
      )}

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2, mt: 3 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>Past runs</Typography>
        <Chip label={`${pastRuns.length} runs`} color="primary" variant="outlined" />
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>Refresh</Button>
      </Box>

      {pastLoading ? (
        <Skeleton variant="rounded" height={200} />
      ) : pastError ? (
        <Card>
          <CardContent>
            <Alert severity="error" sx={{ mb: 2 }}>{pastError}</Alert>
            <Button variant="contained" onClick={load}>Retry</Button>
          </CardContent>
        </Card>
      ) : pastRuns.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No validation runs yet — run one for an application above.
        </Typography>
      ) : (
        <Card>
          <List dense>
            {pastRuns.map((item) => (
              <ListItem key={item.id} divider disablePadding>
                <ListItemButton onClick={() => openPast(item.id)}>
                  <ListItemText
                    primary={item.applicationName}
                    secondary={`${item.passedCount} passed · ${item.failedCount} failed · ${item.totalCount} total · ${formatTimestamp(item.runAt)}`}
                  />
                  <Chip
                    label={item.failedCount > 0 ? 'Failed' : 'Passed'}
                    size="small"
                    color={item.failedCount > 0 ? 'error' : 'success'}
                  />
                </ListItemButton>
              </ListItem>
            ))}
          </List>
        </Card>
      )}
    </Box>
  )
}
