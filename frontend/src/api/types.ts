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

export type WorkspaceRole = 'OWNER' | 'ADMIN' | 'MEMBER'

export interface Workspace {
  id: string
  name: string
  description: string | null
  createdBy: string
  role: WorkspaceRole
  createdAt: string
  updatedAt: string
}

export interface WorkspaceInput {
  name: string
  description: string
}

export type JiraTokenType = 'UNSCOPED' | 'SCOPED'
export interface JiraConnection {
  id: string | null
  workspaceId: string
  siteUrl: string | null
  cloudId: string | null
  status: 'CONNECTED' | 'DISCONNECTED' | 'REAUTH_REQUIRED'
  tokenType: JiraTokenType | null
  connectedBy: string | null
  lastVerifiedAt: string | null
  createdAt: string | null
  updatedAt: string | null
}
export interface JiraConnectInput {
  siteUrl: string
  email: string
  apiToken: string
  tokenType: JiraTokenType
}
export interface JiraSpace {
  id: string
  key: string
  name: string
  projectTypeKey: string | null
}
export interface JiraSpacePage {
  startAt: number
  maxResults: number
  total: number
  isLast: boolean
  values: JiraSpace[]
}
