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
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { Application, RiskAssessment, RiskItem } from '../types'
import {
  getApplications,
  listRiskItems,
  listRisks,
  runRiskAssessment,
} from '../services/api'
import ProviderChip from '../components/ProviderChip'
import SearchBox from '../components/SearchBox'

function severityColor(severity: string): 'error' | 'warning' | 'info' | 'success' | 'default' {
  if (severity === 'CRITICAL') return 'error'
  if (severity === 'HIGH') return 'warning'
  if (severity === 'MEDIUM') return 'info'
  if (severity === 'LOW') return 'success'
  return 'default'
}

function itemStatusColor(status: string): 'error' | 'warning' | 'success' | 'default' {
  if (status === 'OPEN') return 'error'
  if (status === 'MITIGATING') return 'warning'
  if (status === 'RESOLVED') return 'success'
  return 'default'
}

function levelColor(level: string): 'success' | 'error' | 'warning' | 'default' {
  if (level === 'HIGH') return 'error'
  if (level === 'MEDIUM') return 'warning'
  if (level === 'LOW') return 'success'
  return 'default'
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

function StringList({ title, items, empty }: { title: string; items: string[]; empty: string }) {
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

export default function Risks() {
  const [risks, setRisks] = useState<RiskAssessment[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [applications, setApplications] = useState<Application[]>([])
  const [selectedApp, setSelectedApp] = useState('')
  const [assessing, setAssessing] = useState(false)
  const [assessError, setAssessError] = useState<string | null>(null)
  const [assessNotice, setAssessNotice] = useState<string | null>(null)

  // per-risk records for the selected application.
  const [riskItems, setRiskItems] = useState<RiskItem[]>([])
  const [itemsError, setItemsError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [severityFilter, setSeverityFilter] = useState('')
  const [categoryFilter, setCategoryFilter] = useState('')

  const loadItems = useCallback(async (applicationName: string) => {
    setItemsError(null)
    try {
      setRiskItems(await listRiskItems(applicationName))
    } catch {
      // The per-risk endpoint is new in an older backend 404s.
      // The aggregate assessments above still render; the table below
      // explains that per-risk records are not available yet.
      setRiskItems([])
      setItemsError('Per-risk records are not available from this backend yet.')
    }
  }, [])

  useEffect(() => {
    if (selectedApp) loadItems(selectedApp)
  }, [selectedApp, loadItems])

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [items, apps] = await Promise.all([listRisks(), getApplications()])
      setRisks(items)
      setApplications(apps)
      if (apps.length > 0) setSelectedApp((prev) => prev || apps[0].name)
    } catch {
      setError('Could not load risk assessments. Check that the backend is running.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const assess = useCallback(async () => {
    if (!selectedApp || assessing) return
    setAssessing(true)
    setAssessError(null)
    setAssessNotice(null)
    try {
      const run = await runRiskAssessment(selectedApp)
      setRisks(await listRisks())
      await loadItems(selectedApp)
      const findings = run.findingsJson
      const score = typeof findings.score === 'number' ? findings.score : null
      const level = typeof findings.level === 'string' ? findings.level : ''
      setAssessNotice(
        `Risk Assessment Agent assessed ${selectedApp}${score !== null ? ` — score ${score}${level ? ` (${level})` : ''}` : ''}.`,
      )
    } catch {
      setAssessError('Could not assess risk. Check that the backend is running.')
    } finally {
      setAssessing(false)
    }
  }, [selectedApp, assessing, loadItems])

  // client-side filtering of the per-risk table.
  const categories = [...new Set(riskItems.map((item) => item.category).filter(Boolean))].sort()
  const query = search.trim().toLowerCase()
  const filteredItems = riskItems.filter((item) => {
    if (severityFilter && item.severity !== severityFilter) return false
    if (categoryFilter && item.category !== categoryFilter) return false
    if (!query) return true
    return [item.riskId, item.category, item.description, item.owner, item.businessImpact]
      .join(' ')
      .toLowerCase()
      .includes(query)
  })

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Risks</Typography>
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The Risk Assessment Agent scores an application&apos;s modernization risk and lists the
        factors behind the score plus mitigations. Assessments are read-only — they inform
        decisions, they are not themselves approved or rejected here.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Assess risk</Typography>
          {loading ? (
            <Skeleton variant="rounded" height={56} />
          ) : applications.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No applications found.</Typography>
          ) : (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
              <FormControl sx={{ minWidth: { xs: '100%', sm: 280 }, flexGrow: 1 }}>
                <InputLabel id="risk-app-label">Application</InputLabel>
                <Select
                  labelId="risk-app-label"
                  label="Application"
                  value={selectedApp}
                  onChange={(e) => setSelectedApp(e.target.value)}
                  disabled={assessing}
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
                startIcon={assessing ? <CircularProgress size={18} color="inherit" /> : <PlayArrowIcon />}
                onClick={assess}
                disabled={assessing || !selectedApp}
              >
                {assessing ? 'Assessing…' : 'Assess risk'}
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
        <Typography variant="h5" sx={{ flexGrow: 1 }}>All risk assessments</Typography>
        <Chip label={`${risks.length} assessments`} color="primary" variant="outlined" />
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
      ) : risks.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No risk assessments yet — assess an application above.
        </Typography>
      ) : (
        risks.map((item) => (
          <Accordion key={item.id} sx={{ mb: 1 }}>
            <AccordionSummary expandIcon={<ExpandMoreIcon />}>
              <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', width: '100%' }}>
                <Typography variant="subtitle1" sx={{ fontWeight: 600, flexGrow: 1 }}>
                  {item.applicationName}
                </Typography>
                <Chip label={`Score ${item.score}`} size="small" variant="outlined" />
                <Chip label={item.level || '—'} size="small" color={levelColor(item.level)} />
              </Box>
            </AccordionSummary>
            <AccordionDetails>
              {/* Live factors are {factor, points} objects — render the
                  factor text with its points, not a bare string list. */}
              <Box sx={{ mt: 2 }}>
                <Typography variant="subtitle1" gutterBottom>Risk factors</Typography>
                {item.factors.length === 0 ? (
                  <Typography variant="body2" color="text.secondary">No risk factors listed.</Typography>
                ) : (
                  <List dense>
                    {item.factors.map((factor, i) => (
                      <ListItem key={`factor-${i}`} divider>
                        <ListItemText
                          primary={factor.factor}
                          secondary={
                            typeof factor.points === 'number' ? `${factor.points} points` : undefined
                          }
                        />
                      </ListItem>
                    ))}
                  </List>
                )}
              </Box>
              <StringList title="Mitigations" items={item.mitigations} empty="No mitigations listed." />

              <Divider sx={{ my: 2 }} />
              <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                Assessed by {item.assessedBy || '—'}
                {item.assessedAt ? ` · ${formatTimestamp(item.assessedAt)}` : ''}
              </Typography>
            </AccordionDetails>
          </Accordion>
        ))
      )}
      {/* per-risk records — all 10 fields, with severity
          and status chips and severity/category/search filters. */}
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2, mt: 3 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>
          Per-risk records{selectedApp ? ` — ${selectedApp}` : ''}
        </Typography>
        <Chip label={`${filteredItems.length} of ${riskItems.length} risks`} color="primary" variant="outlined" />
      </Box>
      <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', mb: 2, alignItems: 'center' }}>
        <SearchBox
          value={search}
          onChange={setSearch}
          label="Search risks"
          placeholder="Risk ID, description, owner…"
        />
        <FormControl size="small" sx={{ minWidth: { xs: '100%', sm: 160 } }}>
          <InputLabel id="risk-severity-label">Severity</InputLabel>
          <Select
            labelId="risk-severity-label"
            label="Severity"
            value={severityFilter}
            onChange={(e) => setSeverityFilter(e.target.value)}
          >
            <MenuItem value="">All severities</MenuItem>
            {['CRITICAL', 'HIGH', 'MEDIUM', 'LOW'].map((level) => (
              <MenuItem key={level} value={level}>{level}</MenuItem>
            ))}
          </Select>
        </FormControl>
        <FormControl size="small" sx={{ minWidth: { xs: '100%', sm: 180 } }}>
          <InputLabel id="risk-category-label">Category</InputLabel>
          <Select
            labelId="risk-category-label"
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
      </Box>
      {itemsError ? (
        <Typography variant="body2" color="text.secondary">{itemsError}</Typography>
      ) : riskItems.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No per-risk records yet — assess {selectedApp || 'an application'} above.
        </Typography>
      ) : filteredItems.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No risks match the current filters.
        </Typography>
      ) : (
        <Card>
          <CardContent>
            <TableContainer>
              <Table aria-label="Per-risk records">
                <TableHead>
                  <TableRow>
                    <TableCell>Risk ID</TableCell>
                    <TableCell>Category</TableCell>
                    <TableCell>Description</TableCell>
                    <TableCell>Severity</TableCell>
                    <TableCell>Probability</TableCell>
                    <TableCell>Business impact</TableCell>
                    <TableCell>Evidence</TableCell>
                    <TableCell>Mitigation</TableCell>
                    <TableCell>Owner</TableCell>
                    <TableCell>Status</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {filteredItems.map((item) => (
                    <TableRow key={item.id || item.riskId}>
                      <TableCell>{item.riskId || '—'}</TableCell>
                      <TableCell>{item.category || '—'}</TableCell>
                      <TableCell>{item.description || '—'}</TableCell>
                      <TableCell>
                        <Chip label={item.severity || '—'} size="small" color={severityColor(item.severity)} />
                      </TableCell>
                      <TableCell>{item.probability || '—'}</TableCell>
                      <TableCell>{item.businessImpact || '—'}</TableCell>
                      <TableCell>{item.evidence || '—'}</TableCell>
                      <TableCell>{item.mitigation || '—'}</TableCell>
                      <TableCell>{item.owner || '—'}</TableCell>
                      <TableCell>
                        <Chip label={item.status || '—'} size="small" color={itemStatusColor(item.status)} />
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          </CardContent>
        </Card>
      )}
    </Box>
  )
}
