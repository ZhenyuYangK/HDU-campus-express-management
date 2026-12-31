import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { chromium, request } from 'playwright-core'

// 仅在Req003MySqlTest准备的独立测试库中串行运行。每批使用新编号，统计期间禁止其他写入。
assert.equal(process.env.REQ002_COVERAGE_TEST, 'true')
const run = process.env.REQ002_BROWSER_RUN
assert.match(run || '', /^\d{3}$/)
const prefix = 'QA' + run + '-'
const phone = '13800000001'
const owner = '00100001'
const pendingPhone = '13970200' + run
const target = '09270' + run
const missing = 'RK20000101000000'
const absent = 'TJ20000101000000'
const day = new Date(Date.now() + 28800000).toISOString().slice(0, 10)
const contexts = []
const data = (fields = {}) => ({ submissionId: randomUUID(), version: 0, ...fields })
const form = (key, receiverPhone = phone) => ({
  submissionId: randomUUID(), companyId: '1', trackingNo: prefix + key,
  receiverName: '核查员', receiverPhone, locationCode: 'A-1',
})
const path = p => 'inbounds/' + p.inboundNo
const mine = p => 'student/parcels/' + p.inboundNo
const pickup = (p, version = 0) => ({ pickupCode: p.pickupCode, phoneSuffix: '0001', version })
const link = (studentNo = target, version = 0) => data({ studentNo, version, confirmed: true })
const start = (version = 0) => data({ returnReason: '包装破损', returnDestination: '退回寄件人', version })
const finish = version => data({ version, handedOver: true })
const edit = (value = 'B-2', version = 0) => data({ field: 'locationCode', value, reason: '核对层位', version })
const complete = ret => 'returns/' + ret.returnNo + '/completion'
const passed = (id, result) => console.log(id, 'PASS', result)

async function call(client, url, body, expected = 200) {
  const res = body ? await client.post(url, { data: body }) : await client.get(url)
  const json = await res.json()
  assert.ok([expected].flat().includes(res.status()), url + ' ' + res.status() + ' ' + json.message)
  if (res.status() >= 400) assert.equal(json.data, null)
  return Array.isArray(expected) ? res.status() : json.data
}
async function session(identifier) {
  const client = await request.newContext({ baseURL: 'http://localhost:18080/api/v1/' })
  contexts.push(client)
  if (identifier) await call(client, 'sessions', { identifier, password: 'TestPass0' })
  return client
}
const [staff, other, student, admin, guest] = await Promise.all(
  ['staff001', 'staff001', owner, 'admin001', null].map(session))
const post = (url, body, expected) => call(staff, url, body, expected)
const register = (key, mobile) => post('inbounds', form(key, mobile), 201)
const read = p => call(staff, path(p))
const list = (filters, who = staff) => call(who, 'inbounds?' + new URLSearchParams(filters))
const check = trackingNo => call(staff, 'inbounds/check?companyId=1&trackingNo=' + trackingNo)
async function count(code) {
  const stats = await call(staff, 'statistics?from=' + day + '&to=' + day)
  assert.equal(stats.complete, true)
  const value = stats.indicators.find(i => i.indicator.code === code).value
  assert.ok(Number.isInteger(value))
  return value
}
async function unchanged(p, action) {
  const before = await read(p)
  await action()
  assert.deepEqual(await read(p), before)
}
async function denied(url, body) {
  for (const [who, status] of [[guest, 401], [admin, 403], [student, 403]]) {
    await call(who, url, body, status)
  }
}
async function race(a, b, success) {
  const result = await Promise.all([a, b])
  assert.ok(result.includes(409) && success.includes(result.find(v => v !== 409)), String(result))
  return result
}

async function registration() {
  const first = form('FIRST')
  const p = await post('inbounds', first, 201)
  const replay = await post('inbounds', first)
  assert.match(p.eventTime, /\+08:00$/)
  assert.match(replay.eventTime, /\+08:00$/)
  assert.deepEqual(replay, p)
  assert.equal((await list({ keyword: first.trackingNo })).total, 1)
  passed('T51', p.inboundNo + ' 重放时间一致 ' + p.eventTime)
  const n = await count('PERIOD_INBOUND')
  await unchanged(p, async () => {
    for (const field of Object.keys(form('BAD'))) {
      for (const value of [undefined, null, '   ']) {
        await post('inbounds', { ...form('BAD'), [field]: value }, 400)
      }
    }
    await post('inbounds', { ...form('BAD'), companyId: '99999999' }, 404)
    await denied('inbounds', form('BAD'))
    await denied(path(p) + '/duplicate-confirmations',
      { submissionId: randomUUID(), companyId: '1', trackingNo: prefix + 'FIRST', isDuplicate: true })
  })
  assert.equal((await list({ keyword: prefix + 'BAD' })).total, 0)
  assert.equal(await count('PERIOD_INBOUND'), n)
  passed('T23', '18×400, 404, 入库增量0')
  passed('T24', '登记与重复确认各401/403/403，原记录未变')

  await call(student, mine(p) + '/pickup', pickup(p))
  const old = await read(p)
  assert.equal(old.record.packageStatus, 'PICKED_UP')
  for (const extra of [{ sameParcel: true }, { previousInboundNo: p.inboundNo },
    { previousInboundNo: p.inboundNo, sameParcel: false }]) {
    await post('inbounds', { ...form('FIRST'), ...extra }, 400)
  }
  assert.equal((await list({ keyword: prefix + 'FIRST' })).total, 1)
  const next = await post('inbounds', { ...form('FIRST'), previousInboundNo: p.inboundNo, sameParcel: true }, 201)
  assert.notEqual(next.inboundNo, p.inboundNo)
  assert.notEqual(next.pickupCode, p.pickupCode)
  assert.equal((await read(next)).previousInboundNo, p.inboundNo)
  assert.deepEqual(await read(p), old)
  assert.equal(await count('PERIOD_INBOUND'), n + 1)
  passed('T25', [p.inboundNo, next.inboundNo].join(' -> '))
  return p
}

async function linking() {
  const waiting = []
  for (let i = 0; i < 4; i++) waiting.push(await register('QUEUE' + i, pendingPhone))
  const [p, competing, move, retired] = waiting
  const mixed = await register('MIXED', pendingPhone)
  const pages = []
  for (const page of [1, 2]) {
    const result = await list({ pendingOnly: true, keyword: prefix + 'QUEUE', page, size: 2 })
    assert.equal(result.total, 4)
    assert.equal(result.items.length, 2)
    pages.push(...result.items.map(row => row.inboundNo))
  }
  assert.deepEqual(pages, waiting.map(row => row.inboundNo))
  passed('T26', '待关联两页共4件，按入库顺序无重复')
  await unchanged(p, async () => {
    await post('inbounds/' + missing + '/link', link(), 404)
    await post(path(p) + '/link', link(), 404)
    await post(path(p) + '/link', link(owner), 409)
    await denied(path(p) + '/candidate', { studentNo: target })
    await denied(path(p) + '/link', link())
  })
  passed('T27', '404/404/409，候选与保存各401/403/403，详情不变')
  await call(admin, 'accounts', { accountNo: target, boundPhone: pendingPhone,
    accountName: '补测员', initialPassword: 'TestPass0', role: 'student' }, 201)
  const late = await session(target)
  assert.equal((await late.put('accounts/current/password', { data: { newPassword: 'ChangedPass2' } })).status(), 200)
  await call(late, mine(p), null, 404)
  const result = await race(post(path(mixed) + '/link', link(), [200, 409]),
    call(other, path(mixed) + '/link', link('00100002'), [409]), [200])
  const linked = await read(mixed)
  assert.equal(linked.studentNo, target)
  assert.equal(linked.record.version, 1)
  assert.equal(linked.pickupCode, mixed.pickupCode)
  passed('T52', mixed.inboundNo + ' 匹配/不匹配 ' + result)
  const candidate = await post(path(p) + '/candidate', { studentNo: target })
  assert.ok(candidate.matched && candidate.accountId)
  const before = await read(p)
  const n = await count('PERIOD_INBOUND')
  const res = await post(path(p) + '/link', link())
  const after = await read(p)
  assert.equal(after.linkMethod, '人工补关联')
  assert.equal(after.linkedBy, 'staff001')
  assert.match(after.linkedAt, /\+08:00$/)
  assert.equal(after.linkedAt, res.eventTime)
  assert.equal(after.studentNo, target)
  assert.equal((await call(late, mine(p))).inboundNo, p.inboundNo)
  assert.equal(after.pickupCode, before.pickupCode)
  assert.equal(after.record.arrivedAt, before.record.arrivedAt)
  assert.equal((await list({ keyword: prefix + 'QUEUE0' })).total, 1)
  assert.equal(await count('PERIOD_INBOUND'), n)
  await unchanged(p, () => post(path(p) + '/link', link(target, 1), 409))
  passed('T28', p.inboundNo + ' ' + after.linkedBy + ' ' + after.linkedAt + ' 入库增量0')
  const url = path(competing) + '/link'
  const pair = await race(post(url, link(), [200, 409]), call(other, url, link(), [200, 409]), [200])
  const current = await read(competing)
  assert.equal(current.record.version, 1)
  assert.equal(current.studentNo, target)
  assert.equal(current.pickupCode, competing.pickupCode)
  passed('T29', competing.inboundNo + ' ' + pair)
  const route = path(retired) + '/returns'
  const ret = await post(route, start(), 201)
  await unchanged(retired, () => post(path(retired) + '/link', link(target, 1), 409))
  await post(complete(ret), finish(1))
  await unchanged(retired, () => post(path(retired) + '/link', link(target, 2), 409))
  passed('T30', '待关联且已匹配手机号，退件中及已退件均409')
  const both = await race(post(path(move) + '/corrections', edit(), [201, 409]),
    call(other, path(move) + '/link', link(), [200, 409]), [201, 200])
  const saved = await read(move)
  assert.equal(saved.record.version, 1)
  assert.equal(saved.record.locationCode, both[0] === 201 ? 'B-2' : 'A-1')
  assert.equal(saved.corrections.length, both[0] === 201 ? 1 : 0)
  assert.equal(saved.studentNo, both[1] === 200 ? target : undefined)
  passed('T31', move.inboundNo + ' 更正/补关联 ' + both)
}

async function returns() {
  const p = await register('MANUAL')
  const route = path(p) + '/returns'
  const ref = await register('REFUSE')
  const request = await call(student, mine(ref) + '/refusals', { version: 0 })
  const studentRoute = path(ref) + '/refusals/' + request.requestNo + '/returns'
  const body = { ...start(1), returnReason: '学生拒收' }
  await unchanged(ref, async () => {
    await post(path(ref) + '/returns', start(1), 409)
    await post(path(ref) + '/refusals/JS00000000/returns', body, 409)
    await post(studentRoute, { ...start(1), returnReason: '其他' }, 400)
    await denied(studentRoute, body)
    await post(path(ref) + '/link', link(owner, 1), 409)
  })
  await unchanged(p, async () => {
    await post(route, { ...start(), returnSource: '学生拒收' }, 400)
    await post('inbounds/' + missing + '/returns', start(), 404)
    await post('returns/' + absent + '/completion', finish(1), 404)
    await denied(route, start())
  })
  await post(studentRoute, start(1), 201)
  const info = (await read(ref)).record.returnInfo
  assert.equal(info.returnSource, '学生拒收')
  assert.equal(info.returnReason, '包装破损')
  assert.equal(info.refusalRequestNo, request.requestNo)
  passed('T32', '错误来源/申请/入口、越权及不存在的RK与TJ均拒绝，当前申请未变')
  const ret = await post(route, start(), 201)
  const current = await read(p)
  assert.equal(current.record.returnInfo.startedAt, ret.eventTime)
  assert.equal(current.record.returnInfo.returnNo, ret.returnNo)
  const n = await count('PERIOD_RETURN_COMPLETED')
  await unchanged(p, async () => {
    await post(route, start(1), 409)
    await post(complete(ret), data({ version: 1, handedOver: false }), 400)
    await denied(complete(ret), finish(1))
    await denied('returns/' + ret.returnNo + '/corrections',
      data({ version: 1, reason: '核对去向', field: 'returnDestination', value: '退回原快递公司' }))
    await call(student, mine(p) + '/pickup', pickup(p, 1), 409)
  })
  assert.equal(await count('PERIOD_RETURN_COMPLETED'), n)
  const done = await post(complete(ret), finish(1))
  const closed = await read(p)
  assert.equal(closed.record.returnInfo.completedAt, done.eventTime)
  assert.equal(closed.record.returnInfo.startedAt, ret.eventTime)
  await unchanged(p, async () => {
    await post(complete(ret), finish(2), 409)
    await post(route, start(2), 409)
    await call(student, mine(p) + '/pickup', pickup(p, 2), 409)
  })
  assert.equal(await count('PERIOD_RETURN_COMPLETED'), n + 1)
  passed('T33', ret.returnNo + ' ' + done.eventTime + ' 完成量仅+1')
  const both = await register('PICK')
  const pair = await race(post(path(both) + '/returns', start(), [201, 409]),
    call(student, mine(both) + '/pickup', pickup(both), [200, 409]), [201, 200])
  const saved = await read(both)
  assert.equal(saved.record.version, 1)
  assert.equal(saved.record.packageStatus, pair[0] === 201 ? 'RETURNING' : 'PICKED_UP')
  assert.equal(!!saved.record.returnInfo, pair[0] === 201)
  assert.equal(!!saved.pickedUpAt, pair[1] === 200)
  passed('T34', both.inboundNo + ' 退件/取件 ' + pair)
  return p
}

async function terminal(p, status, metric) {
  const before = await read(p)
  const v = before.record.version
  assert.equal(before.record.packageStatus, status)
  const target = status === 'RETURNED' ? 'returns/' + before.record.returnInfo.returnNo : path(p)
  const url = target + '/corrections'
  const n = await count(metric)
  const append = data({ version: v, reason: '交接补记', note: '核对完成' })
  await unchanged(p, async () => {
    await post(path(p) + '/corrections', edit('C-1', v), 409)
    await post(path(p) + '/link', link(owner, v), 409)
    for (const key of ['reason', 'note']) {
      for (const value of [undefined, null, '  ']) {
        await post(url, { ...append, submissionId: randomUUID(), [key]: value }, 400)
      }
    }
    await denied(url, append)
  })
  await post(url, append, 201)
  const after = await read(p)
  assert.equal(after.corrections.length, 1)
  assert.equal(after.corrections[0].note, append.note)
  assert.equal(after.corrections[0].targetNo, target.split('/')[1])
  assert.equal(after.record.version, v + 1)
  assert.deepEqual({ ...after, corrections: [], record: { ...after.record, version: v } }, before)
  assert.equal(await count(metric), n)
  passed(status === 'RETURNED' ? 'T36' : 'T35', p.inboundNo + ' ' + status + ' 仅新增一条说明')
}

async function corrections() {
  const p = await register('EDIT')
  const url = path(p) + '/corrections'
  await unchanged(p, async () => {
    await post('inbounds/' + missing + '/corrections', edit(), 404)
    await post('returns/' + absent + '/corrections', edit(), 404)
    for (const key of ['field', 'value', 'reason', 'version']) {
      await post(url, { ...edit(), [key]: undefined }, 400)
    }
    await post(url, { ...edit(), field: 'packageStatus', value: 'PICKED_UP' }, 400)
    await post(url, { ...edit(), packageStatus: 'RETURNED' }, 400)
    await denied(url, edit())
  })
  passed('T37', '2×404，6×400，401/403/403，原值、版本、留痕均不变')
  const first = await post(url, edit(), 201)
  const second = await post(url, { ...edit('C-3', 1), reason: '二次移架' }, 201)
  const record = await read(p)
  assert.equal(record.record.locationCode, 'C-3')
  assert.deepEqual(record.corrections.map(h => [h.field, h.beforeValue, h.afterValue, h.reason, h.operator, h.correctedAt]), [
    ['locationCode', 'B-2', 'C-3', '二次移架', 'staff001', second.eventTime],
    ['locationCode', 'A-1', 'B-2', '核对层位', 'staff001', first.eventTime],
  ])
  assert.match(first.eventTime, /\+08:00$/)
  assert.match(second.eventTime, /\+08:00$/)
  passed('T38', p.inboundNo + ' 两条倒序留痕 ' + first.eventTime + ' ' + second.eventTime)
  const racing = await register('RACE')
  const result = await race(post(path(racing) + '/corrections', edit(), [201, 409]),
    call(other, path(racing) + '/returns', start(), [201, 409]), [201])
  const saved = await read(racing)
  assert.equal(saved.record.version, 1)
  assert.equal(saved.record.packageStatus, result[0] === 201 ? 'PENDING_PICKUP' : 'RETURNING')
  assert.equal(!!saved.record.returnInfo, result[1] === 201)
  assert.equal(saved.record.locationCode, result[0] === 201 ? 'B-2' : 'A-1')
  assert.equal(saved.corrections.length, result[0] === 201 ? 1 : 0)
  passed('T39', racing.inboundNo + ' 更正/开始退件 ' + result)
}

async function queries() {
  const p = await register('MATCH1')
  await register('MATCH2', '13900008888')
  const ret = await register('MATCH3')
  await post(path(ret) + '/returns', start(), 201)
  await post(path(p) + '/corrections', { ...edit(), field: 'receiverName', value: '李' }, 201)
  const filters = { packageStatus: 'PENDING_PICKUP', linkStatus: '已关联', keyword: prefix + 'MATCH' }
  await unchanged(p, async () => {
    for (const user of [staff, admin]) {
      const page = await list(filters, user)
      assert.equal(page.total, 1)
      assert.deepEqual(page.items.map(i => i.inboundNo), [p.inboundNo])
      assert.equal(page.items[0].receiverName, '*')
      assert.equal(page.items[0].receiverPhone, '138****0001')
      await call(user, 'inbounds/' + missing, null, 404)
      await call(user, 'inbounds?endDate=' + day, null, 400)
    }
    const detail = await call(admin, path(p))
    assert.equal(detail.record.receiverName, '*')
    assert.equal(detail.record.receiverPhone, '138****0001')
    assert.ok(!('pickupCode' in detail) && !('studentNo' in detail))
    assert.equal(detail.corrections.length, 1)
    for (const key of ['beforeValue', 'afterValue', 'reason', 'note', 'previousAccountId', 'newAccountId']) {
      assert.ok(!(key in detail.corrections[0]), key)
    }
  })
  passed('T40', '两角色三条件只命中 ' + p.inboundNo + '，单字姓名为*，缺起始日400，缺详情404')
}

async function browserChecks() {
  const browser = await chromium.launch({ channel: 'msedge', headless: true })
  try {
    const page = await browser.newPage({ viewport: { width: 1440, height: 1000 } })
    const errors = []
    page.on('pageerror', error => errors.push(error.name))
    page.setDefaultTimeout(7000)
    const dialog = page.getByRole('dialog')
    const btn = (name, root = page) => root.getByRole('button', { name, exact: true })
    const label = name => page.getByLabel(name, { exact: true })
    const nav = name => page.getByRole('link', { name, exact: true }).click()
    async function close() {
      await page.keyboard.press('Escape')
      await dialog.waitFor({ state: 'hidden' })
    }
    async function locate(no) {
      await label('入库或退件记录编号').fill(no)
      await btn('定位记录').click()
    }
    await page.goto('http://localhost:15173/login')
    await label('账号或绑定手机号').fill('staff001')
    await label('密码').fill('TestPass0')
    await btn('登录').click()
    const original = await register('OLD', '13900008889')
    await nav('收件入库')
    await label('快递公司').selectOption('1')
    await label('运单号').fill(prefix + 'OLD')
    await btn('查重').click()
    await dialog.getByText(original.inboundNo).waitFor()
    await dialog.getByText('待关联', { exact: true }).waitFor()
    await btn('更正记录', dialog).click()
    await label('更正字段').selectOption('trackingNo')
    await label('更正后的内容').fill(prefix + 'NEW')
    await label('更正原因').fill('核对面单')
    await btn('保存更正').click()
    await dialog.getByText('更正已保存。').waitFor()
    await close()
    assert.equal((await check(prefix + 'NEW')).open.inboundNo, original.inboundNo)
    assert.ok(!(await check(prefix + 'OLD')).open)
    await label('运单号').fill(prefix + 'OLD')
    await btn('查重').click()
    await page.getByText('未找到同公司同运单号的记录。').waitFor()
    await label('存放位置').selectOption('L-6')
    await label('收件人姓名').fill('复核员')
    await label('收件手机号').fill(phone)
    await btn('保存入库').click()
    await page.getByText('入库成功 · 已关联').waitFor()
    const fresh = (await check(prefix + 'OLD')).open
    assert.notEqual(fresh.inboundNo, original.inboundNo)
    await btn('继续入库').click()
    assert.equal(await label('快递公司').inputValue(), '1')
    assert.equal(await label('存放位置').inputValue(), 'L-6')
    for (const field of ['运单号', '收件人姓名', '收件手机号']) assert.equal(await label(field).inputValue(), '')
    await label('运单号').fill(prefix + 'OLD')
    await btn('查重').click()
    await dialog.getByText('已关联', { exact: true }).waitFor()
    passed('T45', '弹窗可区分待关联与已关联')
    await btn('不同包裹').click()
    await page.getByText('已记录为不同包裹，请先核对或更正运单号。').waitFor()
    assert.equal((await list({ keyword: prefix + 'OLD' })).total, 1)
    passed('T41', original.inboundNo + ' 改号后重新入库 ' + fresh.inboundNo)

    await page.getByRole('link', { name: /查看全部/ }).click()
    await page.getByText(/条 · 第1页/).waitFor()
    await btn('下一页').click()
    await page.getByText(/条 · 第2页/).waitFor()
    await btn('上一页').click()
    await page.getByText(/条 · 第1页/).waitFor()
    await page.getByRole('row').filter({ hasText: fresh.inboundNo }).waitFor()
    passed('T53', '最近入库经查看全部翻至第2页再返回，首屏含新入库记录')
    await nav('记录更正')
    await unchanged(original, async () => {
      await locate(missing)
      await dialog.getByText(/入库记录不存在/).waitFor()
      await close()
    })
    passed('T42', '不存在提示，原包裹详情未变')
    const stale = await register('STALE')
    await locate(stale.inboundNo)
    await label('更正字段').selectOption('locationCode')
    await label('更正后的内容').selectOption('D-4')
    await label('更正原因').fill('旧页面更正')
    await call(student, mine(stale) + '/pickup', pickup(stale))
    const done = await read(stale)
    assert.equal(done.record.packageStatus, 'PICKED_UP')
    const response = page.waitForResponse(r => r.url().endsWith('/corrections') && r.request().method() === 'POST')
    await btn('保存更正').click()
    assert.equal((await response).status(), 409)
    await btn('追加说明', dialog).waitFor()
    await dialog.getByText(/本次操作未保存/).waitFor()
    assert.equal(await label('更正字段').count(), 0)
    assert.deepEqual(await read(stale), done)
    await btn('追加说明', dialog).click()
    await btn('保存说明').waitFor()
    await close()
    passed('T43', stale.inboundNo + ' 取件后旧保存409，展示未保存提示与追加说明入口')

    const pending = await register('LATER', '13970300' + run)
    const number = '09271' + run
    await call(admin, 'accounts', { accountNo: number, boundPhone: '13970300' + run,
      accountName: '核对人', initialPassword: 'TempCase9', role: 'student' }, 201)
    await nav('待关联补关联')
    const search = label('运单号、收件人或手机号')
    await search.fill(prefix + 'LATER')
    await btn('查询').click()
    const row = page.getByRole('row').filter({ hasText: prefix + 'LATER' })
    await btn('补关联', row).click()
    await btn('更正记录', dialog).click()
    await label('更正字段').selectOption('locationCode')
    await label('更正后的内容').selectOption('D-4')
    await label('更正原因').fill('复核所在层')
    await btn('保存更正').click()
    await dialog.getByText('更正已保存。').waitFor()
    await btn('补关联', dialog).click()
    await label('学生学号').fill(number)
    await btn('核对账号').click()
    const preview = await dialog.getByText(/绑定手机号一致/).innerText()
    assert.ok(preview.includes(number) && preview.includes('核*'))
    await btn('确认补关联').click()
    await dialog.getByText('补关联成功。').waitFor()
    await dialog.getByText('人工补关联', { exact: true }).waitFor()
    assert.ok(preview.includes('139****0' + run) && !preview.includes('13970300' + run))
    const history = dialog.getByRole('region', { name: '关联历史' })
    assert.deepEqual(await history.locator('strong').allTextContents(), ['自动匹配 · 待关联', '人工补关联 · 已关联'])
    assert.equal(await history.getByText(/staff001/).count(), 2)
    passed('T46', pending.inboundNo + ' 已核对脱敏绑定号码、初始待关联及人工补关联历史')
    await close()
    const latest = await read(pending)
    assert.equal(latest.studentNo, number)
    assert.equal(latest.record.locationCode, 'D-4')
    assert.equal(latest.record.version, 2)
    passed('T44', pending.inboundNo + ' 更正返回补关联，版本2')

    const wrong = await register('PHYSICAL')
    await nav('退件办理')
    await btn('人工发起').click()
    await search.fill(prefix + 'PHYSICAL')
    await btn('查询').click()
    const manual = page.getByRole('row').filter({ hasText: prefix + 'PHYSICAL' })
    await btn('开始退件', manual).click()
    await btn('确认开始退件', dialog).waitFor()
    await dialog.getByText(/信息不一致时，请先更正记录/).waitFor()
    await btn('更正记录', dialog).click()
    await label('更正字段').selectOption('locationCode')
    await label('更正后的内容').selectOption('B-3')
    await label('更正原因').fill('实物层位不一致')
    await btn('保存更正').click()
    await dialog.getByText('更正已保存。').waitFor()
    await close()
    const corrected = await read(wrong)
    assert.equal(corrected.record.locationCode, 'B-3')
    assert.equal(corrected.record.packageStatus, 'PENDING_PICKUP')
    assert.equal(corrected.record.returnInfo, undefined)
    await post(path(wrong) + '/returns', start(1), 201)
    passed('T49', '实物不一致提示及更正入口有效，更正完成前无退件记录')
    const a = await register('TIME1')
    const b = await register('TIME2')
    const r1 = await post(path(a) + '/returns', start(), 201)
    const r2 = await post(path(b) + '/returns', start(), 201)
    await search.fill(r2.returnNo)
    await btn('查询').click()
    const progress = page.getByRole('row').filter({ hasText: r2.returnNo })
    await progress.getByText('退件中', { exact: true }).waitFor()
    assert.ok((await progress.innerText()).includes(b.inboundNo))
    const byReturnNo = await list({ keyword: r2.returnNo })
    assert.equal(byReturnNo.total, 1)
    assert.equal(byReturnNo.items[0].inboundNo, b.inboundNo)
    await nav('记录更正')
    await locate(r2.returnNo.toLowerCase())
    await dialog.getByText(b.inboundNo, { exact: true }).waitFor()
    assert.equal(await label('更正对象').inputValue(), '退件记录')
    assert.equal(await label('更正字段').inputValue(), 'returnReason')
    await label('更正字段').selectOption('returnDestination')
    await label('更正后的内容').selectOption('退回原快递公司')
    await label('更正原因').fill('按退件编号复核')
    await btn('保存更正').click()
    await dialog.getByText('更正已保存。').waitFor()
    await close()
    const amended = await read(b)
    assert.equal(amended.corrections[0].targetNo, r2.returnNo)
    assert.equal(amended.record.returnInfo.returnDestination, '退回原快递公司')
    const later = await post(complete(r2), finish(2))
    await new Promise(resolve => setTimeout(resolve, 1100))
    const last = await post(complete(r1), finish(1))
    assert.ok(last.eventTime > later.eventTime)
    const rows = await list({ keyword: prefix + 'TIME', timeField: 'completedAt', startDate: day, endDate: day })
    assert.equal(rows.total, 2)
    assert.deepEqual(rows.items.map(item => item.inboundNo), [a.inboundNo, b.inboundNo])
    await nav('退件办理')
    await search.fill(r2.returnNo)
    await btn('查询').click()
    await progress.getByText('已退件', { exact: true }).waitFor()
    await nav('记录更正')
    await locate(r2.returnNo)
    await btn('保存说明').waitFor()
    assert.equal(await label('更正对象').inputValue(), '退件记录')
    assert.equal(await label('更正字段').count(), 0)
    await close()
    passed('T47', r2.returnNo + ' 命中' + b.inboundNo + '，退件中更正去向，办结后仅可追加说明')
    await search.fill(prefix + 'TIME')
    await label('日期类型').selectOption('completedAt')
    await label('开始日期').fill(day)
    await label('结束日期').fill(day)
    await btn('查询').click()
    await page.getByText('共2条 · 第1页').waitFor()
    await page.getByRole('columnheader', { name: '退件完成时间' }).waitFor()
    const rendered = await page.locator('tbody tr').allInnerTexts()
    assert.ok(rendered[0].includes(a.inboundNo) && rendered[1].includes(b.inboundNo))
    assert.ok(rendered[0].includes(last.eventTime.slice(11, 19)))
    passed('T48', a.inboundNo + ' ' + last.eventTime + ' 排在' + b.inboundNo + ' ' + later.eventTime + '之前')
    await btn('重置').click()
    // 21件均有更正，跨页检查最早一件的两条留痕。
    const changed = []
    for (let i = 0; i <= 20; i++) {
      const item = await register('PAGE' + i)
      await post(path(item) + '/corrections', edit(), 201)
      changed.push(item)
    }
    await post(path(changed[0]) + '/corrections', edit('C-3', 1), 201)
    await search.fill(prefix + 'PAGE')
    await btn('查询').click()
    await page.getByText('共21条 · 第1页').waitFor()
    await btn('下一页').click()
    await page.getByText('共21条 · 第2页').waitFor()
    await btn('详情', page.getByRole('row').filter({ hasText: changed[0].inboundNo })).click()
    await dialog.getByText('B-2 → C-3').waitFor()
    const text = await dialog.innerText()
    assert.ok(text.indexOf('B-2 → C-3') < text.indexOf('A-1 → B-2'))
    await close()
    await page.getByText('共21条 · 第2页').waitFor()
    passed('T50', '更正页21件，第2页留痕倒序，返回保留页码')
    assert.deepEqual(errors, [])
  } finally {
    await browser.close()
  }
}

try {
  const picked = await registration()
  await linking()
  const returned = await returns()
  await terminal(picked, 'PICKED_UP', 'PERIOD_PICKUP')
  await terminal(returned, 'RETURNED', 'PERIOD_RETURN_COMPLETED')
  await corrections()
  await queries()
  await browserChecks()
} finally {
  await Promise.all(contexts.map(client => client.dispose()))
}
