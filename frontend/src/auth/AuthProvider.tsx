import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { ApiError, authApi, errorMessage } from '../api/client'
import type { AuthSession, LoginInput } from '../api/types'
import { AuthContext } from './context'
import type { AuthStatus } from './context'

interface State {
  status: AuthStatus
  session: AuthSession | null
  issue: string | null
}

async function restoreState(): Promise<State> {
  try {
    const session = await authApi.refresh()
    return { status: 'authenticated', session, issue: null }
  } catch (error) {
    const anonymous = error instanceof ApiError && [401, 403, 409].includes(error.status)
    return {
      status: anonymous ? 'anonymous' : 'unavailable',
      session: null,
      issue: anonymous ? null : errorMessage(error),
    }
  }
}
export function AuthProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<State>({ status: 'loading', session: null, issue: null })
  const epoch = useRef(0)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    const generation = epoch.current
    void restoreState().then(next => {
      if (active && generation === epoch.current) setState(next)
    })
    return () => { active = false }
  }, [])

  const login = useCallback(async (input: LoginInput) => {
    setNotice(null)
    const generation = ++epoch.current
    const session = await authApi.login(input)
    if (generation === epoch.current) {
      setState({ status: 'authenticated', session, issue: null })
    }
  }, [])

  const logout = useCallback(async () => {
    ++epoch.current
    try {
      await authApi.logout()
      setNotice("Bạn đã đăng xuất.")
    } catch (error) {
      setNotice("Đã xóa phiên trên trình duyệt. Máy chủ chưa xác nhận kết thúc phiên từ xa; vui lòng thử lại sau.")
      throw error
    } finally {
      setState({ status: 'anonymous', session: null, issue: null })
    }
  }, [])

  const retry = useCallback(async () => {
    setState({ status: 'loading', session: null, issue: null })
    const generation = epoch.current
    const next = await restoreState()
    if (generation === epoch.current) setState(next)
  }, [])

  const authorized = useCallback(async <T,>(operation: (accessToken: string) => Promise<T>): Promise<T> => {
    if (!state.session) throw new ApiError(401, 'Vui lòng đăng nhập để tiếp tục.')
    const generation = epoch.current
    try {
      const result = await operation(state.session.accessToken)
      if (generation !== epoch.current) throw new ApiError(401, 'Phiên đăng nhập đã thay đổi.')
      return result
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 401) throw error
      if (generation !== epoch.current) throw error
      let session: AuthSession
      try {
        session = await authApi.refresh()
        if (generation !== epoch.current) throw new ApiError(401, 'Phiên đăng nhập đã thay đổi.')
        setState({ status: 'authenticated', session, issue: null })
      } catch (refreshError) {
        if (generation === epoch.current && refreshError instanceof ApiError
          && [401, 403, 409].includes(refreshError.status)) {
          setState({ status: 'anonymous', session: null, issue: null })
        }
        throw refreshError
      }
      const result = await operation(session.accessToken)
      if (generation !== epoch.current) throw new ApiError(401, 'Phiên đăng nhập đã thay đổi.')
      return result
    }
  }, [state.session])

  const profile = useCallback(() => authorized(authApi.profile), [authorized])

  const value = useMemo(() => ({
    ...state, notice, login, logout, retry, profile, authorized,
  }), [state, notice, login, logout, retry, profile, authorized])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
