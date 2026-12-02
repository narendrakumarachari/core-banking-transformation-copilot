import { useEffect, useState } from 'react'
import {
  Alert,
  Box,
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
  Typography,
} from '@mui/material'
import type { SystemInfo } from '../types'
import { getSystemInfo } from '../services/api'
import ProviderChip from '../components/ProviderChip'

/**
 * Demo users seeded by the backend (DemoDataSeeder — the same eight
 * accounts shown on the login page's demo shortcuts). Labelled demo data:
 * these are the local demo accounts, not a live directory listing — there
 * is no user-management endpoint in the backend.
 */
const DEMO_USERS: { username: string; role: string }[] = [
  { username: 'admin@abcbank.demo', role: 'ADMINISTRATOR' },
  { username: 'analyst@abcbank.demo', role: 'BUSINESS_ANALYST' },
  { username: 'architect@abcbank.demo', role: 'SOLUTION_ARCHITECT' },
  { username: 'developer@abcbank.demo', role: 'DEVELOPER' },
  { username: 'data@abcbank.demo', role: 'DATA_ENGINEER' },
  { username: 'qa@abcbank.demo', role: 'QA_ENGINEER' },
  { username: 'pm@abcbank.demo', role: 'PROJECT_MANAGER' },
  { username: 'compliance@abcbank.demo', role: 'COMPLIANCE_OFFICER' },
]

/**
 * Role matrix, transcribed from the backend's SecurityConfig: which roles
 * may do what. This is documentation of the live server rules, not a
 * second copy of the enforcement — the backend still decides.
 */
const ROLE_MATRIX: { capability: string; roles: string }[] = [
  { capability: 'Approve / reject recommendations, mappings, API plans, test cases', roles: 'ADMINISTRATOR, SOLUTION_ARCHITECT, PROJECT_MANAGER' },
  { capability: 'View audit history', roles: 'ADMINISTRATOR, COMPLIANCE_OFFICER' },
  { capability: 'Create / delete approval delegations', roles: 'ADMINISTRATOR' },
  { capability: 'Admin endpoints (/api/v1/admin/**)', roles: 'ADMINISTRATOR' },
  { capability: 'Run agents, view inventory, banking and assessments', roles: 'Any authenticated role' },
  { capability: 'Sign in (/api/v1/auth/**)', roles: 'Public' },
]

/**
 * Administration — replaces the Placeholder at
 * /module/admin. Live system info (provider/model/version from
 * GET /api/v1/system/info), the seeded demo users + roles table, and the
 * role matrix.
 */
export default function Administration() {
  const [systemInfo, setSystemInfo] = useState<SystemInfo | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    getSystemInfo()
      .then((info) => {
        if (!cancelled) setSystemInfo(info)
      })
      .catch(() => {
        if (!cancelled) setError('Could not load system information. Check that the backend is running.')
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [])

  return (
    <Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mb: 2 }}>
        <Typography variant="h4" sx={{ flexGrow: 1 }}>Users and roles</Typography>
        <ProviderChip />
      </Box>

      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        Runtime system information, the demo users seeded for local use, and
        the role matrix enforced by the backend.
      </Typography>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>System information</Typography>
          {loading ? (
            <Skeleton variant="rounded" height={80} />
          ) : error ? (
            <Alert severity="error">{error}</Alert>
          ) : systemInfo ? (
            <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap' }}>
              <Chip label={`Provider: ${systemInfo.provider}`} color="primary" variant="outlined" />
              <Chip label={`Model: ${systemInfo.model || '—'}`} variant="outlined" />
              <Chip label={`Version: ${systemInfo.version || '—'}`} variant="outlined" />
            </Box>
          ) : (
            <Typography variant="body2" color="text.secondary">
              System information is not available from this backend.
            </Typography>
          )}
        </CardContent>
      </Card>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Demo users and roles</Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
            Demo accounts seeded by the backend for local use. There is no
            user-management endpoint — users are managed by the backend
            seeder, not from this page.
          </Typography>
          <TableContainer>
            <Table aria-label="Demo users and roles">
              <TableHead>
                <TableRow>
                  <TableCell>Username</TableCell>
                  <TableCell>Role</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {DEMO_USERS.map((user) => (
                  <TableRow key={user.username}>
                    <TableCell>{user.username}</TableCell>
                    <TableCell>
                      <Chip label={user.role.replaceAll('_', ' ')} size="small" variant="outlined" />
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
        </CardContent>
      </Card>

      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Typography variant="subtitle1" gutterBottom>Role matrix</Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
            As enforced by the backend&apos;s security configuration.
          </Typography>
          <TableContainer>
            <Table aria-label="Role matrix">
              <TableHead>
                <TableRow>
                  <TableCell>Capability</TableCell>
                  <TableCell>Roles allowed</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {ROLE_MATRIX.map((row) => (
                  <TableRow key={row.capability}>
                    <TableCell>{row.capability}</TableCell>
                    <TableCell>{row.roles}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
        </CardContent>
      </Card>
    </Box>
  )
}
