import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  FormControl,
  InputLabel,
  MenuItem,
  Select,
  Skeleton,
  TextField,
  Typography,
} from '@mui/material'
import RefreshIcon from '@mui/icons-material/Refresh'
import { useAuth } from '../context/AuthContext'
import { DEMO_USERS } from '../data/demo'
import type { ApprovalDelegation } from '../types'
import {
  createDelegation,
  delegationErrorMessage,
  deleteDelegation,
  listDelegations,
} from '../services/api'

const TYPE_OPTIONS: { value: string | null; label: string }[] = [
  { value: null, label: 'All item types' },
  { value: 'RECOMMENDATION', label: 'Recommendations' },
  { value: 'MIGRATION_MAPPING', label: 'Field mappings' },
  { value: 'API_PLAN', label: 'API plans' },
  { value: 'TEST_CASE', label: 'Test cases' },
]

function typeLabel(targetType: string | null): string {
  if (!targetType) return 'All item types'
  return TYPE_OPTIONS.find((o) => o.value === targetType)?.label ?? targetType.replaceAll('_', ' ')
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleDateString()
}

function isExpired(delegation: ApprovalDelegation): boolean {
  if (!delegation.active) return true
  if (!delegation.expiresAt) return false
  const expiry = new Date(delegation.expiresAt)
  return !Number.isNaN(expiry.getTime()) && expiry.getTime() < Date.now()
}

export default function Delegations() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMINISTRATOR'

  const [delegations, setDelegations] = useState<ApprovalDelegation[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [delegator, setDelegator] = useState('architect@abcbank.demo')
  const [delegate, setDelegate] = useState('pm@abcbank.demo')
  const [targetType, setTargetType] = useState<string | null>(null)
  const [expiryDate, setExpiryDate] = useState('2026-12-31')
  const [creating, setCreating] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const [deactivatingId, setDeactivatingId] = useState<number | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      setDelegations(await listDelegations())
    } catch {
      setError('Could not load delegations. Check that the backend is running.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const create = useCallback(async () => {
    if (!delegator || !delegate || creating) return
    if (delegator === delegate) {
      setFormError('Delegator and delegate must be different people.')
      return
    }
    if (!expiryDate) {
      setFormError('Please pick an expiry date for the delegation.')
      return
    }
    setCreating(true)
    setFormError(null)
    setNotice(null)
    try {
      const created = await createDelegation({
        delegator,
        delegate,
        targetType,
        expiresAt: `${expiryDate}T00:00:00Z`,
      })
      setDelegations((prev) => [created, ...prev])
      setNotice(`Delegation created — ${created.delegator} → ${created.delegate} (${typeLabel(created.targetType)}).`)
    } catch (err) {
      setFormError(delegationErrorMessage(err))
    } finally {
      setCreating(false)
    }
  }, [delegator, delegate, targetType, expiryDate, creating])

  const deactivate = useCallback(async (id: number) => {
    setDeactivatingId(id)
    setFormError(null)
    setNotice(null)
    try {
      await deleteDelegation(id)
      await load()
      setNotice('Delegation deactivated.')
    } catch (err) {
      setFormError(delegationErrorMessage(err))
    } finally {
      setDeactivatingId(null)
    }
  }, [load])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Stand-in approvers</Typography>
        <Chip label="Admin only" color="warning" variant="outlined" />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        When an approver is away, an administrator can delegate their approval authority to
        another user — for all item types, or just one — until an expiry date. Only
        administrators can create or deactivate delegations.
      </Typography>

      {notice && (
        <Alert severity="success" sx={{ mb: 2 }} onClose={() => setNotice(null)}>
          {notice}
        </Alert>
      )}
      {formError && (
        <Alert severity="error" sx={{ mb: 2 }} onClose={() => setFormError(null)}>
          {formError}
        </Alert>
      )}

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Create a delegation</Typography>
          {!isAdmin && (
            <Alert severity="warning" sx={{ mb: 2 }}>
              You are signed in as {user?.username ?? 'an unknown user'} ({user?.role ?? 'no role'}).
              Only administrators can create delegations — sign in as admin@abcbank.demo to manage them.
            </Alert>
          )}
          <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'flex-end' }}>
            <FormControl sx={{ minWidth: { xs: '100%', sm: 260 }, flexGrow: 1 }}>
              <InputLabel id="delegator-label">Delegator (away)</InputLabel>
              <Select
                labelId="delegator-label"
                label="Delegator (away)"
                value={delegator}
                onChange={(e) => setDelegator(e.target.value)}
                disabled={creating || !isAdmin}
              >
                {DEMO_USERS.map((u) => (
                  <MenuItem key={u.username} value={u.username}>
                    {u.label} — {u.username}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <FormControl sx={{ minWidth: { xs: '100%', sm: 260 }, flexGrow: 1 }}>
              <InputLabel id="delegate-label">Delegate (acts for them)</InputLabel>
              <Select
                labelId="delegate-label"
                label="Delegate (acts for them)"
                value={delegate}
                onChange={(e) => setDelegate(e.target.value)}
                disabled={creating || !isAdmin}
              >
                {DEMO_USERS.map((u) => (
                  <MenuItem key={u.username} value={u.username}>
                    {u.label} — {u.username}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <FormControl sx={{ minWidth: { xs: '100%', sm: 200 } }}>
              <InputLabel id="delegation-type-label">Applies to</InputLabel>
              <Select
                labelId="delegation-type-label"
                label="Applies to"
                value={targetType ?? ''}
                onChange={(e) => setTargetType(e.target.value === '' ? null : e.target.value)}
                disabled={creating || !isAdmin}
              >
                {TYPE_OPTIONS.map((o) => (
                  <MenuItem key={o.label} value={o.value ?? ''}>
                    {o.label}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <TextField
              label="Expires"
              type="date"
              value={expiryDate}
              onChange={(e) => setExpiryDate(e.target.value)}
              disabled={creating || !isAdmin}
              slotProps={{ inputLabel: { shrink: true } }}
            />
            <Button variant="contained" onClick={create} disabled={creating || !isAdmin}>
              {creating ? 'Creating…' : 'Create delegation'}
            </Button>
          </Box>
        </CardContent>
      </Card>

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>All delegations</Typography>
        <Chip label={`${delegations.length} delegations`} color="primary" variant="outlined" />
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>Refresh</Button>
      </Box>

      {loading ? (
        <Skeleton variant="rounded" height={200} />
      ) : error ? (
        <Card>
          <CardContent>
            <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
            <Button variant="contained" onClick={load}>Retry</Button>
          </CardContent>
        </Card>
      ) : delegations.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          No delegations yet — create one above.
        </Typography>
      ) : (
        delegations.map((d) => {
          const expired = isExpired(d)
          const deactivating = deactivatingId === d.id
          return (
            <Card key={d.id} sx={{ mb: 1 }}>
              <CardContent>
                <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center' }}>
                  <Typography variant="subtitle1" sx={{ fontWeight: 600, flexGrow: 1 }}>
                    {d.delegator} → {d.delegate}
                  </Typography>
                  <Chip label={typeLabel(d.targetType)} size="small" variant="outlined" />
                  <Chip
                    label={expired ? 'Expired' : 'Active'}
                    size="small"
                    color={expired ? 'default' : 'success'}
                  />
                  <Typography variant="body2" color="text.secondary">
                    Expires {formatTimestamp(d.expiresAt)}
                  </Typography>
                  {d.active && !expired && (
                    <Button
                      variant="outlined"
                      color="error"
                      size="small"
                      onClick={() => deactivate(d.id)}
                      disabled={deactivating || !isAdmin}
                    >
                      {deactivating ? 'Deactivating…' : 'Deactivate'}
                    </Button>
                  )}
                </Box>
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
                  Created {formatTimestamp(d.createdAt)}
                </Typography>
              </CardContent>
            </Card>
          )
        })
      )}
    </Box>
  )
}
