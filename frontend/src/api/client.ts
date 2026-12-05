import type { AuthSession, LoginInput, RegisterInput, RegistrationResult, User, Workspace, WorkspaceInput, JiraConnection, JiraConnectInput, JiraSpacePage, JiraProject, JiraSyncResponse, JiraIssuePage } from './types'

const API_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/+$/, '')

const errorMessages: Record<string, string> = {
  INVALID_CREDENTIALS: 'Email hoặc mật khẩu chưa đúng.',
  EMAIL_NOT_CONFIRMED: 'Bạn cần xác nhận email trước khi đăng nhập. Hãy kiểm tra hộp thư.',
  SESSION_REQUIRED: 'Vui lòng đăng nhập để tiếp tục.',
  SESSION_EXPIRED: 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
  AUTH_RATE_LIMITED: 'Bạn đã thử quá nhiều lần. Hãy chờ một lát rồi thử lại.',
  AUTH_NOT_CONFIGURED: 'Dịch vụ đăng nhập chưa được cấu hình. Vui lòng liên hệ người quản trị.',
  AUTH_UNAVAILABLE: 'Dịch vụ đăng nhập đang tạm gián đoạn. Vui lòng thử lại sau.',
  AUTH_INVALID_RESPONSE: 'Chưa nhận được phản hồi hợp lệ từ dịch vụ đăng nhập.',
  AUTH_INVALID_TOKEN: 'Không thể xác nhận phiên đăng nhập. Vui lòng thử lại.',
  REGISTRATION_FAILED: 'Chưa thể đăng ký. Hãy kiểm tra thông tin và thử lại.',
  JIRA_INVALID_SITE_URL: 'Nhập địa chỉ gốc dạng https://ten-team.atlassian.net, không kèm đường dẫn.',
  JIRA_AUTH_FAILED: 'Jira từ chối thông tin kết nối. Kiểm tra email, token, hạn sử dụng và loại token đã chọn.',
  JIRA_ACCOUNT_INACTIVE: 'Tài khoản Atlassian này đã bị ngừng hoạt động. Hãy kết nối bằng tài khoản khác.',
  JIRA_ACCESS_DENIED: 'Tài khoản Jira hoặc token chưa có đủ quyền. Hãy kiểm tra quyền truy cập và scopes của token.',
  JIRA_SITE_NOT_FOUND: 'Không tìm thấy site Jira. Kiểm tra địa chỉ và loại token.',
  JIRA_SITE_CONFLICT: 'Workspace này đã gắn với một site Jira khác. Hãy dùng lại site đã kết nối hoặc tạo Workspace mới.',
  JIRA_NOT_CONNECTED: 'Kết nối lại Jira để xem danh sách Space.',
  JIRA_RATE_LIMITED: 'Jira đang giới hạn số yêu cầu. Hãy chờ một lát rồi thử lại.',
  JIRA_UNAVAILABLE: 'Chưa thể kết nối đến Jira. Vui lòng thử lại sau.',
  JIRA_INVALID_RESPONSE: 'Phản hồi từ Jira chưa hợp lệ. Vui lòng thử lại sau.',
  JIRA_REDIRECT_REJECTED: 'Địa chỉ Jira chuyển hướng ngoài dự kiến. Hãy kiểm tra lại site URL.',
  JIRA_NOT_CONFIGURED: 'Chức năng Jira chưa được cấu hình trên máy chủ. Vui lòng liên hệ người quản trị.',
  JIRA_CREDENTIALS_UNAVAILABLE: 'Máy chủ không đọc được thông tin Jira đã lưu. Hãy kết nối lại hoặc liên hệ người quản trị.',
  JIRA_NO_PROJECTS_SELECTED: 'Hãy lưu ít nhất một Space được chọn trước khi đồng bộ.',
  JIRA_PROJECT_UNAVAILABLE: 'Một Space đã chọn không còn tồn tại hoặc tài khoản Jira không có quyền xem.',
  JIRA_INVALID_PROJECT_ID: 'Space được chọn chưa hợp lệ. Hãy tải lại danh sách từ Jira.',
  JIRA_QUERY_FAILED: 'Jira từ chối truy vấn đồng bộ. Hãy kiểm tra quyền truy cập Space và thử lại.',
  JIRA_SYNC_TIMEOUT: 'Đã hết thời gian đồng bộ. Dữ liệu cũ của Space chưa hoàn tất được giữ lại; hãy thử lại.',
  JIRA_SYNC_LIMIT: 'Space vượt giới hạn đồng bộ hiện tại. Dữ liệu cũ được giữ lại; hãy liên hệ người quản trị.',
}

export class ApiError extends Error {
  readonly status: number
  readonly code?: string

  constructor(status: number, message: string, code?: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

async function request<T>(path: string, options: RequestInit = {}, timeoutMs = 20_000): Promise<T> {
  let response: Response
  try {
    response = await fetch(API_URL + path, {
      ...options,
      credentials: 'include',
      cache: 'no-store',
      signal: AbortSignal.timeout(timeoutMs),
    })
  } catch {
    throw new ApiError(0, 'Không thể kết nối máy chủ. Hãy kiểm tra kết nối và thử lại.')
  }

  let payload: unknown
  try {
    payload = response.status === 204 ? undefined : await response.json()
  } catch {
    payload = undefined
  }

  if (!response.ok) {
    const code = isRecord(payload) && typeof payload.code === 'string' ? payload.code : undefined
    const fallback: Record<number, string> = {
      400: 'Thông tin chưa hợp lệ. Hãy kiểm tra lại các trường.',
      401: 'Phiên đăng nhập không còn hợp lệ. Vui lòng đăng nhập lại.',
      403: 'Yêu cầu chưa được chấp nhận. Tài khoản có thể bị giới hạn hoặc phiên bảo mật đã thay đổi.',
      404: path.startsWith('/api/workspaces') ? 'Không tìm thấy Workspace hoặc bạn không có quyền truy cập.' : 'Không tìm thấy hồ sơ người dùng.',
      409: path.startsWith('/api/workspaces') ? 'Dữ liệu bị xung đột. Vui lòng tải lại và thử lại.' : 'Email này đã liên kết với một hồ sơ khác. Vui lòng liên hệ người quản trị.',
      429: 'Bạn đã thử quá nhiều lần. Hãy chờ một lát rồi thử lại.',
    }
    throw new ApiError(response.status,
      (code && errorMessages[code]) || fallback[response.status] || 'Đã có lỗi xảy ra. Vui lòng thử lại.',
      code)
  }

  return payload as T
}

interface CsrfToken {
  headerName: string
  token: string
}

let csrfRequest: Promise<CsrfToken> | null = null

function getCsrfToken(): Promise<CsrfToken> {
  if (!csrfRequest) {
    csrfRequest = request<CsrfToken>('/api/auth/csrf').finally(() => {
      csrfRequest = null
    })
  }
  return csrfRequest
}

async function authPost<T>(operation: string, body?: LoginInput | RegisterInput): Promise<T> {
  // Obtain the masked token through JSON; the matching cookie remains HttpOnly.
  const csrf = await getCsrfToken()
  if (!csrf?.token || csrf.headerName !== 'X-XSRF-TOKEN') {
    throw new ApiError(0, 'Không thể khởi tạo phiên bảo mật. Vui lòng thử lại.')
  }
  return request<T>('/api/auth/' + operation, {
    method: 'POST',
    headers: {
      [csrf.headerName]: csrf.token,
      ...(body ? { 'Content-Type': 'application/json' } : {}),
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
  })
}

// Serialize cookie-changing operations to prevent refresh from undoing logout.
// This lock applies within this browser tab.
let sessionQueue: Promise<void> = Promise.resolve()
function withSessionLock<T>(operation: () => Promise<T>): Promise<T> {
  const pending = sessionQueue.then(operation, operation)
  sessionQueue = pending.then(() => undefined, () => undefined)
  return pending
}

let refreshRequest: Promise<AuthSession> | null = null
function refreshSession(): Promise<AuthSession> {
  if (!refreshRequest) {
    refreshRequest = withSessionLock(() => authPost<AuthSession>('refresh'))
      .finally(() => { refreshRequest = null })
  }
  return refreshRequest
}

export const authApi = {
  register: (input: RegisterInput) => authPost<RegistrationResult>('register', input),
  login: (input: LoginInput) => withSessionLock(() => authPost<AuthSession>('login', input)),
  refresh: refreshSession,
  logout: () => withSessionLock(() => authPost<void>('logout')),
  profile: (accessToken: string) => request<User>('/api/users/me', {
    headers: { Authorization: 'Bearer ' + accessToken },
  }),
}

export const workspaceApi = {
  list: (token: string) => request<Workspace[]>('/api/workspaces', {
    headers: { Authorization: 'Bearer ' + token },
  }),
  get: (token: string, id: string) => request<Workspace>('/api/workspaces/' + encodeURIComponent(id), {
    headers: { Authorization: 'Bearer ' + token },
  }),
  create: (token: string, input: WorkspaceInput) => request<Workspace>('/api/workspaces', {
    method: 'POST', headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  }),
  update: (token: string, id: string, input: WorkspaceInput) => request<Workspace>('/api/workspaces/' + encodeURIComponent(id), {
    method: 'PATCH', headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  }),
}

export function errorMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : 'Đã có lỗi xảy ra. Vui lòng thử lại.'
}

function jiraPath(workspaceId: string) {
  return '/api/workspaces/' + encodeURIComponent(workspaceId) + '/jira-connection'
}

export const jiraApi = {
  status: (token: string, id: string) => request<JiraConnection>(jiraPath(id), {
    headers: { Authorization: 'Bearer ' + token },
  }),
  connect: (token: string, id: string, input: JiraConnectInput) => request<JiraConnection>(jiraPath(id), {
    method: 'PUT', headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  }, 45_000),
  disconnect: (token: string, id: string) => request<void>(jiraPath(id), {
    method: 'DELETE', headers: { Authorization: 'Bearer ' + token },
  }),
  spaces: (token: string, id: string, startAt: number) => request<JiraSpacePage>(jiraPath(id) + '/spaces?startAt=' + startAt + '&maxResults=20', {
    headers: { Authorization: 'Bearer ' + token },
  }, 45_000),
}

function projectPath(id: string) {
  return '/api/workspaces/' + encodeURIComponent(id) + '/jira-projects'
}

export const jiraProjectApi = {
  list: (token: string, id: string) => request<JiraProject[]>(projectPath(id), { headers: { Authorization: 'Bearer ' + token } }),
  select: (token: string, id: string, jiraProjectIds: string[]) => request<JiraProject[]>(projectPath(id) + '/selection', {
    method: 'PUT', headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' },
    body: JSON.stringify({ jiraProjectIds }),
  }, 120_000),
  sync: (token: string, id: string) => request<JiraSyncResponse>(projectPath(id) + '/sync', {
    method: 'POST', headers: { Authorization: 'Bearer ' + token },
  }, 120_000),
  issues: (token: string, id: string, projectId: string, page: number) => request<JiraIssuePage>(projectPath(id) + '/' + encodeURIComponent(projectId) + '/issues?page=' + page + '&size=20', {
    headers: { Authorization: 'Bearer ' + token },
  }),
}

export function jiraErrorMessage(code: string | null): string {
  return (code && errorMessages[code]) || 'Space chưa thể đồng bộ. Hãy thử lại hoặc kiểm tra quyền truy cập Jira.'
}
