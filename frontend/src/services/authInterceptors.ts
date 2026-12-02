import axios from 'axios'
import type { AxiosError, AxiosInstance, InternalAxiosRequestConfig } from 'axios'
import { getAccessToken, setAccessToken } from './session'

export interface RefreshedSession {
  token: string
  username: string
  role: string
}

const baseURL = (import.meta.env.VITE_API_URL as string | undefined) || '/api'

let refreshing: Promise<RefreshedSession | null> | null = null

/**
 * Exchanges the HttpOnly refresh cookie for a new access token.
 * Concurrent 401s share one refresh call. Resolves null when there is no
 * valid session (the user must sign in again).
 */
export function refreshSession(): Promise<RefreshedSession | null> {
  if (!refreshing) {
    refreshing = axios
      .post<RefreshedSession>(`${baseURL}/v1/auth/refresh`, null, { withCredentials: true, timeout: 10000 })
      .then((r) => {
        setAccessToken(r.data.token)
        return r.data
      })
      .catch(() => null)
      .finally(() => {
        refreshing = null
      })
  }
  return refreshing
}

/** Revokes the access token and the refresh cookie on the server, then clears memory. */
export async function logoutSession(): Promise<void> {
  const token = getAccessToken()
  setAccessToken(null)
  try {
    await axios.post(`${baseURL}/v1/auth/logout`, null, {
      withCredentials: true,
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      timeout: 5000,
    })
  } catch {
    // Logging out locally is enough if the server is unreachable.
  }
}

type RetriableConfig = InternalAxiosRequestConfig & { _retried?: boolean }

/** Adds the in-memory bearer token, and on a 401 refreshes once and retries the request. */
export function installAuth(instance: AxiosInstance): void {
  instance.interceptors.request.use((config) => {
    const token = getAccessToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  })
  instance.interceptors.response.use(
    (response) => response,
    async (error: AxiosError) => {
      const config = error.config as RetriableConfig | undefined
      const isAuthCall = config?.url?.includes('/v1/auth/')
      if (error.response?.status === 401 && config && !config._retried && !isAuthCall) {
        config._retried = true
        const session = await refreshSession()
        if (session) {
          config.headers.Authorization = `Bearer ${session.token}`
          return instance.request(config)
        }
        setAccessToken(null)
      }
      return Promise.reject(error)
    },
  )
}
