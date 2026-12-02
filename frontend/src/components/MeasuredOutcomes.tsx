import { useEffect, useState } from 'react'
import { Alert, Box, Card, CardContent, Grid, Skeleton, Tooltip, Typography } from '@mui/material'
import { getValueMetrics, type MeasuredKpi } from '../services/api.ai'

function format(kpi: MeasuredKpi): string {
  if (kpi.value === null) return 'Not yet measured'
  const v = Math.abs(kpi.value) >= 100 || Number.isInteger(kpi.value) ? Math.round(kpi.value) : kpi.value.toFixed(1)
  return kpi.unit === '%' ? `${v}%` : `${v} ${kpi.unit}`
}

/**
 * Business-value KPIs measured from what the platform has recorded (GET
 * /api/v1/value/metrics) - each shows its sample size and source table, so
 * nothing on this card is an illustrative number.
 */
export default function MeasuredOutcomes() {
  const [kpis, setKpis] = useState<MeasuredKpi[] | null>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    getValueMetrics().then(setKpis).catch(() => setFailed(true))
  }, [])

  return (
    <Card sx={{ mt: 2 }}>
      <CardContent>
        <Typography variant="h6">Measured outcomes</Typography>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Computed live from recorded activity on synthetic data - every figure shows its sample size and source.
        </Typography>
        {failed ? (
          <Alert severity="info">Measured outcomes are unavailable (backend not reachable).</Alert>
        ) : !kpis ? (
          <Skeleton variant="rounded" height={120} />
        ) : (
          <Grid container spacing={2}>
            {kpis.map((kpi) => (
              <Grid key={kpi.key} size={{ xs: 12, sm: 6, md: 3 }}>
                <Tooltip title={kpi.note}>
                  <Box sx={{ p: 1.5, border: 1, borderColor: 'divider', borderRadius: 1, height: '100%' }}>
                    <Typography variant="body2" color="text.secondary">{kpi.label}</Typography>
                    <Typography variant="h6" color={kpi.value === null ? 'text.secondary' : 'primary'}>{format(kpi)}</Typography>
                    <Typography variant="caption" color="text.secondary">
                      n = {kpi.sample} - {kpi.source}
                    </Typography>
                  </Box>
                </Tooltip>
              </Grid>
            ))}
          </Grid>
        )}
      </CardContent>
    </Card>
  )
}
