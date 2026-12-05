import { createContext } from 'react'
import type { AuthSession, LoginInput, User } from '../api/types'

export type AuthStatus = 'loading' | 'authenticated' | 'anonymous' | 'unavailable'

export interface AuthContextValue {
  status: AuthStatus
  session: AuthSession | null
  issue: string | null
  notice: string | null
  login: (input: LoginInput) => Promise<void>
  logout: () => Promise<void>
  retry: () => Promise<void>
  profile: () => Promise<User>
  authorized: <T>(operation: (accessToken: string) => Promise<T>) => Promise<T>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
