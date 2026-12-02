import { useEffect, useState } from 'react'
import { Alert, Box, Button, Card, CardContent, Chip, Stack, Table, TableBody, TableCell, TableRow, Typography } from '@mui/material'
import { useAuth } from '../context/AuthContext'
import type { AiStatus } from '../services/api.ai'
import { aiErrorMessage, aiStatus, aiUsage, evaluationHistory, platformHealth, runEvaluation } from '../services/api.ai'

/**
 * AI governance and platform view: which model is active, token usage and
 * cost, the golden-set evaluation (SR 11-7 style validation) and the health of
 * every microservice behind the gateway.
 */
export default function AiCenter() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMINISTRATOR'
  const [status, setStatus] = useState<AiStatus | null>(null)
  const [usage, setUsage] = useState<Record<string, unknown> | null>(null)
  const [evalResult, setEvalResult] = useState<Record<string, unknown> | null>(null)
  const [health, setHealth] = useState<{ status: string; services: Record<string, { url: string; status: string }> } | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [confirmCost, setConfirmCost] = useState(false)

  useEffect(() => {
    aiStatus().then(setStatus).catch((e) => setError(aiErrorMessage(e, 'AI status unavailable')))
    platformHealth().then(setHealth).catch(() => setHealth(null))
    if (isAdmin) {
      aiUsage().then(setUsage).catch(() => setUsage(null))
      evaluationHistory().then((h) => setEvalResult(h[0] ?? null)).catch(() => undefined)
    }
  }, [isAdmin])

  const evaluate = async () => {
    setError(null)
    try {
      setEvalResult(await runEvaluation(confirmCost))
    } catch (e) {
      setError(aiErrorMessage(e, 'Evaluation failed'))
      setConfirmCost(true)
    }
  }

  const metrics = (evalResult?.metrics ?? {}) as Record<string, number>
  const passed = (evalResult?.passed ?? {}) as Record<string, boolean>

  return (
    <Box>
      <Typography variant="h4" gutterBottom>AI health and cost</Typography>
      {error && <Alert severity="warning" sx={{ mb: 2 }}>{error}</Alert>}
      {status && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Typography variant="h6">Active AI</Typography>
            <Stack direction="row" spacing={1} sx={{ my: 1, flexWrap: 'wrap' }} useFlexGap>
              <Chip color={status.aiReasoningAvailable ? 'secondary' : 'default'} label={`Provider: ${status.provider}`} />
              {status.modelChain.map((m, i) => <Chip key={m} variant={i === 0 ? 'filled' : 'outlined'} label={`${i + 1}. ${m}`} />)}
            </Stack>
            <Typography variant="body2">{status.note}</Typography>
            <Typography variant="caption" color="text.secondary">
              Safeguards: PII redaction before any external call, prompt-injection screening (questions and uploads),
              output validation, grounding check, model fallback chain, circuit breaker, human approval gates.
            </Typography>
          </CardContent>
        </Card>
      )}
      {health && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Typography variant="h6">Microservices ({health.status})</Typography>
            <Box sx={{ overflowX: 'auto' }}>
            <Table size="small">
              <TableBody>
                {Object.entries(health.services).map(([name, s]) => (
                  <TableRow key={name}>
                    <TableCell>{name}</TableCell>
                    <TableCell>{s.url}</TableCell>
                    <TableCell><Chip size="small" color={s.status === 'UP' ? 'success' : 'error'} label={s.status} /></TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            </Box>
            <Typography variant="caption" color="text.secondary">
              Browser → API gateway :8080 → core-banking :8081 · data-quality :8084 · notification :8083; events flow through Kafka :9092.
            </Typography>
          </CardContent>
        </Card>
      )}
      {isAdmin ? (
        <>
          {usage && (
            <Card sx={{ mb: 2 }}>
              <CardContent>
                <Typography variant="h6">LLM usage since start</Typography>
                <Typography>{String(usage.totalCalls)} call(s), estimated ${String(usage.estimatedCostUsd)}</Typography>
                <Box component="pre" sx={{ fontSize: 12, m: 0 }}>{JSON.stringify(usage.models, null, 2)}</Box>
                <Typography variant="caption">{String(usage.pricingNote)}</Typography>
              </CardContent>
            </Card>
          )}
          <Card>
            <CardContent>
              <Typography variant="h6">AI evaluation (golden set)</Typography>
              <Typography variant="body2" sx={{ mb: 1 }}>
                16 questions, 3 requirements and 7 legacy fields with expected answers. With Gemini active this makes
                about 20 paid LLM calls, so it asks for confirmation first.
              </Typography>
              <Button variant="contained" onClick={evaluate}>
                {confirmCost ? 'Confirm and run (uses LLM tokens)' : 'Run evaluation'}
              </Button>
              {evalResult && (
                <Box sx={{ overflowX: 'auto' }}>
                <Table size="small" sx={{ mt: 2 }}>
                  <TableBody>
                    {Object.entries(metrics).map(([k, v]) => (
                      <TableRow key={k}>
                        <TableCell>{k}</TableCell>
                        <TableCell>{v}</TableCell>
                        <TableCell><Chip size="small" color={passed[k] ? 'success' : 'error'} label={passed[k] ? 'PASS' : 'FAIL'} /></TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
                </Box>
              )}
              {evalResult && (
                <Typography variant="caption" color="text.secondary">
                  {String(evalResult.goldenSet)} · provider {String(evalResult.provider)} · {String(evalResult.runAt)}
                </Typography>
              )}
            </CardContent>
          </Card>
        </>
      ) : (
        <Alert severity="info">Usage and the evaluation harness are visible to administrators.</Alert>
      )}
    </Box>
  )
}
