import { decideRequirement } from '../services/api.ai'
import { useCallback, useEffect, useState } from 'react'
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
  Divider,
  Skeleton,
  TextField,
  Typography,
} from '@mui/material'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { ApprovalDecision, ApprovalQueueItem } from '../types'
import {
  actionErrorMessage,
  approvalProgressNotice,
  approveApiPlan,
  approveMigrationMapping,
  approveRecommendation,
  approveTestCase,
  getApprovalDecisions,
  listEscalatedApprovals,
  listPendingApprovals,
  rejectApiPlan,
  rejectMigrationMapping,
  rejectRecommendation,
  rejectTestCase,
} from '../services/api'

const TYPE_LABELS: Record<string, string> = {
  RECOMMENDATION: 'Recommendation',
  MIGRATION_MAPPING: 'Field mapping',
  API_PLAN: 'API plan',
  TEST_CASE: 'Test case',
  REQUIREMENT_ANALYSIS: 'Requirement impact analysis',
}

const TYPE_FILTERS: { key: string; label: string }[] = [
  { key: 'ALL', label: 'All' },
  { key: 'RECOMMENDATION', label: 'Recommendations' },
  { key: 'MIGRATION_MAPPING', label: 'Mappings' },
  { key: 'API_PLAN', label: 'API Plans' },
  { key: 'TEST_CASE', label: 'Test Cases' },
  { key: 'REQUIREMENT_ANALYSIS', label: 'Requirement Analyses' },
]

function typeLabel(targetType: string): string {
  return TYPE_LABELS[targetType] ?? targetType.replaceAll('_', ' ')
}

function itemKey(item: ApprovalQueueItem): string {
  return `${item.targetType}:${item.targetId}`
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

async function approveItem(item: ApprovalQueueItem) {
  switch (item.targetType) {
    case 'RECOMMENDATION':
      return approveRecommendation(item.targetId)
    case 'MIGRATION_MAPPING':
      return approveMigrationMapping(item.targetId)
    case 'API_PLAN':
      return approveApiPlan(item.targetId)
    case 'TEST_CASE':
      return approveTestCase(item.targetId)
    case 'REQUIREMENT_ANALYSIS':
      return decideRequirement(item.targetId, 'approved').then((o) => ({ status: o.finalStatus, approvalsReceived: o.approvalsReceived, approvalsRequired: o.approvalsRequired }))
    default:
      throw new Error(`Unknown approval target type: ${item.targetType}`)
  }
}

async function rejectItem(item: ApprovalQueueItem, reason: string) {
  switch (item.targetType) {
    case 'RECOMMENDATION':
      return rejectRecommendation(item.targetId, reason)
    case 'MIGRATION_MAPPING':
      return rejectMigrationMapping(item.targetId, reason)
    case 'API_PLAN':
      return rejectApiPlan(item.targetId, reason)
    case 'TEST_CASE':
      return rejectTestCase(item.targetId, reason)
    case 'REQUIREMENT_ANALYSIS':
      return decideRequirement(item.targetId, 'rejected', reason).then((o) => ({ status: o.finalStatus, approvalsReceived: o.approvalsReceived, approvalsRequired: o.approvalsRequired }))
    default:
      throw new Error(`Unknown approval target type: ${item.targetType}`)
  }
}

export default function Approvals() {
  const [pending, setPending] = useState<ApprovalQueueItem[]>([])
  const [escalated, setEscalated] = useState<ApprovalQueueItem[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [typeFilter, setTypeFilter] = useState('ALL')

  const [actingKey, setActingKey] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [actionNotice, setActionNotice] = useState<string | null>(null)
  const [rejectingKey, setRejectingKey] = useState<string | null>(null)
  const [rejectReason, setRejectReason] = useState('')

  const [expandedDecisions, setExpandedDecisions] = useState<Record<string, boolean>>({})
  const [decisions, setDecisions] = useState<Record<string, ApprovalDecision[]>>({})
  const [decisionsLoading, setDecisionsLoading] = useState<Record<string, boolean>>({})

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [pendingItems, escalatedItems] = await Promise.all([
        listPendingApprovals(),
        listEscalatedApprovals(),
      ])
      setPending(pendingItems)
      setEscalated(escalatedItems)
    } catch {
      setError('Could not load the approval queue. Check that the backend is running.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const approve = useCallback(
    async (item: ApprovalQueueItem) => {
      const key = itemKey(item)
      setActingKey(key)
      setActionError(null)
      setActionNotice(null)
      try {
        const updated = await approveItem(item)
        await load()
        setActionNotice(
          approvalProgressNotice(updated) ??
            `${typeLabel(item.targetType)} for ${item.applicationName} approved.`,
        )
      } catch (err) {
        setActionError(actionErrorMessage(err, typeLabel(item.targetType).toLowerCase()))
      } finally {
        setActingKey(null)
      }
    },
    [load],
  )

  const reject = useCallback(
    async (item: ApprovalQueueItem) => {
      const reason = rejectReason.trim()
      if (!reason) {
        setActionError(`Please give a short reason for rejecting this ${typeLabel(item.targetType).toLowerCase()}.`)
        return
      }
      const key = itemKey(item)
      setActingKey(key)
      setActionError(null)
      setActionNotice(null)
      try {
        await rejectItem(item, reason)
        await load()
        setRejectingKey(null)
        setRejectReason('')
        setActionNotice(`${typeLabel(item.targetType)} for ${item.applicationName} rejected.`)
      } catch (err) {
        setActionError(actionErrorMessage(err, typeLabel(item.targetType).toLowerCase()))
      } finally {
        setActingKey(null)
      }
    },
    [rejectReason, load],
  )

  const toggleDecisions = useCallback(
    async (item: ApprovalQueueItem) => {
      const key = itemKey(item)
      const open = !expandedDecisions[key]
      setExpandedDecisions((prev) => ({ ...prev, [key]: open }))
      if (open && !decisions[key]) {
        setDecisionsLoading((prev) => ({ ...prev, [key]: true }))
        try {
          const list = await getApprovalDecisions(item.targetType, item.targetId)
          setDecisions((prev) => ({ ...prev, [key]: list }))
        } catch {
          setDecisions((prev) => ({ ...prev, [key]: [] }))
        } finally {
          setDecisionsLoading((prev) => ({ ...prev, [key]: false }))
        }
      }
    },
    [decisions, expandedDecisions],
  )

  // Escalated items are shown in "Needs attention" above; the pending list
  // below shows the rest so no item appears twice.
  const escalatedKeys = new Set(escalated.map(itemKey))
  const otherPending = pending.filter((item) => !escalatedKeys.has(itemKey(item)))
  const filteredPending =
    typeFilter === 'ALL'
      ? otherPending
      : otherPending.filter((item) => item.targetType === typeFilter)

  const renderItem = (item: ApprovalQueueItem, showAge: boolean) => {
    const key = itemKey(item)
    const isActing = actingKey === key
    const isRejecting = rejectingKey === key
    const itemDecisions = decisions[key] ?? []
    const decisionsOpen = Boolean(expandedDecisions[key])
    return (
      <Accordion key={key} sx={{ mb: 1 }}>
        <AccordionSummary expandIcon={<ExpandMoreIcon />}>
          <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', width: '100%' }}>
            <Typography variant="subtitle1" sx={{ fontWeight: 600, flexGrow: 1 }}>
              {item.applicationName}
            </Typography>
            <Chip label={typeLabel(item.targetType)} size="small" color="primary" variant="outlined" />
            <Chip
              label={`${item.approvalsReceived} of ${item.approvalsRequired} approvals`}
              size="small"
              color="info"
              variant="outlined"
            />
            {showAge && typeof item.ageDays === 'number' && (
              <Chip label={`${item.ageDays} days old`} size="small" color="error" />
            )}
            <Chip label={item.status} size="small" color="warning" />
          </Box>
        </AccordionSummary>
        <AccordionDetails>
          <Typography variant="subtitle1" sx={{ fontWeight: 600 }}>
            {item.title || 'Awaiting review'}
          </Typography>
          {/* The live backend sends no summary field — the title above is
              the description. The old code rendered item.summary here, so
              every item showed "—". A summary renders only if one arrives. */}
          {item.summary && (
            <Typography variant="body1" sx={{ whiteSpace: 'pre-wrap' }}>
              {item.summary}
            </Typography>
          )}

          <Typography variant="caption" color="text.secondary" sx={{ mt: 2, display: 'block' }}>
            Created {formatTimestamp(item.createdAt)}
            {item.decidedBy.length > 0 ? ` · Approved so far by ${item.decidedBy.join(', ')}` : ' · No approvals yet'}
          </Typography>

          <Divider sx={{ my: 2 }} />
          <Button
            variant="text"
            size="small"
            onClick={() => toggleDecisions(item)}
            endIcon={<ExpandMoreIcon />}
          >
            {decisionsOpen ? 'Hide decision history' : 'Show decision history'}
          </Button>
          {decisionsOpen &&
            (decisionsLoading[key] ? (
              <Skeleton variant="rounded" height={60} sx={{ mt: 1 }} />
            ) : itemDecisions.length === 0 ? (
              <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
                No decisions recorded yet.
              </Typography>
            ) : (
              <Box sx={{ mt: 1 }}>
                {itemDecisions.map((d) => (
                  <Typography key={d.id} variant="body2" sx={{ mb: 0.5 }}>
                    <strong>{d.decision}</strong> by {d.decidedBy} · {formatTimestamp(d.decidedAt)}
                    {d.reason ? ` · Reason: ${d.reason}` : ''}
                  </Typography>
                ))}
              </Box>
            ))}

          {isRejecting ? (
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'flex-end', mt: 2 }}>
              <TextField
                label="Reason for rejection"
                value={rejectReason}
                onChange={(e) => setRejectReason(e.target.value)}
                sx={{ flexGrow: 1, minWidth: { xs: '100%', sm: 240 } }}
                disabled={isActing}
              />
              <Button
                variant="contained"
                color="error"
                onClick={() => reject(item)}
                disabled={isActing || !rejectReason.trim()}
              >
                {isActing ? 'Rejecting…' : 'Confirm reject'}
              </Button>
              <Button
                variant="text"
                onClick={() => {
                  setRejectingKey(null)
                  setRejectReason('')
                }}
                disabled={isActing}
              >
                Cancel
              </Button>
            </Box>
          ) : (
            <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mt: 2 }}>
              <Button variant="contained" color="success" onClick={() => approve(item)} disabled={isActing}>
                {isActing ? 'Approving…' : 'Approve'}
              </Button>
              <Button
                variant="outlined"
                color="error"
                onClick={() => {
                  setRejectingKey(key)
                  setRejectReason('')
                  setActionError(null)
                }}
                disabled={isActing}
              >
                Reject
              </Button>
            </Box>
          )}
        </AccordionDetails>
      </Accordion>
    )
  }

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Approvals</Typography>
        <Chip label="Human approval required" color="warning" variant="outlined" />
        <Chip label="Multi-approver" color="info" variant="outlined" />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        One queue for every item waiting on a human decision — recommendations, field mappings,
        API plans and test cases. An item stays PENDING until the required number of distinct
        approvers have approved it; a rejection closes it immediately. Items pending longer than
        7 days are escalated to the top.
      </Typography>

      {actionNotice && (
        <Alert severity="success" sx={{ mb: 2 }} onClose={() => setActionNotice(null)}>
          {actionNotice}
        </Alert>
      )}
      {actionError && (
        <Alert severity="error" sx={{ mb: 2 }} onClose={() => setActionError(null)}>
          {actionError}
        </Alert>
      )}

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>Approval queue</Typography>
        <Chip label={`${pending.length} pending`} color="primary" variant="outlined" />
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>Refresh</Button>
      </Box>

      {loading ? (
        <Skeleton variant="rounded" height={300} />
      ) : error ? (
        <Card>
          <CardContent>
            <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
            <Button variant="contained" onClick={load}>Retry</Button>
          </CardContent>
        </Card>
      ) : (
        <>
          <Typography variant="h6" gutterBottom>Needs attention</Typography>
          {escalated.length === 0 ? (
            <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
              Nothing escalated — no item has been pending longer than 7 days.
            </Typography>
          ) : (
            <Box sx={{ mb: 3 }}>{escalated.map((item) => renderItem(item, true))}</Box>
          )}

          <Typography variant="h6" gutterBottom>Pending items</Typography>
          <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mb: 2 }}>
            {TYPE_FILTERS.map((f) => (
              <Chip
                key={f.key}
                label={f.label}
                color={typeFilter === f.key ? 'primary' : 'default'}
                onClick={() => setTypeFilter(f.key)}
              />
            ))}
          </Box>
          {filteredPending.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              {pending.length === 0
                ? 'Nothing waiting — the approval queue is clear.'
                : 'No pending items match this filter.'}
            </Typography>
          ) : (
            filteredPending.map((item) => renderItem(item, false))
          )}
        </>
      )}
    </Box>
  )
}
