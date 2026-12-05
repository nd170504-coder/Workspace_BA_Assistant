import { test, expect } from '@playwright/test'
import type { Page } from '@playwright/test'
import type { Workspace } from '../src/api/types'

const user = {
  id: 'user-a', supabaseUserId: 'auth-a', email: 'member@example.com', displayName: 'Nguyễn Bá Đoàn',
  status: 'ACTIVE', avatarUrl: null, createdAt: '2026-12-05T12:00:00Z', updatedAt: '2026-12-05T12:00:00Z',
}
const workspace: Workspace = {
  id: 'workspace-a', name: 'Nền tảng thương mại điện tử', description: 'Không gian phân tích yêu cầu cho hành trình mua sắm, thanh toán và quản lý đơn hàng.',
  role: 'OWNER', createdBy: 'user-a', createdAt: '2026-12-05T12:00:00Z', updatedAt: '2026-12-05T12:00:00Z',
}

async function mockApi(page: Page, initial: Workspace[] = []) {
  const state = { items: [...initial], token: 'access-1', refreshes: 0, rejectOnce: false, unavailable: false, forbidden: false, delaySave: false, creates: 0 }
  await page.route('https://fonts.googleapis.com/**', route => route.abort())
  await page.route('https://fonts.gstatic.com/**', route => route.abort())
  await page.route('**/test-api/api/**', async route => {
    const request = route.request()
    const path = new URL(request.url()).pathname.replace('/test-api', '')
    const respond = (status: number, body: unknown) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
    if (path === '/api/auth/csrf') return respond(200, { headerName: 'X-XSRF-TOKEN', token: 'csrf-token' })
    if (path === '/api/auth/refresh') {
      state.refreshes++
      state.token = 'access-' + state.refreshes
      return respond(200, { accessToken: state.token, tokenType: 'bearer', expiresIn: 3600, user })
    }
    if (path.startsWith('/api/workspaces')) {
      if (state.rejectOnce) { state.rejectOnce = false; return respond(401, {}) }
      if (request.headers().authorization !== 'Bearer ' + state.token) return respond(401, {})
      if (state.unavailable) return respond(503, {})
      if (path.endsWith('/jira-projects')) return respond(200, [])
      if (path.endsWith('/jira-connection')) return respond(200, {
        workspaceId: path.split('/')[3], id: null, status: 'DISCONNECTED', siteUrl: null,
        cloudId: null, tokenType: null, connectedBy: null, lastVerifiedAt: null, createdAt: null, updatedAt: null,
      })
      if (path === '/api/workspaces' && request.method() === 'GET') return respond(200, state.items)
      if (path === '/api/workspaces' && request.method() === 'POST') {
        state.creates++
        if (state.delaySave) await new Promise(resolve => setTimeout(resolve, 250))
        const input = request.postDataJSON()
        const created = { ...workspace, id: 'new-workspace', name: input.name, description: input.description || null }
        state.items.unshift(created)
        return respond(201, created)
      }
      const item = state.items.find(value => value.id === path.split('/').pop())
      if (!item) return respond(404, {})
      if (request.method() === 'PATCH') {
        if (state.forbidden) return respond(403, {})
        const input = request.postDataJSON()
        Object.assign(item, { name: input.name, description: input.description || null })
      }
      return respond(200, item)
    }
    return respond(404, {})
  })
  return state
}

test('empty state creates workspace, prevents duplicate submit and edits details', async ({ page }) => {
  const state = await mockApi(page)
  await page.goto('/')
  await expect(page).toHaveURL(/\/workspaces$/)
  await expect(page.getByRole('heading', { name: 'Workspace đầu tiên đang chờ bạn.' })).toBeVisible()
  await page.screenshot({ path: 'test-results/workspaces-empty-desktop.png', fullPage: true })
  await page.getByRole('button', { name: 'Tạo Workspace đầu tiên', exact: true }).click()
  const dialog = page.getByRole('dialog')
  await expect(page.getByLabel('Tên Workspace')).toBeFocused()
  await page.getByLabel('Tên Workspace').fill('  Sản phẩm mới  ')
  await page.getByLabel('Mô tả', { exact: false }).fill('Yêu cầu sản phẩm và quy tắc nghiệp vụ.')
  await page.screenshot({ path: 'test-results/workspace-create-dialog.png', fullPage: true })
  state.delaySave = true
  await dialog.getByRole('button', { name: 'Tạo Workspace', exact: true }).click()
  await expect(dialog.getByRole('button', { name: 'Đang lưu…' })).toBeDisabled()
  await expect(page).toHaveURL(/\/workspaces\/new-workspace$/)
  expect(state.creates).toBe(1)
  await expect(page.getByRole('heading', { name: 'Sản phẩm mới', exact: true })).toBeVisible()
  await expect(page.getByRole('status').filter({ hasText: 'Workspace đã sẵn sàng' })).toBeVisible()
  await page.getByRole('button', { name: 'Chỉnh sửa Workspace' }).click()
  await page.getByLabel('Tên Workspace').fill('Sản phẩm đã cập nhật')
  await page.getByLabel('Mô tả', { exact: false }).fill('')
  await page.getByRole('button', { name: 'Lưu thay đổi' }).click()
  await expect(page.getByRole('heading', { name: 'Sản phẩm đã cập nhật', exact: true })).toBeVisible()
  await expect(page.getByRole('status').filter({ hasText: 'Đã lưu thay đổi' })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Sản phẩm đã cập nhật', exact: true })).toBeVisible()
  expect(state.items[0].description).toBeNull()
  await page.getByRole('link', { name: 'Tất cả Workspace', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Sản phẩm đã cập nhật', exact: true })).toBeVisible()
})

test('lists and searches workspaces with desktop and mobile layouts', async ({ page }) => {
  await mockApi(page, [workspace,
    { ...workspace, id: 'workspace-b', name: 'Ứng dụng ngân hàng số', description: 'Làm rõ luồng mở tài khoản và trải nghiệm giao dịch trên ứng dụng.', role: 'ADMIN' },
    { ...workspace, id: 'workspace-c', name: 'Cổng quản lý nội bộ', description: 'Tập hợp các yêu cầu vận hành và quy trình phối hợp giữa các phòng ban.', role: 'MEMBER' },
  ])
  await page.setViewportSize({ width: 1440, height: 1080 })
  await page.goto('/workspaces')
  await expect(page.getByRole('heading', { name: workspace.name, exact: true })).toBeVisible()
  await page.screenshot({ path: 'test-results/workspaces-desktop.png', fullPage: true })
  await page.getByRole('textbox', { name: 'Tìm Workspace' }).fill('ngân hàng')
  await expect(page.getByRole('heading', { name: 'Ứng dụng ngân hàng số', exact: true })).toBeVisible()
  await expect(page.getByRole('heading', { name: workspace.name, exact: true })).toHaveCount(0)
  await page.getByRole('textbox', { name: 'Tìm Workspace' }).fill('không tồn tại')
  await expect(page.getByRole('heading', { name: 'Chưa tìm thấy Workspace phù hợp' })).toBeVisible()
  await page.getByRole('button', { name: 'Xóa tìm kiếm' }).click()
  await page.setViewportSize({ width: 390, height: 844 })
  await expect(page.getByRole('heading', { name: workspace.name, exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: 'test-results/workspaces-mobile.png', fullPage: true })
  await page.getByRole('link').filter({ has: page.getByRole('heading', { name: workspace.name, exact: true }) }).click()
  await expect(page.getByRole('heading', { name: 'Thông tin Workspace' })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: 'test-results/workspace-detail-mobile.png', fullPage: true })
  await page.getByRole('button', { name: 'Chỉnh sửa Workspace' }).click()
  await expect(page.getByRole('dialog')).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.getByRole('button', { name: 'Hủy', exact: true }).click()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await page.setViewportSize({ width: 1440, height: 1000 })
  await page.screenshot({ path: 'test-results/workspace-detail-desktop.png', fullPage: true })
})

test('member cannot edit and inaccessible workspace is explained', async ({ page }) => {
  await mockApi(page, [{ ...workspace, role: 'MEMBER' }])
  await page.goto('/workspaces/workspace-a')
  await expect(page.getByRole('heading', { name: workspace.name, exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Chỉnh sửa Workspace' })).toHaveCount(0)
  await page.goto('/workspaces/unknown')
  await expect(page.getByRole('heading', { name: 'Workspace chưa thể truy cập.' })).toBeVisible()
  await expect(page.getByRole('alert')).toContainText('Không tìm thấy Workspace hoặc bạn không có quyền truy cập.')
})

test('recovers from server failure and refreshes expired access token', async ({ page }) => {
  const state = await mockApi(page, [workspace])
  state.unavailable = true
  await page.goto('/workspaces')
  await expect(page.getByRole('alert')).toBeVisible()
  state.unavailable = false
  state.rejectOnce = true
  const before = state.refreshes
  await page.getByRole('button', { name: 'Thử lại', exact: true }).click()
  await expect(page.getByRole('heading', { name: workspace.name, exact: true })).toBeVisible()
  expect(state.refreshes).toBeGreaterThan(before)
  expect(await page.evaluate(() => localStorage.length + sessionStorage.length)).toBe(0)
})

test('failed edit retains input and escape closes dialog without saving', async ({ page }) => {
  const state = await mockApi(page, [workspace])
  await page.goto('/workspaces/workspace-a')
  await page.getByRole('button', { name: 'Chỉnh sửa Workspace' }).click()
  await page.getByLabel('Tên Workspace').fill('Chưa được lưu')
  state.forbidden = true
  await page.getByRole('button', { name: 'Lưu thay đổi' }).click()
  await expect(page.getByRole('alert')).toContainText('Bạn không có quyền')
  await expect(page.getByLabel('Tên Workspace')).toHaveValue('Chưa được lưu')
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await expect(page.getByRole('heading', { name: workspace.name, exact: true })).toBeVisible()
})
