import { Box, Button, Card, CardContent, Typography } from '@mui/material'
import ConstructionIcon from '@mui/icons-material/Construction'
import { useNavigate, useParams } from 'react-router-dom'
import { NAV_ITEMS } from '../types'

export default function Placeholder() {
  const { moduleId } = useParams<{ moduleId: string }>()
  const navigate = useNavigate()
  const item = NAV_ITEMS.find((nav) => nav.key === moduleId)

  return (
    <Box>
      <Card sx={{ maxWidth: 640, mx: 'auto', mt: 6, textAlign: 'center' }}>
        <CardContent sx={{ p: 4 }}>
          <ConstructionIcon color="primary" sx={{ fontSize: 48, mb: 2 }} />
          <Typography variant="h5" gutterBottom>
            {item ? item.label : 'Module'}
          </Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 3 }}>
            This module is not part of this demo.
          </Typography>
          <Button variant="contained" onClick={() => navigate('/dashboard')}>
            Back to dashboard
          </Button>
        </CardContent>
      </Card>
    </Box>
  )
}
