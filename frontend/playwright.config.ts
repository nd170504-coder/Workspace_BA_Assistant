import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  reporter: 'list',
  use: {
    baseURL: 'http://localhost:5174',
    channel: 'chrome',
    headless: true,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  webServer: {
    command: 'npm run dev -- --port 5174 --strictPort --bypass-lock',
    url: 'http://localhost:5174',
    reuseExistingServer: false,
    env: { VITE_API_BASE_URL: 'http://localhost:5174/test-api' },
  },
})
