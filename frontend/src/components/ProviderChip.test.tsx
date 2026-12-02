import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import ProviderChip, { providerChipLabel } from './ProviderChip'

/**
 * Provider chip: the chip must show the provider the
 * backend actually runs with — never the hard-coded "mock provider" when
 * the backend runs Gemini, and no provider claim when the provider is
 * unknown.
 */
const systemInfoState = vi.hoisted(() => ({
  value: {
    provider: 'mock',
    model: 'icbtc-mock-llm-1',
    version: '0.1.0-SNAPSHOT',
  } as { provider: string; model: string; version: string } | null,
}))

vi.mock('../services/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../services/api')>()
  return {
    ...actual,
    getSystemInfo: async () => systemInfoState.value,
  }
})

describe('ProviderChip', () => {
  it('shows the mock provider label when the backend runs the mock', async () => {
    systemInfoState.value = {
      provider: 'mock',
      model: 'icbtc-mock-llm-1',
      version: '0.1.0-SNAPSHOT',
    }
    render(<ProviderChip />)
    expect(await screen.findByText('Demo AI — mock provider')).toBeInTheDocument()
  })

  it('shows the Gemini provider and model when the backend runs Gemini', async () => {
    systemInfoState.value = {
      provider: 'gemini',
      model: 'gemini-2.0-flash',
      version: '0.1.0-SNAPSHOT',
    }
    render(<ProviderChip />)
    expect(await screen.findByText('AI — Gemini · gemini-2.0-flash')).toBeInTheDocument()
  })

  it('claims no provider when the provider is unknown', async () => {
    systemInfoState.value = null
    render(<ProviderChip />)
    expect(await screen.findByText('Demo AI')).toBeInTheDocument()
    expect(screen.queryByText(/mock provider/)).not.toBeInTheDocument()
  })

  it('labels any other provider with its model', () => {
    expect(
      providerChipLabel({ provider: 'openai', model: 'gpt-4o', version: '1.0' }),
    ).toBe('AI — openai · gpt-4o')
    expect(providerChipLabel(null)).toBe('Demo AI')
  })
})
