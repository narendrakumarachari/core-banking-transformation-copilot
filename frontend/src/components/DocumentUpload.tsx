import { useCallback, useRef, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  CircularProgress,
  LinearProgress,
  TextField,
  Typography,
} from '@mui/material'
import UploadIcon from '@mui/icons-material/Upload'
import type { KnowledgeDocument } from '../types'
import { toolsErrorMessage, uploadKnowledgeDocument } from '../services/api.tools'

/** File types backend extracts text from. */
export const ACCEPTED_UPLOAD_TYPES = '.txt,.md,.pdf,.docx,.xlsx,.java,.sql,.cob'

interface DocumentUploadProps {
  onUploaded?: (doc: KnowledgeDocument) => void
}

export default function DocumentUpload({ onUploaded }: DocumentUploadProps) {
  const [file, setFile] = useState<File | null>(null)
  const [title, setTitle] = useState('')
  const [source, setSource] = useState('')
  const [uploading, setUploading] = useState(false)
  const [progress, setProgress] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)
  const inputRef = useRef<HTMLInputElement>(null)

  const pickFile = useCallback((picked: File | null) => {
    setFile(picked)
    setError(null)
    setSuccess(null)
    if (picked && !title) setTitle(picked.name.replace(/\.[^.]+$/, ''))
  }, [title])

  const upload = useCallback(async () => {
    if (!file || uploading) return
    setUploading(true)
    setProgress(0)
    setError(null)
    setSuccess(null)
    try {
      const doc = await uploadKnowledgeDocument(file, {
        title: title || undefined,
        source: source || undefined,
        onProgress: setProgress,
      })
      setSuccess(`“${doc.title}” uploaded and indexed for the Knowledge Assistant.`)
      setFile(null)
      setTitle('')
      setSource('')
      if (inputRef.current) inputRef.current.value = ''
      onUploaded?.(doc)
    } catch (err) {
      setError(toolsErrorMessage(err, 'Upload failed. Check that the backend is running.'))
    } finally {
      setUploading(false)
      setProgress(null)
    }
  }, [file, uploading, title, source, onUploaded])

  return (
    <Card sx={{ mb: 2 }}>
      <CardContent>
        <Typography variant="subtitle1" gutterBottom>Upload a document</Typography>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Text, Markdown, PDF, Word, Excel, Java, SQL and COBOL files are extracted, chunked
          and indexed into the knowledge base, so the Knowledge Assistant can answer from them.
        </Typography>

        <input
          ref={inputRef}
          type="file"
          accept={ACCEPTED_UPLOAD_TYPES}
          style={{ display: 'none' }}
          onChange={(e) => pickFile(e.target.files?.[0] ?? null)}
        />
        <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center', mb: 2 }}>
          <Button
            variant="outlined"
            startIcon={<UploadIcon />}
            onClick={() => inputRef.current?.click()}
            disabled={uploading}
          >
            {file ? 'Change file' : 'Choose file'}
          </Button>
          <Typography variant="body2" color="text.secondary" sx={{ flexGrow: 1 }}>
            {file ? `${file.name} (${Math.round(file.size / 1024)} KB)` : 'No file chosen — .txt, .md, .pdf, .docx, .xlsx, .java, .sql, .cob'}
          </Typography>
        </Box>

        {file && (
          <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', mb: 2 }}>
            <TextField
              label="Title (optional)"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              disabled={uploading}
              sx={{ flexGrow: 1, minWidth: { xs: '100%', sm: 220 } }}
            />
            <TextField
              label="Source (optional)"
              placeholder="e.g. docs/savings-account-guide.md"
              value={source}
              onChange={(e) => setSource(e.target.value)}
              disabled={uploading}
              sx={{ flexGrow: 1, minWidth: { xs: '100%', sm: 220 } }}
            />
          </Box>
        )}

        {uploading && progress !== null && (
          <Box sx={{ mb: 2 }}>
            <LinearProgress variant="determinate" value={progress} />
            <Typography variant="caption" color="text.secondary">Uploading… {progress}%</Typography>
          </Box>
        )}

        {error && (
          <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
        )}
        {success && (
          <Alert severity="success" sx={{ mb: 2 }} onClose={() => setSuccess(null)}>
            {success}
          </Alert>
        )}

        <Button
          variant="contained"
          startIcon={uploading ? <CircularProgress size={18} color="inherit" /> : <UploadIcon />}
          onClick={upload}
          disabled={uploading || !file}
        >
          {uploading ? 'Uploading…' : 'Upload document'}
        </Button>
      </CardContent>
    </Card>
  )
}
