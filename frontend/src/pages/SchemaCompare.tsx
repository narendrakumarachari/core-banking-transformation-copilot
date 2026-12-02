import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  List,
  ListItem,
  ListItemButton,
  ListItemText,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import CompareArrowsIcon from '@mui/icons-material/CompareArrows'
import RefreshIcon from '@mui/icons-material/Refresh'
import UploadFileIcon from '@mui/icons-material/UploadFile'
import type { ParsedSchema, SchemaComparison, SchemaMatchType } from '../types.tools'
import {
  compareSchemas,
  toolsErrorMessage,
  getSchemaComparison,
  listSchemaComparisons,
  parseSchema,
} from '../services/api.tools'
import ProviderChip from '../components/ProviderChip'

function matchTypeColor(
  matchType: SchemaMatchType,
): 'success' | 'warning' | 'info' | 'error' | 'default' {
  if (matchType === 'EXACT') return 'success'
  if (matchType === 'TYPE_MISMATCH') return 'error'
  if (matchType === 'RENAMED') return 'info'
  return 'warning'
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

function schemaSummary(schema: ParsedSchema | null): string {
  if (!schema) return 'Not parsed yet'
  const fields = schema.tables.reduce((n, t) => n + t.fields.length, 0)
  return `${schema.name || 'Unnamed schema'} — ${schema.tables.length} tables, ${fields} fields`
}

function IssueSection({ title, items }: { title: string; items: string[] }) {
  if (items.length === 0) return null
  return (
    <Card sx={{ mb: 2 }}>
      <CardContent>
        <Typography variant="subtitle1" gutterBottom>
          {title} ({items.length})
        </Typography>
        <List dense>
          {items.map((item, i) => (
            <ListItem key={`${title}-${i}`} divider>
              <ListItemText primary={item} />
            </ListItem>
          ))}
        </List>
      </CardContent>
    </Card>
  )
}

export default function SchemaCompare() {
  const [legacyFile, setLegacyFile] = useState<File | null>(null)
  const [modernFile, setModernFile] = useState<File | null>(null)
  const [legacySchema, setLegacySchema] = useState<ParsedSchema | null>(null)
  const [modernSchema, setModernSchema] = useState<ParsedSchema | null>(null)
  const [parsing, setParsing] = useState<'legacy' | 'modern' | null>(null)
  const [parseError, setParseError] = useState<string | null>(null)

  const [comparing, setComparing] = useState(false)
  const [compareError, setCompareError] = useState<string | null>(null)
  const [result, setResult] = useState<SchemaComparison | null>(null)

  const [past, setPast] = useState<SchemaComparison[]>([])
  const [pastLoading, setPastLoading] = useState(true)
  const [pastError, setPastError] = useState<string | null>(null)

  const loadPast = useCallback(async () => {
    setPastLoading(true)
    setPastError(null)
    try {
      setPast(await listSchemaComparisons())
    } catch {
      setPastError('Could not load past comparisons. Check that the backend is running.')
    } finally {
      setPastLoading(false)
    }
  }, [])

  useEffect(() => {
    loadPast()
  }, [loadPast])

  const pickFile = useCallback(async (side: 'legacy' | 'modern', file: File | null) => {
    if (!file) return
    if (side === 'legacy') {
      setLegacyFile(file)
      setLegacySchema(null)
    } else {
      setModernFile(file)
      setModernSchema(null)
    }
    setParseError(null)
    setParsing(side)
    try {
      const parsed = await parseSchema(file)
      if (side === 'legacy') setLegacySchema(parsed)
      else setModernSchema(parsed)
    } catch (err) {
      setParseError(toolsErrorMessage(err, 'Could not parse that schema file.'))
    } finally {
      setParsing(null)
    }
  }, [])

  const compare = useCallback(async () => {
    if (!legacySchema || !modernSchema || comparing) return
    setComparing(true)
    setCompareError(null)
    setResult(null)
    try {
      const comparison = await compareSchemas(legacySchema, modernSchema)
      setResult(comparison)
      setPast((prev) => [comparison, ...prev.filter((p) => p.id !== comparison.id)])
    } catch (err) {
      setCompareError(toolsErrorMessage(err, 'Comparison failed. Check that the backend is running.'))
    } finally {
      setComparing(false)
    }
  }, [legacySchema, modernSchema, comparing])

  const openPast = useCallback(async (id: number) => {
    try {
      setResult(await getSchemaComparison(id))
    } catch {
      setCompareError('Could not load that comparison.')
    }
  }, [])

  const exactCount = result?.fieldComparisons.filter((c) => c.matchType === 'EXACT').length ?? 0

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Compare databases</Typography>
        <Chip label="Human approval required" color="warning" variant="outlined" />
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        Upload a legacy schema and a modern schema (.sql DDL or .json) and compare field names
        and data types. The comparison reports missing fields, incompatible types, mandatory
        fields, duplicates and data-quality issues. AI output is unverified until a human
        reviews it.
      </Typography>


      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Upload schemas</Typography>
          <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap' }}>
            <Box sx={{ flexGrow: 1, minWidth: { xs: '100%', sm: 260 } }}>
              <Button
                variant="outlined"
                component="label"
                startIcon={parsing === 'legacy' ? <CircularProgress size={18} /> : <UploadFileIcon />}
                disabled={parsing !== null}
                sx={{ mb: 1 }}
              >
                {legacyFile ? 'Change legacy schema' : 'Choose legacy schema'}
                <input
                  type="file"
                  accept=".sql,.json"
                  hidden
                  onChange={(e) => pickFile('legacy', e.target.files?.[0] ?? null)}
                />
              </Button>
              <Typography variant="body2" color="text.secondary">
                {legacyFile ? legacyFile.name : 'No legacy file chosen — .sql or .json'}
              </Typography>
              <Typography variant="body2">{schemaSummary(legacySchema)}</Typography>
            </Box>
            <Box sx={{ flexGrow: 1, minWidth: { xs: '100%', sm: 260 } }}>
              <Button
                variant="outlined"
                component="label"
                startIcon={parsing === 'modern' ? <CircularProgress size={18} /> : <UploadFileIcon />}
                disabled={parsing !== null}
                sx={{ mb: 1 }}
              >
                {modernFile ? 'Change modern schema' : 'Choose modern schema'}
                <input
                  type="file"
                  accept=".sql,.json"
                  hidden
                  onChange={(e) => pickFile('modern', e.target.files?.[0] ?? null)}
                />
              </Button>
              <Typography variant="body2" color="text.secondary">
                {modernFile ? modernFile.name : 'No modern file chosen — .sql or .json'}
              </Typography>
              <Typography variant="body2">{schemaSummary(modernSchema)}</Typography>
            </Box>
          </Box>

          {parseError && (
            <Alert severity="error" sx={{ mt: 2 }}>{parseError}</Alert>
          )}

          <Button
            variant="contained"
            startIcon={comparing ? <CircularProgress size={18} color="inherit" /> : <CompareArrowsIcon />}
            onClick={compare}
            disabled={comparing || !legacySchema || !modernSchema}
            sx={{ mt: 2 }}
          >
            {comparing ? 'Comparing…' : 'Compare schemas'}
          </Button>
          {compareError && (
            <Alert severity="error" sx={{ mt: 2 }}>{compareError}</Alert>
          )}
        </CardContent>
      </Card>

      {result && (
        <Box sx={{ mb: 2 }}>
          <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: 2 }}>
            <Typography variant="h5" sx={{ flexGrow: 1 }}>
              {result.legacyName} → {result.modernName}
            </Typography>
            <Chip label={`${exactCount} of ${result.fieldComparisons.length} fields exact`} color="primary" variant="outlined" />
            <Chip label={formatTimestamp(result.comparedAt)} variant="outlined" />
          </Box>

          {result.summary && (
            <Alert severity="info" sx={{ mb: 2 }}>{result.summary}</Alert>
          )}

          <Card sx={{ mb: 2 }}>
            <CardContent>
              <Typography variant="subtitle1" gutterBottom>
                Field comparisons ({result.fieldComparisons.length})
              </Typography>
              {result.fieldComparisons.length === 0 ? (
                <Typography variant="body2" color="text.secondary">
                  No field comparisons returned.
                </Typography>
              ) : (
                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Legacy field</TableCell>
                        <TableCell>Modern field</TableCell>
                        <TableCell>Legacy type</TableCell>
                        <TableCell>Modern type</TableCell>
                        <TableCell>Match</TableCell>
                        <TableCell>Note</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {result.fieldComparisons.map((c, i) => (
                        <TableRow key={`${c.legacyField ?? ''}-${c.modernField ?? ''}-${i}`}>
                          <TableCell>{c.legacyField ?? '—'}</TableCell>
                          <TableCell>{c.modernField ?? '—'}</TableCell>
                          <TableCell>{c.legacyType ?? '—'}</TableCell>
                          <TableCell>{c.modernType ?? '—'}</TableCell>
                          <TableCell>
                            <Chip label={c.matchType} size="small" color={matchTypeColor(c.matchType)} />
                          </TableCell>
                          <TableCell>{c.note || '—'}</TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>
              )}
            </CardContent>
          </Card>

          <IssueSection title="Missing fields" items={result.missingFields} />
          {result.incompatibleTypes.length > 0 && (
            <Card sx={{ mb: 2 }}>
              <CardContent>
                <Typography variant="subtitle1" gutterBottom>
                  Incompatible types ({result.incompatibleTypes.length})
                </Typography>
                <List dense>
                  {result.incompatibleTypes.map((t, i) => (
                    <ListItem key={`${t.field}-${i}`} divider>
                      <ListItemText
                        primary={t.field}
                        secondary={`${t.legacyType} → ${t.modernType}`}
                      />
                    </ListItem>
                  ))}
                </List>
              </CardContent>
            </Card>
          )}
          <IssueSection title="Mandatory fields missing" items={result.mandatoryFieldsMissing} />
          <IssueSection title="Duplicate candidates" items={result.duplicateCandidates} />
          <IssueSection title="Data-quality issues" items={result.dataQualityIssues} />
        </Box>
      )}

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2, mt: 3 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>Past comparisons</Typography>
        <Chip label={`${past.length} comparisons`} color="primary" variant="outlined" />
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={loadPast}>Refresh</Button>
      </Box>

      {pastLoading ? (
        <Skeleton variant="rounded" height={200} />
      ) : pastError ? (
        <Card>
          <CardContent>
            <Alert severity="error" sx={{ mb: 2 }}>{pastError}</Alert>
            <Button variant="contained" onClick={loadPast}>Retry</Button>
          </CardContent>
        </Card>
      ) : past.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No comparisons yet — upload two schemas and compare them above.
        </Typography>
      ) : (
        <Card>
          <List dense>
            {past.map((item) => (
              <ListItem key={item.id} divider disablePadding>
                <ListItemButton onClick={() => openPast(item.id)}>
                  <ListItemText
                    primary={`${item.legacyName} → ${item.modernName}`}
                    secondary={`${item.fieldComparisons.length} field comparisons · ${item.missingFields.length} missing fields · ${formatTimestamp(item.comparedAt)}`}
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
