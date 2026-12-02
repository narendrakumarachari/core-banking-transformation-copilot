import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import type { AuthUser } from '../types'
import { login as apiLogin } from '../services/api'
import { logoutSession, refreshSession } from '../services/authInterceptors'
import { getAccessToken, onTokenChange, setAccessToken } from '../services/session'

interface AuthContextValue {
  user: AuthUser | null
  token: string | null
  isAuthenticated: boolean
  /** False until the initial session restore (refresh cookie) has finished. */
  ready: boolean
  login: (username: string, password: string) => Promise<void>
  logout: () => void
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined)

/**
 * the access token is kept in memory only. On load, the session is
 * restored from the HttpOnly refresh cookie; on 401 the API clients refresh
 * transparently; logout revokes both tokens on the server.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [token, setToken] = useState<string | null>(() => getAccessToken())
  const [ready, setReady] = useState<boolean>(() => getAccessToken() !== null)

  useEffect(() => {
    const unsubscribe = onTokenChange((t) => {
      setToken(t)
      if (!t) setUser(null)
    })
    if (!getAccessToken()) {
      refreshSession()
        .then((s) => {
          if (s) setUser({ username: s.username, role: s.role as AuthUser['role'] })
        })
        .finally(() => setReady(true))
    }
    return () => {
      unsubscribe()
    }
  }, [])

  const login = useCallback(async (username: string, password: string) => {
    const response = await apiLogin({ username, password })
    setAccessToken(response.token)
    setUser({ username: response.username, role: response.role })
    setReady(true)
  }, [])

  const logout = useCallback(() => {
    void logoutSession()
    setUser(null)
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({ user, token, isAuthenticated: Boolean(token && user), ready, login, logout }),
    [user, token, ready, login, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
