import { useEffect, useState } from 'react'
import { Chip } from '@mui/material'
import type { SystemInfo } from '../types'
import { getSystemInfo } from '../services/api'

/**
 * The AI provider chip. The old pages hardcoded
 * "Demo AI — mock provider" on every page, which lies the moment the
 * backend runs with a real provider. This chip reads the provider the
 * backend actually runs with (GET /api/v1/system/info — see getSystemInfo).
 * When that is not reachable it claims no provider at all.
 */
export function providerChipLabel(info: SystemInfo | null): string {
  if (!info) return 'Demo AI'
  const provider = info.provider.toLowerCase()
  if (provider === 'mock') return 'Demo AI — mock provider'
  if (provider === 'gemini') {
    return info.model ? `AI — Gemini · ${info.model}` : 'AI — Gemini'
  }
  return info.model ? `AI — ${info.provider} · ${info.model}` : `AI — ${info.provider}`
}

export default function ProviderChip({ size }: { size?: 'small' | 'medium' }) {
  const [info, setInfo] = useState<SystemInfo | null>(null)
  const [loaded, setLoaded] = useState(false)

  useEffect(() => {
    let alive = true
    getSystemInfo().then((result) => {
      if (!alive) return
      setInfo(result)
      setLoaded(true)
    })
    return () => {
      alive = false
    }
  }, [])

  return (
    <Chip
      label={loaded ? providerChipLabel(info) : 'Demo AI'}
      color="secondary"
      variant="outlined"
      size={size}
    />
  )
}
