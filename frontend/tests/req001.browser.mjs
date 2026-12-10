import assert from 'node:assert/strict'
import { mkdir } from 'node:fs/promises'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'

const extraModule = process.env.REQ001_PLAYWRIGHT_MODULE
const { chromium } = await import(extraModule ? pathToFileURL(extraModule).href : 'playwright-core')
const base = process.env.REQ001_FRONTEND || 'http://localhost:15173'
const apiBase = process.env.REQ001_BACKEND || 'http://localhost:18080/api/v1'
const evidence = process.env.REQ001_EVIDENCE
const runId = process.env.REQ001_BROWSER_RUN || '991'
assert.match(runId, /^9[0-9]{2}$/)
const studentNo = '00129' + runId
const staffNo = 'staff' + runId
const studentPhone = '138999' + runId + '01'
const staffPhone = '138999' + runId + '02'
const newPhone = '138999' + runId + '03'
const companyName = '浏览器验收快递' + runId
const renamedCompany = '浏览器更名快递' + runId
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const pageErrors = []
const adminContext = await browser.newContext({ viewport: { width: 1440, height: 1000 } })
const studentContext = await browser.newContext({ viewport: { width: 390, height: 844 } })
const otherContext = await browser.newContext({ viewport: { width: 1024, height: 768 } })
const admin = await adminContext.newPage()
const student = await studentContext.newPage()
const other = await otherContext.newPage()
for (const page of [admin, student, other]) {
  page.on('pageerror', error => pageErrors.push(error.name))
}

const heading = async (page, name) => {
  await page.getByRole('heading', { name, exact: true }).waitFor()
}

const screenshot = async (page, name) => {
  if (evidence) await page.screenshot({ path: join(evidence, name + '.png'), animations: 'disabled' })
}

async function login(page, loginId, password, target) {
  await page.goto(base + '/login')
  await page.getByLabel('账号或绑定手机号').fill(loginId)
  await page.getByLabel('密码', { exact: true }).fill(password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  if (target) await page.waitForURL('**/' + target)
}

async function create(page, number, name, phone, role) {
  await page.getByLabel('固定角色').selectOption(role)
  await page.getByLabel('账号', { exact: true }).fill(number)
  await page.getByLabel('账号姓名').fill(name)
  await page.getByLabel('绑定手机号', { exact: true }).fill(phone)
  await page.getByLabel('初始密码').fill('UiFixture1')
  await page.getByRole('button', { name: '创建账号', exact: true }).click()
  await page.getByRole('status').filter({ hasText: number }).waitFor()
}

async function sampleCookies(context) {
  const result = (await context.cookies()).find(cookie => cookie.name === 'EXPRESS_SESSION')
  assert.ok(result?.httpOnly)
  assert.equal(result.sameSite, 'Lax')
  return result.value
}

async function apiStatus(page, path) {
  return page.evaluate(async (url) => {
    const response = await fetch(url, { credentials: 'include' })
    return response.status
  }, apiBase + path)
}

try {
  if (evidence) await mkdir(evidence, { recursive: true })
  await admin.goto(base + '/login')
  await heading(admin, '登录校园驿站')
  await screenshot(admin, 'UI-001-01')
  await admin.getByLabel('账号或绑定手机号').fill(' admin001')
  await admin.getByLabel('密码', { exact: true }).fill('UiFixture1')
  await admin.getByRole('button', { name: '登录', exact: true }).click()
  await admin.getByText('请去掉首尾空白', { exact: true }).waitFor()
  await screenshot(admin, 'UI-001-02')

  await login(admin, 'admin001', process.env.REQ001_BROWSER_ADMIN_PASSWORD || 'FixtureAdmin2', 'admin/accounts/create')
  await create(admin, studentNo, '浏览器学生', studentPhone, 'student')
  await screenshot(admin, 'UI-001-03')
  await create(admin, staffNo, '浏览器员工', staffPhone, 'staff')

  await login(student, studentNo, 'UiFixture1', 'password')
  await login(other, studentPhone, 'UiFixture1', 'password')
  const firstCookie = await sampleCookies(studentContext)
  await sampleCookies(otherContext)
  const force = student.getByRole('dialog', { name: '请先修改密码' })
  await force.waitFor()
  assert.equal(await force.getByLabel('原密码').count(), 0)
  await student.keyboard.press('Escape')
  assert.ok(await force.isVisible())
  assert.equal(await apiStatus(student, '/storage-locations'), 403)
  await student.reload()
  await force.getByLabel('新密码').fill('UiFixture1')
  await force.getByRole('button', { name: '保存新密码' }).click()
  await force.getByText('新密码必须与当前密码不同', { exact: true }).waitFor()
  await screenshot(student, 'UI-001-05')
  await force.getByLabel('新密码').fill('UiFixture2')
  await force.getByRole('button', { name: '保存新密码' }).click()
  await heading(student, '学生首页')
  await student.waitForURL('**/student')
  assert.ok((await sampleCookies(studentContext)) !== firstCookie, '首次改密应换发会话Cookie')
  await other.reload()
  await heading(other, '登录校园驿站')
  await student.reload()
  await heading(student, '学生首页')

  await login(other, studentPhone, 'UiFixture2', 'student')
  await student.getByRole('link', { name: '修改密码', exact: true }).click()
  await heading(student, '修改密码')
  await student.getByLabel('原密码').fill('UiWrong12')
  await student.getByLabel('新密码').fill('UiFixture3')
  await student.getByRole('button', { name: '保存新密码' }).click()
  await student.getByText('原密码不正确', { exact: true }).waitFor()
  await screenshot(student, 'UI-001-04')
  await student.getByLabel('原密码').fill('UiFixture2')
  await student.getByRole('button', { name: '保存新密码' }).click()
  await student.getByRole('status').filter({ hasText: '密码已修改' }).waitFor()
  await other.reload()
  await heading(other, '登录校园驿站')
  await login(other, studentNo, 'UiFixture3', 'student')

  await admin.getByRole('link', { name: '重置密码', exact: true }).click()
  const resetForm = admin.locator('form')
  const resetButton = resetForm.getByRole('button', { name: '重置密码', exact: true })
  await admin.getByRole('button', { name: '选择 ' + studentNo, exact: true }).click()
  await admin.getByText(studentPhone, { exact: true }).waitFor()
  assert.equal(await resetButton.isDisabled(), true)
  await admin.getByLabel('已完成线下身份核对').check()
  await admin.getByLabel('临时密码').fill('UiFixture3')
  await resetButton.click()
  await admin.getByText('临时密码必须与目标账号当前密码不同', { exact: true }).waitFor()
  await admin.getByRole('button', { name: '选择 ' + staffNo, exact: true }).click()
  await admin.getByText(staffPhone, { exact: true }).waitFor()
  assert.equal(await admin.getByText('临时密码必须与目标账号当前密码不同', { exact: true }).count(), 0)
  assert.equal(await admin.getByLabel('已完成线下身份核对').isChecked(), false)
  await admin.getByRole('button', { name: '选择 ' + studentNo, exact: true }).click()
  await admin.getByText(studentPhone, { exact: true }).waitFor()
  await admin.getByLabel('已完成线下身份核对').check()
  await admin.getByLabel('临时密码').fill('ＵiFixture5')
  await resetButton.click()
  await admin.getByText(/不接受全角字符/).waitFor()
  await screenshot(admin, 'UI-001-06')
  await admin.getByLabel('临时密码').fill('UiFixture5')
  await resetButton.click()
  await admin.getByRole('status').filter({ hasText: '密码已重置' }).waitFor()
  await student.reload()
  await other.reload()
  await heading(student, '登录校园驿站')
  await heading(other, '登录校园驿站')

  await admin.getByRole('link', { name: '变更绑定手机号', exact: true }).click()
  await admin.getByRole('button', { name: '选择 ' + studentNo, exact: true }).click()
  await admin.getByLabel('已完成线下身份核对').check()
  await admin.getByLabel('新绑定手机号').fill(staffPhone)
  const phoneButton = admin.locator('form').getByRole('button', { name: '变更绑定手机号', exact: true })
  await phoneButton.click()
  await admin.getByText('新手机号已被其他账号占用', { exact: true }).waitFor()
  assert.ok(await admin.getByText(studentPhone, { exact: true }).isVisible())
  await screenshot(admin, 'UI-001-07')
  await admin.getByLabel('新绑定手机号').fill(newPhone)
  await phoneButton.click()
  await admin.getByText('绑定手机号已更新。', { exact: true }).waitFor()
  await login(student, studentPhone, 'UiFixture5')
  await student.getByText('账号、绑定手机号或密码不匹配', { exact: true }).waitFor()
  await login(student, newPhone, 'UiFixture5', 'password')
  await student.getByLabel('新密码').fill('UiFixture6')
  await student.getByRole('button', { name: '保存新密码' }).click()
  await heading(student, '学生首页')
  await student.waitForURL('**/student')
  await student.getByRole('button', { name: '退出登录', exact: true }).click()
  await heading(student, '登录校园驿站')
  assert.equal((await studentContext.cookies()).some(cookie => cookie.name === 'EXPRESS_SESSION'), false)

  await login(other, staffNo, 'UiFixture1', 'password')
  await other.getByLabel('新密码').fill('UiStaffNow1')
  await other.getByRole('button', { name: '保存新密码' }).click()
  await heading(other, '工作人员工作台')
  await other.goto(base + '/admin/reference/locations')
  await heading(other, '工作人员工作台')
  assert.equal(await apiStatus(other, '/storage-locations'), 403)

  await admin.getByRole('link', { name: '快递公司', exact: true }).click()
  await admin.getByRole('cell', { name: '顺丰速运', exact: true }).waitFor()
  await admin.getByRole('button', { name: '新增快递公司', exact: true }).click()
  const editor = admin.getByRole('dialog', { name: '新增快递公司' })
  await editor.getByLabel('快递公司名称').fill('　' + companyName + ' ')
  await screenshot(admin, 'UI-001-08')
  await editor.getByRole('button', { name: '保存', exact: true }).click()
  await admin.getByText('快递公司已新增。', { exact: true }).waitFor()
  await admin.getByRole('button', { name: '修改 ' + companyName, exact: true }).click()
  const rename = admin.getByRole('dialog', { name: '修改快递公司' })
  await rename.getByLabel('快递公司名称').fill(renamedCompany)
  await screenshot(admin, 'UI-001-09')
  await rename.getByRole('button', { name: '保存', exact: true }).click()
  await admin.getByText('公司名称已更新。', { exact: true }).waitFor()
  const deleteButton = admin.getByRole('button', { name: '删除 ' + renamedCompany })
  await deleteButton.click()
  await admin.getByText(/暂无法核实收件和寄件引用/).waitFor()
  await screenshot(admin, 'UI-001-10-真实引用未接入')
  await admin.getByRole('button', { name: '返回清单' }).click()
  assert.ok(await deleteButton.isVisible())

  // 仅替换预查响应以验证引用阻止和确认取消的前端状态。
  let hasReference = true
  await admin.route('**/deletion-check', async route => {
    await route.fulfill({
      status: hasReference ? 409 : 200,
      headers: { 'Access-Control-Allow-Origin': base, 'Access-Control-Allow-Credentials': 'true' },
      json: hasReference
        ? { code: 'CONFLICT', message: '该公司已有收件业务引用，已保留公司', data: null }
        : { code: 'OK', message: '成功', data: { confirmation: 'fixture-only' } },
    })
  })
  await deleteButton.click()
  await admin.getByText('该公司已有收件业务引用，已保留公司').waitFor()
  await screenshot(admin, 'UI-001-10-引用阻止界面夹具')
  await admin.getByRole('button', { name: '返回清单' }).click()
  hasReference = false
  await deleteButton.click()
  const dialog = admin.getByRole('dialog', { name: '确认删除快递公司' })
  await dialog.waitFor()
  await screenshot(admin, 'UI-001-11-确认界面夹具')
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  assert.ok(await deleteButton.isVisible())
  await admin.unroute('**/deletion-check')

  await admin.getByRole('link', { name: '存放位置', exact: true }).click()
  await admin.getByText('12个区 · 72个固定层位').waitFor()
  const locations = await admin.getByRole('listitem').allTextContents()
  assert.equal(locations.length, 72)
  assert.equal(new Set(locations).size, 72)
  assert.equal(locations.at(0), 'A-1')
  assert.equal(locations.at(-1), 'L-6')
  for (const width of [1440, 1024, 390]) {
    await admin.setViewportSize({ width, height: 900 })
    assert.ok(await admin.evaluate(() => document.documentElement.scrollWidth <= innerWidth), `宽度${width}页面溢出`)
    await heading(admin, '存放位置')
  }
  await admin.setViewportSize({ width: 1440, height: 1000 })
  await screenshot(admin, 'UI-001-12')
  assert.deepEqual(pageErrors, [])
  console.log('Edge验收通过：UI-001-01～12；UI-001-10引用阻止和11确认取消使用浏览器预查夹具；其余通过真实接口。')
} finally {
  await browser.close()
}
