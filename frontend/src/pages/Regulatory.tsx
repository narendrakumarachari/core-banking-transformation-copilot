import { useEffect, useState } from 'react'
import { Alert, Box, Button, Card, CardContent, Chip, Stack, TextField, Typography } from '@mui/material'
import { aiErrorMessage, contractDiff, regulatoryCatalog, regulatoryCheck } from '../services/api.ai'

interface Regulation {
  id: string
  name: string
  scope: string
  obligations: string[]
  platformControls: string[]
}

const SAMPLE_DIFF = {
  legacy: [
    { name: 'CUST_NM', type: 'PIC X', length: 35 },
    { name: 'ACCT_NO', type: 'PIC X', length: 12 },
    { name: 'AMT', type: 'PIC S9(13)', length: 13 },
    { name: 'BRANCH_CD', type: 'PIC X', length: 4 },
  ],
  modern: [
    { name: 'customerName', type: 'string', length: 140 },
    { name: 'accountNumber', type: 'string', length: 34 },
    { name: 'amount', type: 'decimal', length: 18 },
    { name: 'purposeCode', type: 'string', length: 4 },
  ],
}

export default function Regulatory() {
  const [catalog, setCatalog] = useState<Regulation[]>([])
  const [disclaimer, setDisclaimer] = useState('')
  const [text, setText] = useState('Store the customer card PAN and e-mail for chargeback disputes and notify them by SMS.')
  const [matched, setMatched] = useState<Regulation[] | null>(null)
  const [diffText, setDiffText] = useState(JSON.stringify(SAMPLE_DIFF, null, 2))
  const [diff, setDiff] = useState<{ matched: number; changes: { kind: string; legacyField: string; modernField: string; detail: string; severity: string }[]; coexistenceNotes: string[] } | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    regulatoryCatalog()
      .then((r) => {
        setCatalog(r.regulations)
        setDisclaimer(r.disclaimer)
      })
      .catch((e) => setError(aiErrorMessage(e, 'Could not load the catalog')))
  }, [])

  return (
    <Box>
      <Typography variant="h4" gutterBottom>Rules and contracts</Typography>
      <Alert severity="info" sx={{ mb: 2 }}>{disclaimer || 'Decision support, not a compliance determination.'}</Alert>
      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="h6" gutterBottom>Which regulations does this change touch?</Typography>
          <TextField fullWidth multiline minRows={2} value={text} onChange={(e) => setText(e.target.value)} />
          <Button sx={{ mt: 1 }} variant="contained" onClick={() => regulatoryCheck(text).then((r) => setMatched(r.regulations)).catch((e) => setError(aiErrorMessage(e, 'Check failed')))}>
            Check
          </Button>
          {matched && (
            <Stack spacing={1} sx={{ mt: 2 }}>
              {matched.length === 0 && <Typography>No catalogued regulation is triggered.</Typography>}
              {matched.map((r) => (
                <Box key={r.id}>
                  <Typography variant="subtitle1"><Chip size="small" label={r.id} sx={{ mr: 1 }} />{r.name}</Typography>
                  {r.obligations.map((o) => <Typography key={o} variant="body2">• {o}</Typography>)}
                  <Typography variant="caption" color="text.secondary">Platform controls: {r.platformControls.join('; ')}</Typography>
                </Box>
              ))}
            </Stack>
          )}
        </CardContent>
      </Card>
      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="h6" gutterBottom>Legacy vs new interface contract diff</Typography>
          <TextField fullWidth multiline minRows={6} value={diffText} onChange={(e) => setDiffText(e.target.value)}
            sx={{ fontFamily: 'monospace' }} />
          <Button sx={{ mt: 1 }} variant="contained" onClick={() => {
            try {
              contractDiff(JSON.parse(diffText)).then(setDiff).catch((e) => setError(aiErrorMessage(e, 'Diff failed')))
            } catch {
              setError('The contract JSON is not valid.')
            }
          }}>Compare contracts</Button>
          {diff && (
            <Stack spacing={0.5} sx={{ mt: 2 }}>
              <Typography>{diff.matched} field(s) matched.</Typography>
              {diff.changes.map((c, i) => (
                <Typography key={i} variant="body2">
                  <Chip size="small" label={c.kind} color={c.severity === 'HIGH' ? 'error' : c.severity === 'MEDIUM' ? 'warning' : 'default'} sx={{ mr: 1 }} />
                  {c.legacyField ?? '-'} → {c.modernField ?? '-'}: {c.detail}
                </Typography>
              ))}
              {diff.coexistenceNotes.map((n) => <Alert key={n} severity="info">{n}</Alert>)}
            </Stack>
          )}
        </CardContent>
      </Card>
      <Typography variant="h6" gutterBottom>Regulatory catalog</Typography>
      {catalog.map((r) => (
        <Card key={r.id} sx={{ mb: 1 }}>
          <CardContent>
            <Typography variant="subtitle1"><Chip size="small" label={r.id} sx={{ mr: 1 }} />{r.name} <Typography component="span" variant="caption">({r.scope})</Typography></Typography>
            <Typography variant="body2">{r.obligations.join(' · ')}</Typography>
          </CardContent>
        </Card>
      ))}
    </Box>
  )
}
