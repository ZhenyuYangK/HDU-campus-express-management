import assert from 'node:assert/strict'
import { mkdirSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { chromium } from 'playwright-core'

assert.equal(process.env.REQ005_BROWSER_TEST, 'true')
const base = process.env.REQ005_FRONTEND || 'http://localhost:5173'
const shots = process.env.REQ005_SCREENSHOT_DIR || join(tmpdir(), 'req005-shots')
mkdirSync(shots, { recursive: true })
const browser = await chromium.launch({ channel: 'msedge', headless: true })

try {
  const errors = []

  async function login(page, accountNo, password) {
    await page.goto(base + '/login')
    await page.getByLabel('账号或绑定手机号', { exact: true }).fill(accountNo)
    await page.getByLabel('密码', { exact: true }).fill(password)
    await page.getByRole('button', { name: '登录', exact: true }).click()
    await page.waitForURL(url => !url.pathname.endsWith('/login'))
  }

  async function setPeriod(page, from, to) {
    await page.getByLabel('起始日期', { exact: true }).fill(from)
    await page.getByLabel('结束日期', { exact: true }).fill(to)
  }

  const staffCtx = await browser.newContext({ viewport: { width: 1440, height: 960 } })
  const staff = await staffCtx.newPage()
  staff.setDefaultTimeout(10000)
  staff.on('pageerror', e => errors.push(e.name))

  const adminCtx = await browser.newContext({ viewport: { width: 1440, height: 960 } })
  const admin = await adminCtx.newPage()
  admin.setDefaultTimeout(10000)
  admin.on('pageerror', e => errors.push(e.name))

  const studentCtx = await browser.newContext({ viewport: { width: 1440, height: 960 } })
  const student = await studentCtx.newPage()
  student.setDefaultTimeout(10000)
  student.on('pageerror', e => errors.push(e.name))

  // 1. 工作人员进入统计汇总，核对七项指标顺序与数值
  await login(staff, 'staff005', 'TestPass0')
  await staff.getByRole('link', { name: '统计查询', exact: true }).click()
  await staff.waitForURL('**/staff/statistics')
  await staff.getByRole('heading', { name: '业务统计', exact: true }).waitFor()
  await staff.getByLabel('起始日期', { exact: true }).waitFor()
  await setPeriod(staff, '2026-03-01', '2026-03-31')
  await staff.getByRole('button', { name: '查询', exact: true }).click()
  const cards = staff.locator('article.statistic-card')
  await cards.first().waitFor()
  await staff.waitForFunction(
    () => document.querySelector('.statistic-value')?.textContent?.includes('5'),
  )
  assert.equal(await cards.count(), 7)
  assert.deepEqual(
    (await cards.locator('h2').allInnerTexts()).map(text => text.trim()),
    ['期间入库量', '期间取件量', '当前待取量', '期间寄出量', '期间有效拒收量', '期间退件完成量', '期间寄件取消量'],
  )
  assert.deepEqual(
    (await staff.locator('.statistic-value').allInnerTexts()).map(text => text.replace(/\s+/g, '')),
    ['5件', '1件', '2件', '1件', '1件', '1件', '1件'],
  )
  assert.equal(await staff.locator('.statistic-summary-table tbody tr').count(), 7)
  assert.ok((await staff.locator('.access-card').innerText()).includes('staff005'))
  assert.ok((await staff.locator('.access-card').innerText()).includes('工作人员'))
  await staff.screenshot({ path: join(shots, 'staff-statistics.png') })

  // 1b. 期间校验：起止颠倒、缺少日期，期间外指标为0而当前待取量不受期间影响
  await setPeriod(staff, '2026-03-31', '2026-03-01')
  await staff.getByRole('button', { name: '查询', exact: true }).click()
  await staff.getByText('结束日期不得早于起始日期', { exact: true }).waitFor()
  await staff.getByLabel('结束日期', { exact: true }).fill('')
  await staff.getByRole('button', { name: '查询', exact: true }).click()
  assert.equal(
    await staff.getByLabel('结束日期', { exact: true }).evaluate(input => input.validity.valueMissing),
    true,
  )
  await setPeriod(staff, '2020-01-01', '2020-01-02')
  await staff.getByRole('button', { name: '查询', exact: true }).click()
  await staff.waitForFunction(
    () => document.querySelector('.statistic-value')?.textContent?.includes('0'),
  )
  assert.deepEqual(
    (await staff.locator('.statistic-value').allInnerTexts()).map(text => text.replace(/\s+/g, '')),
    ['0件', '0件', '2件', '0件', '0件', '0件', '0件'],
  )
  await setPeriod(staff, '2026-03-01', '2026-03-31')
  await staff.getByRole('button', { name: '查询', exact: true }).click()
  await staff.waitForFunction(
    () => document.querySelector('.statistic-value')?.textContent?.includes('5'),
  )

  // 2. 来源明细：顶部数值、运单号与计入列
  await cards.nth(0).getByRole('link', { name: '查看来源明细' }).click()
  await staff.waitForURL('**/staff/statistics/PERIOD_INBOUND**')
  await staff.getByRole('heading', { name: '期间入库量', exact: true }).waitFor()
  assert.equal((await staff.locator('.detail-value').innerText()).replace(/\s+/g, ''), '5件')
  assert.equal(await staff.locator('tbody tr').count(), 5)
  const detailCells = staff.locator('tbody tr').first().locator('td')
  assert.equal((await detailCells.nth(0).innerText()).trim(), 'RK20260309000001')
  assert.equal((await detailCells.nth(1).innerText()).trim(), 'TCK00500005')
  assert.equal((await detailCells.nth(6).innerText()).trim(), '计入')
  await staff.screenshot({ path: join(shots, 'staff-statistics-detail.png') })
  await staff.getByRole('link', { name: '返回统计汇总' }).click()
  await staff.getByRole('heading', { name: '业务统计', exact: true }).waitFor()

  // 3. 结果核对：七项同表，系统值5、实际值7、差异+2，说明不保存
  await staff.getByRole('link', { name: '结果核对' }).click()
  await staff.waitForURL('**/staff/statistics/check')
  await staff.getByRole('heading', { name: '统计结果核对', exact: true }).waitFor()
  await setPeriod(staff, '2026-03-01', '2026-03-31')
  await staff.getByRole('button', { name: '重新查询', exact: true }).click()
  const inboundRow = staff.locator('table tbody tr', { hasText: '期间入库量' }).first()
  await inboundRow.getByLabel('期间入库量实际值').waitFor()
  await staff.getByRole('button', { name: '核对全部', exact: true }).click()
  await staff.getByText('请至少填写一项实际值', { exact: true }).waitFor()
  await inboundRow.getByLabel('期间入库量实际值').fill('-1')
  await staff.getByRole('button', { name: '核对全部', exact: true }).click()
  await staff.getByText('期间入库量的实际值须为非负整数', { exact: true }).waitFor()
  await inboundRow.getByLabel('期间入库量实际值').fill('7')
  const checkedResponse = staff.waitForResponse(response => response.url().includes('/statistics/reconciliation-checks'))
  await staff.getByRole('button', { name: '核对全部', exact: true }).click()
  await checkedResponse
  await inboundRow.locator('.check-status.diff').waitFor()
  const checkCells = inboundRow.locator('td')
  assert.equal((await checkCells.nth(1).innerText()).replace(/\s+/g, ' ').trim(), '5 件')
  assert.equal((await checkCells.nth(3).innerText()).trim(), '+2')
  assert.equal((await checkCells.nth(4).innerText()).trim(), '差异')
  assert.ok((await staff.locator('.check-note').innerText()).includes('不保存'))
  await staff.screenshot({ path: join(shots, 'staff-statistics-check.png') })
  await staff.reload()
  await staff.getByLabel('期间入库量实际值').waitFor()
  assert.equal(await staff.getByLabel('期间入库量实际值').inputValue(), '')
  assert.equal((await staff.locator('.check-status').first().innerText()).trim(), '未核对')

  // 4. 管理员侧栏入口与只读汇总
  await login(admin, 'admin005', 'TestPass0')
  assert.ok(await admin.getByRole('link', { name: '统计查询', exact: true }).isVisible())
  await admin.goto(base + '/admin/statistics')
  await admin.getByRole('heading', { name: '业务统计', exact: true }).waitFor()
  await admin.locator('article.statistic-card').first().waitFor()
  assert.equal(await admin.locator('article.statistic-card').count(), 7)

  // 5. 学生无统计入口，直接访问被重定向
  await login(student, '00105003', 'TestPass0')
  assert.equal(await student.getByRole('link', { name: '统计查询', exact: true }).count(), 0)
  await student.goto(base + '/staff/statistics')
  await student.waitForURL('**/student')
  assert.equal(new URL(student.url()).pathname, '/student')

  assert.deepEqual(errors, [])
  console.log('REQ-005 browser checks passed')
} finally {
  await browser.close()
}
