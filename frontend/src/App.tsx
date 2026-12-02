import { lazy, Suspense } from 'react'
import type { ReactNode } from 'react'
import { Navigate, Route, BrowserRouter, Routes, useLocation } from 'react-router-dom'
import { Box, CircularProgress, CssBaseline, ThemeProvider } from '@mui/material'
import { AuthProvider, useAuth } from './context/AuthContext'
import theme from './theme'
import Layout from './components/Layout'
import Login from './pages/Login'
import Join from './pages/Join'
import Copilot from './pages/Copilot'
import DataQuality from './pages/DataQuality'
import Regulatory from './pages/Regulatory'
import AiCenter from './pages/AiCenter'
import Dashboard from './pages/Dashboard'
import Applications from './pages/Applications'
import Customers from './pages/Customers'
import Accounts from './pages/Accounts'
import Loans from './pages/Loans'
import KnowledgeAssistant from './pages/KnowledgeAssistant'
import LegacyAnalysis from './pages/LegacyAnalysis'
import Recommendations from './pages/Recommendations'
import MigrationMappings from './pages/MigrationMappings'
import ApiPlans from './pages/ApiPlans'
import TestCases from './pages/TestCases'
import Risks from './pages/Risks'
import Readiness from './pages/Readiness'
import Approvals from './pages/Approvals'
import Delegations from './pages/Delegations'
import BusinessAnalysis from './pages/BusinessAnalysis'
import AuditHistory from './pages/AuditHistory'
import Administration from './pages/Administration'
import Placeholder from './pages/Placeholder'

// Lazy-loaded pages. Menu entries live in types.ts; every page is also
// reachable by its route.
const SchemaCompare = lazy(() => import('./pages/SchemaCompare'))
const CodeTemplates = lazy(() => import('./pages/CodeTemplates'))
const Validations = lazy(() => import('./pages/Validations'))

function ProtectedRoute({ children }: { children: ReactNode }) {
  const { isAuthenticated, ready } = useAuth()
  const location = useLocation()
  if (!ready) {
    return (
      <Box sx={{ display: 'flex', justifyContent: 'center', mt: 8 }}>
        <CircularProgress />
      </Box>
    )
  }
  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />
  }
  return <>{children}</>
}

export default function App() {
  return (
    <ThemeProvider theme={theme}>
      <CssBaseline />
      <AuthProvider>
        <BrowserRouter>
          <Suspense
            fallback={
              <Box sx={{ display: 'flex', justifyContent: 'center', mt: 8 }}>
                <CircularProgress />
              </Box>
            }
          >
          <Routes>
            <Route path="/login" element={<Login />} />
            <Route path="/join" element={<Join />} />
            <Route
              element={
                <ProtectedRoute>
                  <Layout />
                </ProtectedRoute>
              }
            >
              <Route path="/" element={<Navigate to="/dashboard" replace />} />
              <Route path="/dashboard" element={<Dashboard />} />
              <Route path="/copilot" element={<Copilot />} />
              <Route path="/data-quality" element={<DataQuality />} />
              <Route path="/regulatory" element={<Regulatory />} />
              <Route path="/ai-center" element={<AiCenter />} />
              <Route path="/applications" element={<Applications />} />
              <Route path="/customers" element={<Customers />} />
              <Route path="/accounts" element={<Accounts />} />
              <Route path="/loans" element={<Loans />} />
              <Route path="/knowledge" element={<KnowledgeAssistant />} />
              <Route path="/legacy" element={<LegacyAnalysis />} />
              <Route path="/recommendations" element={<Recommendations />} />
              <Route path="/agents" element={<Navigate to="/copilot" replace />} />
              <Route path="/migration" element={<MigrationMappings />} />
              <Route path="/apis" element={<ApiPlans />} />
              <Route path="/testing" element={<TestCases />} />
              <Route path="/risks" element={<Risks />} />
              <Route path="/readiness" element={<Readiness />} />
              <Route path="/approvals" element={<Approvals />} />
              <Route path="/delegations" element={<Delegations />} />
              <Route path="/business-analysis" element={<BusinessAnalysis />} />
              <Route path="/schemas" element={<SchemaCompare />} />
              <Route path="/code-templates" element={<CodeTemplates />} />
              <Route path="/validations" element={<Validations />} />
              <Route path="/documents" element={<Navigate to="/knowledge" replace />} />
              {/* real Audit + Admin pages replace the
                  Placeholder for these two modules. */}
              <Route path="/module/audit" element={<AuditHistory />} />
              <Route path="/module/admin" element={<Administration />} />
              <Route path="/module/:moduleId" element={<Placeholder />} />
            </Route>
            <Route path="*" element={<Navigate to="/dashboard" replace />} />
          </Routes>
          </Suspense>
        </BrowserRouter>
      </AuthProvider>
    </ThemeProvider>
  )
}
