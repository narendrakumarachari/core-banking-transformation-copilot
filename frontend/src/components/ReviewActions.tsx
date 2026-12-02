import { Box, Button, Chip, TextField } from '@mui/material'

/**
 * Approve / Reject controls for a reviewable item (migration mapping,
 * API plan, test case). Mirrors the Recommendations page:
 * Reject opens an inline reason field; Confirm reject requires a reason.
 * Renders nothing once the item has been decided.
 *
 * multi-approver workflow: when the backend reports how many
 * approvals have been recorded out of how many are required, a progress
 * chip is shown next to the buttons so a partially-approved item does not
 * look unreviewed.
 *
 * `reviewableStatuses`: migration mappings are also
 * reviewable from AI_SUGGESTED, not just PENDING. Defaults to PENDING
 * only, so the other pages are unchanged.
 */
export default function ReviewActions({
  status,
  acting,
  rejecting,
  rejectReason,
  approvalsReceived,
  approvalsRequired,
  onApprove,
  onStartReject,
  onCancelReject,
  onRejectReasonChange,
  onConfirmReject,
  reviewableStatuses = ['PENDING'],
}: {
  status: string
  acting: boolean
  rejecting: boolean
  rejectReason: string
  approvalsReceived?: number
  approvalsRequired?: number
  onApprove: () => void
  onStartReject: () => void
  onCancelReject: () => void
  onRejectReasonChange: (value: string) => void
  onConfirmReject: () => void
  reviewableStatuses?: string[]
}) {
  if (!reviewableStatuses.includes(status)) return null

  const showProgress =
    typeof approvalsReceived === 'number' &&
    typeof approvalsRequired === 'number' &&
    approvalsRequired > 0
  const progressChip = showProgress ? (
    <Chip
      label={`${approvalsReceived} of ${approvalsRequired} approvals`}
      size="small"
      color="info"
      variant="outlined"
    />
  ) : null

  if (rejecting) {
    return (
      <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'flex-end', mt: 2 }}>
        <TextField
          label="Reason for rejection"
          value={rejectReason}
          onChange={(e) => onRejectReasonChange(e.target.value)}
          sx={{ flexGrow: 1, minWidth: { xs: '100%', sm: 240 } }}
          disabled={acting}
        />
        <Button
          variant="contained"
          color="error"
          onClick={onConfirmReject}
          disabled={acting || !rejectReason.trim()}
        >
          {acting ? 'Rejecting…' : 'Confirm reject'}
        </Button>
        <Button variant="text" onClick={onCancelReject} disabled={acting}>
          Cancel
        </Button>
        {progressChip}
      </Box>
    )
  }

  return (
    <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mt: 2, alignItems: 'center' }}>
      <Button variant="contained" color="success" onClick={onApprove} disabled={acting}>
        {acting ? 'Approving…' : 'Approve'}
      </Button>
      <Button variant="outlined" color="error" onClick={onStartReject} disabled={acting}>
        Reject
      </Button>
      {progressChip}
    </Box>
  )
}
