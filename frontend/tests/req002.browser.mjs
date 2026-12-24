import assert from 'node:assert/strict'
import { verifyIntake } from './req002.intake.mjs'
import { mkdir } from 'node:fs/promises'
import { join } from 'node:path'
import { chromium, request } from 'playwright-core'

// Use a disposable, local database. A fresh 3-digit suffix isolates each run.
const base = 'http://localhost:15173'
const api = 'http://localhost:18080/api/v1/'
const suffix = process.env.REQ002_BROWSER_RUN
assert.match(suffix || '', /^[0-9]{3}$/)
const adminPassword = process.env.REQ002_BROWSER_ADMIN_PASSWORD
assert.ok(adminPassword, '请设置临时验收库管理员密码')
const staff = 'staff' + suffix
const student = '00155' + suffix
const mobile = '13812345' + suffix
const track = '00UI-' + suffix
const evidence = process.env.REQ002_EVIDENCE
if (evidence) await mkdir(evidence, { recursive: true })
const fixture = await request.newContext({ baseURL: api })
async function create(accountNo, boundPhone, role) {
  const res = await fixture.post('accounts', { data: {
    accountNo, boundPhone, accountName: '验收样例', initialPassword: 'TempCase9', role,
  } })
  assert.equal(res.status(), 201)
}
assert.equal((await fixture.post('sessions', { data: { identifier: 'admin001', password: adminPassword } })).status(), 200)
await create(staff, '13712345' + suffix, 'staff')
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const page = await browser.newPage({ viewport: { width: 1440, height: 960 } })
page.setDefaultTimeout(9000)
const errors = []
page.on('pageerror', err => errors.push(err.name))
const btn = (name, scope = page) => scope.getByRole('button', { name, exact: true })
const label = name => page.getByLabel(name, { exact: true })
const link = name => page.getByRole('link', { name, exact: true }).click()
const dialog = page.getByRole('dialog')
const row = page.getByRole('row').filter({ hasText: track }).first()
async function checkView(name) {
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), name)
  if (evidence) await page.screenshot({ path: join(evidence, name + '.png'), fullPage: name.startsWith('records-'), animations: 'disabled' })
}
async function login(identifier, password) {
  await page.goto(base + '/login')
  await label('账号或绑定手机号').fill(identifier)
  await label('密码').fill(password)
  await btn('登录').click()
}
async function close() {
  await page.keyboard.press('Escape')
  await dialog.waitFor({ state: 'hidden' })
}
try {
  await login(staff, 'TempCase9')
  await label('新密码').fill('NewCase9')
  await btn('保存新密码').click()
  await link('收件入库')
  await label('快递公司').selectOption({ label: '顺丰速运' })
  assert.equal(await label('存放位置').locator('optgroup option').count(), 72)
  await label('运单号').fill(track.toLowerCase())
  await label('收件人姓名').fill('样例人')
  await label('收件手机号').fill('123')
  await label('存放位置').selectOption({ label: 'L-6' })
  await btn('保存入库').click()
  await page.getByText('请输入以1开头的11位手机号').waitFor()
  await label('收件手机号').fill(mobile)
  await btn('查重').click()
  await page.getByText('未找到同公司同运单号的记录。').waitFor()
  await checkView('intake')
  // Only drop the response. The real service must persist the first request and replay it.
  const writes = []
  await page.route(api + 'inbounds', async route => {
    if (route.request().method() !== 'POST') return route.continue()
    writes.push(route.request().postDataJSON().submissionId)
    const result = await route.fetch()
    assert.equal(result.status(), writes.length === 1 ? 201 : 200)
    if (writes.length === 1) await route.abort('failed')
    else await route.fulfill({ response: result })
  })
  await btn('保存入库').click()
  await btn('重试原提交').click()
  await page.getByText('入库成功 · 待关联').waitFor()
  await page.unroute(api + 'inbounds')
  assert.equal(writes.length, 2)
  assert.equal(writes[0], writes[1])
  const registered = await fixture.get('inbounds?keyword=' + track)
  assert.equal((await registered.json()).data.total, 1)
  const code = await page.locator('.pickup-label strong').innerText()
  assert.match(code, /^[A-Z0-9]{6}$/)
  await row.waitFor()
  await page.emulateMedia({ media: 'print' })
  assert.equal(await page.locator('aside').isVisible(), false)
  // Ctrl+P must never show a previously verified code without a new print action.
  assert.equal(await page.locator('.pickup-label').isVisible(), false)
  await page.emulateMedia({ media: 'screen' })
  await btn('继续入库').click()
  assert.equal(await label('存放位置').inputValue(), 'L-6')
  assert.equal(await label('运单号').inputValue(), '')
  await label('运单号').fill(track)
  await btn('查重').click()
  await btn('返回入库').waitFor()
  assert.ok(await btn('返回入库').evaluate(el => el === document.activeElement))
  await close()
  assert.ok(await btn('查重').evaluate(el => el === document.activeElement))
  assert.equal(await label('运单号').inputValue(), track)
  await btn('查重').click()
  await btn('确认重复').click()
  await page.getByText('已确认重复，未新增入库记录。').waitFor()
  console.log('入库、标签、查重通过')
  await link('待关联补关联')
  await label('运单号、收件人或手机号').fill(track)
  await btn('查询').click()
  await btn('补关联', row).click()
  const wrong = '00166' + suffix
  await create(wrong, '13612345' + suffix, 'student')
  await label('学生学号').fill(wrong)
  await btn('核对账号').click()
  await dialog.getByText('学生绑定号码与收件手机号不一致').waitFor()
  assert.equal(await btn('确认补关联').count(), 0)
  await label('学生学号').fill(student)
  await btn('核对账号').click()
  await dialog.getByText('未找到学生').waitFor()
  await create(student, mobile, 'student')
  await btn('更正记录', dialog).click()
  await label('更正字段').selectOption('receiverPhone')
  await label('更正后的内容').fill(mobile)
  await dialog.getByText(/号码未变化/).waitFor()
  assert.equal(await btn('预览归属').count(), 0)
  assert.equal(await btn('保存更正').count(), 0)
  await btn('前往补关联').click()
  await label('学生学号').fill(student)
  await btn('核对账号').click()
  await btn('确认补关联').click()
  await dialog.getByText('补关联成功。').waitFor()
  await dialog.getByText(code, { exact: true }).waitFor()
  await close()
  await page.getByText('暂无符合条件的记录').waitFor()
  console.log('补关联通过')
  await link('记录更正')
  await btn('更正', row).click()
  await label('更正字段').selectOption('locationCode')
  await label('更正后的内容').selectOption({ label: 'B-3' })
  await label('更正原因').fill('核对货架')
  await btn('保存更正').click()
  await dialog.getByText('L-6 → B-3').waitFor()
  await btn('记录更正', dialog).click()
  await label('更正字段').selectOption('receiverPhone')
  await label('更正后的内容').fill(mobile)
  await dialog.getByText(/号码未变化/).waitFor()
  assert.equal(await btn('前往补关联').count(), 0)
  assert.equal(await btn('预览归属').count(), 0)
  await label('更正后的内容').fill('13912345' + suffix)
  await btn('预览归属').click()
  await dialog.getByText(/未匹配到账号/).waitFor()
  await label('更正原因').fill('核对面单')
  await btn('保存更正').click()
  await dialog.getByText('更正已保存。').waitFor()
  await dialog.getByText('待关联', { exact: true }).waitFor()
  await close()
  console.log('层位与手机号更正通过')
  await link('退件办理')
  await btn('人工发起').click()
  await btn('开始退件', row).click()
  await label('退件原因').selectOption({ label: '其他' })
  await label('退件去向').selectOption({ label: '退回寄件人' })
  await btn('确认开始退件').click()
  await dialog.getByText('请补充原因说明').waitFor()
  await label('原因说明').fill('外箱破损')
  await btn('确认开始退件').click()
  await dialog.getByText(/已开始退件/).waitFor()
  await btn('记录更正', dialog).click()
  assert.equal(await label('更正字段').locator('[value=receiverPhone]').count(), 0)
  await label('更正对象').selectOption({ label: '退件记录' })
  await label('更正字段').selectOption('returnDestination')
  await label('更正后的内容').selectOption({ label: '退回原快递公司' })
  await label('更正原因').fill('复核去向')
  await btn('保存更正').click()
  await dialog.getByText('退回寄件人 → 退回原快递公司').waitFor()
  await close()
  await btn('完成登记', row).click()
  await btn('确认完成登记').click()
  await dialog.getByText('请先确认实际交接').waitFor()
  await page.getByRole('checkbox').check()
  await btn('确认完成登记').click()
  await dialog.getByText('退件已完成。').waitFor()
  await btn('追加说明', dialog).click()
  assert.equal(await label('更正字段').count(), 0)
  await dialog.getByRole('textbox', {name:'追加说明'}).fill('已核实签收')
  await label('更正原因').fill('交接补记')
  await btn('保存说明').click()
  await dialog.getByText('已核实签收').waitFor()
  await close()
  console.log('人工退件、去向更正、交接完成、终态追加通过')
  await link('记录查询')
  await label('开始日期').fill('2026-01-01')
  await btn('查询').click()
  await page.getByText('请同时填写起止日期').waitFor()
  await btn('重置').click()
  await label('运单号、收件人或手机号').fill(track)
  await label('包裹状态').selectOption('RETURNED')
  await btn('查询').click()
  await row.waitFor()
  for (const [width, height] of [[1440,960],[1024,768],[390,844]]) {
    await page.setViewportSize({width,height})
    await page.evaluate(() => window.scrollTo(0, 0))
    await checkView('records-' + width)
    assert.ok(await page.locator('.parcel-list .table-scroll').evaluate(el => el.scrollWidth <= el.clientWidth))
    await btn('详情', row).click()
    await dialog.getByText('已核实签收').waitFor()
    await checkView('drawer-' + width)
    await close()
    assert.equal(await label('包裹状态').inputValue(), 'RETURNED')
  }
  await page.setViewportSize({width:1440,height:960})
  await link('收件入库')
  await label('快递公司').selectOption({ label: '顺丰速运' })
  await label('运单号').fill(track)
  await label('收件人姓名').fill('样例人')
  await label('收件手机号').fill(mobile)
  await label('存放位置').selectOption({ label: 'A-1' })
  await btn('保存入库').click()
  await btn('同一包裹再次到站').click()
  await btn('保存入库').click()
  await page.getByText('入库成功 · 已关联').waitFor()
  assert.notEqual(await page.locator('.pickup-label strong').innerText(), code)
  // REQ-003 has no implementation yet. Only this section uses a fixture for the student history.
  const no = await page.locator('.pickup-label div').last().innerText()
  const headers = { 'Access-Control-Allow-Origin': base, 'Access-Control-Allow-Credentials': 'true' }
  let posted = false
  const detailUrl = api + 'inbounds/' + no
  const startUrl = detailUrl + '/refusals/JS-ACTIVE/returns'
  await page.route(detailUrl, async route => {
    const response = await route.fetch()
    const json = await response.json()
    json.data.record.packageStatus = 'REFUSED_PENDING_RETURN'
    json.data.studentHistoryAvailable = true
    json.data.refusals = [
      { requestNo: 'JS-OLD', status: 'WITHDRAWN', requestedAt: '2026-12-01T12:00:00+08:00' },
      { requestNo: 'JS-ACTIVE', status: 'PENDING_RETURN', requestedAt: '2026-12-02T12:00:00+08:00' },
    ]
    await route.fulfill({ response, json })
  })
  await page.route(startUrl, async route => {
    const body = route.request().postDataJSON()
    posted = body.returnReason === '学生拒收' && body.version === 0 && !!body.submissionId
    await route.fulfill({ status: 409, headers, json: {
      code: 'CONFLICT', message: '申请已撤回', data: null, requestId: 'fixture-only',
    } })
  })
  await btn('详情', page.getByRole('row').filter({hasText:no})).click()
  await btn('开始退件', dialog).click()
  await dialog.getByText('拒收申请 JS-ACTIVE').waitFor()
  await label('退件去向').selectOption({label: '退回寄件人'})
  await btn('确认开始退件', dialog).click()
  await dialog.getByText('申请已撤回').waitFor()
  assert.ok(posted)
  await close()
  await page.unroute(detailUrl)
  await page.unroute(startUrl)
  console.log('学生拒收选取当前申请与撤回冲突提示通过（浏览器夹具）')
  // Real requests from two independent staff sessions. No intercepted routes in this section.
  const peer = await request.newContext({ baseURL: api })
  try {
    const secondStaff = 'staff' + String((Number(suffix) + 500) % 1000).padStart(3, '0')
    await create(secondStaff, '13512345' + suffix, 'staff')
    assert.equal((await peer.post('sessions', {
      data: { identifier: secondStaff, password: 'TempCase9' },
    })).status(), 200)
    assert.equal((await peer.put('accounts/current/password', {
      data: { newPassword: 'PeerCase9' },
    })).status(), 200)
    const companyId = (await (await peer.get('inbounds/options')).json()).data.companies[0].companyId
    const name = '联调核对' + suffix
    const batch = []
    for (let i = 0; i < 21; i++) {
      const res = await peer.post('inbounds', { data: {
        companyId, trackingNo: '00PAGE-' + suffix + '-' + i, receiverName: name,
        receiverPhone: '13412345' + suffix, locationCode: 'C-1', submissionId: 'batch-' + i,
      } })
      assert.equal(res.status(), 201)
      batch.push((await res.json()).data.inboundNo)
    }
    const deletion = await fixture.post('courier-companies/' + companyId + '/deletion-check')
    assert.equal(deletion.status(), 409)
    assert.match((await deletion.json()).message, /收件/)
    await link('记录查询')
    await label('运单号、收件人或手机号').fill('字'.repeat(51))
    await btn('查询').click()
    await page.getByText('关键词不能超过50个字符').waitFor()
    await label('运单号、收件人或手机号').fill(name)
    await btn('查询').click()
    await page.getByText('共21条 · 第1页').waitFor()
    assert.equal(await page.locator('tbody tr').count(), 20)
    await btn('下一页').click()
    await page.getByText('共21条 · 第2页').waitFor()
    const oldest = page.getByRole('row').filter({ hasText: batch[0] })
    await btn('详情', oldest).click()
    await btn('记录更正', dialog).click()
    await label('更正字段').selectOption('locationCode')
    await label('更正后的内容').selectOption({ label: 'C-2' })
    await label('更正原因').fill('旧页面提交')
    const competing = await peer.post('inbounds/' + batch[0] + '/corrections', { data: {
      field: 'locationCode', value: 'C-3', reason: '先核对货架', submissionId: 'race', version: 0,
    } })
    assert.equal(competing.status(), 201)
    const stale = page.waitForResponse(r => r.url().endsWith('/corrections'))
    await btn('保存更正').click()
    assert.equal((await stale).status(), 409)
    await dialog.getByText('记录发生变化，请刷新').waitFor()
    await btn('重新核对').click()
    await dialog.getByText('C-1 → C-3').waitFor()
    assert.ok(!(await dialog.innerText()).includes('旧页面提交'))
    await close()
    assert.equal(await label('运单号、收件人或手机号').inputValue(), name)
    await page.getByText('共21条 · 第2页').waitFor()
    await oldest.getByText('C-3', {exact: true}).waitFor()
    // Closing after a conflict must refresh the list too, even without reopening the detail.
    await btn('详情', oldest).click()
    await btn('记录更正', dialog).click()
    await label('更正后的内容').fill('旧页面收件人')
    await label('更正原因').fill('并发复核')
    assert.equal((await peer.post('inbounds/' + batch[0] + '/corrections', { data: {
      field: 'locationCode', value: 'C-4', reason: '第二次核对', submissionId: 'race-2', version: 1,
    } })).status(), 201)
    await btn('保存更正').click()
    await dialog.getByText('记录发生变化，请刷新').waitFor()
    await close()
    await oldest.getByText('C-4', { exact: true }).waitFor()
    await btn('查询').click()
    await page.getByText('共21条 · 第1页').waitFor()
    console.log('真实中文检索、跨页返回、公司引用保护、双工作人员并发更正通过')
    await verifyIntake({ page, peer, fixture, suffix, api, mobile, btn, label, link, dialog })
  } finally {
    await peer.dispose()
  }
  await btn('退出登录').click()
  await page.waitForURL('**/login')
  await login('admin001', adminPassword)
  await link('记录查询（只读）')
  await label('运单号、收件人或手机号').fill(track)
  await btn('查询').click()
  await btn('详情', row).click()
  await dialog.getByText('更正留痕').waitFor()
  assert.equal(await dialog.getByRole('button').count(), 1)
  assert.ok(!(await dialog.innerText()).includes(mobile))
  assert.ok(!(await dialog.innerText()).includes('取件码'))
  await close()
  await page.goto(base + '/staff/inbounds')
  await page.waitForURL('**/admin/accounts/create')
  await link('记录查询（只读）')
  await page.locator('.parcel-list tbody').waitFor()
  assert.equal((await page.request.delete(api + 'sessions/current')).status(), 200)
  await btn('刷新').click()
  await page.waitForURL('**/login')
  assert.equal(await page.locator('.parcel-list').count(), 0)
  assert.deepEqual(errors, [])
  console.log('三档视口、详情返回、重新入库、管理员只读与路由守卫通过')
} finally {
  await browser.close()
  await fixture.dispose()
}
