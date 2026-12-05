import { test, expect } from '@playwright/test'
import type { Page } from '@playwright/test'
import type { JiraConnectInput, JiraConnection, JiraSpace, WorkspaceRole } from '../src/api/types'

const user = { id: 'user-a', supabaseUserId: 'auth-a', email: 'member@example.com', displayName: 'Nguyễn Bá Đoàn', status: 'ACTIVE' }
const disconnected: JiraConnection = {
  id: null, workspaceId: 'workspace-a', siteUrl: null, cloudId: null, status: 'DISCONNECTED', tokenType: null,
  connectedBy: null, lastVerifiedAt: null, createdAt: null, updatedAt: null,
}
const connected: JiraConnection = {
  ...disconnected, id: 'connection-a', siteUrl: 'https://demo.atlassian.net', cloudId: 'cloud-a',
  status: 'CONNECTED', tokenType: 'SCOPED', connectedBy: 'user-a', lastVerifiedAt: '2026-12-05T12:00:00Z',
  createdAt: '2026-12-05T12:00:00Z', updatedAt: '2026-12-05T12:00:00Z',
}
const path = '/workspaces/workspace-a'

async function mockApi(page: Page, options: { role?: WorkspaceRole; connection?: JiraConnection } = {}) {
  const state = {
    connection: { ...(options.connection ?? disconnected) },
    spaces: [{ id: '10001', key: 'BADEMO', name: 'BA Assistant Demo', projectTypeKey: 'software' }] as JiraSpace[],
    connectError: null as string | null, spacesError: null as string | null,
    disconnectError: false, statusError: false, delayConnect: false, rejectAppTokenOnce: false,
    connectCalls: [] as JiraConnectInput[], spaceOffsets: [] as number[], disconnectCalls: 0, refreshes: 0, token: '',
  }
  await page.route('**/test-api/api/**', async route => {
    const request = route.request()
    const url = new URL(request.url())
    const apiPath = url.pathname.replace('/test-api', '')
    const respond = (status: number, body?: unknown) => route.fulfill({ status, contentType: 'application/json', body: status === 204 ? undefined : JSON.stringify(body) })
    if (apiPath === '/api/auth/csrf') return respond(200, { token: 'csrf', headerName: 'X-XSRF-TOKEN' })
    if (apiPath === '/api/auth/refresh') {
      state.refreshes++
      state.token = 'app-token-' + state.refreshes
      return respond(200, { accessToken: state.token, tokenType: 'bearer', expiresIn: 3600, user })
    }
    if (request.headers().authorization !== 'Bearer ' + state.token) return respond(401, {})
    if (apiPath === '/api' + path) return respond(200, {
      id: 'workspace-a', name: 'Đội sản phẩm', description: 'Phân tích yêu cầu sản phẩm.', role: options.role ?? 'OWNER',
      createdBy: 'user-a', createdAt: '2026-12-05T12:00:00Z', updatedAt: '2026-12-05T12:00:00Z',
    })
    if (apiPath.endsWith('/jira-connection/spaces')) {
      if (state.rejectAppTokenOnce) { state.rejectAppTokenOnce = false; return respond(401, {}) }
      const offset = Number(url.searchParams.get('startAt'))
      state.spaceOffsets.push(offset)
      if (state.spacesError) {
        if (state.spacesError === 'JIRA_AUTH_FAILED') state.connection.status = 'REAUTH_REQUIRED'
        return respond(state.spacesError === 'JIRA_AUTH_FAILED' ? 422 : state.spacesError === 'JIRA_ACCESS_DENIED' ? 403 : 503, { code: state.spacesError })
      }
      return respond(200, { startAt: offset, maxResults: 20, total: state.spaces.length,
        isLast: offset + 20 >= state.spaces.length, values: state.spaces.slice(offset, offset + 20) })
    }
    if (apiPath.endsWith('/jira-connection')) {
      if (request.method() === 'PUT') {
        const input = request.postDataJSON() as JiraConnectInput
        state.connectCalls.push(input)
        if (state.delayConnect) await new Promise(resolve => setTimeout(resolve, 300))
        if (state.connectError) return respond(422, { code: state.connectError, detail: 'DO_NOT_RENDER_UPSTREAM_DETAILS' })
        state.connection = { ...connected, siteUrl: input.siteUrl, tokenType: input.tokenType, updatedAt: '2026-12-05T13:00:00Z' }
        return respond(200, state.connection)
      }
      if (request.method() === 'DELETE') {
        state.disconnectCalls++
        if (state.disconnectError) return respond(503, { code: 'JIRA_UNAVAILABLE' })
        state.connection = { ...state.connection, status: 'DISCONNECTED' }
        return respond(204)
      }
      if (state.statusError) return respond(503, { code: 'JIRA_UNAVAILABLE' })
      return respond(200, state.connection)
    }
    return respond(404, {})
  })
  return state
}

async function fillConnection(page: Page) {
  await page.getByLabel('Địa chỉ Jira', { exact: true }).fill('https://demo.atlassian.net/')
  await page.getByLabel('Email Atlassian', { exact: true }).fill('jira@example.com')
  await page.getByLabel('API token Jira', { exact: true }).fill('test-jira-token')
}

test('owner connects scoped token, lists spaces and reconnect form never prefills secrets', async ({ page }) => {
  const state = await mockApi(page)
  await page.setViewportSize({ width: 1440, height: 1080 })
  await page.goto(path)
  await expect(page.getByText('Chưa kết nối', { exact: true })).toBeVisible()
  await page.screenshot({ path: 'test-results/jira-disconnected-desktop.png', fullPage: true })
  await page.getByRole('button', { name: 'Kết nối Jira', exact: true }).click()
  await expect(page.getByLabel('Địa chỉ Jira', { exact: true })).toBeFocused()
  await fillConnection(page)
  await page.getByRole('radio', { name: 'Token có scopes', exact: false }).check()
  await expect(page.getByLabel('API token Jira', { exact: true })).toHaveAttribute('type', 'password')
  await page.screenshot({ path: 'test-results/jira-connect-dialog.png', fullPage: true })
  state.delayConnect = true
  await page.getByRole('button', { name: 'Kiểm tra và kết nối' }).click()
  await expect(page.getByRole('button', { name: 'Đang kiểm tra…' })).toBeDisabled()
  await expect(page.getByText('Đã kết nối', { exact: true })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'BA Assistant Demo', exact: true })).toBeVisible()
  expect(state.connectCalls).toHaveLength(1)
  expect(state.connectCalls[0]).toEqual({ siteUrl: 'https://demo.atlassian.net', email: 'jira@example.com', apiToken: 'test-jira-token', tokenType: 'SCOPED' })
  expect(await page.evaluate(() => localStorage.length + sessionStorage.length)).toBe(0)
  await page.screenshot({ path: 'test-results/jira-connected-desktop.png', fullPage: true })
  await page.getByRole('button', { name: 'Thay thông tin kết nối' }).click()
  await expect(page.getByLabel('API token Jira', { exact: true })).toHaveValue('')
  await expect(page.getByLabel('Email Atlassian', { exact: true })).toHaveValue('')
  await expect(page.getByLabel('Địa chỉ Jira', { exact: true })).toHaveAttribute('readonly', '')
  await page.getByRole('button', { name: 'Hủy', exact: true }).click()
  await page.getByRole('button', { name: 'Ngắt kết nối', exact: true }).click()
  await expect(page.getByText('Chưa kết nối', { exact: true })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'BA Assistant Demo', exact: true })).toHaveCount(0)
  expect(state.disconnectCalls).toBe(1)
  await page.reload()
  await expect(page.getByRole('button', { name: 'Kết nối lại Jira', exact: true })).toBeVisible()
})

test('connection form validates site and retains input after Jira rejects credentials', async ({ page }) => {
  const state = await mockApi(page)
  await page.goto(path)
  await page.getByRole('button', { name: 'Kết nối Jira', exact: true }).click()
  await fillConnection(page)
  await page.getByLabel('Địa chỉ Jira', { exact: true }).fill('https://demo.atlassian.net/jira/software')
  await page.getByRole('button', { name: 'Kiểm tra và kết nối' }).click()
  await expect(page.getByRole('alert')).toContainText('Nhập địa chỉ gốc')
  expect(state.connectCalls).toHaveLength(0)
  await page.getByLabel('Địa chỉ Jira', { exact: true }).fill('https://demo.atlassian.net')
  state.connectError = 'JIRA_AUTH_FAILED'
  await page.getByRole('button', { name: 'Kiểm tra và kết nối' }).click()
  await expect(page.getByRole('alert')).toContainText('Kiểm tra email, token, hạn sử dụng và loại token')
  await expect(page.getByLabel('API token Jira', { exact: true })).toHaveValue('test-jira-token')
  await expect(page.getByText('DO_NOT_RENDER_UPSTREAM_DETAILS')).toHaveCount(0)
  expect(state.connectCalls[0].tokenType).toBe('UNSCOPED')
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await page.getByRole('button', { name: 'Kết nối Jira', exact: true }).click()
  await expect(page.getByLabel('API token Jira', { exact: true })).toHaveValue('')
})

test('members can browse paginated spaces but cannot change connection', async ({ page }) => {
  const state = await mockApi(page, { role: 'MEMBER', connection: connected })
  state.spaces = Array.from({ length: 21 }, (_, index) => ({ id: String(index), key: 'DEMO' + index,
    name: 'Space ' + index, projectTypeKey: 'software' }))
  await page.goto(path)
  await expect(page.getByRole('heading', { name: 'Space 0', exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Thay thông tin kết nối' })).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'Ngắt kết nối', exact: true })).toHaveCount(0)
  await page.getByRole('button', { name: 'Trang sau', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Space 20', exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Trang sau', exact: true })).toBeDisabled()
  await page.getByRole('button', { name: 'Trang trước', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Space 0', exact: true })).toBeVisible()
  expect(state.spaceOffsets.slice(-2)).toEqual([20, 0])
  expect(state.spaceOffsets.slice(0, -2).every(offset => offset === 0)).toBe(true)
  state.connection = { ...disconnected }
  await page.reload()
  await expect(page.getByText('Nhờ chủ sở hữu hoặc quản trị viên Workspace kết nối Jira.')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Kết nối Jira', exact: true })).toHaveCount(0)
})

test('expired Jira token requires reconnect without logging the user out', async ({ page }) => {
  const state = await mockApi(page, { connection: connected })
  state.spacesError = 'JIRA_AUTH_FAILED'
  await page.goto(path)
  await expect(page.getByText('Cần kết nối lại', { exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Kết nối lại Jira', exact: true })).toBeVisible()
  await expect(page).toHaveURL(new RegExp(path + '$'))
  expect(state.refreshes).toBe(1)
  await page.getByRole('button', { name: 'Kết nối lại Jira', exact: true }).click()
  await page.getByLabel('Email Atlassian', { exact: true }).fill('jira@example.com')
  await page.getByLabel('API token Jira', { exact: true }).fill('replacement-token')
  state.spacesError = null
  await page.getByRole('button', { name: 'Kiểm tra và kết nối' }).click()
  await expect(page.getByRole('heading', { name: 'BA Assistant Demo', exact: true })).toBeVisible()
})

test('API failures allow retry, app token refresh works, and empty Space page is explained', async ({ page }) => {
  const state = await mockApi(page, { connection: connected })
  state.statusError = true
  await page.goto(path)
  await expect(page.getByRole('button', { name: 'Thử lại kết nối Jira' })).toBeVisible()
  state.statusError = false
  state.spacesError = 'JIRA_ACCESS_DENIED'
  await page.getByRole('button', { name: 'Thử lại kết nối Jira' }).click()
  await expect(page.getByRole('alert')).toContainText('kiểm tra quyền truy cập và scopes')
  await expect(page.getByText('Đã kết nối', { exact: true })).toBeVisible()
  state.spacesError = null
  state.rejectAppTokenOnce = true
  state.spaces = []
  await page.getByRole('button', { name: 'Thử lại danh sách Space' }).click()
  await expect(page.getByRole('heading', { name: 'Chưa có Space hiển thị.' })).toBeVisible()
  expect(state.refreshes).toBeGreaterThan(1)
})

test('Jira connection and form fit mobile, and failed disconnect retains connection', async ({ page }) => {
  const state = await mockApi(page, { connection: connected, role: 'ADMIN' })
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto(path)
  await expect(page.getByRole('heading', { name: 'BA Assistant Demo', exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: 'test-results/jira-connected-mobile.png', fullPage: true })
  state.disconnectError = true
  await page.getByRole('button', { name: 'Ngắt kết nối', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('Chưa thể kết nối đến Jira')
  await expect(page.getByText('Đã kết nối', { exact: true })).toBeVisible()
  await page.getByRole('button', { name: 'Thay thông tin kết nối' }).click()
  await expect(page.getByRole('dialog')).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: 'test-results/jira-connect-mobile.png', fullPage: true })
})
