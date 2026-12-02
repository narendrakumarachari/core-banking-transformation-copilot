/**
 * Session state. The access token lives ONLY in memory - never in
 * localStorage or sessionStorage - so an XSS payload cannot read it from
 * storage. A page reload restores the session through the HttpOnly refresh
 * cookie (POST /api/v1/auth/refresh), which JavaScript cannot read either.
 */
let accessToken: string | null = null
const listeners = new Set<(token: string | null) => void>()

export function getAccessToken(): string | null {
  return accessToken
}

export function setAccessToken(token: string | null): void {
  accessToken = token
  listeners.forEach((l) => l(token))
}

/** Subscribe to token changes (e.g. the 401 handler clearing the session). */
export function onTokenChange(listener: (token: string | null) => void): () => void {
  listeners.add(listener)
  return () => listeners.delete(listener)
}
