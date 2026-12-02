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
  List,
  ListItem,
  ListItemText,
  Skeleton,
  TextField,
  Typography,
} from '@mui/material'
import SendIcon from '@mui/icons-material/Send'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { KnowledgeAnswer, KnowledgeDocument } from '../types'
import { askKnowledge, getKnowledgeDocuments } from '../services/api'
import ProviderChip from '../components/ProviderChip'
import DocumentUpload from '../components/DocumentUpload'

const SUGGESTED_QUESTIONS = [
  'How does the Savings Account work?',
  'What is the payment failure investigation workflow?',
  'How are legacy CUST_ACCT records mapped during migration?',
  'What is the nightly batch schedule?',
]

export default function KnowledgeAssistant() {
  const [question, setQuestion] = useState('')
  const [asking, setAsking] = useState(false)
  const [answer, setAnswer] = useState<KnowledgeAnswer | null>(null)
  const [askError, setAskError] = useState<string | null>(null)

  const [documents, setDocuments] = useState<KnowledgeDocument[]>([])
  const [docsLoading, setDocsLoading] = useState(true)
  const [docsError, setDocsError] = useState<string | null>(null)

  const loadDocuments = useCallback(async () => {
    setDocsLoading(true)
    setDocsError(null)
    try {
      setDocuments(await getKnowledgeDocuments())
    } catch {
      setDocsError('Could not load the knowledge documents. Check that the backend is running.')
    } finally {
      setDocsLoading(false)
    }
  }, [])

  useEffect(() => {
    loadDocuments()
  }, [loadDocuments])

  // A newly uploaded document appears in the list straight away.
  const onUploaded = useCallback((doc: KnowledgeDocument) => {
    setDocuments((prev) => [doc, ...prev.filter((d) => d.id !== doc.id)])
  }, [])

  const ask = useCallback(async (q: string) => {
    const trimmed = q.trim()
    if (!trimmed || asking) return
    setAsking(true)
    setAskError(null)
    setAnswer(null)
    try {
      setAnswer(await askKnowledge(trimmed))
    } catch {
      setAskError('Could not reach the Knowledge Assistant. Check that the backend is running.')
    } finally {
      setAsking(false)
    }
  }, [asking])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Ask AI</Typography>
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        Ask about ABC Bank&apos;s systems, workflows and migration. Answers are generated from the
        indexed knowledge documents and cite their sources. Every answer is unverified until a
        human reviews it.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <TextField
            fullWidth
            multiline
            rows={3}
            label="Ask a question"
            placeholder="e.g. How does the Savings Account work?"
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) {
                ask(question)
              }
            }}
            disabled={asking}
          />
          <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mt: 2, alignItems: 'center' }}>
            <Button
              variant="contained"
              startIcon={asking ? <CircularProgress size={18} color="inherit" /> : <SendIcon />}
              onClick={() => ask(question)}
              disabled={asking || !question.trim()}
            >
              {asking ? 'Asking…' : 'Ask'}
            </Button>
            <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap' }}>
              {SUGGESTED_QUESTIONS.map((q) => (
                <Chip
                  key={q}
                  label={q}
                  variant="outlined"
                  clickable
                  onClick={() => {
                    setQuestion(q)
                    ask(q)
                  }}
                  disabled={asking}
                />
              ))}
            </Box>
          </Box>
        </CardContent>
      </Card>

      {askError && (
        <Alert
          severity="error"
          sx={{ mb: 2 }}
          action={<Button color="inherit" size="small" onClick={() => ask(question)}>Retry</Button>}
        >
          {askError}
        </Alert>
      )}

      {asking && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Skeleton variant="text" width="90%" />
            <Skeleton variant="text" width="70%" />
            <Skeleton variant="text" width="80%" />
          </CardContent>
        </Card>
      )}

      {answer && !asking && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: 1 }}>
              <Typography variant="h6" sx={{ flexGrow: 1 }}>Answer</Typography>
              <ProviderChip size="small" />
              <Chip
                label={`Confidence ${Math.round(answer.confidence * 100)}%`}
                size="small"
                variant="outlined"
              />
            </Box>
            <Typography variant="body1" sx={{ whiteSpace: 'pre-wrap' }}>{answer.answer}</Typography>
            <Typography variant="caption" color="text.secondary" sx={{ mt: 1, display: 'block' }}>
              Provider: {answer.provider} · Model: {answer.model || '—'}
            </Typography>
            {answer.grounding && (
              <Alert severity={answer.grounding.grounded ? 'success' : 'warning'} sx={{ mt: 2 }}>
                Grounding check: {Math.round(answer.grounding.faithfulness * 100)}% of statements are supported by the
                cited sources ({answer.grounding.citedChunks} of {answer.grounding.retrievedChunks} retrieved passages used).
                {answer.grounding.unsupportedSentences.length > 0 && (
                  <> Not supported: {answer.grounding.unsupportedSentences.join(' | ')}</>
                )}
              </Alert>
            )}
            {answer.disclaimer && (
              <Alert severity="info" sx={{ mt: 2 }}>{answer.disclaimer}</Alert>
            )}

            <Divider sx={{ my: 2 }} />
            <Typography variant="subtitle1" gutterBottom>Sources</Typography>
            {answer.citations.length === 0 ? (
              <Typography variant="body2" color="text.secondary">
                No relevant source found for this question.
              </Typography>
            ) : (
              <List dense>
                {answer.citations.map((citation) => (
                  <ListItem key={citation.chunkId} divider sx={{ alignItems: 'flex-start' }}>
                    <ListItemText
                      primary={`${citation.documentTitle} — ${citation.source}`}
                      secondary={
                        <>
                          <Typography component="span" variant="body2" color="text.primary">
                            {citation.excerpt}
                          </Typography>
                          <Typography component="span" variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                            Relevance: {Math.round(citation.score * 100)}%
                          </Typography>
                        </>
                      }
                    />
                  </ListItem>
                ))}
              </List>
            )}
          </CardContent>
        </Card>
      )}

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2, mt: 3 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>Documents the AI reads</Typography>
        <Chip label={`${documents.length} documents`} color="primary" variant="outlined" />
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={loadDocuments}>Refresh</Button>
      </Box>

      <DocumentUpload onUploaded={onUploaded} />

      <Card>
        <CardContent>
          {docsLoading ? (
            <Skeleton variant="rounded" height={200} />
          ) : docsError ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{docsError}</Alert>
              <Button variant="contained" onClick={loadDocuments}>Retry</Button>
            </>
          ) : documents.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              No knowledge documents indexed yet.
            </Typography>
          ) : (
            <List dense>
              {documents.map((doc) => (
                <ListItem key={doc.id} divider>
                  <ListItemText primary={doc.title} secondary={doc.source} />
                </ListItem>
              ))}
            </List>
          )}
        </CardContent>
      </Card>
    </Box>
  )
}
