import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Grid,
  LinearProgress,
  List,
  ListItem,
  ListItemText,
  Paper,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import { BarChart } from '@mui/x-charts/BarChart'
import RefreshIcon from '@mui/icons-material/Refresh'
import MeasuredOutcomes from '../components/MeasuredOutcomes'
import type { Application, DashboardSummary } from '../types'
import {
  demoApplications,
  demoDashboard,
  getApplications,
  getDashboardSummary,
  isBackendUnavailable,
} from '../services/api'

interface Kpi {
  label: string
  value: string
  /** Backend field name, for the per-KPI source label. */
  sourceKey: string
  sub?: string
}

function kpis(summary: DashboardSummary): Kpi[] {
  return [
    { label: 'Total legacy applications', value: String(summary.totalApplications), sourceKey: 'totalLegacyApplications' },
    { label: 'Applications analyzed', value: String(summary.applicationsAnalyzed), sourceKey: 'applicationsAnalyzed' },
    { label: 'In modernization', value: String(summary.applicationsInModernization), sourceKey: 'applicationsInModernization' },
    { label: 'Migration completion', value: `${summary.migrationCompletionPct}%`, sourceKey: 'migrationCompletionPct' },
    { label: 'High-risk applications', value: String(summary.highRiskApplications), sourceKey: 'highRiskApplications' },
    { label: 'Pending approvals', value: String(summary.pendingApprovals), sourceKey: 'pendingApprovals' },
    { label: 'Data migration progress', value: `${summary.dataMigrationProgressPct}%`, sourceKey: 'dataMigrationProgressPct' },
    { label: 'Test pass rate', value: `${summary.testPassRatePct}%`, sourceKey: 'testPassRatePct' },
    { label: 'Open critical defects', value: String(summary.openCriticalDefects), sourceKey: 'openCriticalDefects' },
    { label: 'Transformation readiness', value: `${summary.readinessPct}%`, sourceKey: 'overallReadinessPct' },
  ]
}

/** Honest source label for one KPI: "Live data" / "Synthetic data" when
 * the backend reports it, nothing when it does not (never a silent
 * constant presented as a measurement). */
function sourceLabel(summary: DashboardSummary, sourceKey: string): string | undefined {
  const source = summary.sources?.[sourceKey]
  if (source === 'live') return 'Live data'
  if (source === 'synthetic') return 'Synthetic data'
  return undefined
}

function riskChip(risk: string) {
  const color =
    risk === 'CRITICAL' ? 'error' : risk === 'HIGH' ? 'warning' : risk === 'MEDIUM' ? 'info' : 'success'
  return <Chip label={risk} size="small" color={color} variant="outlined" />
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

export default function Dashboard() {
  const [summary, setSummary] = useState<DashboardSummary | null>(null)
  const [applications, setApplications] = useState<Application[]>([])
  const [loading, setLoading] = useState(true)
  const [usingDemoData, setUsingDemoData] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [summaryResult, applicationsResult] = await Promise.all([
        getDashboardSummary(),
        getApplications(),
      ])
      setSummary(summaryResult)
      setApplications(applicationsResult)
      setUsingDemoData(false)
    } catch (err) {
      if (isBackendUnavailable(err)) {
        // Backend is down — show clearly labelled demo data so the
        // dashboard is still demonstrable, never as live data.
        setSummary(demoDashboard)
        setApplications(demoApplications)
        setUsingDemoData(true)
      } else {
        setError('Could not load the dashboard. Please try again.')
      }
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  if (loading) {
    return (
      <Box>
        <Typography variant="h4" gutterBottom>Home</Typography>
        <Grid container spacing={2}>
          {Array.from({ length: 5 }).map((_, i) => (
            <Grid key={i} size={{ xs: 12, sm: 6, md: 4, lg: 2.4 }}>
              <Skeleton variant="rounded" height={96} />
            </Grid>
          ))}
        </Grid>
        <Skeleton variant="rounded" height={280} sx={{ mt: 2 }} />
      </Box>
    )
  }

  if (error || !summary) {
    return (
      <Box>
        <Typography variant="h4" gutterBottom>Home</Typography>
        <Alert severity="error" sx={{ mb: 2 }}>{error ?? 'Dashboard data is unavailable.'}</Alert>
        <Button variant="contained" startIcon={<RefreshIcon />} onClick={load}>
          Retry
        </Button>
      </Box>
    )
  }

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>
          Home
        </Typography>
        {usingDemoData && (
          <Chip label="Demo data" color="secondary" variant="outlined" />
        )}
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>
          Refresh
        </Button>
      </Box>

      {usingDemoData && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          Backend unavailable — showing demo data. Start the Spring Boot backend on
          http://localhost:8080 to see live data.
        </Alert>
      )}

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        All figures on this page are synthetic ABC Bank demo data unless the backend is connected.
      </Typography>

      <Grid container spacing={2}>
        {kpis(summary).map((kpi) => {
          const source = sourceLabel(summary, kpi.sourceKey)
          return (
            <Grid key={kpi.label} size={{ xs: 12, sm: 6, md: 4, lg: 2.4 }}>
              <Card>
                <CardContent>
                  <Typography variant="body2" color="text.secondary" gutterBottom>
                    {kpi.label}
                  </Typography>
                  <Typography variant="h5">{kpi.value}</Typography>
                  {source && (
                    <Typography variant="caption" color="text.secondary">{source}</Typography>
                  )}
                  {kpi.sub && (
                    <Typography variant="caption" color="text.secondary">{kpi.sub}</Typography>
                  )}
                </CardContent>
              </Card>
            </Grid>
          )
        })}
      </Grid>

      {!usingDemoData && <MeasuredOutcomes />}

      <Grid container spacing={2} sx={{ mt: 1 }}>
        <Grid size={{ xs: 12, md: 4 }}>
          <Card>
            <CardContent>
              <Typography variant="h6" gutterBottom>Transformation readiness</Typography>
              <Typography variant="h4" color="primary">{summary.readinessPct}%</Typography>
              <LinearProgress
                variant="determinate"
                value={summary.readinessPct}
                sx={{ height: 10, borderRadius: 5, mt: 1, mb: 1 }}
                aria-label="Transformation readiness"
              />
              <Typography variant="body2" color="text.secondary">
                {summary.applicationsAnalyzed} of {summary.totalApplications} applications analyzed ·{' '}
                {summary.pendingApprovals} approvals pending · {summary.highRiskApplications} high-risk applications.
              </Typography>
              {sourceLabel(summary, 'overallReadinessPct') && (
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
                  {sourceLabel(summary, 'overallReadinessPct')}
                </Typography>
              )}
            </CardContent>
          </Card>
        </Grid>
        <Grid size={{ xs: 12, md: 4 }}>
          <Card>
            <CardContent>
              <Typography variant="h6" gutterBottom>Migration progress</Typography>
              {summary.migrationProgress.length === 0 ? (
                <Typography variant="body2" color="text.secondary">
                  No migration progress data yet.
                </Typography>
              ) : (
                <BarChart
                  xAxis={[{ data: summary.migrationProgress.map((p) => p.label), scaleType: 'band' }]}
                  series={[{ data: summary.migrationProgress.map((p) => p.completedPct), label: 'Completed %' }]}
                  yAxis={[{ min: 0, max: 100 }]}
                  height={220}
                />
              )}
            </CardContent>
          </Card>
        </Grid>
        {/* risk-distribution chart, rendered only when the
            backend reports the distribution — older backends show nothing
            here rather than a made-up chart. */}
        {summary.riskDistribution && (
          <Grid size={{ xs: 12, md: 4 }}>
            <Card>
              <CardContent>
                <Typography variant="h6" gutterBottom>Risk distribution</Typography>
                <BarChart
                  xAxis={[{ data: ['Low', 'Medium', 'High'], scaleType: 'band' }]}
                  series={[{
                    data: [
                      summary.riskDistribution.low,
                      summary.riskDistribution.medium,
                      summary.riskDistribution.high,
                    ],
                    label: 'Applications',
                  }]}
                  height={220}
                />
                <Typography variant="body2" color="text.secondary">
                  {summary.riskDistribution.low} low · {summary.riskDistribution.medium} medium ·{' '}
                  {summary.riskDistribution.high} high-risk applications.
                </Typography>
                {sourceLabel(summary, 'riskDistribution') && (
                  <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
                    {sourceLabel(summary, 'riskDistribution')}
                  </Typography>
                )}
              </CardContent>
            </Card>
          </Grid>
        )}
      </Grid>

      <Grid container spacing={2} sx={{ mt: 1 }}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Card>
            <CardContent>
              <Typography variant="h6" gutterBottom>Recent AI activities</Typography>
              {summary.recentActivities.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No recent AI activities.</Typography>
              ) : (
                <List dense>
                  {summary.recentActivities.map((activity) => (
                    <ListItem key={activity.id} divider>
                      <ListItemText
                        primary={activity.title}
                        secondary={`${activity.description} — ${activity.agent} · ${formatTimestamp(activity.timestamp)}`}
                      />
                    </ListItem>
                  ))}
                </List>
              )}
            </CardContent>
          </Card>
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Card>
            <CardContent>
              <Typography variant="h6" gutterBottom>Actionable alerts</Typography>
              {summary.alerts.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No open alerts.</Typography>
              ) : (
                <List dense>
                  {summary.alerts.map((alert) => (
                    <ListItem key={alert.id} divider>
                      <ListItemText
                        primary={alert.message}
                        secondary={alert.severity.toUpperCase()}
                      />
                    </ListItem>
                  ))}
                </List>
              )}
            </CardContent>
          </Card>
        </Grid>
      </Grid>

      <Card sx={{ mt: 2 }}>
        <CardContent>
          <Typography variant="h6" gutterBottom>Application inventory</Typography>
          {applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              No applications found.
            </Typography>
          ) : (
            <TableContainer component={Paper} variant="outlined">
              <Table size="small" aria-label="Application inventory">
                <TableHead>
                  <TableRow>
                    <TableCell>Application</TableCell>
                    <TableCell>Type</TableCell>
                    <TableCell>Status</TableCell>
                    <TableCell>Risk</TableCell>
                    <TableCell>Migration</TableCell>
                    <TableCell>Owner</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {applications.slice(0, 10).map((app) => (
                    <TableRow key={app.id}>
                      <TableCell>
                        {app.name}
                        {app.code ? ` (${app.code})` : ''}
                      </TableCell>
                      <TableCell>{app.type}</TableCell>
                      <TableCell>{app.status.replaceAll('_', ' ')}</TableCell>
                      <TableCell>{riskChip(app.riskLevel)}</TableCell>
                      <TableCell>
                        <LinearProgress variant="determinate" value={app.migrationProgressPct} sx={{ width: 90 }} />
                        <Typography variant="caption">{app.migrationProgressPct}%</Typography>
                      </TableCell>
                      <TableCell>{app.owner}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          )}
          <Box sx={{ mt: 1 }}>
            <Button variant="text" href="/applications">View full inventory →</Button>
          </Box>
        </CardContent>
      </Card>

    </Box>
  )
}
