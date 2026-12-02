import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { BankingLoan, BankingSummary } from '../types'
import { getBankingSummary, getLoans, repayLoan } from '../services/api'
import SearchBox from '../components/SearchBox'

function money(amount: number): string {
  return `USD ${amount.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

export default function Loans() {
  const [loans, setLoans] = useState<BankingLoan[]>([])
  const [summary, setSummary] = useState<BankingSummary | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  // repayment action + client-side search.
  const [search, setSearch] = useState('')
  const [repayLoanId, setRepayLoanId] = useState<number | null>(null)
  const [repayAmount, setRepayAmount] = useState('')
  const [repayBusy, setRepayBusy] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [list, sum] = await Promise.all([getLoans(), getBankingSummary()])
      setLoans(list)
      setSummary(sum)
    } catch {
      setError('Could not load loans. Check that the backend is running.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const query = search.trim().toLowerCase()
  const filtered = query
    ? loans.filter((l) =>
        [l.loanNumber, l.customerName, l.type, l.status, l.repaymentStatus ?? '']
          .join(' ')
          .toLowerCase()
          .includes(query),
      )
    : loans

  const repay = useCallback(async () => {
    if (repayLoanId === null || repayBusy) return
    const amount = Number(repayAmount)
    if (!Number.isFinite(amount) || amount <= 0) {
      setActionError('Enter a repayment amount greater than 0.')
      return
    }
    setRepayBusy(true)
    setActionError(null)
    setNotice(null)
    try {
      const updated = await repayLoan(repayLoanId, amount)
      setLoans((prev) => prev.map((l) => (l.id === updated.id ? updated : l)))
      setNotice(`Repayment of ${money(amount)} recorded for ${updated.loanNumber} — outstanding ${money(updated.outstandingBalance)}.`)
      setRepayLoanId(null)
      setRepayAmount('')
    } catch {
      setActionError('Could not record the repayment. Check that the backend is running and your role allows it.')
    } finally {
      setRepayBusy(false)
    }
  }, [repayLoanId, repayAmount, repayBusy])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Loans</Typography>
        {summary && (
          <Chip
            label={`Outstanding ${money(summary.totalActiveLoanOutstanding)}`}
            color="primary"
            variant="outlined"
          />
        )}
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>Refresh</Button>
      </Box>

      {notice && (
        <Alert severity="success" sx={{ mb: 2 }} onClose={() => setNotice(null)}>
          {notice}
        </Alert>
      )}
      {actionError && (
        <Alert severity="error" sx={{ mb: 2 }} onClose={() => setActionError(null)}>
          {actionError}
        </Alert>
      )}

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', mb: 2, alignItems: 'center' }}>
            <SearchBox value={search} onChange={setSearch} label="Search loans" placeholder="Loan, customer, type…" />
            <Chip label={`${filtered.length} of ${loans.length} loans`} color="primary" variant="outlined" />
          </Box>
          {loading ? (
            <Skeleton variant="rounded" height={300} />
          ) : error ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
              <Button variant="contained" onClick={load}>Retry</Button>
            </>
          ) : loans.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No loans found.</Typography>
          ) : filtered.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              No loans match the current search.
            </Typography>
          ) : (
            <TableContainer>
              <Table aria-label="Loans">
                <TableHead>
                  <TableRow>
                    <TableCell>Loan</TableCell>
                    <TableCell>Customer</TableCell>
                    <TableCell>Type</TableCell>
                    <TableCell align="right">Principal</TableCell>
                    <TableCell align="right">Rate</TableCell>
                    <TableCell align="right">EMI</TableCell>
                    <TableCell align="right">Outstanding</TableCell>
                    <TableCell>Status</TableCell>
                    <TableCell>Repayment</TableCell>
                    <TableCell>Action</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {filtered.map((l) => (
                    <TableRow key={l.id}>
                      <TableCell>{l.loanNumber}</TableCell>
                      <TableCell>{l.customerName}</TableCell>
                      <TableCell>{l.type}</TableCell>
                      <TableCell align="right">{money(l.principalAmount)}</TableCell>
                      <TableCell align="right">{l.interestRateAnnualPct}%</TableCell>
                      <TableCell align="right">
                        {typeof l.emi === 'number' ? money(l.emi) : '—'}
                      </TableCell>
                      <TableCell align="right">{money(l.outstandingBalance)}</TableCell>
                      <TableCell>
                        <Chip label={l.status} size="small" color={l.status === 'ACTIVE' ? 'success' : 'default'} variant="outlined" />
                      </TableCell>
                      <TableCell>{(l.repaymentStatus || '—').replaceAll('_', ' ')}</TableCell>
                      <TableCell>
                        {repayLoanId === l.id ? (
                          <Box sx={{ display: 'flex', gap: 1, alignItems: 'center', flexWrap: 'wrap' }}>
                            <TextField
                              label="Amount (USD)"
                              value={repayAmount}
                              onChange={(e) => setRepayAmount(e.target.value)}
                              size="small"
                              sx={{ width: 140 }}
                              disabled={repayBusy}
                            />
                            <Button variant="contained" size="small" onClick={repay} disabled={repayBusy}>
                              {repayBusy ? 'Saving…' : 'Repay'}
                            </Button>
                            <Button variant="text" size="small" onClick={() => { setRepayLoanId(null); setRepayAmount('') }} disabled={repayBusy}>
                              Cancel
                            </Button>
                          </Box>
                        ) : (
                          <Button
                            variant="outlined"
                            size="small"
                            onClick={() => {
                              setRepayLoanId(l.id)
                              setRepayAmount('')
                              setActionError(null)
                            }}
                          >
                            Repay
                          </Button>
                        )}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          )}
        </CardContent>
      </Card>
    </Box>
  )
}
