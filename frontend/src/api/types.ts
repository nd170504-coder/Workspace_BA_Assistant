export interface User {
  id: string
  supabaseUserId: string
  email: string
  displayName: string
  avatarUrl: string | null
  status: 'ACTIVE' | 'SUSPENDED'
  createdAt: string | null
  updatedAt: string | null
}

export interface AuthSession {
  accessToken: string
  tokenType: string
  expiresIn: number
  user: User
}

export interface LoginInput {
  email: string
  password: string
}

export interface RegisterInput extends LoginInput {
  displayName: string
}

export interface RegistrationResult {
  message: string
  emailConfirmationRequired: boolean
}
