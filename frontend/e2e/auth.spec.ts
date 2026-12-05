import { test, expect } from '@playwright/test'
import type { Page } from '@playwright/test'

const user = {
  id: 'local-user-id',
  supabaseUserId: '5e0fdcac-9371-4dc0-9bb2-3fcb366cff1c',
  displayName: 'Nguyễn Bá Đoàn',
  email: 'member@example.com',
  avatarUrl: null,
  status: 'ACTIVE',
  createdAt: '2026-12-05T12:00:00Z',
  updatedAt: '2026-12-05T12:00:00Z',
}

async function mockApi(page: Page) {
  const state = {
    authenticated: false,
    accessToken: '',
    refreshCount: 0,
    rejectProfileOnce: false,
    delayRefreshMs: 0,
    refreshing: false,
    logoutUnavailable: false,
    calls: [] as { path: string; authorization: string | undefined }[],
  }
  await page.route('https://fonts.googleapis.com/**', route => route.abort())
  await page.route('https://fonts.gstatic.com/**', route => route.abort())
  await page.route('**/test-api/api/**', async route => {
    const request = route.request()
    const path = new URL(request.url()).pathname.replace('/test-api', '')
    state.calls.push({ path, authorization: request.headers().authorization })
    const session = () => ({
      accessToken: state.accessToken, tokenType: 'bearer', expiresIn: 3600, user,
    })
    const respond = (status: number, body?: unknown, cookie?: string) => route.fulfill({
      status,
      contentType: 'application/json',
      headers: { 'Cache-Control': 'no-store', ...(cookie ? { 'Set-Cookie': cookie } : {}) },
      body: status === 204 ? undefined : JSON.stringify(body),
    })
    const refreshCookie = () => 'workspaceba_refresh=refresh-' + state.refreshCount
      + '; Path=/test-api/api/auth; HttpOnly; SameSite=Lax'
    const clearCookie = 'workspaceba_refresh=; Path=/test-api/api/auth; Max-Age=0; HttpOnly; SameSite=Lax'

    if (path === '/api/auth/csrf') return respond(200, {
      headerName: 'X-XSRF-TOKEN', token: 'csrf-header',
    }, 'XSRF-TOKEN=csrf-cookie; Path=/test-api/api/auth; HttpOnly; SameSite=Lax')

    if (request.method() === 'POST' && path.startsWith('/api/auth/')) {
      if (request.headers()['x-xsrf-token'] !== 'csrf-header'
        || !request.headers().cookie?.includes('XSRF-TOKEN=csrf-cookie')) {
        return respond(403, { code: 'CSRF_INVALID' })
      }
    }
    if (path === '/api/auth/register') return respond(202, {
      emailConfirmationRequired: true, message: 'Check your email.',
    })
    if (path === '/api/auth/login') {
      const body = request.postDataJSON() as { email: string; password: string }
      if (body.password === 'wrong-password') return respond(401, { code: 'INVALID_CREDENTIALS' })
      state.authenticated = true
      state.refreshCount++
      state.accessToken = 'access-' + state.refreshCount
      return respond(200, session(), refreshCookie())
    }
    if (path === '/api/auth/refresh') {
      if (!state.authenticated || !request.headers().cookie?.includes('workspaceba_refresh=')) {
        return respond(401, { code: 'SESSION_REQUIRED' }, clearCookie)
      }
      state.refreshing = true
      if (state.delayRefreshMs) {
        await new Promise(resolve => setTimeout(resolve, state.delayRefreshMs))
      }
      state.refreshCount++
      state.accessToken = 'access-' + state.refreshCount
      state.refreshing = false
      return respond(200, session(), refreshCookie())
    }
    if (path === '/api/auth/logout') {
      if (state.logoutUnavailable) {
        return respond(503, { code: 'AUTH_UNAVAILABLE' }, clearCookie)
      }
      state.authenticated = false
      return respond(204, undefined, clearCookie)
    }
    if (path === '/api/users/me') {
      if (state.rejectProfileOnce) {
        state.rejectProfileOnce = false
        return respond(401, {})
      }
      if (!state.authenticated || request.headers().authorization !== 'Bearer ' + state.accessToken) {
        return respond(401, {})
      }
      return respond(200, user)
    }
    if (path === '/api/workspaces') return respond(200, [])
    return respond(404, {})
  })
  return state
}

async function login(page: Page) {
  await page.goto('/login')
  await expect(page.getByRole('heading', { name: 'Chào mừng trở lại.' })).toBeVisible()
  await page.getByLabel('Email', { exact: true }).fill('member@example.com')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('password123')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page).toHaveURL(/\/workspaces$/)
  await page.getByRole('link', { name: 'Tài khoản', exact: true }).click()
  await expect(page).toHaveURL(/\/profile$/)
  await expect(page.getByRole('heading', { name: 'Xin chào, Nguyễn Bá Đoàn.' })).toBeVisible()
}

test('login page is responsive and protects private routes', async ({ page }) => {
  await mockApi(page)
  await page.setViewportSize({ width: 1440, height: 960 })
  await page.goto('/profile')
  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('heading', { name: 'Chào mừng trở lại.' })).toBeVisible()
  await page.screenshot({ path: 'test-results/login-desktop.png', fullPage: true })
  await page.setViewportSize({ width: 390, height: 844 })
  await expect(page.getByRole('button', { name: 'Đăng nhập', exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: 'test-results/login-mobile.png', fullPage: true })
})

test('register checks password confirmation and displays email instructions', async ({ page }) => {
  const state = await mockApi(page)
  await page.goto('/register')
  await page.getByLabel('Tên hiển thị').fill('Nguyễn Bá Đoàn')
  await page.getByLabel('Email', { exact: true }).fill('member@example.com')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('password123')
  await page.getByLabel('Xác nhận mật khẩu', { exact: true }).fill('different123')
  await page.getByRole('button', { name: 'Tạo tài khoản', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('Mật khẩu xác nhận chưa khớp')
  expect(state.calls.filter(call => call.path === '/api/auth/register')).toHaveLength(0)
  await page.getByLabel('Xác nhận mật khẩu', { exact: true }).fill('password123')
  await page.getByRole('button', { name: 'Tạo tài khoản', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Kiểm tra hộp thư nhé.' })).toBeVisible()
})

test('login handles bad credentials, restores on reload and refreshes expired access', async ({ page }) => {
  const state = await mockApi(page)
  await page.goto('/login')
  await page.getByLabel('Email', { exact: true }).fill('member@example.com')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('wrong-password')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('Email hoặc mật khẩu chưa đúng')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('password123')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page).toHaveURL(/\/workspaces$/)
  await page.getByRole('link', { name: 'Tài khoản', exact: true }).click()
  await expect(page).toHaveURL(/\/profile$/)
  await expect(page.getByText('member@example.com').first()).toBeVisible()
  expect(await page.evaluate(() => localStorage.length + sessionStorage.length)).toBe(0)
  const cookies = await page.context().cookies()
  expect(cookies.find(cookie => cookie.name === 'workspaceba_refresh')?.httpOnly).toBe(true)

  const beforeReload = state.refreshCount
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Xin chào, Nguyễn Bá Đoàn.' })).toBeVisible()
  expect(state.refreshCount).toBeGreaterThan(beforeReload)
  await expect(page.getByRole('button', { name: 'Làm mới hồ sơ' })).toBeEnabled()
  state.rejectProfileOnce = true
  const beforeExpiry = state.refreshCount
  await page.getByRole('button', { name: 'Làm mới hồ sơ' }).click()
  await expect.poll(() => state.refreshCount).toBeGreaterThan(beforeExpiry)
  await expect(page.getByRole('button', { name: 'Làm mới hồ sơ' })).toBeEnabled()
  await expect(page.getByRole('alert')).toHaveCount(0)
  const navigation = page.getByRole('navigation', { name: 'Điều hướng chính' })
  await expect(navigation).toBeVisible()
  await expect(navigation.getByRole('link', { name: 'Tài khoản', exact: true })).toHaveAttribute('aria-current', 'page')
  await expect(navigation.getByRole('link', { name: 'Workspace', exact: true })).not.toHaveAttribute('aria-current', 'page')
  await expect(page.getByRole('main')).toHaveCount(1)
  await page.screenshot({ path: 'test-results/profile-desktop.png', fullPage: true })
  await page.setViewportSize({ width: 390, height: 844 })
  await expect(navigation).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: 'test-results/profile-mobile.png', fullPage: true })
  await navigation.getByRole('link', { name: 'Workspace', exact: true }).click()
  await expect(page).toHaveURL(/\/workspaces$/)
  await expect(navigation.getByRole('link', { name: 'Workspace', exact: true })).toHaveAttribute('aria-current', 'page')
  await page.goBack()
  await expect(page.getByRole('heading', { name: 'Xin chào, Nguyễn Bá Đoàn.' })).toBeVisible()
  await expect(navigation.getByRole('link', { name: 'Tài khoản', exact: true })).toHaveAttribute('aria-current', 'page')
})

test('logout runs after pending refresh and does not resurrect the session', async ({ page }) => {
  const state = await mockApi(page)
  await login(page)
  await expect(page.getByRole('button', { name: 'Làm mới hồ sơ' })).toBeEnabled()
  state.rejectProfileOnce = true
  state.delayRefreshMs = 350
  await page.getByRole('button', { name: 'Làm mới hồ sơ' }).click()
  await expect.poll(() => state.refreshing).toBe(true)
  await page.getByRole('button', { name: 'Đăng xuất', exact: true }).click()
  await expect(page).toHaveURL(/\/login$/)
  expect(state.authenticated).toBe(false)
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Chào mừng trở lại.' })).toBeVisible()
  expect(await page.evaluate(() => localStorage.length + sessionStorage.length)).toBe(0)
})

test('logout clears local state even when remote revocation fails', async ({ page }) => {
  const state = await mockApi(page)
  await login(page)
  state.logoutUnavailable = true
  await page.getByRole('button', { name: 'Đăng xuất', exact: true }).click()
  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('status')).toContainText('Máy chủ chưa xác nhận')
})

test('callback removes confirmation tokens and expired links are explained safely', async ({ page }) => {
  const state = await mockApi(page)
  await page.goto('/auth/callback#access_token=confirmation-access-fixture&refresh_token=confirmation-refresh-fixture')
  await expect(page).toHaveURL('http://localhost:5174/auth/callback')
  await expect(page.getByRole('heading', { name: 'Email đã được xác nhận.' })).toBeVisible()
  expect(await page.evaluate(() => localStorage.length + sessionStorage.length)).toBe(0)
  expect(state.calls.every(call => !call.authorization?.includes('confirmation-'))).toBe(true)
  await page.goto('/auth/callback#error=access_denied&error_code=otp_expired&error_description=DO_NOT_RENDER')
  await expect(page).toHaveURL('http://localhost:5174/auth/callback')
  await expect(page.getByRole('heading', { name: 'Liên kết chưa hợp lệ.' })).toBeVisible()
  await expect(page.getByText('DO_NOT_RENDER')).toHaveCount(0)
})
