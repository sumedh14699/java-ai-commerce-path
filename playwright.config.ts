import { defineConfig, devices } from '@playwright/test';
import { BASE } from './src/data/site.ts';

const PORT = 4321;
const isCI = Boolean(process.env.CI);

/**
 * End-to-end tests run against the production build served with the GitHub
 * Pages base path, never against `astro dev`. Run `npm run build` first.
 * In tests, use relative paths such as page.goto('roadmap/') so the base is kept.
 */
export default defineConfig({
  testDir: 'tests/e2e',
  fullyParallel: true,
  forbidOnly: isCI,
  retries: isCI ? 1 : 0,
  reporter: isCI ? [['github'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: `http://localhost:${PORT}${BASE}/`,
    trace: 'on-first-retry',
  },
  projects: [
    { name: 'desktop', use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 900 } } },
    {
      name: 'mobile-360',
      use: { ...devices['Desktop Chrome'], viewport: { width: 360, height: 780 }, hasTouch: true },
    },
  ],
  webServer: {
    command: `npm run preview -- --port ${PORT}`,
    url: `http://localhost:${PORT}${BASE}/`,
    reuseExistingServer: !isCI,
    timeout: 120_000,
  },
});
