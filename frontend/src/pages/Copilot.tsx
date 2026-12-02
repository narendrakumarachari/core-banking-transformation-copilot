import { useEffect, useState } from 'react'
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
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography,
} from '@mui/material'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import AutoAwesomeIcon from '@mui/icons-material/AutoAwesome'
import { useAuth } from '../context/AuthContext'
import type { CopilotRun, CopilotStep, DecisionOutcome } from '../services/api.ai'
import { aiErrorMessage, decideRequirement, listCopilotRuns, runCopilot } from '../services/api.ai'

const EXAMPLES = [
  {
    title: 'SMS when a payment fails',
    text: 'Customers must receive an SMS within 5 minutes when an outgoing payment fails. The payment engine must retry timeouts up to three times. Failed payments must not be retried after the customer cancels them.',
  },
  {
    title: 'Tiered savings interest',
    text: 'Introduce a tiered savings interest rate: 3.5% up to 10,000 USD and 2% above. Interest must be accrued daily and posted monthly by the nightly batch.',
  },
  {
    title: 'Business KYC before lending',
    text: 'New business customers must pass KYC verification including beneficial owners before a loan account is opened.',
  },
]

const APPROVER_ROLES = ['ADMINISTRATOR', 'SOLUTION_ARCHITECT', 'PROJECT_MANAGER', 'COMPLIANCE_OFFICER']

function ProvenanceChip({ step }: { step: CopilotStep }) {
  if (step.generatedBy === 'LLM') {
    return <Chip size="small" color="secondary" icon={<AutoAwesomeIcon />} label="AI-generated" title={step.provenance} />
  }
  if (step.generatedBy === 'HUMAN') return <Chip size="small" color="warning" label="Human decision" />
  if (step.generatedBy === 'RETRIEVAL') return <Chip size="small" label="Retrieval" title={step.provenance} />
  return <Chip size="small" variant="outlined" label="Rule-generated" title={step.provenance} />
}

function StepData({ step }: { step: CopilotStep }) {
  const data = step.data as Record<string, unknown> | unknown[] | null
  if (!data) return <Typography color="text.secondary">No details.</Typography>
  if (step.key === 'impact') {
    const d = data as Record<string, { name?: string; entity?: string; path?: string; method?: string; reason?: string }[] | string[]>
    const list = (k: string) => (d[k] as unknown[]) ?? []
    return (
      <Stack spacing={1}>
        <Typography variant="subtitle2">Affected systems</Typography>
        {(list('affectedSystems') as { name: string; reason: string }[]).map((s) => (
          <Typography key={s.name} variant="body2">• <strong>{s.name}</strong> - {s.reason}</Typography>
        ))}
        <Typography variant="subtitle2">Data entities</Typography>
        <Box>{(list('affectedEntities') as { entity: string }[]).map((e) => <Chip key={e.entity} label={e.entity} size="small" sx={{ mr: 0.5 }} />)}</Box>
        <Typography variant="subtitle2">Gaps (missing requirements)</Typography>
        {(list('gaps') as string[]).map((g) => <Typography key={g} variant="body2" color="warning.main">• {g}</Typography>)}
        {(list('contradictions') as string[]).length > 0 && <Typography variant="subtitle2">Contradictions</Typography>}
        {(list('contradictions') as string[]).map((c) => <Typography key={c} variant="body2" color="error.main">• {c}</Typography>)}
        {(list('validationNotes') as string[]).map((n) => <Typography key={n} variant="caption" sx={{ display: 'block' }}>Check: {n}</Typography>)}
      </Stack>
    )
  }
  if (step.key === 'regulatory') {
    return (
      <Stack spacing={1}>
        {(data as { id: string; name: string; obligations: string[] }[]).map((r) => (
          <Box key={r.id}>
            <Typography variant="subtitle2">{r.name}</Typography>
            {r.obligations.map((o) => <Typography key={o} variant="body2">• {o}</Typography>)}
          </Box>
        ))}
      </Stack>
    )
  }
  if (step.key === 'tests') {
    const g = data as { tests: { name: string; category: string; clauseRef: string; testCaseId?: number }[]; uncoveredClauses: string[] }
    return (
      <Stack spacing={0.5}>
        {g.tests.map((t, i) => (
          <Typography key={i} variant="body2">
            <Chip size="small" label={t.category} sx={{ mr: 1 }} /> {t.clauseRef} - {t.name}
            {t.testCaseId ? ` (test case #${t.testCaseId}, pending approval)` : ''}
          </Typography>
        ))}
        {g.uncoveredClauses.map((c) => <Alert key={c} severity="warning">Not covered: {c}</Alert>)}
      </Stack>
    )
  }
  return (
    <Box component="pre" sx={{ m: 0, fontSize: 12, whiteSpace: 'pre-wrap', maxHeight: 320, overflow: 'auto' }}>
      {JSON.stringify(data, null, 2)}
    </Box>
  )
}

export default function Copilot() {
  const { user } = useAuth()
  const [title, setTitle] = useState(EXAMPLES[0].title)
  const [text, setText] = useState(EXAMPLES[0].text)
  const [run, setRun] = useState<CopilotRun | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [decision, setDecision] = useState<DecisionOutcome | null>(null)
  const [history, setHistory] = useState<CopilotRun[]>([])

  useEffect(() => {
    listCopilotRuns().then(setHistory).catch(() => setHistory([]))
  }, [run])

  const start = async () => {
    setBusy(true)
    setError(null)
    setDecision(null)
    try {
      setRun(await runCopilot(title, text))
    } catch (e) {
      setError(aiErrorMessage(e, 'The copilot run failed'))
    } finally {
      setBusy(false)
    }
  }

  const decide = async (d: 'approved' | 'rejected') => {
    if (!run) return
    try {
      setDecision(await decideRequirement(run.requirementAnalysisId, d, d === 'rejected' ? 'Rejected in copilot review' : undefined))
    } catch (e) {
      setError(aiErrorMessage(e, 'Decision failed'))
    }
  }

  const canDecide = user && APPROVER_ROLES.includes(user.role)

  return (
    <Box>
      <Typography variant="h4" gutterBottom>AI Copilot</Typography>
      <Typography color="text.secondary" sx={{ mb: 2 }}>
        Paste a business requirement. The copilot finds the evidence, analyses impact across systems, data, APIs and
        regulations, checks legacy data quality and risk, generates tests, and stops at a human approval gate. Every
        step says whether the AI or the rule engine produced it.
      </Typography>
      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Stack direction="row" spacing={1} sx={{ mb: 2, flexWrap: 'wrap' }} useFlexGap>
            {EXAMPLES.map((ex) => (
              <Chip key={ex.title} label={ex.title} onClick={() => { setTitle(ex.title); setText(ex.text) }} />
            ))}
          </Stack>
          <TextField fullWidth label="Title" value={title} onChange={(e) => setTitle(e.target.value)} sx={{ mb: 2 }} />
          <TextField fullWidth multiline minRows={4} label="Business requirement" value={text}
            onChange={(e) => setText(e.target.value)} />
          <Button variant="contained" size="large" sx={{ mt: 2 }} onClick={start} disabled={busy || !text.trim()}
            startIcon={busy ? <CircularProgress size={18} color="inherit" /> : <AutoAwesomeIcon />}>
            {busy ? 'Running the copilot...' : 'Run copilot'}
          </Button>
        </CardContent>
      </Card>
      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
      {run && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2, alignItems: { sm: 'center' } }}>
              <Typography variant="h6" sx={{ flex: 1 }}>Run #{run.id}: {run.title}</Typography>
              <Chip label={`${run.aiSteps} AI step(s)`} color="secondary" size="small" />
              <Chip label={`${run.ruleSteps} rule step(s)`} variant="outlined" size="small" />
              <Chip label={`${(run.durationMs / 1000).toFixed(1)} s`} size="small" />
            </Stack>
            <Stepper alternativeLabel sx={{ mb: 2, display: { xs: 'none', md: 'flex' } }}>
              {run.steps.map((s) => (
                <Step key={s.key} completed={s.status === 'DONE'}>
                  <StepLabel error={s.status === 'FAILED'}>{s.title}</StepLabel>
                </Step>
              ))}
            </Stepper>
            {run.steps.map((s) => (
              <Accordion key={s.key} defaultExpanded={s.key === 'impact' || s.key === 'approval'}>
                <AccordionSummary expandIcon={<ExpandMoreIcon />}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }} useFlexGap>
                    <Chip size="small" label={s.status} color={s.status === 'DONE' ? 'success' : s.status === 'PENDING' ? 'warning' : 'default'} />
                    <Typography sx={{ fontWeight: 600 }}>{s.title}</Typography>
                    <ProvenanceChip step={s} />
                    <Typography variant="body2" color="text.secondary">{s.summary}</Typography>
                  </Stack>
                </AccordionSummary>
                <AccordionDetails>
                  {s.key === 'approval' ? (
                    <Stack spacing={1}>
                      <Typography>{s.summary}</Typography>
                      {canDecide ? (
                        <Stack direction="row" spacing={1}>
                          <Button variant="contained" color="success" onClick={() => decide('approved')}>Approve analysis</Button>
                          <Button variant="outlined" color="error" onClick={() => decide('rejected')}>Reject</Button>
                        </Stack>
                      ) : (
                        <Alert severity="info">Signed in as {user?.role}: an architect, project manager or compliance officer approves this.</Alert>
                      )}
                      {decision && (
                        <Alert severity={decision.finalStatus === 'REJECTED' ? 'warning' : 'success'}>
                          Status {decision.finalStatus}: {decision.approvalsReceived} of {decision.approvalsRequired} approval(s).
                          Generated tests are in the Approvals queue; the decision is in Audit History.
                        </Alert>
                      )}
                    </Stack>
                  ) : (
                    <StepData step={s} />
                  )}
                  <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
                    {s.provenance} · {s.durationMs} ms · trace {run.traceId.slice(0, 8)}
                  </Typography>
                </AccordionDetails>
              </Accordion>
            ))}
          </CardContent>
        </Card>
      )}
      {history.length > 0 && (
        <Card>
          <CardContent>
            <Typography variant="h6" gutterBottom>Recent copilot runs</Typography>
            {history.slice(0, 8).map((h) => (
              <Typography key={h.id} variant="body2" sx={{ cursor: 'pointer' }} onClick={() => setRun(h)}>
                #{h.id} {h.title} - {h.requestedBy} - {new Date(h.requestedAt).toLocaleString()} ({h.aiSteps} AI / {h.ruleSteps} rule)
              </Typography>
            ))}
          </CardContent>
        </Card>
      )}
    </Box>
  )
}
