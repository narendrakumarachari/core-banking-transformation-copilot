import { Box, Button, Card, CardContent, Typography } from '@mui/material'
import DownloadIcon from '@mui/icons-material/Download'

/** Download helper shared with the Code Templates page pattern. */
export function downloadText(filename: string, content: string): void {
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

/**
 * Shared code/template block with a download button.
 * Used for JUnit / API-automation templates and SQL on test cases, and for
 * the OpenAPI spec / controller / DTO / service-interface templates on
 * API plans. Renders nothing but an empty note when there is no content —
 * the backend only ships these on the newer shapes.
 */
export default function CodeBlock({
  title,
  filename,
  content,
}: {
  title: string
  filename: string
  content: string | null | undefined
}) {
  return (
    <Card sx={{ mb: 2 }}>
      <CardContent>
        <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: 1 }}>
          <Typography variant="subtitle1" sx={{ flexGrow: 1 }}>{title}</Typography>
          <Button
            variant="outlined"
            size="small"
            startIcon={<DownloadIcon />}
            onClick={() => content && downloadText(filename, content)}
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
          <Typography variant="body2" color="text.secondary">
            Not generated for this item.
          </Typography>
        )}
      </CardContent>
    </Card>
  )
}
