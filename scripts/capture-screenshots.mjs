import { chromium } from 'playwright'
import fs from 'node:fs/promises'

const base = (process.env.DEMO_URL || 'https://frmnjn.my.id/expense-tracker-demo/').replace(/\/?$/, '/')
const outDir = process.env.OUT_DIR || '/out'
const pages = [
  ['dashboard', 'dashboard'],
  ['catat', 'catat'],
  ['riwayat', 'riwayat'],
  ['scan', 'scan'],
  ['voice', 'voice'],
  ['inbox', 'inbox'],
  ['laporan', 'laporan'],
]

await fs.mkdir(outDir, { recursive: true })

const browser = await chromium.launch({ headless: true })
const errors = []

async function expandMobileLayout(page) {
  await page.addStyleTag({
    content: `
      @media (max-width: 47.99em) {
        html, body, #root { height: auto !important; min-height: 100% !important; overflow: visible !important; }
        .app-shell {
          display: flex !important;
          flex-direction: column !important;
          height: auto !important;
          min-height: 100dvh !important;
        }
        .app-header { position: static !important; order: 0 !important; }
        .app-shell .mantine-AppShell-main {
          order: 1 !important;
          height: auto !important;
          min-height: 0 !important;
          overflow: visible !important;
        }
        .app-navbar {
          position: static !important;
          order: 2 !important;
          top: auto !important;
          bottom: auto !important;
          width: 100% !important;
          height: auto !important;
          min-height: 76px !important;
        }
      }
    `,
  })
  await page.waitForTimeout(250)
}

async function capture(viewport, suffix, mobile) {
  const context = await browser.newContext({
    viewport,
    deviceScaleFactor: 1,
    colorScheme: 'dark',
    locale: 'id-ID',
    isMobile: mobile,
    hasTouch: mobile,
    serviceWorkers: 'block',
  })
  await context.addInitScript(() => {
    // Tutup tutorial otomatis agar screenshot menampilkan konten halaman.
    localStorage.setItem(
      'expense-tutorial-v1',
      JSON.stringify(['/', '/catat', '/riwayat', '/scan', '/voice', '/inbox', '/dashboard', '/laporan']),
    )
  })
  const page = await context.newPage()
  page.on('pageerror', (error) => errors.push(`${suffix}: ${error.message}`))

  for (const [name, path] of pages) {
    await page.goto(`${base}${path}`, { waitUntil: 'networkidle', timeout: 60000 })
    await page.waitForTimeout(1200)
    const fullPage = ['dashboard', 'catat', 'inbox', 'scan', 'voice'].includes(name)
    if (mobile && fullPage) await expandMobileLayout(page)
    await page.screenshot({
      path: `${outDir}/${name}-${suffix}.jpg`,
      type: 'jpeg',
      quality: 80,
      fullPage,
    })
    console.log(`captured ${name}-${suffix}`)
  }
  await context.close()

}

await capture({ width: 1440, height: 900 }, 'desktop', false)
await capture({ width: 390, height: 844 }, 'mobile', true)
await browser.close()

if (errors.length) {
  console.error(errors.join('\n'))
  process.exit(1)
}
