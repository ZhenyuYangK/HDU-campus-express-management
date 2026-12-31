import assert from 'node:assert/strict'
import { request } from 'playwright-core'

// The staff browser owns the new intake. Use an independent student session for the same parcel.
export async function verifyRefusal({ page, api, student, fixture, btn, label, dialog, close }) {
  const box = page.locator('.pickup-label')
  const no = await box.locator('div').last().innerText()
  const code = await box.locator('strong').innerText()
  const row = page.getByRole('row').filter({ hasText: no })
  const client = await request.newContext({ baseURL: api })
  const path = 'student/parcels/' + no
  async function data(response) {
    assert.equal(response.status(), 200)
    return (await response.json()).data
  }
  const refuse = version => client.post(path + '/refusals', {
    data: { version, reason: '现场核对包裹' },
  }).then(data)
  try {
    await data(await client.post('sessions', { data: { identifier: student, password: 'TempCase9' } }))
    await data(await client.put('accounts/current/password', { data: { newPassword: 'StudentCase9' } }))
    const original = await data(await client.get(path))
    assert.equal(original.pickupCode, code)
    const first = await refuse(original.version)
    await btn('打印标签').click()
    await page.getByText(/当前状态.*拒收待退件/).waitFor()
    assert.equal(await box.count(), 0)

    await btn('详情', row).click()
    await btn('开始退件', dialog).click()
    await dialog.getByText('拒收申请 ' + first.requestNo).waitFor()
    assert.equal(await dialog.getByText('取件码', { exact: true }).count(), 0)
    await label('退件去向').selectOption({ label: '退回寄件人' })
    const withdrawn = await data(await client.post(path + '/refusals/' + first.requestNo + '/withdraw', {
      data: { version: first.version },
    }))
    assert.equal(withdrawn.pickupCode, code)
    const oldUrl = api + 'inbounds/' + no + '/refusals/' + first.requestNo + '/returns'
    const stale = page.waitForResponse(r => r.url() === oldUrl && r.request().method() === 'POST')
    await btn('确认开始退件', dialog).click()
    assert.equal((await stale).status(), 409)
    await dialog.getByText(first.requestNo + ' · 已撤回').waitFor()
    await dialog.getByText(/本次操作未保存/).waitFor()
    await dialog.getByText('待取件', { exact: true }).waitFor()
    await dialog.getByText(code, { exact: true }).waitFor()
    assert.equal(await btn('确认开始退件', dialog).count(), 0)
    assert.equal((await data(await client.get(path))).returnNo, undefined)
    await close()

    const second = await refuse(withdrawn.version)
    assert.notEqual(second.requestNo, first.requestNo)
    await btn('详情', row).click()
    await btn('开始退件', dialog).click()
    await dialog.getByText('拒收申请 ' + second.requestNo).waitFor()
    await label('退件去向').selectOption({ label: '退回寄件人' })
    await btn('确认开始退件', dialog).click()
    await dialog.getByText(/已开始退件/).waitFor()
    const started = await data(await client.get(path))
    assert.equal(started.status, 'RETURNING')
    assert.equal(started.requestNo, second.requestNo)
    await btn('完成登记', dialog).click()
    await dialog.getByRole('checkbox').check()
    await btn('确认完成登记', dialog).click()
    await dialog.getByText('退件已完成。').waitFor()
    await dialog.getByText(second.requestNo + ' · 已退件').waitFor()
    assert.equal(await dialog.getByText('取件码', { exact: true }).count(), 0)
    const completed = await data(await client.get(path))
    const admin = await data(await fixture.get('inbounds/' + no))
    assert.equal(completed.status, 'RETURNED')
    assert.equal(completed.returnNo, started.returnNo)
    assert.equal(admin.record.returnInfo.returnNo, completed.returnNo)
    assert.equal(admin.record.returnInfo.completedAt, completed.completedAt)
    assert.equal(admin.record.returnInfo.refusalRequestNo, second.requestNo)
    assert.deepEqual(admin.refusals.map(r => r.status), ['RETURNED', 'WITHDRAWN'])
    assert.ok(admin.refusals.every(r => !r.reason))
    await close()
    await page.getByText(/当前状态.*已退件/).waitFor()
    console.log('真实拒收、撤回冲突回读、重新申请、交接与管理员脱敏通过')
  } finally {
    await client.dispose()
  }
}
