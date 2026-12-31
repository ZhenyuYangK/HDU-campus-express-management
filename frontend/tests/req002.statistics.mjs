import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { request } from 'playwright-core'

// 仅在Req003MySqlTest准备的独立库接入REQ-005后运行。测试期间不并行办理其他业务。
assert.equal(process.env.REQ002_STATISTICS_TEST, 'true')
const sessions = []
async function call(client, path, body, expected = 200) {
  const response = body ? await client.post(path, { data: body }) : await client.get(path)
  assert.equal(response.status(), expected, path)
  return (await response.json()).data
}
async function login(identifier) {
  const client = await request.newContext({ baseURL: 'http://localhost:18080/api/v1/' })
  sessions.push(client)
  await call(client, 'sessions', { identifier, password: 'TestPass0' })
  return client
}

try {
  const staff = await login('staff001')
  const first = await login('00100001')
  const second = await login('00100002')
  const day = new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10)
  const range = 'from=' + day + '&to=' + day
  async function counts() {
    const summary = await call(staff, 'statistics?' + range)
    assert.equal(summary.complete, true)
    return Object.fromEntries(summary.indicators.map(row => [row.indicator.code, row.value]))
  }
  const before = await counts()
  const register = phone => call(staff, 'inbounds', {
    submissionId: randomUUID(), companyId: '1', trackingNo: 'STAT-' + randomUUID().slice(0, 12),
    receiverName: '统计验收', receiverPhone: phone, locationCode: 'A-1',
  }, 201)
  const mine = p => 'student/parcels/' + p.inboundNo
  const record = p => 'inbounds/' + p.inboundNo
  const refuse = p => call(first, mine(p) + '/refusals', { version: p.version })
  async function returnParcel(p, refusal) {
    const path = record(p) + (refusal ? '/refusals/' + refusal.requestNo : '') + '/returns'
    const start = await call(staff, path, {
      submissionId: randomUUID(), version: refusal?.version ?? p.version,
      returnReason: refusal ? '学生拒收' : '包装破损', returnDestination: '退回寄件人',
    }, 201)
    const complete = { submissionId: randomUUID(), version: start.version, handedOver: true }
    const url = 'returns/' + start.returnNo + '/completion'
    const saved = await call(staff, url, complete)
    assert.deepEqual(await call(staff, url, complete), saved)
    return start.returnNo
  }

  // 更正归属终止原申请，新学生沿用原码取件。
  const moved = await register('13800000001')
  const ended = await refuse(moved)
  const receiverPhone = '13800000002'
  const candidate = await call(staff, record(moved) + '/candidate', { receiverPhone })
  const corrected = await call(staff, record(moved) + '/corrections', {
    submissionId: randomUUID(), version: ended.version, reason: '核实归属',
    field: 'receiverPhone', value: receiverPhone, expectedAccountId: candidate.accountId,
  }, 201)
  await call(first, mine(moved), null, 404)
  assert.equal((await call(staff, record(moved))).refusals[0].status, 'ENDED_BY_CORRECTION')
  const picked = await call(second, mine(moved) + '/pickup', {
    version: corrected.version, pickupCode: moved.pickupCode, phoneSuffix: '0002',
  })
  assert.equal(picked.status, 'PICKED_UP')

  const parcel = await register('13800000001')
  const old = await refuse(parcel)
  const restored = await call(first, mine(parcel) + '/refusals/' + old.requestNo + '/withdraw', { version: old.version })
  const active = await refuse(restored)
  const returned = await returnParcel(parcel, active)
  const manual = await register('13900009991')
  const manualReturn = await returnParcel(manual)
  const pending = await register('13900009992')
  assert.equal(pending.linkStatus, '待关联')

  const expected = {
    PERIOD_INBOUND: [moved.inboundNo, parcel.inboundNo, manual.inboundNo, pending.inboundNo],
    PERIOD_PICKUP: [moved.inboundNo],
    CURRENT_PENDING_PICKUP: [pending.inboundNo],
    PERIOD_EFFECTIVE_REFUSAL: [active.requestNo],
    PERIOD_RETURN_COMPLETED: [returned, manualReturn],
  }
  const after = await counts()
  for (const [indicator, ids] of Object.entries(expected)) {
    assert.equal(after[indicator] - before[indicator], ids.length, indicator)
    const records = new Set()
    for (let page = 1; page <= Math.ceil(after[indicator] / 100); page++) {
      const details = await call(staff, 'statistics/details?' + range + '&indicator=' + indicator + '&size=100&page=' + page)
      assert.equal(details.total, after[indicator])
      for (const item of details.items) {
        assert.ok(!('receiverName' in item || 'receiverPhone' in item || 'pickupCode' in item))
        records.add(item.recordNo)
      }
    }
    assert.equal(records.size, after[indicator])
    for (const id of ids) assert.ok(records.has(id), indicator)
    if (indicator === 'PERIOD_EFFECTIVE_REFUSAL') {
      assert.ok(!records.has(ended.requestNo) && !records.has(old.requestNo))
    }
    console.log(indicator, before[indicator], '->', after[indicator])
  }
} finally {
  await Promise.all(sessions.map(client => client.dispose()))
}
