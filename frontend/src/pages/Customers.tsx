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
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import RefreshIcon from '@mui/icons-material/Refresh'
import type { BankingCustomer, BankingSummary } from '../types'
import { getBankingSummary, getCustomers, updateCustomerKyc } from '../services/api'
import SearchBox from '../components/SearchBox'

const KYC_STATUSES = ['NOT_STARTED', 'IN_PROGRESS', 'VERIFIED', 'FAILED']

function kycColor(status: string | null | undefined): 'success' | 'warning' | 'error' | 'default' {
  if (status === 'VERIFIED') return 'success'
  if (status === 'IN_PROGRESS') return 'warning'
  if (status === 'FAILED') return 'error'
  return 'default'
}

export default function Customers() {
  const [customers, setCustomers] = useState<BankingCustomer[]>([])
  const [summary, setSummary] = useState<BankingSummary | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  // KYC action + client-side search.
  const [search, setSearch] = useState('')
  const [kycCustomerId, setKycCustomerId] = useState<number | null>(null)
  const [kycStatus, setKycStatus] = useState('VERIFIED')
  const [kycBusy, setKycBusy] = useState(false)
  const [kycError, setKycError] = useState<string | null>(null)
  const [kycNotice, setKycNotice] = useState<string | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [list, sum] = await Promise.all([getCustomers(), getBankingSummary()])
      setCustomers(list)
      setSummary(sum)
    } catch {
      setError('Could not load customers. Check that the backend is running.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const query = search.trim().toLowerCase()
  const filtered = query
    ? customers.filter((c) =>
        [c.customerNumber, c.fullName, c.email, c.type, c.status, c.kycStatus ?? '']
          .join(' ')
          .toLowerCase()
          .includes(query),
      )
    : customers

  const applyKyc = useCallback(async () => {
    if (kycCustomerId === null || kycBusy) return
    setKycBusy(true)
    setKycError(null)
    setKycNotice(null)
    try {
      const updated = await updateCustomerKyc(kycCustomerId, kycStatus)
      setCustomers((prev) => prev.map((c) => (c.id === updated.id ? updated : c)))
      setKycNotice(`KYC status for ${updated.fullName} set to ${kycStatus.replaceAll('_', ' ')}.`)
      setKycCustomerId(null)
    } catch {
      setKycError('Could not update the KYC status. Check that the backend is running and your role allows it.')
    } finally {
      setKycBusy(false)
    }
  }, [kycCustomerId, kycStatus, kycBusy])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Customers</Typography>
        {summary && <Chip label={`${summary.totalCustomers} customers`} color="primary" variant="outlined" />}
        <Button variant="outlined" startIcon={<RefreshIcon />} onClick={load}>Refresh</Button>
      </Box>

      {kycNotice && (
        <Alert severity="success" sx={{ mb: 2 }} onClose={() => setKycNotice(null)}>
          {kycNotice}
        </Alert>
      )}
      {kycError && (
        <Alert severity="error" sx={{ mb: 2 }} onClose={() => setKycError(null)}>
          {kycError}
        </Alert>
      )}

      <Card>
        <CardContent>
          <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', mb: 2, alignItems: 'center' }}>
            <SearchBox value={search} onChange={setSearch} label="Search customers" placeholder="Name, number, email…" />
            <Chip label={`${filtered.length} of ${customers.length} customers`} color="primary" variant="outlined" />
          </Box>
          {loading ? (
            <Skeleton variant="rounded" height={300} />
          ) : error ? (
            <>
              <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>
              <Button variant="contained" onClick={load}>Retry</Button>
            </>
          ) : customers.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No customers found.</Typography>
          ) : filtered.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              No customers match the current search.
            </Typography>
          ) : (
            <TableContainer>
              <Table aria-label="Customers">
                <TableHead>
                  <TableRow>
                    <TableCell>Customer</TableCell>
                    <TableCell>Name</TableCell>
                    <TableCell>Email</TableCell>
                    <TableCell>Type</TableCell>
                    <TableCell>Status</TableCell>
                    <TableCell>KYC status</TableCell>
                    <TableCell>KYC action</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {filtered.map((c) => (
                    <TableRow key={c.id}>
                      <TableCell>{c.customerNumber}</TableCell>
                      <TableCell>{c.fullName}</TableCell>
                      <TableCell>{c.email}</TableCell>
                      <TableCell>{c.type}</TableCell>
                      <TableCell>
                        <Chip label={c.status} size="small" color={c.status === 'ACTIVE' ? 'success' : 'default'} variant="outlined" />
                      </TableCell>
                      <TableCell>
                        <Chip label={(c.kycStatus || '—').replaceAll('_', ' ')} size="small" color={kycColor(c.kycStatus)} variant="outlined" />
                      </TableCell>
                      <TableCell>
                        {kycCustomerId === c.id ? (
                          <Box sx={{ display: 'flex', gap: 1, alignItems: 'center', flexWrap: 'wrap' }}>
                            <FormControl size="small" sx={{ minWidth: 140 }}>
                              <InputLabel id={`kyc-${c.id}-label`}>KYC status</InputLabel>
                              <Select
                                labelId={`kyc-${c.id}-label`}
                                label="KYC status"
                                value={kycStatus}
                                onChange={(e) => setKycStatus(e.target.value)}
                                disabled={kycBusy}
                              >
                                {KYC_STATUSES.map((status) => (
                                  <MenuItem key={status} value={status}>{status.replaceAll('_', ' ')}</MenuItem>
                                ))}
                              </Select>
                            </FormControl>
                            <Button variant="contained" size="small" onClick={applyKyc} disabled={kycBusy}>
                              {kycBusy ? 'Saving…' : 'Save'}
                            </Button>
                            <Button variant="text" size="small" onClick={() => setKycCustomerId(null)} disabled={kycBusy}>
                              Cancel
                            </Button>
                          </Box>
                        ) : (
                          <Button
                            variant="outlined"
                            size="small"
                            onClick={() => {
                              setKycCustomerId(c.id)
                              setKycStatus(c.kycStatus && KYC_STATUSES.includes(c.kycStatus) ? c.kycStatus : 'VERIFIED')
                              setKycError(null)
                            }}
                          >
                            Set KYC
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
