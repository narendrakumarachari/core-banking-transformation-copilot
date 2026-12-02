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
import type { BankingAccount, BankingSummary, BankingTransaction, ReconciliationResult } from '../types'
import {
  applyInterest,
  getAccountTransactions,
  getAccounts,
  getBankingSummary,
  getReconciliation,
} from '../services/api'
import SearchBox from '../components/SearchBox'

function money(amount: number, currency: string): string {
  return `${currency} ${amount.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

function fmtNum(amount: number): string {
  return amount.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function formatTimestamp(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

export default function Accounts() {
  const [accounts, setAccounts] = useState<BankingAccount[]>([])
  const [summary, setSummary] = useState<BankingSummary | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  // search, interest action, transactions view,
  // reconciliation.
  const [search, setSearch] = useState('')
  const [interestAccountId, setInterestAccountId] = useState<number | null>(null)
  const [ratePct, setRatePct] = useState('3.25')
  const [days, setDays] = useState('30')
  const [interestBusy, setInterestBusy] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [txAccountId, setTxAccountId] = useState<number | null>(null)
  const [transactions, setTransactions] = useState<BankingTransaction[]>([])
  const [txLoading, setTxLoading] = useState(false)
  const [reconciliation, setReconciliation] = useState<ReconciliationResult | null>(null)
  const [reconBusy, setReconBusy] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [list, sum] = await Promise.all([getAccounts(), getBankingSummary()])
      setAccounts(list)
      setSummary(sum)
    } catch {
      setError('Could not load accounts. Check that the backend is running.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const query = search.trim().toLowerCase()
  const filtered = query
    ? accounts.filter((a) =>
        [a.accountNumber, a.customerName, a.type, a.status]
          .join(' ')
          .toLowerCase()
          .includes(query),
      )
    : accounts

  const applyInterestFor = useCallback(async () => {
    if (interestAccountId === null || interestBusy) return
    const rate = Number(ratePct)
    const dayCount = Number(days)
    if (!Number.isFinite(rate) || rate < 0 || !Number.isFinite(dayCount) || dayCount <= 0) {
      setActionError('Enter a valid annual rate and a number of days greater than 0.')
      return
    }
    setInterestBusy(true)
    setActionError(null)
    setNotice(null)
    try {
      const updated = await applyInterest(interestAccountId, { annualRatePct: rate, days: dayCount })
      setAccounts((prev) => prev.map((a) => (a.id === updated.id ? updated : a)))
      setNotice(`Interest applied to ${updated.accountNumber} — new balance ${money(updated.balance, updated.currency)}.`)
      setInterestAccountId(null)
    } catch {
      setActionError('Could not apply interest. Check that the backend is running and your role allows it.')
    } finally {
      setInterestBusy(false)
    }
  }, [interestAccountId, ratePct, days, interestBusy])

  const showTransactions = useCallback(async (accountId: number) => {
    setTxAccountId(accountId)
    setTxLoading(true)
    setActionError(null)
    try {
      setTransactions(await getAccountTransactions(accountId))
    } catch {
      setActionError('Could not load transactions for that account.')
      setTransactions([])
    } finally {
      setTxLoading(false)
    }
  }, [])

  const runReconciliation = useCallback(async () => {
    setReconBusy(true)
    setActionError(null)
    try {
      setReconciliation(await getReconciliation())
    } catch {
      setActionError('Could not run reconciliation. Check that the backend is running.')
    } finally {
      setReconBusy(false)
    }
  }, [])

  const txAccount = txAccountId !== null ? accounts.find((a) => a.id === txAccountId) : undefined
  // Reconciliation, live shape: accountsChecked /
  // discrepancyCount / totalDiscrepancy / note render generically below,
  // and discrepancies are OBJECT rows {accountId, accountNumber, balance,
  // transactionSum, difference} — rendered as a table, not String(d)
  // (which printed "[object Object]" for every row). A lone string
  // discrepancy (older shape) still renders as a bullet line.
  const reconExtras = reconciliation
    ? Object.entries(reconciliation).filter(
        ([key, value]) =>
          !['balanced', 'discrepancies'].includes(key) &&
          (typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean'),
      )
    : []
  const reconObjectRows = reconciliation
    ? (Array.isArray(reconciliation.discrepancies) ? reconciliation.discrepancies : []).filter(
        (d): d is { accountId: number; accountNumber: string; balance: number; transactionSum: number; difference: number } =>
          typeof d === 'object' && d !== null,
      )
    : []
  const reconStringRows = reconciliation
    ? (Array.isArray(reconciliation.discrepancies) ? reconciliation.discrepancies : []).filter(
        (d): d is string => typeof d === 'string',
      )
    : []

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Accounts</Typography>
        {summary && (
          <Chip
            label={`Total balances ${money(summary.totalActiveBalances, 'USD')}`}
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
            <SearchBox value={search} onChange={setSearch} label="Search accounts" placeholder="Account, customer, type…" />
            <Chip label={`${filtered.length} of ${accounts.length} accounts`} color="primary" variant="outlined" />
            <Button variant="outlined" onClick={runReconciliation} disabled={reconBusy}>
              {reconBusy ? 'Running…' : 'Run reconciliation'}
            </Button>
          </Box>
          {loading ? (
            <Skeleton variant="rounded" height={300} />
          ) : error ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
              <Button variant="contained" onClick={load}>Retry</Button>
            </>
          ) : accounts.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No accounts found.</Typography>
          ) : filtered.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              No accounts match the current search.
            </Typography>
          ) : (
            <TableContainer>
              <Table aria-label="Accounts">
                <TableHead>
                  <TableRow>
                    <TableCell>Account</TableCell>
                    <TableCell>Customer</TableCell>
                    <TableCell>Type</TableCell>
                    <TableCell align="right">Ledger balance</TableCell>
                    <TableCell align="right">Available balance</TableCell>
                    <TableCell>Status</TableCell>
                    <TableCell>Actions</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {filtered.map((a) => (
                    <TableRow key={a.id}>
                      <TableCell>{a.accountNumber}</TableCell>
                      <TableCell>{a.customerName}</TableCell>
                      <TableCell>{a.type.replaceAll('_', ' ')}</TableCell>
                      <TableCell align="right">{money(a.balance, a.currency)}</TableCell>
                      <TableCell align="right">
                        {typeof a.availableBalance === 'number'
                          ? money(a.availableBalance, a.currency)
                          : '—'}
                      </TableCell>
                      <TableCell>
                        <Chip label={a.status} size="small" color={a.status === 'ACTIVE' ? 'success' : 'default'} variant="outlined" />
                      </TableCell>
                      <TableCell>
                        <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap' }}>
                          <Button variant="outlined" size="small" onClick={() => showTransactions(a.id)}>
                            Transactions
                          </Button>
                          <Button
                            variant="outlined"
                            size="small"
                            onClick={() => {
                              setInterestAccountId(a.id)
                              setActionError(null)
                            }}
                          >
                            Interest
                          </Button>
                        </Box>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          )}
        </CardContent>
      </Card>

      {interestAccountId !== null && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Typography variant="subtitle1" gutterBottom>
              Apply interest — {accounts.find((a) => a.id === interestAccountId)?.accountNumber}
            </Typography>
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'flex-end' }}>
              <TextField
                label="Annual rate (%)"
                value={ratePct}
                onChange={(e) => setRatePct(e.target.value)}
                size="small"
                sx={{ width: 160 }}
                disabled={interestBusy}
              />
              <TextField
                label="Days"
                value={days}
                onChange={(e) => setDays(e.target.value)}
                size="small"
                sx={{ width: 120 }}
                disabled={interestBusy}
              />
              <Button variant="contained" onClick={applyInterestFor} disabled={interestBusy}>
                {interestBusy ? 'Applying…' : 'Apply interest'}
              </Button>
              <Button variant="text" onClick={() => setInterestAccountId(null)} disabled={interestBusy}>
                Cancel
              </Button>
            </Box>
          </CardContent>
        </Card>
      )}

      {txAccountId !== null && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Box sx={{ display: 'flex', gap: 1, alignItems: 'center', mb: 1 }}>
              <Typography variant="subtitle1" sx={{ flexGrow: 1 }}>
                Transactions — {txAccount?.accountNumber ?? txAccountId}
              </Typography>
              <Button variant="text" size="small" onClick={() => setTxAccountId(null)}>Close</Button>
            </Box>
            {txLoading ? (
              <Skeleton variant="rounded" height={200} />
            ) : transactions.length === 0 ? (
              <Typography variant="body2" color="text.secondary">No transactions for this account.</Typography>
            ) : (
              <TableContainer>
                <Table aria-label="Account transactions">
                  <TableHead>
                    <TableRow>
                      <TableCell>Reference</TableCell>
                      <TableCell>Type</TableCell>
                      <TableCell align="right">Amount</TableCell>
                      <TableCell>Debit account</TableCell>
                      <TableCell>Credit account</TableCell>
                      <TableCell>Description</TableCell>
                      <TableCell>Status</TableCell>
                      <TableCell>Date</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {transactions.map((t) => (
                      <TableRow key={t.id}>
                        <TableCell>{t.transactionRef}</TableCell>
                        <TableCell>{t.type}</TableCell>
                        <TableCell align="right">{money(t.amount, t.currency)}</TableCell>
                        <TableCell>{t.debitAccountNumber || '—'}</TableCell>
                        <TableCell>{t.creditAccountNumber || '—'}</TableCell>
                        <TableCell>{t.description}</TableCell>
                        <TableCell>{t.status}</TableCell>
                        <TableCell>{formatTimestamp(t.createdAt)}</TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </TableContainer>
            )}
          </CardContent>
        </Card>
      )}

      {reconciliation !== null && (
        <Card sx={{ mb: 2 }}>
          <CardContent>
            <Typography variant="subtitle1" gutterBottom>Reconciliation</Typography>
            {typeof reconciliation.balanced === 'boolean' && (
              <Chip
                label={reconciliation.balanced ? 'Balanced' : 'Out of balance'}
                color={reconciliation.balanced ? 'success' : 'error'}
                sx={{ mb: 1 }}
              />
            )}
            {reconExtras.length > 0 && (
              <TableContainer>
                <Table aria-label="Reconciliation details" size="small">
                  <TableBody>
                    {reconExtras.map(([key, value]) => (
                      <TableRow key={key}>
                        <TableCell>{key.replaceAll('_', ' ')}</TableCell>
                        <TableCell>{String(value)}</TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </TableContainer>
            )}
            {reconObjectRows.length > 0 && (
              <Box sx={{ mt: 2 }}>
                <Typography variant="subtitle2" gutterBottom>Discrepancies</Typography>
                <TableContainer>
                  <Table aria-label="Reconciliation discrepancies" size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Account</TableCell>
                        <TableCell align="right">Ledger balance</TableCell>
                        <TableCell align="right">Transaction sum</TableCell>
                        <TableCell align="right">Difference</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {reconObjectRows.map((d) => (
                        <TableRow key={d.accountId || d.accountNumber}>
                          <TableCell>{d.accountNumber}</TableCell>
                          <TableCell align="right">{fmtNum(d.balance)}</TableCell>
                          <TableCell align="right">{fmtNum(d.transactionSum)}</TableCell>
                          <TableCell align="right">{fmtNum(d.difference)}</TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>
              </Box>
            )}
            {reconStringRows.length > 0 && (
              <Box sx={{ mt: 2 }}>
                <Typography variant="subtitle2" gutterBottom>Discrepancies</Typography>
                {reconStringRows.map((d, i) => (
                  <Typography key={`disc-${i}`} variant="body2">• {d}</Typography>
                ))}
              </Box>
            )}
            {reconExtras.length === 0 && !Array.isArray(reconciliation.discrepancies) && typeof reconciliation.balanced !== 'boolean' && (
              <Typography variant="body2" color="text.secondary">
                Reconciliation returned no details.
              </Typography>
            )}
          </CardContent>
        </Card>
      )}
    </Box>
  )
}
